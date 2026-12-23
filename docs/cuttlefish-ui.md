# Cuttlefish settings UI: plan

Status: approved 2026-12-22; phases 1 and 2 built. A UI rework only: no look or rule changes behavior.

## What is there now

- `SettingsScreen` home: a Profiles button, five group buttons (Camera, Hands, Bodies, World, Screens), then
  Mechanics: the `server_rules` switch and a Server rules button.
- A group page is a two-column list of vanilla cycle buttons. 65 settings in all: Hands 16, Screens 18, World 14,
  Bodies 11, Camera 5, Mechanics 1.
- `ProfilesScreen`: a world-list of the three eras and saved profiles, Use / Save as / Delete (confirm screen) /
  Copy code / Paste code, and the lent profile's Keep / Give back.
- `RulesScreen`: the server's rules, visual and mechanics split, locked rows grayed, picks where offered.
- Mod Menu, OneConfig and YACL entries.

## Problems

1. **No base profile.** "Current profile" is worked out by comparing every setting against each era and each saved
   profile. Change one setting and you are "Custom", with no link back to where you started. So there is no
   "modified" mark, no "reset to the profile's value", and no "save changes to this profile".
2. **Descriptions live in tooltips only.** A row says `Item dip: 1.8`. What it does shows only on hover.
3. **Every row looks the same.** Item X/Y/Z and Fast grass sit beside Held items with the same weight. Thin rod line
   is apart from Rod line, which it depends on.
4. **Screens is a catch-all.** HUD, inventory, menus, text and debug views share one page of 18. Hitboxes sit there,
   not with players.
5. **Picking a look takes two screens.** Home, then Profiles, then a row, then Use. That is the most common thing a
   new player does.
6. **Server state is split.** The lent profile shows in Profiles, the rules in Server rules, and the refusal switch on
   the home page.
7. **The integrations draw their own pages.** OneConfig and YACL show some state themselves. Every entry point should
   open the same screens.

## Model changes (first, no UI)

- **A base profile.** Add `base` to `cuttlefish.properties`: `era:1.8`, `saved:<name>` or `lent:<server>`. A file
  from before has no `base`: pick the profile that matches; if none does, the era with the fewest differences.
- **Modified** means the value differs from the base's value. Add `Setting.baseValue()`, `modified()` and `reset()`,
  and per group and for everything.
- **Two resets.** Revert goes back to the base profile's values. Factory reset goes to the defaults (modern).
- **Saving.** Superseded (user, 2026-12-22): profiles save themselves. An edit is written into the player's profile at
  once; a first edit on a preset copies it to "My 1.8" (or "My 1.8 2", never over an earlier copy) and continues there.
  A lent profile's edits last the visit, and Keep saves them with it. Revert undoes what changed since the screen
  opened, deleting a copy it made; Save As became Duplicate on the Profiles screen.
- **A preview overlay.** `Setting.preview(Map)` gives a draw call different values without firing watchers or
  saving. It lets a card or a preview pane render an era through the real code, not a copy of it.
- **Named codes.** A share code may carry a name. Old codes still decode and get "Imported" as their name.

## Screens

### Home (`/cf settings`, Mod Menu, OneConfig, YACL all open this)

```
 Cuttlefish
 ┌──────────┐ ┌──────────┐ ┌──────────┐
 │  [doll]  │ │  [doll]  │ │  [doll]  │
 │ 1.7      │ │ 1.8  ✓   │ │ Modern   │
 │ one line │ │ one line │ │ one line │
 └──────────┘ └──────────┘ └──────────┘
 Using 1.8 · 3 changes        [Save as…] [Revert]
 [Customize]   [Profiles]   [Import code]
 ─ This server ─  Borrowed look: Keep / Give back
                  12 rules on: view · Let servers set rules [on]
```

- One click on a card applies that era. The status line updates at once. With changes outstanding, the click asks
  inline on the card ("Replace 3 changes?") rather than in a dialog.
- Saved profiles appear as a row of smaller cards under the eras once there are any.
- Doll: the vanilla inventory player renderer, drawn under the preview overlay. It shows held item, arm angle, cape and
  sneak pose per era. With no world loaded it uses the player's skin and a sword.

### Customize

- A left rail of categories, plus **Changed** (only modified rows) and an **Advanced** switch.
- Each row: name, the value control, a one-line description under the name, a dot and a reset arrow when modified.
  Hovering the arrow shows the base's value.
- **Controls.** An era setting is a segmented control, `Modern | 1.8 | 1.7`. Where 1.7 matches 1.8 it reads
  `Modern | 1.8 & 1.7`. A switch is a toggle. A number is a slider.
- **Dependents.** Thin line sits under Rod line. Item scale and X/Y/Z become one "Item position" block, shown under
  Advanced, beside a first-person preview.
- A Reset category button sits at the top of each category.

Categories, from the 65:

| Category | Settings | Advanced |
| --- | --- | --- |
| Hands & items | held item, item dip, cooldown dip, use swing, dig use, arm angle, hand bob, glint, rod line (+ thin), cast rod | swing speed, item position |
| Camera | sneak camera, hurt tilt, camera, crosshair | minimal bob |
| Players | head turn, body turn, sneak pose, own sneak, hurt tint, bow arm, death limbs, death topple, cape, name tags, hitboxes | always sharp |
| World | fog, water, sky, clouds, lighting, shading, block textures, outline, cracks, flames, dropped items, rotations | fast grass, smooth particles |
| HUD & inventory | hearts, inventory, tooltips, slot hover, rarity, durability, use icons, chat, text, debug screen | |
| Menus | title, panorama, menu buttons, escape, loading, toasts, widgets | |

### Previews

The preview always shows the real renderer:

- **In a world**, the right half of Customize draws no background, so the real game shows through: first-person hand,
  fog, water, crosshair, HUD. A changed row shows at once. Hands & items gets a "swing" and a "use" button that play
  the animation on the real hand.
- **Not in a world**, Players and Hands show the doll, which can be turned and swings on a loop. HUD & inventory
  show a sample tooltip, hotbar and chat line.
- **No preview** for categories nothing can show without a world (World, Camera).

### Profiles

- One list: built-ins (lock icon), saved, imported, and the server's lent look.
- Actions: Use, Duplicate, Rename, Delete, Copy code, Import code.
- Delete shows an Undo toast for a few seconds instead of a confirmation screen.
- Import names the profile from the code, else "Imported N", and selects it.

### Server

- What the server turned on, split Visual / Gameplay. A rule the server holds is grayed with "Set by this server";
  rows with offered picks are live.
- The `server_rules` switch moves here, with one line on what turning it off costs: some games may refuse you.

## Out of scope

- Transitions and animations: vanilla screens have none; they would slow navigation.
- A separate "advanced settings" screen: the Advanced switch only shows more rows in place.
- New dependencies.

## Phases

Each phase ships on its own, with client checks and screenshots on all four versions.

1. Model: base, modified, reset, preview overlay, named codes. Tests only. Built: `Profiles.base()/use/modified/
   reset/revert/factoryReset/saveChanges/saveAs/importCode/code`, `Setting.preview`, `Base`, `ProfileCode.Shared`.
2. Customize: rail, rows, descriptions, reset, Changed filter, Advanced. The integrations open it. The old group
   pages go. Built: `SettingsScreen` is Customize; `Setting.Group` holds each page's order, `advanced()`, `parent()`;
   YACL's own page is gone and OneConfig's page only opens ours. A rule key can name its page (`Rule.page`): the
   sneak eye drop shows on Camera and hidden bars on HUD & Inventory, still the server's to set (user, 2026-12-22).
   Rows show the name only, the description on hover, and each choice's own description on its button; a row's
   buttons share its width equally (user, 2026-12-22).
3. Home: era cards with dolls, status line, Save/Revert, import.
4. Profiles: rename, duplicate, undo delete.
5. Previews: see-through in a world, doll and samples out of one.
6. Server page, with the refusal switch moved.

## Open questions

- Visual server rules: answered 2026-12-22, built. Each look behind one has a Server choice, the default; Modern or 1.8
  is the player's own whatever the server says. A visual rule on the rules page opens its look's Customize page.
- Era cards with a rendered doll cost the most of phase 3. Text-only cards are the fallback.
