# Writing for 3 Things

Lead with what the reader can do. Use short sentences and the labels people see in the app. Write **Inbox** for the single queue, **planned day** for the day someone wants to work and **deadline** for when the task is due.

## Run the docs

Install Node.js 22 or 24 with npm. From the repository root, run `node docs/launch/open-docs.mjs`. The launcher installs dependencies when needed and opens VitePress in the browser. Edit a Markdown file, save it and check the page. Press Ctrl+C to stop.

For a reproducible installation and a production check, run

```sh
npm --prefix docs ci
npm --prefix docs run build
npm --prefix docs run preview
```

Open the address printed by VitePress. Check the home page, navigation, search and diagrams in both themes. The generated site lives in `docs/.vitepress/dist/`.

The site reads the roadmap, design guide and Android release instructions from the existing repository files. Edit those sources directly. The sidebar in `docs/.vitepress/config.mjs` also supplies the home page links.

## Choose a home

| If you changed… | Update |
| --- | --- |
| A build command or prerequisite | [Install and run](getting-started.md) |
| The intended user experience | [Product specification](project/product.md) |
| Data, permissions or component boundaries | [Architecture](project/architecture.md) |
| A delivery step or acceptance check | [Roadmap](../PLAN.md) |
| A decision that someone may revisit | [Decision log](decisions/index.md) or [Android design record](../design/DESIGN.md#android-today-decision-log) |

Keep the [hub](index.md) short. Link to the detail page. For a flow with branches, use a small Mermaid diagram with one question per decision and a label on each branch. Explain the outcome in text too.

## Before sharing

- Distinguish released behavior, prototype behavior and plans. Name a release or link to code for claims about what works.
- Describe the choice, reason, main alternative and evidence that would change it. Link the relevant issue or change when available.
- Use sample task titles. Keep private notes, credentials and real invitation codes out of examples.
- Check commands from the stated directory. Follow relative links and heading links in a Markdown preview.

[Project workflow](project/workflow.md)
