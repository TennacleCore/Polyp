# Cuttlefish

Our client mod: a modern client that plays by a server's 1.8 rules. The server side exists already
([client-mod.md](client-mod.md)); this is the design of the client side. Nothing here is built.

Checked against the decompiled 1.8.9 (MCP-919) and 26.1 clients.

## What it is

- **Rules, not looks.** It changes what a player can do, and the few visuals a server asks for. 1.8 animations, fog and
  menus stay with Animatium, which runs beside it.
- **Nothing happens unasked.** Every rule starts off, and a server turns each on by name. On a server that does not
  speak the protocol, and in singleplayer, the client is vanilla.
- **The server still checks.** An ack can be faked, so it only tells the server to stop covering for the client. It is
  no anticheat and never proves anything.
- **Any Polyp server can use it.** No rule knows about Tennacle or a mode.

## Platform

| | |
|---|---|
| Loader | Fabric, with Fabric API for channels and commands |
| First version | 26.2, the protocol our server speaks, so no Via translation sits between them while testing |
| Then | 26.4, then 1.21.11 and older, as far back as players ask |
| Build | one codebase with Stonecutter, as the old fork had |
| Mod id, namespace | `cuttlefish` |

Each build pins its exact Minecraft versions. A hook that fails to apply stops the game at launch, so a rule is never
listed as offered while its code is missing.

## Structure

```
protocol/    hello, want and ack as plain bytes; no Minecraft classes
rule/        Rule: one entry per capability (id, kind), and whether it is on
link/        the server connection: hello, want, ack, clear
wire/        velocity_shorts
mixin/       one package per rule, named after it
settings/    the player's own options
```

`Rule.LEGACY_FLUIDS.on()` is a field read. Only `link` writes it, on the client thread, which is the thread the physics
runs on.

A mixin asks one rule and does one thing. They use the chaining kind of hook (MixinExtras wraps and value modifiers),
never an overwrite or a redirect, so two mods on one method both run.

## Connection

1. The server lists `cuttlefish:hello` in `minecraft:register`, at the first spawn. The mod sends its hello when that
   arrives. Join is too early: the channel is not known yet.
2. Each want is the whole set. The mod turns off what is missing, turns on what is new, then acks what is really on.
3. Everything clears on a disconnect, a return to configuration and a new Join Game. Velocity moves a player between
   servers through configuration without a disconnect, so clearing on disconnect alone would carry one server's rules
   onto the next.

A rule that changes the player's box has to call `refreshDimensions()` when it turns on or off. The client caches the
box and otherwise keeps the old one until the next pose change.

**The hello's mod list is a short one.** It names only mods we know clash with a rule, not everything installed. What
else a player runs is none of the server's business.

## Rules

"Own" rules touch only the local player. "All" also changes how other players are seen or aimed at.

### Combat

| Rule | What the client does | Who |
|---|---|---|
| `velocity_shorts` | Applies the server's 1.8 velocity exactly, where the vanilla packet rounds it | own |
| `pick_margin` | Grows targets by 0.1 when aiming, with any item and with a bare fist | all |
| `legacy_sneak_height` | Sneaking lowers the eye to 1.54 and leaves the box 1.8 tall | all |
| `sprint_item_use` | Using an item ends a sprint | own |
| `sprint_sneak` | Sneaking ends a sprint | own |
| `sprint_off` | No sprinting | own |
| `server_crits` | No crit particles or sound of its own; the server sends them | own |
| `miss_penalty` | No 10-tick wait after a missed swing | own |
| `left_click_item_use` | Right click works while breaking a block | own |
| `mining_item_use` | Breaking a block works while using an item | own |

The last three are not 1.8.9: it has the miss wait and refuses both clicks, as modern does. They are here because
Animatium offers them. Polyp's 1.8 preset does ask for `left_click_item_use`, which looks like a mistake.

### Movement

| Rule | What the client does | Who |
|---|---|---|
| `swim_pose_off` | Never enters the swim state | own |
| `crawl_pose_off` | Does not fit into gaps under 1.8 blocks | own |
| `auto_sneak_off` | Sneaks only while the key is held | own |
| `legacy_fluids` | 1.8 water and lava: drag, sinking, current, the hop out at a wall | own |
| `legacy_momentum` | Stops each axis below 0.005 by itself, not both together below 0.003 | own |
| `legacy_flight` | Descending in flight slows sideways movement and ends a sprint | own |
| `bed_bounce_off`, `honey_off`, `bubble_column_off` | These act as plain blocks and plain water | own |
| `entity_push_off` | Other entities do not push the player | own |
| `glide_off`, `glide_pose_off` | No gliding; or gliding drawn upright | own; all |

### Items and projectiles

| Rule | What the client does | Who |
|---|---|---|
| `throw_swing_off` | No arm swing on a throw, and no swing packet | own |
| `legacy_placement` | No placing against a block it just broke | own |
| `offhand_off` | The swap key does nothing, in the world and in menus; the slot is hidden | own |
| `legacy_hook_physics` | Moves a fishing hook through water as 1.8 did | all |
| `impact_particles` | Draws a projectile's break itself | all |
| `hide_rod_bobber` | Hides the player's own bobber in first person | own |
| `clientside_entities` | Moves entities itself between server updates | all |
| `legacy_sounds` | Silent where 1.8 was: filling and emptying buckets | own |

### Screen

| Rule | What the client does | Who |
|---|---|---|
| `hud_bars_off` | Hides health, hunger and armor | own |
| `zero_counts` | Draws the 0 on an item the server marks as a 0 stack | own |
| `sword_block_pose` | Draws sword blocking on clients before 1.21.5 | all |

## What changes from the fork

- **Sneaking box.** Animatium uses 1.65, which is 1.9's. In 1.8 the box never shrinks, and Polyp already keeps it at
  1.8. Today a modern player aiming at the top of a sneaking opponent's 1.8 box misses on their own screen.
- **Crawl.** The fork gave every player it drew the standing box. Ours changes only the local player.
- **Offhand.** The fork found the swap key by counting key checks, which breaks when Mojang adds one. Ours looks for
  that key.
- **Velocity.** The fork changed how the vanilla packet is read. Ours has its own channel and never switches formats.

## Not on the list yet

Differences between the two clients that no rule covers. Each needs your yes, then a capability in Polyp:

- **Sprinting along a wall.** In 1.8 any sideways collision ends a sprint. Modern keeps it when the wall turns you by
  less than 8 degrees.
- **Corner collisions.** 1.8 always resolves X before Z. Modern takes the larger of the two first.
- **Block shapes.** A ladder is 2/16 deep in 1.8 and 3/16 now. Farmland is a full block to stand on in 1.8 and 15/16
  now. The server's own shapes would have to agree, so this one is more than a client change.

## The player's side

A settings file, and a screen through Mod Menu when it is installed:

- **Let servers set 1.8 rules** (on). Off sends no hello, and the server treats the player as plain vanilla. There is no
  switch per rule: the player would be out of step with the server.
- **Instant crouch camera** and **equip animation on item use** (both off). The fork's two visuals.
- **Show active rules** (off): a line on the F3 screen.

`/cuttlefish` lists the rules the server has on.

## Fair play

With every rule on, a modded player gets what a 1.8 player already has. Two of them help aim (`pick_margin` and the
taller sneaking box), and both match what the server already accepts from 1.8 clients. The mod never turns a rule on by
itself, so it gives nothing on other networks.

## Testing

- **Protocol:** one file of example bytes, checked by tests on both sides, so neither can drift alone.
- **Each rule:** Fabric's client tests run a real client. Every rule gets an on and an off test.
- **Movement:** record a 1.8.9 client on a small course (water, corners, ice, sneaking, sprint jumps) with scripted
  keys, then play the same keys in Cuttlefish and compare every tick. Aim: within 0.001 blocks for the whole course.
- **Live:** `modDebug` already prints what Polyp sends and what the mod acked.

## Order

1. **Connection and combat.** The link, `/cuttlefish`, `velocity_shorts`, the three sprint rules, `pick_margin`,
   `legacy_sneak_height`. Small hooks, and the sprint rules replace today's server corrections, which the player feels.
2. **Movement**, with the recorded course. `legacy_fluids` is the largest single piece.
3. **Items and projectiles**, and `server_crits`, which Polyp does not ask for yet.
4. **Screen**, the settings screen and older versions.

Polyp needs two changes along the way: ask for `server_crits` and `zero_counts`, and forget a mod's session if it ever
sends a player back to configuration.

## Repository and license

`TennacleCore/Atoll` is there, empty and MIT. It can become `TennacleCore/Cuttlefish`.

Animatium's old repository is GPL-3.0 and Vidalia is PolyForm Shield, so no code comes from either. The nine rules we
share with them are written fresh from the two clients. The fork's own files are yours, but most need the changes above.

## Open questions

1. Rules only, with looks left to Animatium? I recommend yes.
2. 26.2 first? I recommend yes, unless most of your players are on another version.
3. Rename the Atoll repository, and keep MIT?
4. Public on Modrinth from the first version, or private until movement is done?
5. Which of the three missing rules do you want? I would take wall sprinting and corners, and leave block shapes.
