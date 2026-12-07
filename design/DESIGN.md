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
| **Surfaces** | `--bg-recessed` | `#EAECEF` | `#090A0C` | Sidebars, utility rails, table headers, secondary buttons |
| | `--bg-canvas` | `#F4F5F7` | `#121418` | Primary viewport / page background |
| | `--bg-elevated` | `#FFFFFF` | `#1C1F26` | Content panels, inputs (on canvas), active tab indicator |
| | `--bg-hover` | `#E2E5E9` | `#262A33` | Row/item hover, secondary button hover |
| | `--border-divider` | `#E2E5E9` | `#262A33` | **Internal horizontal row dividers ONLY** (tables/lists) |
| **Ink** | `--ink-primary` | `#09090B` | `#F4F5F7` | Headings, primary text, primary CTA fill |
| | `--ink-secondary` | `#3F3F46` | `#A1A1AA` | Body prose, standard table cells |
| | `--ink-muted` | `#71717A` | `#71717A` | Mono metadata, timestamps, placeholders |
| **Focus** | `--focus-ring` | `2px solid #09090B` | `2px solid #F4F5F7` | `outline-offset: 2px` on `:focus-visible` (no soft glow) |
| **Status** | `--status-pos` | `#166534` / `#E7F3EC` | `#4ADE80` / `#13261B` | Positive deltas, verified/active state (ink / tint) |
| *(Muted)* | `--status-warn` | `#92400E` / `#F6EFE2` | `#FBBF24` / `#292112` | Pending, review, caution (ink / tint) |
| | `--status-neg` | `#991B1B` / `#F7E8E8` | `#F87171` / `#2B1516` | Errors, destructive actions, negative deltas (ink / tint) |

### Structural zoning

- Anchor day navigation and persistent actions in recessed rails. The selected date uses a filled active surface. Place actionable buttons on a raised tone relative to their rail.
- Use canvas as the gutter between zones. Group the three priorities on one elevated panel and align index, title and completion control to shared columns. Use one physical-pixel hairline between adjacent rows and leave the panel perimeter open.
- Set task names in Plex Sans at equal weight. Set the date stamp, section label and zero-padded tabular indices in Plex Mono. The order and indices communicate priority.
- Give the completion control a filled tonal square and a visible check when complete. The whole row can be its touch target. Anchor Inbox at the centre of its rail and quick capture at the trailing edge.
- Inspect both rendered palettes with real tasks. A viewer should be able to identify the navigation rail, list panel and action rail before reading the labels.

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
    --color-recessed: #090A0C;
    --color-canvas: #121418;
    --color-elevated: #1C1F26;
    --color-hover: #262A33;
    --color-divider: #262A33;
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