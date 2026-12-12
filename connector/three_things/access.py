"""Pair a client once, then let the MCP SDK handle OAuth discovery and PKCE."""

import hashlib
import re
import secrets
import sqlite3
import time
from contextlib import contextmanager
from pathlib import Path

from mcp.server.auth.provider import (
    AccessToken,
    AuthorizationCode,
    AuthorizationParams,
    AuthorizeError,
    RefreshToken,
    RegistrationError,
    TokenError,
)
from mcp.shared.auth import OAuthClientInformationFull, OAuthToken

from .store import PHONE_ID, TASK_ID, claim_database

SCOPE = "tasks"
PHONE_SCOPE = "phone"
ACCESS_SECONDS = 3600
REFRESH_SECONDS = 30 * 86400

_SCHEMA = """
CREATE TABLE IF NOT EXISTS accounts (owner TEXT PRIMARY KEY);
CREATE TABLE IF NOT EXISTS clients (
    id TEXT PRIMARY KEY, metadata TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS approvals (
    digest BLOB PRIMARY KEY, client TEXT NOT NULL, params TEXT NOT NULL,
    expires INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS invites (
    digest BLOB PRIMARY KEY, owner TEXT NOT NULL, expires INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS codes (
    digest BLOB PRIMARY KEY, owner TEXT NOT NULL, client TEXT NOT NULL,
    params TEXT NOT NULL, expires INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS grants (
    access BLOB PRIMARY KEY, refresh BLOB UNIQUE NOT NULL, owner TEXT NOT NULL,
    client TEXT NOT NULL, access_expires INTEGER NOT NULL, refresh_expires INTEGER NOT NULL
);
"""


def digest(value: str) -> bytes:
    return hashlib.sha256(value.encode()).digest()


@contextmanager
def database(path: Path, *, initialize: bool = False, phone: bool = False):
    db = sqlite3.connect(path)
    db.row_factory = sqlite3.Row
    try:
        if initialize:
            claim_database(db, phone=phone)
            db.executescript(_SCHEMA)
        with db:
            yield db
    finally:
        db.close()


def _account(label: str) -> str:
    if not re.fullmatch(r"[a-z0-9][a-z0-9_-]{0,62}", label):
        raise ValueError("Use a short lowercase account name with letters, digits, - or _.")
    # Hosted accounts must never resolve to the desktop profile, even in the same file.
    return "hosted:" + label


def issue_invite(path: Path, owner: str, *, existing: bool = False) -> str:
    account = _account(owner)
    code = secrets.token_urlsafe(24)
    with database(path, initialize=True) as db:
        db.execute("DELETE FROM invites WHERE expires <= ?", (time.time(),))
        found = db.execute("SELECT 1 FROM accounts WHERE owner = ?", (account,)).fetchone()
        if existing and not found:
            raise ValueError("Unknown account. Check the name or create a new account.")
        if not existing:
            if found:
                raise ValueError("Account already in use. Choose a new name or pass --existing for the same person.")
            db.execute("INSERT INTO accounts VALUES (?)", (account,))
        db.execute("INSERT INTO invites VALUES (?, ?, ?)", (digest(code), account, int(time.time()) + 600))
    return code


def revoke_account(db: sqlite3.Connection, account: str, *, phone: bool) -> None:
    for table in ("invites", "codes", "grants"):
        db.execute(f"DELETE FROM {table} WHERE owner = ?", (account,))
    if phone:
        db.execute("DELETE FROM reviewed WHERE owner = ?", (account,))
        db.execute("DELETE FROM phone_tasks WHERE owner = ?", (account,))
        db.execute("DELETE FROM phones WHERE owner = ?", (account,))
        db.execute("DELETE FROM accounts WHERE owner = ?", (account,))


def revoke_owner(path: Path, owner: str, *, phone: bool | None = None) -> None:
    account = _account(owner)
    with database(path) as db:
        mode = db.execute("PRAGMA application_id").fetchone()[0]
        actual = mode == PHONE_ID
        if mode not in (0, TASK_ID, PHONE_ID) or (phone is not None and actual != phone):
            raise ValueError("Wrong database for this mode.")
        if db.execute("SELECT 1 FROM sqlite_master WHERE name='accounts'").fetchone():
            revoke_account(db, account, phone=actual)


class Access:
    def __init__(self, path: Path, origin: str, *, phone: bool = False):
        self.path = path
        self.origin = origin
        self.resource = origin + "/mcp"
        self.scope = PHONE_SCOPE if phone else SCOPE
        with database(path, initialize=True, phone=phone) as db:
            db.execute("DELETE FROM grants WHERE refresh_expires <= ?", (time.time(),))

    async def get_client(self, client_id: str) -> OAuthClientInformationFull | None:
        with database(self.path) as db:
            row = db.execute("SELECT metadata FROM clients WHERE id = ?", (client_id,)).fetchone()
        return OAuthClientInformationFull.model_validate_json(row["metadata"]) if row else None

    async def register_client(self, client_info: OAuthClientInformationFull) -> None:
        for url in client_info.redirect_uris or []:
            loopback = url.scheme == "http" and url.host in ("127.0.0.1", "localhost", "[::1]")
            if (url.scheme != "https" and not loopback) or url.username or url.password or url.fragment:
                raise RegistrationError("invalid_redirect_uri", "Use an HTTPS or loopback callback.")
        with database(self.path) as db:
            db.execute("INSERT INTO clients VALUES (?, ?)", (client_info.client_id, client_info.model_dump_json()))

    async def authorize(self, client: OAuthClientInformationFull, params: AuthorizationParams) -> str:
        if params.resource and params.resource != self.resource:
            raise AuthorizeError("invalid_request", "Select the 3 Things MCP resource.")
        if params.scopes is not None and params.scopes != [self.scope]:
            raise AuthorizeError("invalid_scope", "Unsupported access scope.")
        ticket = secrets.token_urlsafe(32)
        now = int(time.time())
        with database(self.path) as db:
            db.execute("DELETE FROM approvals WHERE expires <= ?", (now,))
            db.execute("DELETE FROM codes WHERE expires <= ?", (now,))
            db.execute("INSERT INTO approvals VALUES (?, ?, ?, ?)",
                       (digest(ticket), client.client_id, params.model_dump_json(), now + 600))
        return f"{self.origin}/connect/{ticket}"

    def approval(self, ticket: str) -> AuthorizationParams | None:
        with database(self.path) as db:
            row = db.execute("SELECT params FROM approvals WHERE digest = ? AND expires > ?",
                             (digest(ticket), time.time())).fetchone()
        return AuthorizationParams.model_validate_json(row["params"]) if row else None

    def decide(self, ticket: str, invite: str | None) -> str | None:
        # Consume both inputs and issue the code atomically. A denied request has no invite.
        now = int(time.time())
        with database(self.path) as db:
            pending = db.execute("DELETE FROM approvals WHERE digest = ? AND expires > ? RETURNING *",
                                 (digest(ticket), now)).fetchone()
            if not pending or invite is None:
                return None
            account = db.execute("DELETE FROM invites WHERE digest = ? AND expires > ? RETURNING owner",
                                 (digest(invite), now)).fetchone()
            if not account:
                return None
            code = secrets.token_urlsafe(32)
            db.execute("INSERT INTO codes VALUES (?, ?, ?, ?, ?)",
                       (digest(code), account["owner"], pending["client"], pending["params"], now + 90))
            return code

    async def load_authorization_code(
        self, client: OAuthClientInformationFull, authorization_code: str
    ) -> AuthorizationCode | None:
        with database(self.path) as db:
            row = db.execute("SELECT * FROM codes WHERE digest = ? AND client = ? AND expires > ?",
                             (digest(authorization_code), client.client_id, time.time())).fetchone()
        if not row:
            return None
        params = AuthorizationParams.model_validate_json(row["params"])
        return AuthorizationCode(
            code=authorization_code, client_id=row["client"], scopes=[self.scope], subject=row["owner"],
            expires_at=row["expires"], code_challenge=params.code_challenge, resource=self.resource,
            redirect_uri=params.redirect_uri,
            redirect_uri_provided_explicitly=params.redirect_uri_provided_explicitly,
        )

    def _exchange(self, client_id: str, secret: str, *, refresh: bool) -> OAuthToken:
        now = int(time.time())
        with database(self.path) as db:
            if refresh:
                consume = "DELETE FROM grants WHERE refresh = ? AND client = ? AND refresh_expires > ?"
            else:
                consume = "DELETE FROM codes WHERE digest = ? AND client = ? AND expires > ?"
            row = db.execute(consume + " RETURNING owner", (digest(secret), client_id, now)).fetchone()
            if not row:
                raise TokenError("invalid_grant", "This grant has expired or was already used.")
            access_token = secrets.token_urlsafe(32)
            refresh_token = secrets.token_urlsafe(32)
            db.execute("INSERT INTO grants VALUES (?, ?, ?, ?, ?, ?)",
                       (digest(access_token), digest(refresh_token), row["owner"], client_id,
                        now + ACCESS_SECONDS, now + REFRESH_SECONDS))
        return OAuthToken(access_token=access_token, refresh_token=refresh_token,
                          expires_in=ACCESS_SECONDS, scope=self.scope)

    async def exchange_authorization_code(self, client, authorization_code: AuthorizationCode) -> OAuthToken:
        return self._exchange(client.client_id, authorization_code.code, refresh=False)

    async def load_access_token(self, token: str) -> AccessToken | None:
        with database(self.path) as db:
            row = db.execute("SELECT * FROM grants WHERE access = ? AND access_expires > ?",
                             (digest(token), time.time())).fetchone()
        if row:
            return AccessToken(token=token, client_id=row["client"], scopes=[self.scope], subject=row["owner"],
                               expires_at=row["access_expires"], resource=self.resource)
        return None

    async def load_refresh_token(self, client, refresh_token: str) -> RefreshToken | None:
        with database(self.path) as db:
            row = db.execute("SELECT * FROM grants WHERE refresh = ? AND client = ? AND refresh_expires > ?",
                             (digest(refresh_token), client.client_id, time.time())).fetchone()
        if row:
            return RefreshToken(token=refresh_token, client_id=row["client"], scopes=[self.scope],
                                subject=row["owner"], expires_at=row["refresh_expires"])
        return None

    async def exchange_refresh_token(self, client, refresh_token: RefreshToken, scopes: list[str]) -> OAuthToken:
        if scopes != [self.scope]:
            raise TokenError("invalid_scope")
        return self._exchange(client.client_id, refresh_token.token, refresh=True)

    async def revoke_token(self, token: AccessToken | RefreshToken) -> None:
        value = digest(token.token)
        with database(self.path) as db:
            db.execute("DELETE FROM grants WHERE access = ? OR refresh = ?", (value, value))
