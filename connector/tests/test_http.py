"""Pair synthetic users through OAuth and exercise MCP in process, without a network."""

import base64
import hashlib
import secrets
import unittest
from contextlib import asynccontextmanager
from html.parser import HTMLParser
from pathlib import Path
from tempfile import TemporaryDirectory

import httpx
from mcp import ClientSession
from mcp.client.streamable_http import streamable_http_client

from three_things.access import issue_invite, revoke_owner
from three_things.remote import create_app
from three_things.store import Store


ORIGIN = "https://tasks.example.org"
RESOURCE = ORIGIN + "/mcp"
CALLBACK = "http://127.0.0.1:41000/callback"


class ConsentForm(HTMLParser):
    csrf = None

    def handle_starttag(self, tag, attrs):
        fields = dict(attrs)
        if tag == "input" and fields.get("name") == "csrf":
            self.csrf = fields.get("value")


class HttpTest(unittest.IsolatedAsyncioTestCase):
    @asynccontextmanager
    async def server(self):
        # Enter and leave the MCP task group in the same asyncio task.
        with TemporaryDirectory() as directory:
            self.path = Path(directory) / "test.sqlite"
            app = create_app(Store(self.path), ORIGIN)
            self.transport = httpx.ASGITransport(app=app)
            async with app.router.lifespan_context(app):
                async with httpx.AsyncClient(transport=self.transport, base_url=ORIGIN) as browser:
                    self.browser = browser
                    yield

    @asynccontextmanager
    async def session(self, token):
        headers = {"Authorization": f"Bearer {token}"}
        async with httpx.AsyncClient(transport=self.transport, headers=headers) as client:
            async with streamable_http_client(RESOURCE, http_client=client) as (read, write, _):
                async with ClientSession(read, write) as session:
                    await session.initialize()
                    yield session

    async def register(self):
        response = await self.browser.post("/register", json={
            "client_name": "Test assistant",
            "redirect_uris": [CALLBACK],
            "token_endpoint_auth_method": "none",
            "scope": "tasks",
        })
        self.assertEqual(response.status_code, 201, response.text)
        self.client_id = response.json()["client_id"]

    async def consent(self, invite, decision="allow", *, origin=ORIGIN, csrf=None):
        verifier = secrets.token_urlsafe(48)
        challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest())
        response = await self.browser.get("/authorize", params={
            "client_id": self.client_id, "redirect_uri": CALLBACK, "response_type": "code",
            "scope": "tasks", "state": "round-trip", "resource": RESOURCE,
            "code_challenge": challenge.decode().rstrip("="), "code_challenge_method": "S256",
        })
        self.assertEqual(response.status_code, 302)
        page = await self.browser.get(response.headers["location"])
        self.assertEqual(page.status_code, 200, page.text)
        form = ConsentForm()
        form.feed(page.text)
        self.assertTrue(form.csrf)
        outcome = await self.browser.post(
            page.url, headers={"Origin": origin},
            data={"csrf": form.csrf if csrf is None else csrf, "invite": invite, "decision": decision},
        )
        return outcome, verifier

    async def pair(self, invite):
        outcome, verifier = await self.consent(invite)
        self.assertEqual(outcome.status_code, 303, outcome.text)
        callback = httpx.URL(outcome.headers["location"])
        self.assertEqual(str(callback.copy_with(query=None)), CALLBACK)
        self.assertEqual(callback.params["state"], "round-trip")
        response = await self.browser.post("/token", data={
            "client_id": self.client_id, "redirect_uri": CALLBACK, "resource": RESOURCE,
            "grant_type": "authorization_code", "code": callback.params["code"], "code_verifier": verifier,
        })
        self.assertEqual(response.status_code, 200, response.text)
        return response.json()

    async def refresh(self, tokens):
        return await self.browser.post("/token", data={
            "client_id": self.client_id, "grant_type": "refresh_token",
            "refresh_token": tokens["refresh_token"], "resource": RESOURCE,
        })

    async def test_discovery_and_unauthenticated_access(self):
        async with self.server():
            response = await self.browser.post("/mcp", json={})
            self.assertEqual(response.status_code, 401)
            metadata = ORIGIN + "/.well-known/oauth-protected-resource/mcp"
            self.assertIn(metadata, response.headers["www-authenticate"])
            resource = (await self.browser.get(metadata)).json()
            self.assertEqual(resource["resource"], RESOURCE)
            self.assertEqual(resource["authorization_servers"][0].rstrip("/"), ORIGIN)
            oauth = (await self.browser.get("/.well-known/oauth-authorization-server")).json()
            self.assertEqual(oauth["registration_endpoint"], ORIGIN + "/register")
            self.assertIn("S256", oauth["code_challenge_methods_supported"])

    async def test_pairing_code_is_single_use_and_consent_can_be_denied(self):
        async with self.server():
            await self.register()
            invite = issue_invite(self.path, "alice")
            await self.pair(invite)
            replay, _ = await self.consent(invite)
            self.assertIn(replay.status_code, (400, 401, 403))
            with self.assertRaisesRegex(ValueError, "already in use"):
                issue_invite(self.path, "alice")
            denied, _ = await self.consent(issue_invite(self.path, "alice", existing=True), decision="deny")
            callback = httpx.URL(denied.headers["location"])
            self.assertEqual(callback.params["error"], "access_denied")
            self.assertNotIn("code", callback.params)

    async def test_consent_requires_matching_site_and_browser(self):
        async with self.server():
            await self.register()
            invite = issue_invite(self.path, "alice")
            for overrides in ({"origin": "https://other.example.org"}, {"csrf": "different-browser"}):
                rejected, _ = await self.consent(invite, **overrides)
                self.assertEqual(rejected.status_code, 403)
            await self.pair(invite)

    async def test_revocation_also_cancels_pending_codes_and_invites(self):
        async with self.server():
            await self.register()
            invite = issue_invite(self.path, "alice")
            pending = issue_invite(self.path, "alice", existing=True)
            outcome, verifier = await self.consent(invite)
            code = httpx.URL(outcome.headers["location"]).params["code"]
            revoke_owner(self.path, "alice")
            response = await self.browser.post("/token", data={
                "client_id": self.client_id, "redirect_uri": CALLBACK, "resource": RESOURCE,
                "grant_type": "authorization_code", "code": code, "code_verifier": verifier,
            })
            self.assertEqual(response.json()["error"], "invalid_grant")
            rejected, _ = await self.consent(pending)
            self.assertEqual(rejected.status_code, 403)

    async def test_same_client_separate_owners_refresh_and_revocation(self):
        async with self.server():
            await self.register()
            alice = await self.pair(issue_invite(self.path, "alice"))
            bob = await self.pair(issue_invite(self.path, "bob"))
            async with self.session(alice["access_token"]) as client:
                tools = await client.list_tools()
                self.assertIn("add_task", {tool.name for tool in tools.tools})
                created = await client.call_tool("add_task", {"title": "Collect keys", "request_id": "one"})
                self.assertFalse(created.isError, created.content)
                task = created.structuredContent
            async with self.session(bob["access_token"]) as client:
                self.assertEqual((await client.call_tool("list_tasks")).structuredContent, {"tasks": []})
                blocked = await client.call_tool("complete_task", {
                    "task_id": task["id"], "revision": task["revision"],
                })
                self.assertTrue(blocked.isError)
                self.assertNotIn(task["title"], str(blocked.content))

            refreshed = await self.refresh(alice)
            self.assertEqual(refreshed.status_code, 200, refreshed.text)
            tokens = refreshed.json()
            self.assertNotEqual(tokens["refresh_token"], alice["refresh_token"])
            self.assertEqual((await self.refresh(alice)).json()["error"], "invalid_grant")
            async with self.session(tokens["access_token"]) as client:
                self.assertEqual((await client.call_tool("list_tasks")).structuredContent, {"tasks": [task]})
            revoke_owner(self.path, "alice")
            headers = {"Authorization": "Bearer " + tokens["access_token"]}
            self.assertEqual((await self.browser.post("/mcp", headers=headers, json={})).status_code, 401)
            self.assertEqual((await self.refresh(tokens)).json()["error"], "invalid_grant")
            async with self.session(bob["access_token"]) as client:
                self.assertEqual((await client.call_tool("list_tasks")).structuredContent, {"tasks": []})
