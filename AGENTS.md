# Working on 3 Things

Start at the [docs hub](docs/index.md). Check the [roadmap](PLAN.md) for the current change and the [product rules](docs/project/product.md) for the intended behavior. The [architecture](docs/project/architecture.md) separates shipped code from proposals.

- Protect existing tasks. Test upgrades from an occupied database before changing Room.
- Keep one Inbox and at most three priorities per day. Use the [Today design log](design/DESIGN.md#android-today-decision-log) when changing the board.
- Run the [checks for the affected component](docs/getting-started.md). Record durable changes in the [decision log](docs/decisions/index.md).
- A push to `main` can publish a signed APK. See [release checks](docs/project/workflow.md#ship) before release work.
