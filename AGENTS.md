# Working on 3 Things

Start at [Next change](PLAN.md#next-change). It names the first local task, the files to read and the acceptance check. Run `git status --short --branch` and preserve existing edits. See the [product rules](docs/project/product.md) and [architecture](docs/project/architecture.md) for context.

- Protect existing tasks. Test upgrades from an occupied database before changing Room.
- Keep one Inbox and at most three priorities per day. Use the [Today design log](design/DESIGN.md#android-today-decision-log) when changing the board.
- Use [phone mode](docs/project/phone-assistant.md) with sample tasks for Android MCP work. Only phone approval can change saved steps. The desktop connector has a separate task list.
- Run the [component checks](docs/getting-started.md). Verify that `PhoneInteropTest` ran when changing the phone protocol. It skips without the connector environment.
- Before handoff, update [PLAN.md](PLAN.md) in place. Record what passed, what remains unverified and the next runnable task. Log lasting decisions in the [decision log](docs/decisions/index.md). Keep [device and hosting checks](PLAN.md#device-and-hosting-checks) separate from local results.
- A push to `main` can publish a signed APK. See [release checks](docs/project/workflow.md#ship) before release work.
