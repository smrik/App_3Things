# Ask ChatGPT for steps and review them on your phone

**Pilot 1.2 · Local development only.** No external service is configured here. This pilot has not been deployed or verified in ChatGPT. Use sample tasks. [On-device help](offline-models.md) works offline.

## What you share

Once you connect, the host and assistant can read your Inbox, planned days and completion history. This includes titles, priority positions, deadlines and completion dates. In the owner’s pilot, **Include saved steps** and **Include notes** start checked. You can turn either off before connecting. Both start off in the regular build. Notes include links and text shared from other apps. A link in the title is part of the title even if you hide notes. Keep private details out of fields you choose to share. The connector has no access to your email account.

The assistant gets 25 tasks at a time with `list_phone_tasks`. It can ask for a task’s shared details with `get_phone_task`. Use `propose_steps` to draft one to three short steps for an open task. The phone allows one pending draft per task and up to three in total. Completed tasks are read-only. Only you can save a draft.

The pilot shares up to 1,000 tasks and 2 MiB per refresh. It puts today first, then other planned tasks, Inbox and finished tasks. The connection screen reports skipped items. A task may be skipped if its title exceeds 500 characters, shared notes exceed 10,000 characters, it has more than 50 shared steps, a step exceeds 1,000 characters or a field has unsupported formatting. The development build also skips unreadable step lists when step sharing is on.

The host keeps the latest shared list for up to 24 hours after refresh. Each draft expires within 24 hours. An offline phone may have newer tasks than the host. A change to the title, position, day or saved steps invalidates an earlier draft. The phone checks the task again when you save. Disconnecting removes the active host copy when the request reaches the server. Information already seen in a chat follows that service’s retention rules.

## Connect a test account

1. Make **Finally deal with those emails** a priority for today. Ask the host for a phone string and a separate assistant code. Keep both out of chat.
2. Open **Inbox → Menu → ChatGPT**. Paste the phone string, check the host, choose which details to include and tap **Connect**.
3. In a ChatGPT client that supports custom MCP connections, add the host’s HTTPS address ending in `/mcp`. Check the callback address. Enter the **assistant code** in the OAuth consent form and approve access.
4. Try this prompt in ChatGPT.

> Find “Finally deal with those emails” in today’s priorities. Suggest three small steps. Start with one unread email and send the draft to my phone for review.

The phone refreshes when you return to the app and when tasks change while the app is open. You can also tap **Refresh** in the connection settings. Open the task in its Inbox or on its planned day, tap **Review steps**, then edit and save the draft or tap **Discard draft**. Existing steps and checkmarks stay in place.

## Check isolation and disconnect

Give two test accounts different sample titles. Each assistant should see only its own list. A proposal using the other account’s reference should fail. Complete a priority and check that it remains visible as finished after refresh and cannot accept drafts. Check the same task once with each detail permission on and off. Discard one draft and approve another. Only the approved steps should appear, once.

Tap **Disconnect** in **Inbox → Menu → ChatGPT**. If offline, sharing stops locally. Tap **Retry disconnect** when online to remove the host’s copy. Verify that access stops, local tasks remain and the other account still works. Repeat with host revocation.

## Local test results

On 12 December, 107 Android host tests and 28 connector tests passed. The Android client exchanged synthetic tasks with a local Python server. The details test included a checked step, a sample URL and a multiline note. An authenticated MCP SDK client read the task, proposed sample steps and returned them to Android. The Android UI tests covered editing, approving, discarding and retaining existing checkmarks. Another test shared 31 sample tasks, including 24 Inbox items. Two titles were identical. The connector kept the tasks separate and handled a repeated proposal without creating a second draft.

These tests used scripted steps. Live ChatGPT pairing, suggestion quality in a conversation and installation on a physical phone remain unverified. Run [the local checks](../getting-started.md#connector-prototype) before testing a host.

## Run a private host

Use a dedicated HTTPS origin. Forward the whole origin to `127.0.0.1:8765` through a reverse proxy. Keep credentials and request bodies out of logs. Run these commands from `connector/` with the same OS login. Replace the example origin with your own.

```sh
uv sync --locked
uv run --locked three-things serve --phone --origin https://phone.example.org
```

In another terminal, issue one pair of codes per account. The assistant code goes in the sign-in form. The phone string goes only in 3 Things. Deliver them privately. They expire after ten minutes.

```sh
uv run --locked three-things phone-invite alex --origin https://phone.example.org
uv run --locked three-things phone-invite sam --origin https://phone.example.org
```

Phone mode uses its own database at `~/.three-things/phone.sqlite3` and separate OAuth grants. The [standard connector](../connector.md) uses a separate task list. If an invitation expires, revoke the old pair before issuing a new one. To revoke Alex’s access, run

```sh
uv run --locked three-things revoke alex --phone
```
