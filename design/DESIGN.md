# UI Design System: Stark Tonal Precision

Use this specification as the authoritative design system for all frontend code, components, and layouts.

## 1. Philosophy & Hard Anti-Patterns

**Philosophy:** Hierarchy is established strictly through stepped cool-neutral surface tones rather than borders or drop shadows. High-contrast ink paired with `IBM Plex Sans` and `IBM Plex Mono` provides engineering clarity that scales seamlessly from dense analytical tools to long-form editorial pages, grounded by smooth, damped `200ms` tactile interactions.

### Non-Negotiable Anti-Patterns (NEVER DO THESE)
- **No Material Design conventions:** Never use rounded cards (`> 2px`), pill buttons (`rounded-full`), floating action buttons, or heavy padding.
- **No resting borders on containers:** Never put `1px` outline borders around cards, panels, sidebars, or inputs. Containers separate purely via background luminance steps.
- **No resting drop shadows:** Never apply `box-shadow` to cards, panels, or buttons at rest. Shadows are reserved exclusively for floating overlays (modals, popovers, dropdowns).
- **No decorative brand colors:** Avoid bright gradients, saturated accents, or colorful badges. Rely on monochrome contrast and desaturated semantic tints only when conveying state.
- **No spring/bounce animations:** Avoid bouncy cubic-beziers or sluggish transitions.

---

## 2. Visual References
- **IBM Carbon Design System (White / Gray 10):** Stepped tonal layering (`layer-01` → `layer-02`), strict grid discipline, `2px` geometry, and the `IBM Plex` type family.
- **Linear (Light Mode):** Stark monochrome restraint, crisp typographic hierarchy, and weighted, intentional motion.
- **iA Writer / Readwise Reader:** Black-on-cool-white reading ergonomics with monospace metadata and minimal UI chrome.

---

## 3. Design Tokens

### 3.1 Surface, Ink & Semantic Colors

| Layer | Token | Light Mode | Dark Mode Parity | Usage Rule |
| :--- | :--- | :--- | :--- | :--- |
| **Surfaces** | `--bg-recessed` | `#EAECEF` | `#0B0C0E` | Sidebars, utility rails, table headers |
| | `--bg-canvas` | `#F4F5F7` | `#121418` | Primary viewport / page background |
| | `--bg-elevated` | `#FFFFFF` | `#1C1F26` | Content panels, inputs on canvas, secondary rail buttons |
| | `--bg-hover` | `#E2E5E9` | `#262A33` | Row/item hover, secondary button hover |
| | `--border-divider` | `#E2E5E9` | `#272B34` | **Internal horizontal row dividers ONLY** (tables/lists) |
| **Ink** | `--ink-primary` | `#09090B` | `#F4F5F7` | Headings, primary text, primary CTA fill |
| | `--ink-secondary` | `#3F3F46` | `#A1A1AA` | Body prose, standard table cells |
| | `--ink-muted` | `#71717A` | `#71717A` | Mono metadata, timestamps, placeholders |
| **Focus** | `--focus-ring` | `2px solid #09090B` | `2px solid #F4F5F7` | `outline-offset: 2px` on `:focus-visible` (no soft glow) |
| **Status** | `--status-pos` | `#166534` / `#E7F3EC` | `#4ADE80` / `#13261B` | Positive deltas, verified/active state (ink / tint) |
| *(Muted)* | `--status-warn` | `#92400E` / `#F6EFE2` | `#FBBF24` / `#292112` | Pending, review, caution (ink / tint) |
| | `--status-neg` | `#991B1B` / `#F7E8E8` | `#F87171` / `#2B1516` | Errors, destructive actions, negative deltas (ink / tint) |

### Structural zoning

On the mobile Today screen, recessed rails run edge to edge above and below the canvas. Three numbered slots share one elevated surface. Use the Android decision log below for the rail controls, slot geometry, motion and verification procedure.

### 3.2 Geometry & Elevation
- `--radius-none`: `0px` (full-bleed structural panes, sidebars, table rows)
- `--radius-micro`: `2px` (**hard ceiling** for all panels, buttons, inputs, tabs, and badges)
- `--shadow-resting`: `none`
- `--shadow-overlay`: `0 8px 24px -4px rgba(9, 9, 11, 0.12)` (modals, popovers, floating menus only)

### 3.3 Typography (IBM Plex Precision Engineering)
- **Primary Sans (`--font-sans`):** `'IBM Plex Sans', -apple-system, BlinkMacSystemFont, sans-serif`
  - Display/Headings: `font-weight: 600`, `letter-spacing: -0.02em`
  - Body Prose: `15px–16px`, `line-height: 1.65` (editorial) / `14px`, `line-height: 1.5` (tools)
- **Precision Mono (`--font-mono`):** `'IBM Plex Mono', ui-monospace, SFMono-Regular, monospace`
  - Always enforce `font-variant-numeric: tabular-nums`.
  - Use for: navigation links, uppercase micro-labels (`11px`, `letter-spacing: 0.06em`), table column headers, badges, IDs, timestamps, metrics, and code.

### 3.4 Adaptive Density
- **Tool / SaaS Views:** `4px` base unit (`16px` panel padding, `32px` control height, `36px` table row height).
- **Editorial / Blog Views:** `8px` base unit (`65ch` max reading width, `1.65` line-height, `32px–48px` section rhythm).

### 3.5 Motion (Tactile Damped)
- `--duration-tactile`: `200ms`
- `--ease-tactile`: `cubic-bezier(0.22, 1, 0.36, 1)` (smooth deceleration, zero bounce)
- **Press feedback:** Apply `active:translate-y-px` (`1px`) on primary and secondary buttons.

---

## 4. Recommended Stack & Tailwind CSS v4 Config

**Stack:** Tailwind CSS v4 + unstyled primitives (Base UI or Radix Primitives) + `@ibm/plex` (or Google Fonts `IBM Plex Sans` & `IBM Plex Mono`). Avoid heavily styled kits that bake in `1px` borders, `6px+` radii, and soft shadows.

### Drop-in `theme.css` (Tailwind CSS v4)

```css
@import "tailwindcss";

@theme {
  /* Fonts */
  --font-sans: "IBM Plex Sans", -apple-system, BlinkMacSystemFont, sans-serif;
  --font-mono: "IBM Plex Mono", ui-monospace, SFMono-Regular, monospace;

  /* Surfaces & Ink (Light Default) */
  --color-recessed: #EAECEF;
  --color-canvas: #F4F5F7;
  --color-elevated: #FFFFFF;
  --color-hover: #E2E5E9;
  --color-divider: #E2E5E9;

  --color-ink: #09090B;
  --color-ink-secondary: #3F3F46;
  --color-ink-muted: #71717A;

  /* Geometry */
  --radius-none: 0px;
  --radius-micro: 2px;

  /* Motion */
  --ease-tactile: cubic-bezier(0.22, 1, 0.36, 1);
  --duration-tactile: 200ms;

  /* Overlay Elevation Only */
  --shadow-overlay: 0 8px 24px -4px rgb(9 9 11 / 0.12);
}

@layer base {
  body {
    @apply bg-canvas text-ink font-sans antialiased selection:bg-ink selection:text-elevated;
  }

  [data-theme="dark"] {
    --color-recessed: #0B0C0E;
    --color-canvas: #121418;
    --color-elevated: #1C1F26;
    --color-hover: #262A33;
    --color-divider: #272B34;
    --color-ink: #F4F5F7;
    --color-ink-secondary: #A1A1AA;
  }

  [data-numeric], td.num, .font-mono {
    font-variant-numeric: tabular-nums;
  }

  :focus-visible {
    outline: 2px solid var(--color-ink);
    outline-offset: 2px;
  }
}
```

---

## 5. Core Component Recipes

- **Primary Button:**
  `h-8 px-3 rounded-micro bg-ink text-elevated font-mono text-xs uppercase tracking-[0.06em] transition-all duration-200 ease-tactile hover:bg-ink-secondary active:translate-y-px`
- **Secondary Button:**
  `h-8 px-3 rounded-micro bg-recessed text-ink font-mono text-xs uppercase tracking-[0.06em] transition-colors duration-200 ease-tactile hover:bg-hover active:translate-y-px`
- **Text Input (on `#F4F5F7` canvas):**
  `h-8 px-2.5 rounded-micro bg-elevated text-sm text-ink placeholder:text-ink-muted border-none transition-colors duration-200 ease-tactile`
  *(Note: When placed inside a `#FFFFFF` panel, invert the input background to `bg-canvas` so it remains tonally distinct without a border.)*
- **Panel / Card Container:**
  `bg-elevated rounded-micro p-4` *(no border, no shadow)*
- **Data Table:**
  - Header row: `bg-recessed font-mono text-[11px] uppercase tracking-[0.06em] text-ink-muted`
  - Body row: `h-9 bg-elevated border-b border-divider hover:bg-canvas transition-colors duration-200 ease-tactile`
- **Status Badge:**
  `inline-flex items-center gap-1.5 px-2 py-0.5 rounded-micro bg-recessed font-mono text-[11px] uppercase tracking-[0.05em] text-ink`

## Android Today decision log

### 2026-12-11 · Three zones on phones

The date and capture controls stay in fixed rails so the three priorities have a stable position. The canvas below the card stays open even when the inbox grows. Android uses dp for geometry and sp for type.

| Zone | Decision | Reason |
| --- | --- | --- |
| Top rail | Use a full-width recessed surface with square corners and 16 dp horizontal padding. Place Today, the selected date and a 28 dp theme toggle above seven equal Monday–Sunday tiles with 4 dp gaps. Fill the selected tile with primary ink and use the elevated surface color for its text. | The selected date stays distinguishable in either theme. The date strip provides navigation without a separate app bar. |
| Viewport | Inset content by 16 dp with 24 dp above the meta header and 8 dp between the header and card. Place all three 56 dp rows in one elevated card with 2 dp corners and two internal 1 dp dividers. Keep each slot in numerical order, including empty slots. | Completing or assigning a task preserves the position of every other slot. |
| Bottom rail | Use 16 dp horizontal and 12 dp vertical padding. Put the 40 dp-high elevated `INBOX · N` button at the leading edge and the 40 dp square primary quick-add button at the trailing edge. | Full inbox access and one-tap capture stay available at every list length. |

**Type and completion.** Today uses IBM Plex Sans at 22 sp and weight 600 with −0.02 em tracking. Task titles use 15 sp regular, truncate to one line, and show muted ink with a strikethrough when completed. Plex Mono carries the date, ranks and progress. The metadata uses 11 sp with 0.06 em tracking. Each 12 sp rank has a fixed 20 dp column. Progress combines three square-ended 12 × 2 dp ticks with 4 dp gaps and the live `X / 3 DONE` count.

**Task controls.** Each row has 16 dp side insets and 12 dp gaps. A filled slot has an 18 dp checkbox at the trailing edge. An empty slot uses muted “Choose from inbox” text and a 16 dp plus on the same surface. Choosing a task fills that exact slot. When the inbox is empty, the user can create a priority there directly. Task details hold notes, subtasks and Clear completed. Clearing a completed priority preserves its history and keeps it out of the actionable inbox.

**Contrast and motion.** Light is the default and the app remembers the selected theme. The active day and checked box switch their fill and ink together so the first frame remains legible. Icons use a 1.5 dp stroke with square caps and miter joins. Buttons translate down 1 dp on press using 200 ms and `cubic-bezier(0.22, 1, 0.36, 1)`. Transparent system bars use the selected theme’s icon contrast so the recessed rail extends behind three-button navigation.

**Today’s date.** A 1 dp muted-ink outline sits 2 dp inside the current local day’s tile. The outline stays on today when another date is selected. The solid fill follows the selection. TalkBack identifies today separately from the selected tab.

**Review.** Two reviewers inspected both themes at 320 dp and 393 dp. Frame checks caught a previous day’s task briefly appearing under a newly selected date. The date, rows and completion count now come from the same state update. To see the calendar with today and a neighboring day selected, run `./gradlew :app:testDebugUnitTest --tests com.example.TodayRenderTest --rerun-tasks` and open the PNGs in `app/build/outputs/previews/`.

### 2026-12-12 · Count chosen priorities

An empty slot is an option. A person who chose one priority and finished it has finished their plan. The development build keeps the original three rows and changes the header.

| Chosen | Completed | Label | Ticks |
| --- | --- | --- | --- |
| 0 | 0 | `0 PLANNED` | None |
| 1 | 1 | `1 / 1 DONE` | One filled |
| 2 | 1 | `1 / 2 DONE` | One filled, one empty |
| 3 | 2 | `2 / 3 DONE` | Two filled, one empty |

Use one square-ended 12 × 2 dp tick per chosen task with 4 dp gaps. Fill from the left regardless of slot order. Count only occupied rows for the selected date. Clearing or replacing a completed task keeps its record in History. The progress notification follows the same rule for today.

The first development layout put History and the reminder bell in Inbox. Deadlines appear in task details and on the Inbox row. Use `DUE TODAY` for the local day so people can recognize it even when planning a different date. Show a replacement choice only after a person tries to promote an Inbox task to a full day. Today keeps the same three zones, date outline, colors and motion.

### 2026-12-12 · Offer help at the point of choice

Keep Today’s three zones unchanged. Put **Help me choose** inside Inbox. Show the selected date, available places and the deadline ordering before approval. Label today’s deadlines consistently while browsing another day.

The first development layout offered **Help me start** for one action and **Break it down** for three. Use one editor for suggestions and manual steps. Keep completed steps checked and let the person edit or cancel before saving. Keep the save controls reachable above the keyboard. Use 16 dp side insets, primary ink for enabled actions and secondary ink for explanations in both themes.

Keep downloads separate from the task. **On-device models** shows the active choice, size and licenses. Downloading and activating are separate actions. Run `./gradlew :app:testDebugUnitTest --tests com.example.CoachRenderTest --rerun-tasks` to inspect the 320 dp previews in `app/build/outputs/previews/`.

### 2026-12-12 · Simplify priority details and Inbox

The development build and pilot leave Today’s three zones unchanged. Keep the theme switch on Today only. The same choice applies throughout the app.

**Priority details.** Show the saved title, notes, deadline and steps. Keep **Help me start** available on every unfinished priority so someone can resume work after a pause. Show one new idea first. **Show more steps** reveals the remaining suggestions for that priority in the same editor, preserving the person’s edits and checked steps. **Cancel** leaves saved work untouched. Seeing one action first lets a person judge whether more ideas would help.

**More options** groups **Add steps** or **Edit steps**, deadline controls, moving and reordering. Give each move action at least 48 dp of height to reduce accidental taps. Use **Close** to dismiss details so people can distinguish it from completing the task. A completed priority shows **Clear completed** directly so the person can free the slot.

**Inbox.** Keep one list with **+** and **Help me choose** available directly. **Menu** opens one dialog containing **History**, **Reminders** and **On-device models**. Grouping these destinations frees space on narrow phones. Use **Plan** for the one action on each row. An up arrow could suggest reordering the list. Move the row’s **×** into task details as **Delete task** to separate deletion from promotion. Keep swipe left for quick deletion. Both routes offer **Undo**.

In the [owner trial](../docs/project/private-pilot.md), check whether people can still find manual editing, deletion and settings. Watch for accidental deletes or a lost draft when revealing more steps.

### 2026-12-12 · Review assistant drafts in place

Keep Today unchanged. Open the optional connection from **Inbox → Menu → ChatGPT**. Show the host and sharing scope before connection. Saved steps and notes have separate permissions. When sharing notes, state that they include links and text from other apps. On a task with a pending proposal, use **Review steps** in its details. Show all proposed actions together so the person sees what they are saving. Label the rejection action **Discard draft**. Saving appends reviewed steps and preserves checkmarks. The [phone pilot guide](../docs/project/phone-assistant.md) records the local checks.
