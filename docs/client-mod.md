# Client mods

Polyp hands work to client mods through `platform/clientmods`. A system asks `compat().lever(effect)` (which way an
effect reaches this client), `clientInfo().has(player, fact)` (what a client does itself, by its version or through a
mod: `ClientFact`) or `compat().mods().defers(capability)` (whether a mod took something over), never which mod a client
runs. Each mod is one `ClientMod` adapter. Polyp ships two in `Polyp.clientModAdapters`: `AnimatiumMod`, and
`ProtocolMod.cuttlefish()`, ours. What Cuttlefish itself looks like is in [cuttlefish.md](cuttlefish.md).

## What official Animatium covers

Animatium (Legacy-Visuals-Project/Vidalia, `animatium` on the wire) reads nine switches: `miss_penalty`,
`left_click_item_use`, `mining_item_use`, `hide_rod_bobber`, `pick_margin`, `legacy_sneak_height`,
`clientside_entities`, `sprint_item_use`, `sprint_sneak` (bit 0 means all). Its hello lists nothing, so all nine are
assumed.

It also draws 1.8 animations, offered as the `legacy_animations` trait. Those follow the player's own Animatium
settings: the server cannot force them, and it has no throw-swing suppression, so an Animatium player sees the modern
throw swing (the reskin is skipped for them to keep its item animations right).

The Term4/Animatium fork (bits 10 to 24, a listed capability set) is retired. Polyp no longer reads it.

## What ours must do

"Wired" means Polyp already asks for it and steps its own fallback aside once the mod acks it.

| Capability | Kind | What the server does meanwhile | Wired |
|---|---|---|---|
| `swim_pose_off` | switch | 26.4+: the swimmable tag. Older: a FOOD or BLINDNESS sprint gate | yes |
| `legacy_fluids` | switch | `restrictSwimSpeed` dampens the swim sprint; vertical swim speed stays modern | yes |
| `crawl_pose_off` | switch | `restrictMovement` reverts squeeze-to-fit moves | yes |
| `glide_pose_off` | switch | pose forced back to standing | yes |
| `glide_off` | switch | `glider` stripped from the item view | yes |
| `legacy_flight` | switch | nothing | yes |
| `offhand_off` | switch | F-swap and offhand clicks cancelled | yes |
| `recipe_book_off` | switch | nothing | yes |
| `auto_sneak_off` | switch | nothing | yes |
| `legacy_momentum` | switch | nothing | yes |
| `legacy_input`, `legacy_sprint`, `legacy_jump`, `legacy_friction`, `legacy_climbing`, `legacy_collision`, `legacy_blocks`, `sneak_edge`, `legacy_slime`, `legacy_soul_sand`, `legacy_move_packets` | switch | nothing | yes |
| `bed_bounce_off` | switch | nothing | yes |
| `honey_off` | switch | nothing | yes |
| `bubble_column_off` | switch | nothing | yes |
| `entity_push_off` | switch | the shared no-push team | yes |
| `legacy_placement` | switch | `CompatPlacement` refuses air placements; the same-tick refill stays | yes |
| `throw_swing_off` | switch | a non-usable reskin of the item (1.21.2+); nothing for Animatium players | yes |
| `sprint_off` | switch | the `suppressSprint` FOOD or BLINDNESS gate | yes |
| `hud_bars_off` | switch | nothing on a modern client (a 1.8 client is told game mode -1) | yes |
| `velocity_shorts` | wire | lossy LpVec3 velocity | yes |
| `impact_particles` | switch | particle packets on impact | yes |
| `legacy_hook_physics` | switch | a dense velocity escort while the hook is in water | yes |
| `legacy_crits` | switch | nothing: a modern client draws no crit on a sprint and no Sharpness sparkles of its own | yes |
| `legacy_attack` | switch | nothing: a modern client attacks, then swings, misses a Knockback sword's slowdown, and from 1.20.5 isn't slowed by hitting a fireball | yes |
| `legacy_item_use` | switch | nothing: a modern client keeps a use while the item stays the same, and ends it at the server's flag | yes |
| `fullscreen_hold` | switch | nothing: a modern client lets go of held keys and clicks when the window changes | yes |
| `attack_indicator_off` | switch | the indicator flashes at each item switch; `removeAttackCooldown` asks for the rule | yes |
| `armor_swap_off` | switch | `PlayerConfig.armorSwap` refuses the swap and puts both slots back; that setting also asks for the rule | yes |
| `drop_swing_off` | switch | nothing | yes |
| `entity_use_swing_off` | switch | nothing | yes |
| `legacy_mining` | switch | nothing: the client digs by modern numbers, and `DigTime` counts by the same ones | yes |
| `modern_uses_off` | switch | nothing: the client shows a stripped log until the server puts it back | yes |
| `waterlogging_off` | switch | nothing; `FluidsConfig.waterlogging` asks for the rule when it is off | yes |
| `legacy_chests` | switch | nothing: a modern client pairs a chest its own way until the server corrects it; `BlocksConfig.chestPlacement` asks for the rule when it is `LEGACY` | yes |
| `legacy_rails`, `legacy_facing`, `legacy_attach`, `legacy_ground` | switch | nothing: a modern client shows its own placement until the server corrects it; `BlocksConfig`'s `railPlacement`, `facingPlacement`, `attachPlacement` and `groundPlacement` ask for them when they are `LEGACY` | yes |
| `explosion_push` | wire | `ADD_ENTITY_MOTION`, rounded | yes |
| `legacy_interpolation` | switch, with `steps` and `grid` | nothing | yes |
| `legacy_drop` | switch | nothing: a modern client takes a dropped item out of its own hand | yes |
| `zero_counts` | switch | the stack shows as a lone icon | yes |
| `server_place_sound` | switch | asked for where `serverPlaceSound` is set (the 1.8 compat config) and Polyp plays place sounds; the placer then hears the server's copy | yes |
| `sword_block_pose` | switch | the `blocks_attacks` stamp from 1.21.5, and the mod is not asked; nothing before. Cuttlefish starts at 1.21.11, so it does not offer it | yes |

The server's own checks stay on whatever the mod does: a capability replaces a presentation trick, never a check.

To stand alone it should also offer Animatium's nine. Ours outranks Animatium for any capability both offer.

The fork also changed two visuals that are player settings, not server switches: an instant crouch camera and the
equip animation on item use.

## Protocol

`ProtocolMod` speaks it under any namespace; ours is `cuttlefish`. Plugin channels; the server announces
`<namespace>:hello` and `:ack` in `minecraft:register` on first spawn, so Fabric's `canSend` lets the client send.

- `:hello`, client to server, on play join: `String` mod version, `VarInt` protocol (4), `List<String>`
  capability ids it offers, `VarInt` count then `(String id, String version)` of other mods installed beside it.
  Unknown ids are skipped, so a newer mod still talks to an older server. Last a `Boolean`, true when the player refuses
  server rules; a hello that ends before it does not refuse. Then a `Boolean`, true when a debug build's Test Rules is on
  (`ClientModState.testing`): the player sets any rule whatever the want says.
- `:want`, server to client, on the hello and on every change: `VarInt` seq, `VarInt` count, then per capability
  its `String` id and `VarInt` count of `(String key, Double value)` parameters. It is the whole set:
  anything left out the mod must stop doing. A key left out means the mod's own 1.8 number, and the mod skips ids and keys
  it does not know. The numbers come from the profile's `modValues` and any `ClientMods.values` source. Last a
  `List<String>` of the ids in it the player may not refuse, from the profile's `requiredRules`. Then the choices, from
  `modChoices`: `VarInt` count, per capability its `String` id and `VarInt` count of `(String key, List<Double> values)`,
  the first value the default. Key `on` offers the rule itself, 1 on and 0 off.
- `:ack`, client to server: the `VarInt` seq it answers and `List<String>` ids it applied, then the same `Boolean` as the hello,
  then per applied id the `(String, Double)` numbers it runs, the player's picks included (`ClientModState.running`). The
  client sends it again, same seq, when the player picks or refuses. A stale seq is ignored. Last the same Test Rules
  `Boolean` as the hello; turning it on before any want sends an ack with seq 0.
- `:profile`, server to client, protocol 2 and up: a `String` name, then `VarInt` count of `(String id, String value)` of
  the mod's own settings. The player uses them for the visit, saves them, or declines; nothing comes back.
  `ClientMods.offerProfile`.
- `:profiles`, server to client, protocol 3 and up, before the want and again when it changes: `VarInt` count, then
  each profile's `String` name, era, and `VarInt` count of `(String id, String value)` over the era's. `ClientMods.profiles`.
- `:games`, server to client, protocol 4 and up, before the want and again when it changes: `VarInt` count, then each
  game the player could be put in, as the want's context: `String` id, name, era and listed profile (`""` for none), then
  the family it is a mode of as `String` id and name (`""` for none): Bed Wars over Solo and Doubles. After the list, per
  game in order, a `VarInt` 0xRRGGBB for a `custom` game's tag, -1 for the mod's own; a list that ends before it has none. The mod keeps them
  per server so the player can bind looks to a game, or to a whole family, before playing it. `ClientMods.games`.

A choice is the player's within what the server offers: the mod keeps a pick per server and falls back to the first value
when the server stops offering it. Tennacle offers 1.8 or 1.7 for `legacy_sneak_height`'s `ease`.

A capability counts as handed over only once acked: until then the server keeps its own lever. A dropped one stops
counting at once. A trait needs no ack.

A player who refuses turns nothing on. What is required and already on stays on until a want leaves it out, so refusing in
a game waits for its end; the ack says so. `CompatState.barred(CompatConfig)` tells a server whether a profile would keep
the player out: `REFUSES`, or `LACKS` where the profile sets `requiresMod` and no mod offers what it requires. Keeping them
out is the server's to do.

A wire capability's data goes out on `<namespace>:<capability id>` (`ModSession.channel`), server to client.

- `:velocity_shorts`: `VarInt` entity id and three `Short`s in 1.8 units, sent in place of a `SET_ENTITY_MOTION` once
  the capability is acked, and after a spawn that carries motion. Cuttlefish builds the native packet from shorts / 8000
  (its record holds doubles, so nothing rounds) and hands it to the client's own handler, so mods hooking that handler
  see it, in its handler and never later: the client runs custom payloads through the same packet queue as vanilla packets
  (26.1 `ensureRunningOnSameThread`), so it lands when the vanilla packet would have. Each packet says its own format,
  so the mod reads both kinds at all times and there is no switchover.
- `:explosion_push`: three `Float`s in blocks per tick, sent in place of an `ADD_ENTITY_MOTION` (26.4) for the player's
  own body. The mod adds it to the player's motion in its handler.

The server swaps the packet where it leaves for the player's queue (`LegacyMotion.swap`, from
`PolypPlayer.sendPacket` and the outbox), so it keeps the velocity's place, and delays judge it as `entity_velocity`.
Grouped sends pass `sendPacket` too. A spawn with motion is followed by its shorts (`LegacyMotion.afterSpawn`). Only
Minestom's `showPlayer` writes straight to the connection: a player's spawn velocity stays vanilla.

The mod clears everything on disconnect, on a return to configuration and on a new Join Game: a proxy moves a player
between servers without a disconnect.

## Beside other mods

Each capability goes to one mod. `ClientMod.priority(capability)` ranks per capability (ours 10, Animatium 0), and
`ClientMods.order` sources override it per capability: the profile's `modOrder` first, then any a server adds. The
hello's list of co-installed mods lets ours refuse or warn where both patch the same client code unasked.

## A server's own mod

A server on Polyp can bring its own mod. Speaking the protocol needs no server code:

```java
polyp.clientModAdapters.add(new ProtocolMod("theirmod", 5));
```

Any other wire format is its own `ClientMod`. Its capabilities can be Polyp's (it then competes for them) or new ones
from `Capability.register`, reached by the server's mechanics through an `Effect` and `compat().lever(effect)`.
Edit `clientModAdapters` before init to drop or replace a built-in; after init, `clientMods().register` adds one.
