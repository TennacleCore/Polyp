# Cuttlefish

Our client mod. Where a server asks for it, a modern client **plays exactly like 1.8.9**: movement, collision, block
shapes, aiming, hits, velocity, poses, eye height, items. The server side of the connection exists already
([client-mod.md](client-mod.md)). Steps 1 to 3 of the order below are built.

The 1.8.9 column comes from the decompiled client (MCP-919), the modern one from 26.1 to 26.4.1.

## Principles

- **1.8.9 is the answer.** When a question comes up, the 1.8.9 client decides, not what feels right. A recorded 1.8.9
  run is the test.
- **Nothing happens unasked.** Every rule starts off and a server turns each on by name. Elsewhere, and in
  singleplayer, the client is vanilla.
- **The server still checks.** An ack can be faked. It only tells the server to stop covering for the client.
- **Any Polyp server can use it.** No rule knows about Tennacle or a mode.
- **Flaws stay out**, by the same rule as the server: we copy behavior, not bugs. See "Left out".

## Platform

| | |
|---|---|
| Loader | Fabric, with Fabric API |
| Versions | 1.21.11, 26.2, 26.3, 26.4.1 |
| Build | one codebase with Stonecutter, one jar per version |
| Id and namespace | `cuttlefish` |
| Repository | `TennacleCore/Cuttlefish`, private, MIT |

The server runs 26.4.1. Via carries the mod's channels through unchanged for the older versions.

Each build pins its exact Minecraft versions. A hook that fails to apply stops the game at launch, so a rule is never
offered while its code is missing. A test loads every class we hook, so the build finds that first.

### One codebase, four jars

The client code we hook was compared across the four versions. Nearly every method has the same name and shape in all of
them: sneaking, sprinting, travel, jumping, ladders, poses, block shapes, aim, velocity. Most of the mod (`protocol/`,
`rule/`, `legacy/`) has no Minecraft classes at all. A branch per version would repeat each fix four times to keep a few
lines apart. Stonecutter keeps those lines side by side in one file.

| | 1.21.11 | 26.2 | 26.3 | 26.4.1 |
|---|---|---|---|---|
| Java | 21 | 25 | 25 | 25 |
| Game names | obfuscated, remapped | plain | plain | plain |
| Swing on an attack | the swing packet | the swing packet | its own punch packet | its own punch packet |
| Aim runs in | `GameRenderer` | `Minecraft` | `Minecraft` | `Minecraft` |
| Explosion push | in the explosion packet | in the explosion packet | in the explosion packet | an impulse packet |
| Position is sent from | the player's tick | the player's tick | a method of its own | a method of its own |
| Fluids | old code | `updateFluidInteraction` | `updateFluidInteraction` | rewritten |

One jar for all of 26 could be made, by finding the right method at launch. It is not worth it: attacks, explosions and
fluids are the parts we change, each version needs its own test run either way, and a wrong guess would show up in a
fight, not in the build. 1.21.11 needs its own jar whatever we do.

## One port, many switches

1.8.9's movement was written again as a whole, checked against recordings, then cut into sections. Each section is its own
rule with its own hook at the matching spot in the modern tick, so a server can ask for 1.8 ladders and modern jumps. All
of them together play a recorded 1.8.9 run back to the last digit.

In Polyp each is a knob of `CompatConfig`. `oldPhysics` is the shorthand for all of movement, and a knob set beside it wins.
Numbers go through `modValues`, for example a sneak edge of half a block:

```java
CompatConfig.builder().oldPhysics(true).oldClimbing(false)
        .modValues(Map.of(Capability.SNEAK_EDGE, Map.of("drop", 0.5)))
```

| Rule | Numbers | Covers |
|---|---|---|
| `legacy_input` | `sneak` 0.3, `item_use` 0.2 | key strengths, diagonals, slowdown while sneaking or using |
| `legacy_sprint` | | what starts and ends a sprint |
| `legacy_jump` | | jump height and delay |
| `legacy_friction` | | ground and air speed |
| `legacy_momentum` | `cutoff` 0.005 | when leftover speed is dropped |
| `legacy_climbing` | | ladders and vines |
| `legacy_collision` | | order of the axes, stepping, boxes that meet exactly, cobwebs, the push out of a wall |
| `legacy_blocks` | | block shapes, to stand on and to aim at |
| `sneak_edge` | `drop` 1.0 | where sneaking holds you |
| `fullscreen_hold` | | keys and clicks held through a fullscreen toggle stay held until pressed again |
| `legacy_fluids` | `current` 0.014 | water and lava |
| `legacy_slime`, `legacy_soul_sand` | | those blocks |
| `bed_bounce_off`, `honey_off`, `bubble_column_off` | | no effect from those |
| `entity_push_off` | | players and mobs do not push you on your own screen |
| `legacy_flight` | | creative flight |
| `legacy_move_packets` | `distance` 0.03 | when a position is sent |
| `legacy_sneak_height` | `eye` 1.54, `box` 1.8 | eye and box while sneaking |
| `pick_margin` | `margin` 0.1 | how much a target grows; Polyp sends `attackHitboxMargin` |
| `player_box` | `width` 0.6, `height` 1.8, `eye` 1.62 | every player's standing box and eye; a 1.8 sneak keeps the width. Polyp sends `playerBox`, its own box too |

The player cannot change any of these. A client that changed one by itself would look like a cheat to the server.

It is written from what 1.8.9 does, not pasted from MCP: that is Mojang's code and cannot go in our repository.

```
protocol/    hello, want and ack as plain bytes; no Minecraft classes
rule/        Rule: one entry per capability, and whether it is on
link/        the server connection: hello, want, ack, clear
legacy/      the 1.8.9 movement tick; no mixins
move/        runs a section of it on the modern player
block/       the 1.8 shape table
wire/        exact velocity and explosion pushes
mixin/       thin hooks into the game, one package per rule
settings/    the player's own options
```

`legacy/` sees the world through a small interface (block at, boxes in), so tests can run it without starting a game.

## What has to match

Each line was read in both clients.

### Movement

| | 1.8.9 | Modern |
|---|---|---|
| Sideways collision | Always X, then Z | The larger of the two first |
| Step up | Two attempts at 0.6, keeps the one that goes farther | Tries each edge height in turn |
| Sprint along a wall | Any sideways collision ends it | Kept below 8 degrees |
| Double-tap sprint | Only on the ground | Also in the air |
| Sprint with an item or sneaking | Ends | Kept in some cases |
| Sneaking at an edge | Stops at a drop of 1 block or more | Stops at a drop of 0.6 or more |
| Small leftover speed | Each axis cut below 0.005 | Both sideways axes cut together below 0.003 |
| Jump while moving up faster | Speed set to 0.42 | The faster speed is kept |
| Ladders | Climbs when pushing into something | Also climbs while holding jump |
| Climbable | Ladders and vines | Also trapdoors over ladders, scaffolding and more |
| Ground friction | The block 1 below the feet | The block 0.5 below |
| Soul sand | Slows once per block touched | Slows once |
| Water and lava | Flat drag and sinking; a current of 0.014; none in lava | Depth based, with swimming and buoyancy |
| Jump key in shallow water | Swims up | Jumps |
| Sneak key in water | Nothing extra | Sinks |
| Poses | Standing and sneaking only | Swim, crawl, glide, forced sneak |
| Flying | Descending slows and ends a sprint | It does not |
| Beds, honey, bubble columns | No effect (the last two did not exist) | Bounce, slow, push |
| Cobwebs | Caught by the box you end a move in | Caught by any web passed through |
| Boxes that meet | Compared exactly | Forgiven up to 0.0000001 |
| Other players and mobs | Never push you; only the server does | Push you on your own screen too |
| Diagonal keys | Added up, then shortened to 1 if longer | Shortened first, then stretched back to a square |
| Sine table | 65536 steps, rounded down, in floats | The scale is a double; 26.4.1 also rounds to the nearest step |
| Teleport | Stops the speed on each axis that is not relative, answers at once | Its own rules per part, answers with an id |

`legacy/` needs 1.8's own sine table. Every jump, sprint and look direction goes through it, so the modern one puts each
of them off by a hair.

### Position packets: `legacy_move_packets`

1.8.9 sends one every tick, even standing still, and a position only after moving 0.03 blocks. Modern sends nothing
when nothing changed, and a position after 0.0002. Polyp steps a 1.8 player's motion once per packet, so a client that
moves like 1.8 has to report like it too.

### Block shapes: `legacy_blocks`

Both the box you stand on and the box you aim at. 1.8.9's own code was run for every block state and both boxes written
down (`shapes.txt` in the Cuttlefish repository, 3076 states). Next to the modern ones, 98 of 345 blocks differ, and the
same 98 on all four versions, so one set of shapes serves every jar.

Boxes you stand on or run into:

| | 1.8.9 | Modern |
|---|---|---|
| Ladder | 2/16 deep | 3/16 |
| Farmland | A full block | 15/16 |
| Lily pad | The whole block, 1/64 high | 14/16 wide, 1.5/16 high |
| Glass pane, iron bars, on their own | A full cross | Only the post |
| Wall | One box around post and arms, so a corner is filled in | A post and thinner arms |
| Bed | One slab, 9/16 | Legs with a gap under it |
| Anvil | One box, 12/16 wide | Its real outline |
| Cauldron, hopper | Walls and a floor, solid below | Legs; a funnel |
| Brewing stand | A full width base | 14/16 wide base |
| End portal frame, piston head | An eye of 6/16; a shaft of 12/16 | 8/16; 16/16 |

Boxes you only aim at: corner stairs (as if straight), fences, panes and walls on a corner (one box around all of it), a
lone pane (the whole block), crops (4/16 at any age), redstone wire (the whole block), rails on a slope, cactus, flowers,
saplings, grass, torches, buttons, levers, tripwire, stems, vines. Fire cannot be aimed at.

`recorder/table.py` turns the recording into the list the mod ships: only the states that differ. Blocks newer than 1.8 keep
their modern shape. Polyp needs the same shapes, because the server checks movement and placement against its own.

### Aim and hits

| Rule | 1.8.9 | Modern |
|---|---|---|
| `pick_margin` | Targets grow by 0.1 | No growth, unless the held item sets one |
| `legacy_sneak_height` | Sneaking eye at 1.54 at once, box stays 1.8. 1.7's eye glides | Eye at 1.27 at once, but the camera glides after it; box 1.5 |
| `legacy_attack` | Swings, then attacks | Attacks, then swings |
| `legacy_attack` | A Knockback sword slows the attacker without a sprint | The client does not predict that |
| `legacy_crits` | Crit particles on any hit while falling, sprinting or not | None on a sprint or a weak swing |
| `legacy_crits` | Draws the sparkles of Sharpness itself | Waits for the server to send them |

### Where you see other players: `legacy_interpolation`

You hit what you see, so this is part of combat. 1.8.9 moves another player to each new position in 3 equal steps
and starts over on every packet, also one that changes nothing. A packet with a move and no turn stops a turn halfway.
1.21.11 and 26.2 also take 3 steps, but do not start over when the target is the same, and finish the turn. 26.3 and 26.4.1
replaced all of it with queued, weighted steps. It covers players and mobs. Animatium has nothing like it; its "Disable Head
Rotation Interpolation" is about heads alone.

- `steps` (3): how many ticks the glide takes.
- `grid` (0, exact): 32 rounds each position down to 1/32 of a block, as a 1.8 connection does. Off because it is a limit of
  the old packet, not of how 1.8 plays, and it puts players up to 0.03 blocks from where the server has them.

Two things stay modern: a jump of more than 64 blocks is shown at once, where 1.8.9 glides there too, and heads turn over
3 ticks, where 1.8.9 turns them at once. The second is a look (below).

### Velocity

- `velocity_shorts`: 1.8's exact numbers on our own channel. Designed and wired in Polyp.
- `explosion_push`: the same for explosions. On 26.4 that push travels as an impulse packet, which rounds too, by at most
  0.00003 blocks a tick. 1.8.9 adds it to the current speed as exact floats. Of the presets only 1.8 vanilla pushes this way.

### Blocks and items

| Rule | What it matches |
|---|---|
| `legacy_placement` | No placing against a block that was just broken. Whoever is in the way, the player too, is checked by 1.8.9's boxes before anything is sent, and a refused click uses the item instead |
| `legacy_chests` | Chests pair as on a 1.8 server (below) |
| `legacy_rails`, `legacy_facing`, `legacy_attach`, `legacy_ground` | Rails, pistons, torches, beds and the like land as on a 1.8 server (below) |
| `armor_swap_off` | Armor used from the hand only fills an empty slot. Since 1.19.4 it trades places with what is worn. The server decides, with Polyp's `armorSwap`, and asks for this rule by itself |
| `drop_swing_off` | Dropping an item swings nothing |
| `legacy_drop` | A dropped item leaves the hand when the server says so |
| `legacy_fire_charge` | A fire charge places no fire of its own; the server's comes back |
| `entity_use_swing_off` | Right-clicking an entity does not swing, except to light a creeper with flint and steel |
| `offhand_off` | No offhand: key, slot and clicks |
| `throw_swing_off` | No arm swing on a throw |
| `legacy_hook_physics` | The whole flight of a fishing hook: air, walls, water and the server's moves |
| `impact_particles` | Snowballs and eggs break on a block by themselves, and show nothing on a body. Pearls do so in every version |
| `zero_counts` | A stack the server marks with `viabridge:legacy_count` shows that count, a red 0 too |
| `hud_bars_off` | No health, hunger, armor, air, mount or experience, and the hotbar stays: 1.8.9 without a game mode |

`sword_block_pose` is not one of them. From 1.21.5 the server's `blocks_attacks` on the sword does it, and Cuttlefish starts
at 1.21.11.

### Mining: `legacy_mining`

| | 1.8.9 | Modern |
|---|---|---|
| Numbers | Its own hardness and tool speeds, recorded into a table. About a dozen kinds of block differ: iron doors and ender chests by hand, pistons, infested blocks, buttons, pressure plates | |
| Mining Fatigue 3 and up | 0.0027, then 0.00081 | From 26.3: 0.027, 0.0081, and on |
| The tool loses durability during a dig | Carries on | Starts over |
| A teleport, or a screen opened, during a dig | Carries on, or waits | From 26.3: stops it |

A tool or block 1.8.9 did not have, and a tool the server gave its own numbers, keep the modern ones. The server times digs
by each client's own numbers (`DigTime`), so a dig is never held back for being right.

### Right clicks: `modern_uses_off`, `waterlogging_off`

What a right click does is the server's to say, but a modern client shows its own guess first. With `modern_uses_off` the
click is sent and nothing is guessed for: an axe on a log, a shovel on dirt or grass, shears on a pumpkin, a bottle on dirt,
a hand on a filled flower pot or on redstone wire. A hoe, and a plant put in an empty pot, are 1.8's and stay.

With `waterlogging_off` no block holds water: a bucket pours beside a slab and not into it, and a slab placed in water is dry.
The server decides, with Polyp's `FluidsConfig.waterlogging`, and asks for the rule by itself.

`legacy_blocks` covers fire: it cannot be aimed at, so a hit puts out the fire on the face it lands on. In creative the client
does that itself and leaves the block.

### Chests: `legacy_chests`

The server decides, with Polyp's `BlocksConfig.chestPlacement`, and asks for the rule by itself. It is never a required rule.

| | 1.8.9 | Modern |
|---|---|---|
| Beside a chest that faces another way | They join, and the old one turns | Two single chests |
| Sneaking | Joins all the same | Joins only the chest that is clicked |
| Placed along the pair | South or east, unless the old one faces the other way or a full block stands on one side | Two single chests |
| Beside a pair, or two chests | Refused; with `legacy_placement`, not even sent | A single chest |

1.8.9's own client leaves the turn of a chest placed along the pair to the server. The rule shows the server's answer at once.

### How other blocks land: `legacy_rails`, `legacy_facing`, `legacy_attach`, `legacy_ground`

One rule per Polyp setting in `BlocksConfig`: `railPlacement`, `facingPlacement`, `attachPlacement`, `groundPlacement`. The
server asks for each by itself where it is `LEGACY`, and none is ever required. Stairs, slabs, logs, furnaces, anvils, hoppers
and ender chests land the same in 1.8.9 and 26.2.

| Rule | Block | 1.8.9 | Modern |
|---|---|---|---|
| `legacy_rails` | Rails | Turn to the rails beside them; a lone one runs north to south | A lone one runs the way you look, and powered, detector and activator rails keep to it at a corner |
| `legacy_facing` | Pistons, dispensers, droppers | Up or down by where you stand: within 2 blocks, eye more than 2 above its floor or below it | By where you look |
| `legacy_attach` | Buttons, levers | The clicked side or nothing. A button on a floor or ceiling has no direction, a lever there one of two | Another side if the clicked one does not hold it |
| | Torches, ladders | If the clicked side does not hold it, the first of north, east, south, west | The side nearest your look |
| | Those and tripwire hooks | Not on the side of glass, ice, leaves, TNT or glowstone; all but torches not on redstone blocks | On any full side |
| | Signs, heads | Not from below a block | Tries the other sides |
| | Vines | One side to a block | Another click adds a side |
| `legacy_ground` | Beds | On the top of a block, with a solid floor under both halves | Anywhere there is room |
| | Trapdoors | Only on the side of a full block, slab or stair | Anywhere |
| | Fence gates, pumpkins | Need a floor | Anywhere |

1.8.9's own client shows a rail north to south until the server turns it, and shows no bed, sign or head until told. The rules
show the server's answer at once. A powered junction of three rails takes its other curve. The rule
predicts that for the rail you place; the server alone turns one whose power comes or goes later, and as in 1.8 a redstone block or
torch set right beside a junction turns it only at the next redstone change there.

### Eating again: `legacy_item_use`

In both, the client cannot start the next bite until the server says the last one is done. What ends a use differs:

| | 1.8.9 | Modern |
|---|---|---|
| The server's "finished" message | Ends it | Ends it |
| Any update of the held slot | Ends it | Does not, while the item stays the same |
| The server's "is using an item" flag about you | Ignored | Obeyed: a late "no" ends a use you have just started |

So this one is gameplay, not looks. Polyp's `countChangeEndsUse` is the server's half: to end a use it sends a modern client
the flag, and a 1.8 client or one with this rule the stack. Polyp never sends players their own flag otherwise, so on a Polyp
server the rest of the difference is the stack.

### Offered, but not 1.8.9

Built, with the ids Animatium used:

| Rule | What it does | Polyp knob |
|---|---|---|
| `left_click_item_use` | Starts an item use while mining | `leftClickItemUsage` |
| `mining_item_use` | Mines on while an item is in use | `miningItemUsage` |
| `miss_penalty` | No 10-tick wait after a swing at nothing; a hit result that is missing still waits | `removeMissPenalty` |
| `hide_rod_bobber` | A bobber hooked into the viewer is not drawn in first person | `hideHookedBobber` |

The first three are 1.7.10, read in its `Minecraft`: 1.8 added each gate, and modern kept them. A 1.7 client does them
itself. `hide_rod_bobber` is no version's. `clientside_entities` is still not built.

`entity_push_off` used to be in this list by mistake. It is 1.8.9 behavior.

### Where the list came from

Vidalia, our retired Animatium fork and ViaFabricPlus were each read for differences we had missed, and every one taken
was then checked in the 1.8.9 and modern clients. Vidalia had none left: its nine rules for servers are all here, the rest
is looks. The fork's are all here too. ViaFabricPlus gave the swings, the smoothing of other players, the sine table, mining
and the right clicks.

## Left out

- **Bucket sounds.** 1.8.9 has none. A resource pack can silence them, on every server at once, so it needs no rule.
- **Arrows that let go.** When the block under an arrow breaks, 1.8.9 decides for itself that the arrow falls, with its own
  random speed, so it can end up somewhere the server does not have it. Modern waits for the server. It never decides a
  hit or a pickup, so it stays modern.
- **The late aim.** 1.8.9 aims with last tick's sideways rotation and this tick's up and down. It is a known bug that
  most PvP clients fix.

## Looks

Which ones we draw ourselves is not decided. A split that would work:

- **Ours, if you want it:** looks that change how a fight reads. Sword blocking, item use and swing, the instant crouch
  camera, the equip animation, the red hurt tint.
- **Animatium's:** the world and menus. Fog, clouds, panorama, chat, inventory layout.

Looks are the player's choice and never a server's, so they are settings, not rules. Nothing in the first three steps
depends on this.

### 1.7 as well as 1.8

Decided: where 1.7 and 1.8 differ, the setting has three values, modern, 1.8 and 1.7. Vidalia's list of what differs, for the
part that is ours. Only the sneak is read in 1.7.10 so far, the rest has to be before it is built:

| | 1.8 | 1.7 |
|---|---|---|
| Sneaking camera | Snaps | Glides. Built |
| Using an item while digging | Nothing drawn | The arm swings with the item in use; with Vidalia's option also block particles |
| Blocking in third person | 1.8's arm | 1.7's arm |
| Held items, fishing rod, equip animation | 1.8's place and timing | 1.7's |
| Red hurt tint | 1.8's red | 1.7's red, on armor too |
| Heads of others | At once | At once |
| Hearts | Flash | Do not flash |

The swing while digging is drawing only. The server never sees a use, and mining goes on as before.

The sneak is more than a look. In 1.7.10 the eye is lowered by an offset that shrinks to 0.4 of itself each tick: down to
1.54 over one tick, back up over several. The aim starts at that moving eye, drawn between ticks, so a player can hit blocks
in between. 1.8.9 moves the eye and the aim at once. So it is a number of `legacy_sneak_height`, set by the server: `ease`, 0
for 1.8 and 0.4 for 1.7.

The camera is apart from that eye and the player's own: `sneak_camera` is `server` (as the server's rule has it, modern without
the rule), `modern`, `1.8` or `1.7`. A player can watch 1.7's glide on a server that is strict about 1.8's snap. The aim stays
the server's, so for the few ticks of a glide the crosshair is up to 0.08 blocks off what it hits. Modern does that to
everyone, by up to 0.35.

### Smooth between ticks

Some animations only change 20 times a second. Our old mod Butter fixed it for particles, by picking the picture from the
age between ticks, and Cuttlefish does the same. What else steps, read in 26.4.1:

| | |
|---|---|
| Sun, moon, stars, sky color, rain | Smooth already |
| Held item, camera bob | Smooth already |
| Particle position, size, roll | Smooth already |
| Particle picture | Steps in vanilla. `smooth_particles` fixes it |
| Particle color and fade | Steps |
| Water, lava, fire, portal textures | Step, also where two pictures are blended |
| Flicker of block light | Steps |

All of it is drawing only, so it is the player's setting, on from the start. Only the particle picture is built.

## Connection

1. The mod sends its hello once per join, as soon as the server lists `cuttlefish:hello`. Polyp lists it in
   `minecraft:register` at the first spawn. A Fabric server lists it before the join, so the mod also looks then.
2. Each want is the whole set. The mod turns off what is missing, turns on what is new, then acks what is really on.
3. Everything clears on a disconnect, a return to configuration and a new Join Game. Velocity moves a player between
   servers without a disconnect, so clearing only then would carry one server's rules onto the next.

A rule that changes the player's box calls `refreshDimensions()` when it turns on or off. The client caches the box.

The hello names only mods we know clash with a rule, not everything installed.

## The player's side

- **Smooth particles** (on). `/cuttlefish smooth_particles true` or `false`, kept in `config/cuttlefish.properties`. Built.
- **Sneak camera** (`server`). `/cuttlefish sneak_camera server`, `modern`, `1.8` or `1.7`. Built, see below.
- **Server rules** (on). `/cuttlefish server_rules true` or `false`. Built. Off plays as vanilla. No switch per rule: the player would be out of step with the
  server. See below for games that do not allow it.
- **Server looks** (on). `/cf set server_looks`. Built 2026-12-22. The visual rules (`legacy_crits`,
  `impact_particles`, `attack_indicator_off`, `hide_rod_bobber`, `hud_bars_off`) are not refused with the rules: each
  but `hud_bars_off` is a look of the player's own (`crit_particles`, `impact_particles`, `attack_indicator`,
  `hide_rod_bobber`). That look's first value is `server`: the server's rule decides, while this switch is on. Any other
  value is the player's, whatever the server says (user, 2026-12-22). The ack lists a visual rule only while it shows, so
  the server keeps its own fallback otherwise. A local snowball or egg break drops the server's later one.
- **Active rules on the F3 screen** (off). An entry of the game's own F3 options (F3 + F6), `cuttlefish:rules`. Built.
- `/cuttlefish` lists what the server has on. Built.
- `/cuttlefish settings`, or the settings button in Mod Menu, opens a screen with all of these and what the server has on,
  by name. Built.

### Rules a player cannot refuse

Built.

- The server marks a rule as required or not. Which ones is a setting per game, next to the rules themselves.
- The mod still says hello with the switch off, so the server knows the player refuses, rather than has no mod. The ack
  already lists what is really on.
- A player who refuses a required rule cannot queue for, join or be warped into that game, and is told which switch to turn
  on. The lobby and other games stay open. Turning it off during a game takes effect after that game.
- A modern player without the mod is let in, on the server's own fallback. A game can be set to keep them out, or keep out a
  mod too old for the rules it requires.
- On Tennacle every game requires all the rules it turns on, and the lobby requires none. `compat/requiredRules` and
  `compat/requiresMod` change both per game.
- The ack is the client's word. A changed client can lie, so movement and hits are still checked on the server.

## Testing

- **Against 1.8.9:** `recorder/` in the Cuttlefish repository runs the real 1.8.9 player without a window or a server.
  A course is a floor plan and a list of held keys. The result has position, speed, ground, sprint, sneak, fall and the
  packets sent, for every tick. `legacy/` gets the same keys and has to agree on every tick. There are 31 courses: flat
  and sprint jumps, walls and corners, stairs and slabs, sneaking at edges, ladders, ice, soul sand, webs, slime, water
  and currents, lava, hits, teleports, flight, effects, hunger, drawing a bow, low ceilings, being inside a block.
- **In the game:** a real client of each version walks the same 31 courses with every movement rule on. Position, speed,
  ground, sprint and sneak have to be 1.8.9's to the last digit, and the movement packets in 1.8.9's order. Then each rule
  a course covers is turned off alone, and some course has to go wrong. Flight, sneak height and the packet rule are only
  tested together; beds are covered. 1.8.9 has no honey, no bubble columns and no push from a crowd, so those are not courses:
  with the rule on they have to act like a plain block, plain water and nobody at all.
- **Each other rule:** Fabric's client tests, with an on and an off test.
- **Fishing hooks:** the recorder also flies nine hooks (walls, corners, pools, currents, slime, a moved hook), and the tests
  compare them to the last digit in `legacy/` and in the running client.
- **Protocol:** one file of example bytes, tested on both sides.

## Order

Done: 1 to 3, and of step 4 the old fork's rules, the fishing hook, `legacy_item_use`, the swings, `legacy_interpolation`, the sneak of 1.7,
`armor_swap_off`, `legacy_crits`, `legacy_mining`, the right clicks, `explosion_push`, the HUD rules and `impact_particles`;
of step 5 the screen.

1. **Connection and combat.** The link, `velocity_shorts`, `pick_margin`, `legacy_sneak_height`, `legacy_attack`, the
   sprint rules. Small hooks, felt at once.
2. **The 1.8.9 recorder and the shape table.** Everything after is checked against them.
3. **Movement, `legacy_blocks`, `legacy_move_packets`.** The largest part.
4. **The rest of the old fork, items, `legacy_item_use`, projectiles, `legacy_interpolation`, `explosion_push`, `legacy_crits`.**
5. **Screen, looks if any.** Then a public release.

## What Polyp needs

- To forget a mod's session on a return to configuration.

## Licenses

Animatium's old repository and ViaFabricPlus are GPL-3.0 and Vidalia is PolyForm Shield, so no code comes from any of
them. What we share with them is written fresh. The recorder reads a 1.8.9 checkout it is pointed at; our repository holds
only the numbers it wrote down. Three things the fork got wrong are fixed by this design: a 1.65 sneaking box (that is 1.9's), a
crawl change that applied to every player drawn, and an offhand key found by counting key checks.
