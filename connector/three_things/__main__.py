import argparse
import os
import sqlite3
from pathlib import Path

from mcp.server.fastmcp import FastMCP

from .store import Store
from .tools import register_tools


def main() -> None:
    parser = argparse.ArgumentParser(description="3 Things task connector")
    parser.add_argument(
        "--db",
        type=Path,
        help="SQLite file (default ~/.three-things/tasks.sqlite3, or phone.sqlite3 for phone mode)",
    )
    commands = parser.add_subparsers(dest="command")
    commands.add_parser("stdio", help="Run locally for a desktop MCP client (default)")
    serve = commands.add_parser("serve", help="Serve authenticated MCP behind an HTTPS proxy")
    serve.add_argument("--origin", required=True, help="External origin, e.g. https://tasks.example.org")
    serve.add_argument("--port", type=int, default=8765, help="Local port for the proxy to reach")
    serve.add_argument("--phone", action="store_true", help="Read shared phone tasks and propose steps for review")
    invite = commands.add_parser("invite", help="Issue a one-use connection code that expires in ten minutes")
    invite.add_argument("account", help="A unique lowercase name per person")
    invite.add_argument("--existing", action="store_true", help="Authorize another client for this existing account")
    pair = commands.add_parser("phone-invite", help="Pair one phone and one assistant with separate 10-minute codes")
    pair.add_argument("account", help="A unique lowercase name per person")
    pair.add_argument("--origin", required=True, help="Dedicated HTTPS origin for the phone service")
    revoke = commands.add_parser("revoke", help="Disconnect all clients and cancel pending invites for an account")
    revoke.add_argument("account")
    revoke.add_argument("--phone", action="store_true", help="Disconnect the phone and assistant and erase shared data")
    args = parser.parse_args()
    if sqlite3.sqlite_version_info < (3, 35, 0):
        parser.error("SQLite 3.35 or later is required. Run with uv run --managed-python --python 3.12.")
    os.umask(0o077)
    phone = args.command == "phone-invite" or getattr(args, "phone", False)
    default = Path.home() / ".three-things" / ("phone.sqlite3" if phone else "tasks.sqlite3")
    path = (args.db or default).expanduser().resolve()
    path.parent.mkdir(mode=0o700, parents=True, exist_ok=True)
    try:
        if args.command in (None, "stdio"):
            server = FastMCP("3 Things")
            register_tools(server, Store(path), lambda: "local")
            server.run(transport="stdio")
            return

        from .access import issue_invite, revoke_owner
        from .phone import issue_phone_invite
        from .remote import create_app, create_phone_app

        if args.command == "invite":
            print(issue_invite(path, args.account, existing=args.existing))
        elif args.command == "phone-invite":
            pairing, assistant = issue_phone_invite(path, args.account, args.origin)
            print(f"Phone: {pairing}\nAssistant consent form: {assistant}")
        elif args.command == "revoke":
            revoke_owner(path, args.account, phone=True if phone else None)
        else:
            import uvicorn

            app = create_phone_app(path, args.origin) if phone else create_app(Store(path), args.origin)
            uvicorn.run(app, host="127.0.0.1", port=args.port, access_log=False)
    except ValueError as exc:
        parser.error(str(exc))


if __name__ == "__main__":
    main()
