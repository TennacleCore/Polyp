# Our client mod (planned)

Polyp hands work to client mods through `platform/clientmods`: a system asks `compat().lever(effect)` or
`compat().mods().defers(capability)`, never which mod a client runs. Each mod is one `ClientMod` adapter.

Official Animatium (Legacy-Visuals-Project/Vidalia, `animatium` on the wire) covers ten switches and its 1.8
animations. Everything below is ours to build. The Term4/Animatium fork that carried most of it (bits 10 to 24 and a
listed capability set in its hello) is retired: Polyp no longer reads it.

## Capabilities it must offer

| Capability | Kind | What the server does until then |
|---|---|---|
| `swim_pose_off` | switch | 26.4+: the swimmable tag. Older: a FOOD or BLINDNESS sprint gate |
| `crawl_pose_off` | switch | `restrictMovement` reverts squeeze-to-fit moves |
| `glide_pose_off` | switch | pose forced back to standing |
| `legacy_fluids` | switch | `restrictSwimSpeed` dampens the swim sprint; vertical swim speed stays modern |
| `glide_off` | switch | `glider` stripped from the item view |
| `legacy_flight` | switch | nothing |
| `offhand_off` | switch | F-swap and offhand clicks cancelled |
| `auto_sneak_off` | switch | nothing |
| `legacy_momentum` | switch | nothing |
| `entity_push_off` | switch | the shared no-push team |
| `legacy_placement` | switch | `CompatPlacement` refuses air placements; the same-tick refill stays |
| `bed_bounce_off` | switch | nothing |
| `honey_off` | switch | nothing |
| `bubble_column_off` | switch | nothing |
| `velocity_shorts` | wire | lossy LpVec3 velocity |
| `impact_particles` | trait | real particle packets on impact |

The server's own checks stay on whatever the mod does: a capability replaces a presentation trick, never a check.

## Protocol sketch

- `polyp:hello`, client to server: protocol version, the capability ids it offers, and the mods installed beside it
  (`animatium@4.5`).
- `polyp:want`, server to client: a sequence number, then capability ids with parameters (the swim factor, a hitbox
  margin), where Animatium only has on and off.
- `polyp:ack`, client to server: the sequence number and what it applied.

String ids, so nothing is renumbered. A wire capability switches over on the ack.

## Beside Animatium

Each capability goes to one mod. `ClientMod.priority(capability)` ranks per capability, and a profile's `modOrder`
overrides it per capability. The hello's list of co-installed mods lets ours refuse or warn where both patch the same
client code unasked.
