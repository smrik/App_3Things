# 3 Things MCP

For the Android pilot, see [Private phone pilot](#private-phone-pilot). The standard connector gives an assistant a separate Inbox and three priority slots per day. Ask it to “Add collect the keys to my Inbox”, then “Make it my second priority tomorrow” or “Mark it done”. Each assistant can list, add, edit, move, complete and reopen tasks.

Choose **one** connection for the clients you want to use together. Desktop clients on the same computer can share the local database. For access across devices or from a cloud assistant, use the same hosted account in each client.

The standard connector uses its own task database. The Android app’s local tasks and the owner's Patrik Memory data are outside the standard connector.

## Private phone pilot

Phone mode shares task titles, plans, deadlines and completion status from Inbox, planned days and History. The owner’s Pilot 1.2 starts with saved steps and notes selected. Review both before connecting. Notes may include links or text shared from other apps. It offers `list_phone_tasks`, `get_phone_task` and `propose_steps` for open tasks. The person reviews each draft on the phone before saving. This pilot has no configured external service and has not been verified in ChatGPT.

Use a dedicated HTTPS origin with the proxy setup below. Phone mode has separate OAuth grants and a separate database at `~/.three-things/phone.sqlite3`. Run the server from the connector directory. Use a second terminal for the invitation.

```sh
uv run --locked three-things serve --phone --origin https://phone.example.org
uv run --locked three-things phone-invite alex --origin https://phone.example.org
```

Paste the phone string in **Inbox → Menu → ChatGPT** and tap **Connect**. Use the separate assistant code in the OAuth consent form. Keep both out of chat. To revoke this account, run `uv run --locked three-things revoke alex --phone`. The two codes expire in ten minutes. Revoke an expired pair before issuing another. Disconnecting on the phone removes the host copy after the request reaches it. Test with two separate accounts before sharing access.

## Desktop setup

Open `3-Things.mcpb` in a desktop client that supports MCPB 0.4 with the uv runtime. Review the requested tools and install. Ask “Show my 3 Things Inbox” to check the connection. A new list starts empty.

For a client with command-based MCP settings, unzip the source bundle, install [uv](https://docs.astral.sh/uv/getting-started/installation/) and add this entry. Set the folder to the directory containing `pyproject.toml`. Use the absolute path to the uv executable if your client cannot find it.

```json
{
  "mcpServers": {
    "three-things": {
      "command": "uv",
      "args": ["run", "--locked", "--directory", "/absolute/path/to/connector", "desktop.py"]
    }
  }
}
```

The local database lives in `~/.three-things/tasks.sqlite3`. Clients running under the same computer login share this list. Each user should use their own OS login. The first launch downloads dependencies. Use Python 3.11+ with SQLite 3.35+.

## Connect with an invitation

1. In a client that supports Streamable HTTP, OAuth 2.1 and dynamic client registration, add the host's address ending in `/mcp`.
2. Check the callback address on the 3 Things consent page. Paste your one-time code **in the form** and choose **Allow access**. The code expires after ten minutes.
3. Ask to see your tasks. Each additional assistant needs a new code for the same account. Disconnect a client through its OAuth settings or ask the host to revoke access.

## Host a private group

Install uv and run the following in the extracted connector directory. Choose a dedicated HTTPS origin. The address below is an example.

```sh
uv sync --locked
uv run --locked three-things serve --origin https://tasks.example.org
```

The service listens on `127.0.0.1:8765`. Forward the **whole origin** to it through an HTTPS reverse proxy on the same host. Preserve the Host and Origin headers, limit the size and rate of requests, and exclude authorization headers, query strings, consent paths and form bodies from logs. A local test can use `--origin http://127.0.0.1:8765`.

Use the same OS login and database for the service and the following commands. The first command creates a new, empty list. Give each person a unique label and deliver their code privately. Only the server operator runs these commands.

```sh
uv run --locked three-things invite alex
```

To connect a second assistant to Alex's existing list, verify the recipient and issue a new code.

```sh
uv run --locked three-things invite alex --existing
```

To invalidate Alex's open invitations, authorization codes and sessions while preserving their tasks, run

```sh
uv run --locked three-things revoke alex
```

Each account has separate tasks and daily slots. The server operator controls the database and can read its contents. Keep the database in a private persistent directory and protect its backups. The optional global argument `--db /private/path/tasks.sqlite3` goes before the command name. Remote accounts and the desktop profile have separate lists even when the file is shared.

## Verify the connector

```sh
uv run --locked python -m unittest discover -s tests -v
```

Tests use temporary databases. They cover desktop and HTTP clients, consent, retrying an addition, concurrent edits, occupied slots, account separation and revocation.

Run `uv run --locked python bundle.py` to build the desktop extension and source archive under `dist/`.
