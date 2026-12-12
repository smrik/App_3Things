"""Authenticated Streamable HTTP endpoint and browser consent screen."""

import secrets
from html import escape
from pathlib import Path
from urllib.parse import urlsplit

from mcp.server.auth.middleware.auth_context import get_access_token
from mcp.server.auth.provider import construct_redirect_uri
from mcp.server.auth.settings import AuthSettings, ClientRegistrationOptions, RevocationOptions
from mcp.server.fastmcp import FastMCP
from mcp.server.transport_security import TransportSecuritySettings
from pydantic import AnyHttpUrl
from starlette.applications import Starlette
from starlette.requests import Request
from starlette.responses import HTMLResponse, RedirectResponse, Response

from .access import Access
from .phone import PhoneMCP, initialize_phone, register_phone, with_expiry
from .store import Store
from .tools import register_tools

HEADERS = {
    "Cache-Control": "no-store",
    "Referrer-Policy": "same-origin",
    "Content-Security-Policy": "default-src 'none'; frame-ancestors 'none'; base-uri 'none'; style-src 'unsafe-inline'",
    "X-Content-Type-Options": "nosniff",
}


def _page(content: str, status: int = 200) -> HTMLResponse:
    return HTMLResponse(f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Connect to 3 Things</title>
<style>
body {{color-scheme:light dark; margin:0; padding:24px; font:16px/1.5 system-ui,sans-serif;
       color:light-dark(#09090b,#f4f5f7); background:light-dark(#f4f5f7,#121418)}}
main {{max-width:26rem; margin:10vh auto; overflow-wrap:anywhere}}
h1 {{font-size:24px; letter-spacing:-.02em}} label {{font-weight:600}}
input,button {{font:inherit; border:0; border-radius:2px; padding:12px 16px;
               background:light-dark(#fff,#1c1f26); color:inherit}}
input {{display:block; width:100%; box-sizing:border-box; margin:8px 0 24px}}
button {{cursor:pointer}} button[value=allow] {{background:light-dark(#09090b,#f4f5f7);
        color:light-dark(#fff,#1c1f26); margin-right:8px}}
</style><main>{content}</main></html>""", status_code=status, headers=HEADERS)


def _owner() -> str:
    token = get_access_token()
    return token.subject if token and token.subject else ""


def create_app(store: Store, origin: str) -> Starlette:
    return _create_app(store.path, origin, store=store)


def create_phone_app(path: Path, origin: str) -> Starlette:
    return with_expiry(_create_app(path, initialize_phone(path, origin), store=None), path)


def _create_app(path: Path, origin: str, *, store: Store | None) -> Starlette:
    issuer = AnyHttpUrl(origin)
    if issuer.username or issuer.password or issuer.path != "/" or issuer.query or issuer.fragment:
        raise ValueError("Provide the server origin without a path, credentials or query string.")
    origin = str(issuer).rstrip("/")
    url = urlsplit(origin)
    if url.scheme != "https" and not (url.scheme == "http" and url.hostname in ("localhost", "127.0.0.1")):
        raise ValueError("Use HTTPS for hosted connections or HTTP on localhost.")
    phone = store is None
    access = Access(path, origin, phone=phone)
    server_class = PhoneMCP if phone else FastMCP
    server = server_class(
        "3 Things Phone" if phone else "3 Things", stateless_http=True, json_response=True, log_level="WARNING",
        auth_server_provider=access,
        auth=AuthSettings(
            issuer_url=issuer, resource_server_url=AnyHttpUrl(access.resource),
            required_scopes=[access.scope],
            client_registration_options=ClientRegistrationOptions(
                enabled=True, valid_scopes=[access.scope], default_scopes=[access.scope]
            ),
            revocation_options=RevocationOptions(enabled=True),
        ),
        transport_security=TransportSecuritySettings(allowed_hosts=[url.netloc], allowed_origins=[origin]),
    )
    if phone:
        register_phone(server, path, origin)
        permission = (
            "This assistant can read the planner tasks you share from your phone, including Inbox, "
            "priorities, completed tasks, dates, deadlines and status. It can also read notes and saved steps "
            "when you enable sharing those details. It can propose steps for review. Only you can save them "
            "in 3 Things. The assistant cannot edit your tasks."
        )
    else:
        register_tools(server, store, _owner)
        permission = "It will be able to read your tasks and notes, add tasks, edit them, move them and mark them complete."

    @server.custom_route("/connect/{ticket}", methods=["GET", "POST"])
    async def consent(request: Request) -> Response:
        ticket = request.path_params["ticket"]
        params = access.approval(ticket)
        if not params:
            return _page("<h1>Link expired</h1><p>Start the connection again in your assistant.</p>", 400)
        callback = str(params.redirect_uri)
        cookie = "three_things_consent"
        if request.method == "GET":
            csrf = secrets.token_urlsafe(32)
            page = _page(f"""
<h1>Connect to 3 Things</h1>
<p>Check that you recognize the app receiving access at <strong>{escape(callback)}</strong>.</p>
<p>{permission}</p>
<form method="post">
<input type="hidden" name="csrf" value="{csrf}">
<label for="invite">One-time connection code</label>
<input id="invite" type="password" name="invite" autocomplete="off" required maxlength="64">
<button name="decision" value="allow">Allow access</button>
<button name="decision" value="deny" formnovalidate>Cancel</button>
</form>""")
            page.set_cookie(cookie, csrf, max_age=600, secure=url.scheme == "https",
                            httponly=True, samesite="strict", path=request.url.path)
            return page

        if request.headers.get("origin") != origin:
            return _page("<h1>Check the connection link</h1>", 403)
        form = await request.form()
        csrf = request.cookies.get(cookie, "")
        if not csrf or not secrets.compare_digest(csrf.encode(), str(form.get("csrf", "")).encode()):
            return _page("<h1>Reload this page to continue</h1>", 403)
        if form.get("decision") == "allow":
            code = access.decide(ticket, str(form.get("invite", "")).strip())
            if not code:
                return _page("<h1>Invalid or expired code</h1><p>Start again with a fresh connection code.</p>", 403)
            redirect = construct_redirect_uri(callback, code=code, state=params.state)
        else:
            access.decide(ticket, None)
            redirect = construct_redirect_uri(callback, error="access_denied", state=params.state)
        response = RedirectResponse(redirect, status_code=303, headers=HEADERS)
        response.delete_cookie(cookie, path=request.url.path)
        return response

    return server.streamable_http_app()
