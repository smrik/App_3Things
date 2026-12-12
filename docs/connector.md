# MCP connector

The Model Context Protocol (MCP) lets an assistant work with a task list. The [private phone pilot](project/phone-assistant.md) lets a connected assistant review the planner and propose steps for open tasks. The phone owner chooses what to save. This requires a dedicated host and has only been tested locally.

The **standard connector** described below has its own tasks. Its Inbox and priorities stay separate from the phone.

## What you can try

Connect a compatible assistant to a test list. Start with sample tasks. A connected assistant can read notes and edit existing tasks.

| Ask your assistant | Check the result |
| --- | --- |
| “Add collect the keys to my Inbox.” | The task appears once in the connector’s Inbox. |
| “Make it my second priority tomorrow.” | It moves to tomorrow’s second slot if that slot is free. |
| “Mark collect the keys done.” | The task stays in its slot and shows as complete. |
| “Show tomorrow’s priorities, including completed tasks.” | The list includes the finished task. |

## Connect on desktop

If you have the prototype source, [build the desktop extension](getting-started.md#connector-prototype). Open `3-Things.mcpb` from `connector/dist/` in a desktop client that supports MCPB 0.4 with the uv runtime. Review the tools, install the extension and ask to see your Inbox.

Desktop clients using the same local profile share a database at `~/.three-things/tasks.sqlite3`. Each person should use a separate computer login.

## Connect by invitation

A private host can provide an HTTPS address ending in `/mcp` and a one-time invitation. Use a client that supports Streamable HTTP, OAuth and dynamic client registration.

1. Add the address in your assistant’s connector settings.
2. Check the callback address on the consent page. Enter the code in the form within ten minutes. Keep it out of chat.
3. Choose **Allow access** and ask to see your list.

The host can read the hosted list. A second assistant needs a new invitation to the same account. Ask the host to revoke access if you need to close all sessions for that account.

## What is planned

The [assistant access plan](project/architecture.md#assistant-access) covers phone sync, separate permissions for each assistant and approval before changes. The [roadmap](../PLAN.md#phase-4--connect-assistants) explains how each client will be tested.
