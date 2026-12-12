"""Pair synthetic phones and MCP clients through the HTTP app, without a network."""

import base64
import hashlib
import secrets
import sqlite3
import time
import unittest
from contextlib import asynccontextmanager, closing, redirect_stdout
from io import StringIO
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import patch

import httpx

from three_things.__main__ import main
from three_things.access import PHONE_SCOPE, issue_invite, revoke_owner
from three_things.phone import issue_phone_invite
from three_things.remote import create_phone_app
from three_things.store import Store

if __package__:
    from . import test_http as oauth
else:
    import test_http as oauth


ORIGIN = oauth.ORIGIN
TODAY = "2030-01-21"
INBOX = {
    "ref": "c" * 64, "title": "Buy bread", "date": None, "slot": None, "deadline": None,
    "completed": False, "completed_day": None, "notes": None, "steps": [],
}
FIRST = dict(
    INBOX, ref="a" * 64, date=TODAY, slot=1, title="Collect the parcel", deadline="2030-01-22",
    notes="Use the side entrance.\nOpen after 10.", steps=["✓ Check the tracking link", "Find my ID"],
)
SECOND = dict(INBOX, ref="b" * 64, date=TODAY, slot=3, title="Renew the library card")
TOMORROW = dict(INBOX, ref="d" * 64, date="2030-01-22", slot=1, title="Wash the car")
FINISHED = dict(
    INBOX, ref="e" * 64, date=TODAY, slot=2, title="Empty the bins", completed=True, completed_day=TODAY,
)
ARCHIVED = dict(FINISHED, ref="f" * 64, slot=None, title="Dry the dishes", date="2030-01-19")
STEPS = ["Find the pickup code", "Check the opening hours", "Bring the code"]


def page(*tasks, today=TODAY, next_offset=None):
    rows = [{key: value for key, value in task.items() if key not in {"notes", "steps"}} for task in tasks]
    return {"today": today, "tasks": rows, "next_offset": next_offset}


class PhoneTest(unittest.IsolatedAsyncioTestCase):
    # Share the real SDK session, PKCE exchange and refresh flow with the HTTP tests.
    # The phone server, database, OAuth scope and consent page are independent.
    session = oauth.HttpTest.session
    pair = oauth.HttpTest.pair
    refresh = oauth.HttpTest.refresh

    def setUp(self):
        directory = TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.path = Path(directory.name) / "phone.sqlite"

    @asynccontextmanager
    async def server(self, app=None):
        if app is None:
            app = create_phone_app(self.path, ORIGIN)
        self.transport = httpx.ASGITransport(app=app)
        async with (
            app.router.lifespan_context(app),
            httpx.AsyncClient(transport=self.transport, base_url=ORIGIN) as browser,
        ):
            self.browser = browser
            registration = await browser.post("/register", json={
                "client_name": "Test assistant",
                "redirect_uris": [oauth.CALLBACK],
                "token_endpoint_auth_method": "none",
                "scope": PHONE_SCOPE,
            })
            self.assertEqual(registration.status_code, 201, registration.text)
            self.client_id = registration.json()["client_id"]
            yield

    async def consent(self, invite, decision="allow", *, origin=ORIGIN, csrf=None):
        verifier = secrets.token_urlsafe(48)
        challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest())
        response = await self.browser.get("/authorize", params={
            "client_id": self.client_id, "redirect_uri": oauth.CALLBACK, "response_type": "code",
            "scope": PHONE_SCOPE, "state": "round-trip", "resource": oauth.RESOURCE,
            "code_challenge": challenge.decode().rstrip("="), "code_challenge_method": "S256",
        })
        self.assertEqual(response.status_code, 302, response.text)
        page = await self.browser.get(response.headers["location"])
        self.assertEqual(page.status_code, 200, page.text)
        for field in ("planner", "inbox", "date", "status", "step", "note"):
            self.assertIn(field, page.text.lower())
        form = oauth.ConsentForm()
        form.feed(page.text)
        self.assertTrue(form.csrf)
        outcome = await self.browser.post(
            page.url, headers={"Origin": origin},
            data={"csrf": csrf or form.csrf, "invite": invite, "decision": decision},
        )
        return outcome, verifier

    def invite(self, owner):
        phone, assistant = issue_phone_invite(self.path, owner, ORIGIN)
        origin, code = phone.split("#")
        self.assertEqual(origin, ORIGIN)
        self.assertRegex(code, r"^[A-Za-z0-9_-]{32}$")
        self.assertNotEqual(code, assistant)
        return code, assistant

    async def post(self, path, body, token=None, status=200):
        headers = {"Authorization": f"Bearer {token}"} if token else {}
        response = await self.browser.post(path, headers=headers, json=body)
        self.assertEqual(response.status_code, status, response.text)
        if status == 200:
            return response.json()

    async def connect(self, owner="alice"):
        code, invite = self.invite(owner)
        phone = await self.post("/phone/connect", {"code": code})
        self.assertEqual(set(phone), {"token"})
        self.assertRegex(phone["token"], r"^[A-Za-z0-9_-]{43}$")
        tokens = await self.pair(invite)
        self.assertEqual(tokens["scope"], PHONE_SCOPE)
        return phone["token"], tokens

    async def sync(self, token, tasks, dismissed=(), status=200, *, today=TODAY):
        body = {"today": today, "tasks": tasks, "dismissed": list(dismissed)}
        return await self.post("/phone/sync", body, token, status)

    async def call(self, client, name, **args):
        result = await client.call_tool(name, args)
        self.assertFalse(result.isError, result.content)
        self.assertIsNotNone(result.structuredContent)
        return result.structuredContent

    async def propose(self, client, task=FIRST, steps=STEPS):
        proposal = await self.call(client, "propose_steps", ref=task["ref"], steps=steps)
        self.assertRegex(proposal["id"], r"^[0-9a-f]{32}$")
        self.assertEqual(proposal["status"], "pending")
        return {"id": proposal["id"], "ref": task["ref"], "steps": steps}

    def assert_purged(self):
        # Inspect live records, including rows no longer accessible via revoked credentials.
        with closing(sqlite3.connect(self.path)) as db:
            rows = "\n".join(db.iterdump())
        self.assertNotIn(FIRST["title"], rows)
        self.assertNotIn("side entrance", rows)
        self.assertNotIn("tracking link", rows)
        self.assertNotIn(STEPS[0], rows)

    async def test_phone_cli_uses_its_own_database_and_issues_working_codes(self):
        def cli(*args):
            with (
                patch("sys.argv", ["three-things", *args]),
                patch.object(Path, "home", return_value=self.path.parent),
                patch("os.umask"),
                redirect_stdout(StringIO()) as output,
            ):
                main()
                return output.getvalue().splitlines()

        # Capture the actual ASGI app passed to uvicorn without opening a listening socket.
        with patch("uvicorn.run") as run:
            cli("serve", "--phone", "--origin", ORIGIN)
        run.assert_called_once()
        self.assertFalse(run.call_args.kwargs["access_log"])
        phone, assistant = cli("phone-invite", "alice", "--origin", ORIGIN)
        self.assertTrue(phone.startswith(f"Phone: {ORIGIN}#"))
        self.assertTrue((self.path.parent / ".three-things/phone.sqlite3").is_file())
        self.assertFalse((self.path.parent / ".three-things/tasks.sqlite3").exists())
        async with self.server(run.call_args.args[0]):
            connected = await self.post("/phone/connect", {"code": phone.split("#")[1]})
            tokens = await self.pair(assistant.removeprefix("Assistant consent form: "))
            await self.sync(connected["token"], [FIRST])
            async with self.session(tokens["access_token"]) as client:
                self.assertEqual(await self.call(client, "list_phone_tasks"), page(FIRST))
            cli("revoke", "alice", "--phone")
            await self.assert_revoked(connected["token"], tokens)

    def test_https_and_separate_storage_required(self):
        with self.assertRaises(ValueError):
            create_phone_app(self.path, "http://tasks.example.org")
        with self.assertRaises(ValueError):
            issue_phone_invite(self.path, "alice", "http://tasks.example.org")
        legacy = self.path.with_name("legacy.sqlite")
        Store(legacy)
        with self.assertRaises(ValueError):
            create_phone_app(legacy, ORIGIN)
        with self.assertRaises(ValueError):
            issue_phone_invite(legacy, "alice", ORIGIN)
        # A grant for the old priority-only pilot did not cover the rest of the planner.
        narrow = self.path.with_name("old-phone.sqlite")
        with closing(sqlite3.connect(narrow)) as db:
            db.execute("PRAGMA application_id = 0x33545048")
        with self.assertRaises(ValueError):
            create_phone_app(narrow, ORIGIN)
        with self.assertRaises(ValueError):
            issue_phone_invite(narrow, "alice", ORIGIN)
        self.invite("alice")
        with self.assertRaises(ValueError):
            issue_phone_invite(self.path, "bob", "https://different.example.org")
        with self.assertRaises(ValueError):
            Store(self.path)
        with self.assertRaises(ValueError):
            issue_invite(self.path, "bob")

    async def test_distinct_one_use_codes_and_explicit_consent(self):
        async with self.server():
            resource = await self.browser.get("/.well-known/oauth-protected-resource/mcp")
            self.assertEqual(resource.json()["scopes_supported"], ["phone"])
            code, invite = self.invite("alice")
            await self.post("/phone/connect", {"code": invite}, status=401)
            for overrides in ({"origin": "https://other.example.org"}, {"csrf": "different-browser"}):
                rejected, _ = await self.consent(invite, **overrides)
                self.assertEqual(rejected.status_code, 403)
            rejected, _ = await self.consent(code)
            self.assertEqual(rejected.status_code, 403)
            denied, _ = await self.consent(invite, decision="deny")
            callback = httpx.URL(denied.headers["location"])
            self.assertEqual(callback.params["error"], "access_denied")
            self.assertNotIn("code", callback.params)
            await self.post("/phone/connect", {"code": code, "owner": "bob"}, status=400)
            phone = (await self.post("/phone/connect", {"code": code}))["token"]
            await self.post("/phone/connect", {"code": code}, status=401)
            tokens = await self.pair(invite)
            replay, _ = await self.consent(invite)
            self.assertEqual(replay.status_code, 403)
            with self.assertRaises(ValueError):
                self.invite("alice")
            for credential in (None, phone):
                await self.post("/mcp", {}, credential, 401)
            for credential in (None, tokens["access_token"]):
                await self.sync(credential, [FIRST], status=401)
                await self.post("/phone/disconnect", {}, credential, 401)

    async def test_only_planner_read_and_proposal_tools_and_retry_safe_review(self):
        async with self.server():
            phone, tokens = await self.connect()
            self.assertEqual(await self.sync(phone, [FIRST, SECOND]), {"drafts": []})
            async with self.session(tokens["access_token"]) as client:
                tools = (await client.list_tools()).tools
                self.assertEqual(
                    {tool.name: set(tool.inputSchema["properties"]) for tool in tools},
                    {"list_phone_tasks": {"offset"}, "get_phone_task": {"ref"}, "propose_steps": {"ref", "steps"}},
                )
                unexpected = await client.call_tool("list_phone_tasks", {"owner": "bob"})
                self.assertTrue(unexpected.isError)
                unexpected = await client.call_tool("get_phone_task", {"ref": FIRST["ref"], "owner": "bob"})
                self.assertTrue(unexpected.isError)
                unexpected = await client.call_tool("propose_steps", {
                    "ref": FIRST["ref"], "steps": ["Other"], "notes": "private",
                })
                self.assertTrue(unexpected.isError)
                self.assertEqual(await self.call(client, "list_phone_tasks"), page(FIRST, SECOND))
                draft = await self.propose(client)
                self.assertEqual(await self.propose(client), draft)
                conflict = await client.call_tool("propose_steps", {"ref": FIRST["ref"], "steps": ["Other"]})
                self.assertTrue(conflict.isError)
                self.assertEqual(await self.call(client, "get_phone_task", ref=FIRST["ref"]), FIRST)
                for _ in range(2):
                    self.assertEqual(await self.sync(phone, [FIRST, SECOND]), {"drafts": [draft]})
                for _ in range(2):
                    self.assertEqual(await self.sync(phone, [FIRST, SECOND], [draft["id"]]), {"drafts": []})
                other = await self.propose(client, steps=["Get a bag for the parcel"])
                self.assertEqual(await self.sync(phone, [FIRST, SECOND], [other["id"]]), {"drafts": []})
                # Both dismissals still apply if a client retries an earlier request out of order.
                for dismissed in (draft, other):
                    retry = await client.call_tool("propose_steps", {
                        "ref": dismissed["ref"], "steps": dismissed["steps"],
                    })
                    self.assertTrue(retry.isError)
                    self.assertEqual(await self.sync(phone, [FIRST, SECOND]), {"drafts": []})

    async def test_inbox_and_planned_tasks_accept_drafts_but_history_is_read_only(self):
        async with self.server():
            phone, tokens = await self.connect()
            # Slot 1 is occupied on two different dates. History also contains a legacy completion.
            legacy = dict(INBOX, ref="0" * 64, title="Sort receipts", completed=True)
            rows = [INBOX, TOMORROW, FIRST, FINISHED, SECOND, ARCHIVED, legacy]
            self.assertEqual(await self.sync(phone, rows), {"drafts": []})
            async with self.session(tokens["access_token"]) as client:
                self.assertEqual(await self.call(client, "list_phone_tasks"), page(*rows))
                for task in rows:
                    self.assertEqual(await self.call(client, "get_phone_task", ref=task["ref"]), task)
                for closed in (FINISHED, ARCHIVED, legacy):
                    denied = await client.call_tool("propose_steps", {"ref": closed["ref"], "steps": STEPS})
                    self.assertTrue(denied.isError)
                drafts = [
                    await self.propose(client, INBOX, ["Find a bakery"]),
                    await self.propose(client, TOMORROW, ["Get the bucket"]),
                    await self.propose(client),
                ]
                self.assertEqual(await self.propose(client), drafts[-1])
                blocked = await client.call_tool("propose_steps", {"ref": SECOND["ref"], "steps": ["Get the card"]})
                self.assertTrue(blocked.isError)
                self.assertCountEqual((await self.sync(phone, rows))["drafts"], drafts)
                removed = drafts.pop(0)
                self.assertCountEqual((await self.sync(phone, rows, [removed["id"]]))["drafts"], drafts)
                drafts.append(await self.propose(client, SECOND, ["Get the card"]))
                self.assertCountEqual((await self.sync(phone, rows))["drafts"], drafts)

    async def test_withdrawing_notes_and_steps_replaces_the_shared_details(self):
        async with self.server():
            phone, tokens = await self.connect()
            await self.sync(phone, [FIRST])
            async with self.session(tokens["access_token"]) as client:
                self.assertEqual(await self.call(client, "get_phone_task", ref=FIRST["ref"]), FIRST)
                redacted = dict(FIRST, notes=None, steps=[])
                await self.sync(phone, [redacted])
                self.assertEqual(await self.call(client, "get_phone_task", ref=FIRST["ref"]), redacted)
                self.assertEqual(await self.call(client, "list_phone_tasks"), page(FIRST))
            with closing(sqlite3.connect(self.path)) as db:
                records = "\n".join(db.iterdump())
            self.assertNotIn("side entrance", records)
            self.assertNotIn("tracking link", records)

    async def test_pages_preserve_phone_order_and_leave_notes_and_steps_for_details(self):
        async with self.server():
            phone, tokens = await self.connect()
            rows = [dict(INBOX, ref=f"{i:064x}", title=f"Errand {i}") for i in reversed(range(51))]
            rows[25] = FIRST
            await self.sync(phone, rows, today="2032-02-29")
            async with self.session(tokens["access_token"]) as client:
                for offset, next_offset in ((0, 25), (25, 50), (50, None)):
                    result = await client.call_tool("list_phone_tasks", {"offset": offset})
                    self.assertFalse(result.isError, result.content)
                    self.assertEqual(
                        result.structuredContent,
                        page(*rows[offset:offset + 25], today="2032-02-29", next_offset=next_offset),
                    )
                    self.assertNotIn("side entrance", str(result.content))
                    self.assertNotIn("tracking link", str(result.content))
                self.assertEqual(await self.call(client, "get_phone_task", ref=FIRST["ref"]), FIRST)
                for offset in (-1, 0.5, True):
                    self.assertTrue((await client.call_tool("list_phone_tasks", {"offset": offset})).isError)
                await self.sync(phone, rows[:25])
                self.assertEqual(await self.call(client, "list_phone_tasks"), page(*rows[:25]))

    async def test_row_and_body_limits_are_inclusive_and_reject_whole_uploads(self):
        async with self.server():
            phone, tokens = await self.connect()
            rows = [dict(INBOX, ref=f"{i:064x}") for i in range(1001)]
            rows[999] = dict(
                FIRST, notes=" \r\n\t" + "x" * 9994 + "😀",
                steps=["✓ " + "x" * 996 + "😀"] * 50,
            )
            self.assertEqual(await self.sync(phone, rows[:1000]), {"drafts": []})
            await self.sync(phone, rows, status=400)
            headers = {"Authorization": f"Bearer {phone}", "Content-Type": "application/json"}
            body = b'{"today":"2030-01-21","tasks":[],"dismissed":[]}'.ljust(2 * 1024 * 1024)
            oversized = await self.browser.post("/phone/sync", content=body + b" ", headers=headers)
            self.assertEqual(oversized.status_code, 400)
            async with self.session(tokens["access_token"]) as client:
                self.assertEqual(await self.call(client, "list_phone_tasks", offset=975), page(*rows[975:1000]))
                self.assertEqual(await self.call(client, "get_phone_task", ref=FIRST["ref"]), rows[999])
                exact = await self.browser.post("/phone/sync", content=body, headers=headers)
                self.assertEqual(exact.status_code, 200)
                self.assertEqual(await self.call(client, "list_phone_tasks"), page())

    async def test_phone_replacing_or_clearing_snapshot_invalidates_old_references(self):
        async with self.server():
            phone, tokens = await self.connect()
            await self.sync(phone, [FIRST])
            async with self.session(tokens["access_token"]) as client:
                await self.propose(client)
                replacement = dict(FIRST, ref="1" * 64, steps=["✓ Find my ID"])
                self.assertEqual(await self.sync(phone, [replacement]), {"drafts": []})
                self.assertTrue((await client.call_tool("get_phone_task", {"ref": FIRST["ref"]})).isError)
                result = await client.call_tool("propose_steps", {"ref": FIRST["ref"], "steps": STEPS})
                self.assertTrue(result.isError)
                await self.propose(client, replacement)
                self.assertEqual(await self.sync(phone, []), {"drafts": []})
                self.assertEqual(await self.call(client, "list_phone_tasks"), page())
                self.assertEqual(await self.sync(phone, [replacement]), {"drafts": []})

    async def test_two_owners_cannot_read_or_dismiss_each_others_proposals(self):
        async with self.server():
            alice, a = await self.connect("alice")
            bob, b = await self.connect("bob")
            await self.sync(alice, [FIRST])
            # A reference can occur in two accounts. Neither it nor a draft ID grants access.
            shared_ref = dict(INBOX, ref=FIRST["ref"], title="Replace the bike chain", notes="Borrow the tools")
            await self.sync(bob, [SECOND])
            async with self.session(a["access_token"]) as client:
                draft = await self.propose(client)
            async with self.session(b["access_token"]) as client:
                self.assertEqual(await self.call(client, "list_phone_tasks"), page(SECOND))
                private = await client.call_tool("get_phone_task", {"ref": FIRST["ref"]})
                self.assertTrue(private.isError)
                for text in (FIRST["title"], "side entrance", "tracking link"):
                    self.assertNotIn(text, str(private.content))
                rejected = await client.call_tool("propose_steps", {"ref": FIRST["ref"], "steps": STEPS})
                self.assertTrue(rejected.isError)
                self.assertNotIn(FIRST["title"], str(rejected.content))
                self.assertEqual(await self.sync(bob, [shared_ref], [draft["id"]]), {"drafts": []})
                self.assertEqual(await self.call(client, "get_phone_task", ref=FIRST["ref"]), shared_ref)
                other = await self.propose(client, shared_ref, ["Find the bike tools"])
            self.assertEqual(await self.sync(alice, [FIRST]), {"drafts": [draft]})
            revoke_owner(self.path, "alice")
            await self.assert_revoked(alice, a)
            self.assert_purged()
            self.assertEqual(await self.sync(bob, [shared_ref]), {"drafts": [other]})
            async with self.session(b["access_token"]) as client:
                self.assertEqual(await self.call(client, "list_phone_tasks"), page(shared_ref))

    async def assert_revoked(self, phone, tokens):
        await self.sync(phone, [], status=401)
        await self.post("/mcp", {}, tokens["access_token"], 401)
        self.assertEqual((await self.refresh(tokens)).json()["error"], "invalid_grant")

    async def test_disconnect_purges_data_before_pairing_again(self):
        async with self.server():
            phone, tokens = await self.connect()
            await self.sync(phone, [FIRST])
            async with self.session(tokens["access_token"]) as client:
                await self.propose(client)
            await self.post("/phone/disconnect", {"owner": "bob"}, phone, 400)
            self.assertEqual(await self.post("/phone/disconnect", {}, phone), {})
            await self.assert_revoked(phone, tokens)
            self.assert_purged()
            new_phone, new_tokens = await self.connect()
            self.assertNotEqual(new_phone, phone)
            async with self.session(new_tokens["access_token"]) as client:
                self.assertEqual(await self.call(client, "list_phone_tasks"), page(today=None))
            self.assertEqual(await self.sync(new_phone, [FIRST]), {"drafts": []})
            await self.assert_revoked(phone, tokens)

    async def test_invalid_snapshots_cannot_replace_or_dismiss_the_current_draft(self):
        async with self.server():
            phone, tokens = await self.connect()
            await self.sync(phone, [FIRST])
            async with self.session(tokens["access_token"]) as client:
                draft = await self.propose(client)
                invalid = [
                    [dict(INBOX, ref="A" * 64)], [dict(INBOX, ref="c" * 63)],
                    [dict(SECOND, slot=True)], [dict(SECOND, slot=4)], [dict(SECOND, slot="1")],
                    [dict(INBOX, title="   ")], [dict(INBOX, title="x" * 499 + "😀")],
                    [dict(INBOX, title="Hello\nthere")], [dict(INBOX, extras="private")],
                    [dict(INBOX, slot=1)], [dict(SECOND, slot=None)], [dict(SECOND, date="2030-02-29")],
                    [dict(INBOX, completed=1)], [dict(INBOX, completed_day=TODAY)],
                    [dict(ARCHIVED, completed_day="2030-04-31")], [dict(INBOX, deadline="2030-1-2")],
                    [dict(INBOX, steps=["Step"] * 51)], [dict(INBOX, steps=["x" * 999 + "😀"])],
                    [dict(INBOX, steps=["has\nbreak"])], [dict(INBOX, steps=[" trim"])],
                    [dict(INBOX, steps=[False])], [dict(INBOX, steps=None)],
                    [dict(INBOX, notes="x" * 9999 + "😀")], [dict(INBOX, notes="hidden\x00text")],
                    [dict(INBOX, notes=123)], [{k: v for k, v in INBOX.items() if k != "notes"}],
                    [dict(FIRST, title="Changed without a new reference")], [dict(FIRST, slot=2)],
                    [FIRST, dict(SECOND, ref=FIRST["ref"])], [FIRST, dict(SECOND, slot=1)],
                    [None],
                ]
                for index, rows in enumerate(invalid):
                    with self.subTest(case=index):
                        await self.sync(phone, rows, [draft["id"]], status=400)
                for today in (None, "2030-02-29", "20300121", "2030-1-21"):
                    await self.sync(phone, [], today=today, status=400)
                for dismissed in (["bad"], [draft["id"]] * 2, ["a" * 32, "b" * 32, "c" * 32, "d" * 32]):
                    await self.sync(phone, [], dismissed, status=400)
                for body in ({}, {"tasks": [], "dismissed": []}, {"today": TODAY, "tasks": [], "dismissed": [], "other": 1}):
                    await self.post("/phone/sync", body, phone, 400)
                for payload in (b"{", b'{"today":"2030-01-21","tasks":[],"tasks":[],"dismissed":[]}', b"\xff"):
                    response = await self.browser.post(
                        "/phone/sync", content=payload,
                        headers={"Authorization": f"Bearer {phone}", "Content-Type": "application/json"},
                    )
                    self.assertEqual(response.status_code, 400)
                self.assertEqual(await self.call(client, "list_phone_tasks"), page(FIRST))
                self.assertEqual(await self.sync(phone, [FIRST]), {"drafts": [draft]})

    async def test_steps_are_distinct_safe_single_lines_with_android_length_limits(self):
        async with self.server():
            phone, tokens = await self.connect()
            boundary = dict(FIRST, title="x" * 498 + "😀")
            await self.sync(phone, [boundary])
            async with self.session(tokens["access_token"]) as client:
                invalid = [
                    [], ["a", "b", "c", "d"], [None], [False], ["  "], ["✓ Already done"],
                    ["First step", "  FIRST   step."], ["x" * 239 + "😀"], ["line\nbreak"],
                    ["line\rbreak"], ["hidden\x00text"], ["one\u2028two"], ["direction\u202e"],
                ]
                for index, steps in enumerate(invalid):
                    with self.subTest(case=index):
                        result = await client.call_tool("propose_steps", {"ref": FIRST["ref"], "steps": steps})
                        self.assertTrue(result.isError)
                self.assertEqual(await self.sync(phone, [boundary]), {"drafts": []})
                draft = await self.propose(client, boundary, ["x" * 238 + "😀"])
                self.assertEqual(await self.sync(phone, [boundary]), {"drafts": [draft]})

    async def test_unclaimed_codes_expire_or_can_be_revoked(self):
        async with self.server():
            phone, assistant = self.invite("alice")
            revoke_owner(self.path, "alice")
            await self.post("/phone/connect", {"code": phone}, status=401)
            rejected, _ = await self.consent(assistant)
            self.assertEqual(rejected.status_code, 403)
            phone, assistant = self.invite("bob")
            with patch("three_things.phone.time.time", return_value=time.time() + 601):
                await self.post("/phone/connect", {"code": phone}, status=401)
                expired, _ = await self.consent(assistant)
                self.assertEqual(expired.status_code, 403)

    async def test_proposal_expires_even_when_snapshot_is_refreshed(self):
        async with self.server():
            phone, tokens = await self.connect()
            await self.sync(phone, [FIRST])
            async with self.session(tokens["access_token"]) as client:
                draft = await self.propose(client)
            now = time.time()
            with patch("three_things.phone.time.time", return_value=now + 3600):
                self.assertEqual(await self.sync(phone, [FIRST]), {"drafts": [draft]})
            with patch("three_things.phone.time.time", return_value=now + 86401):
                self.assertEqual(await self.sync(phone, [FIRST]), {"drafts": []})

    async def test_expired_snapshot_cannot_be_read_or_used_for_a_proposal(self):
        async with self.server():
            phone, tokens = await self.connect()
            await self.sync(phone, [FIRST])
            async with self.session(tokens["access_token"]) as client:
                await self.propose(client)
            with patch("three_things.phone.time.time", return_value=time.time() + 86401):
                refreshed = await self.refresh(tokens)
                self.assertEqual(refreshed.status_code, 200, refreshed.text)
                async with self.session(refreshed.json()["access_token"]) as client:
                    self.assertEqual(await self.call(client, "list_phone_tasks"), page(today=None))
                    self.assertTrue((await client.call_tool("get_phone_task", {"ref": FIRST["ref"]})).isError)
                    result = await client.call_tool("propose_steps", {"ref": FIRST["ref"], "steps": STEPS})
                    self.assertTrue(result.isError)
                self.assert_purged()
