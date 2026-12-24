# Cuttlefish: games, bound looks, and other mods

Status: stages 1 and 2 built, 2026-12-23 (user: "continue with stage 1 and 2"). The rest is a proposal. A reply to the "context-aware profiles" brief: what we have, what
is missing, where the brief's design is more than we need, and a plan in stages.

## What we already have

Most of the brief exists under other names.

| The brief asks for | What we have |
|---|---|
| Mechanics apart from presentation | **Rules** (the server's: eye height, poses, swimming, miss penalty, pick margin, cooldown, fluids, item-use) and **looks** (the player's: animations, item position, swings, blocking pose, camera, textures). No setting is both. |
| Hybrid combat, per-mechanic choice | One port, many switches: every rule is its own switch. A Polyp profile is any mix: 1.8 knockback with modern item-use is two settings. Presets are starting points. |
| The server changes context during a connection | Polyp re-sends the whole want on every profile, kit or instance change. A duel, then the lobby, then an axe duel is three wants today. |
| Server requirements vs recommendations | Rules are on or off; a game marks which are **required**; a player may pick among **offered** values (`Picks`, kept per server). |
| A server never overwrites the player's profile | A server's look is **lent** (`Setting.borrow`): the player's own come back on leave, and nothing is written unless they press Keep. |
| Visual server settings the player may refuse | Each visual rule has a look with a **Server** choice (built today): Server follows the server, Modern or 1.8 is the player's whatever the server says. |
| Instruction source vs implementation owner | On the server side, Polyp's `ClientMods` hands each capability to exactly one mod (Cuttlefish or Animatium), by order and priority. |
| Many versions, one architecture | Stonecutter: one codebase, four jars; `protocol/`, `rule/` and `profile/` hold no game classes. |

## What is missing

1. **A name for the game.** The want carries rules, not what they are for. Nothing tells the mod "this is a 1.8 Bridge
   duel", so nothing can pick looks for it.
2. **Bound looks.** The player has one set of looks. They cannot say "my 1.8 look in 1.8 games, my modern look in
   modern games, this one on that server".
3. **Why a value is what it is.** The parts are there (base, change, server, required, pick), but nothing shows them
   together.
4. **Other mods on the client.** Polyp arbitrates rules between mods, but on the client nothing stops Cuttlefish and
   another mod from both drawing the same look.
5. **Servers that don't speak our protocol.** Only ours can name a game.
6. **Bug reports.**

## Where I'd push back on the brief

- **No general layered resolver.** The brief's six layers assume settings that both sides write. We have none: the
  server only writes rules, the player only writes looks, and the five visual rules already resolve through the Server
  choice. Layers only stack inside each side. Rules: the server's want, then the player's picks, then refusal, then
  required, all built. Looks: bound profile, then unsaved changes, then a server's loan. A generic engine over both would
  add a model to learn and fix nothing.
- **A game doesn't send "recommended settings".** That is what a lent profile is, and it already has an interface. A game
  sends its name and an era hint; the player's bindings turn the hint into their own look.
- **Lunar's Apollo: not now.** Apollo talks to Lunar Client, which is closed; reading its packets in Cuttlefish gains us
  nothing on servers we run, and I haven't checked its license or its modules. If an Apollo server's combat settings
  matter later, Polyp can speak both protocols from the server side, which is where our arbitration already lives.
- **No per-network detection in the core**, as the brief says. One small entrypoint for other mods, plus optional
  integrations that live in their own classes.

## Design

### 1. A game says what it is

The want gains an optional block, sent with every want:

```
context: id "tennacle:bridge_duel", name "Bridge Duel", era "1.8" | "1.7" | "modern" | "custom", profile "" | "<listed>"
```

- `era` is a hint for looks only. It never turns a rule on: the rules in the same want do that. `custom` means "no
  look hint".
- `profile` names one of the server's listed profiles that fits the game: a combat test, a mixed mode, anything the
  three eras don't cover (user, 2026-12-23). Used only if the player follows that server's picks.
- Polyp never decides what a game is: the app labels its profiles with `CompatConfig.modContext` (`ModContext`: id,
  name, era, profile), and Polyp sends the label with each want. Tennacle labels each mode in `Matches.mechanics`, era from the
  preset (`Preset.era()`), and its global profile `lobby` with era `custom`.
- Protocol 3. The context follows the choices only for a mod that said 3 or more; an older reader stops before it.
- The mod shows it: `/cf` prints the game, the F3 rules entry heads with it.
- Listing (user, 2026-12-23: "list on first join"): `ClientMods.profiles(...)` gives `ModProfile`s (name, era,
  settings over the era's) on `<ns>:profiles`, sent before the want and again only when they change. Cuttlefish names
  them in one chat line on the first visit to a server, with a link to `/cf games`; never a screen of its own (user,
  2026-12-23: "obstructive"). Tennacle lists none: a profile that only repeats an era is noise (user, 2026-12-23), so
  a server lists only looks of its own.

### 2. Bindings: which of the player's profiles a game uses

The player's own profiles stay the only profiles. A binding only points at one, so editing "My 1.8" changes every game
bound to it. Kept in `config/cuttlefish-bindings.properties`:

```
era.1.8=saved:My 1.8
mc.tennacle.net/era.1.8=server:Net 1.8
mc.tennacle.net/theirs=true
mc.tennacle.net/game.axe_duel=saved:Axe
```

Which one wins, most specific first:

1. A pin: the player picked a profile by hand this visit (Use, Back to mine, Keep, a server's offer).
2. The game: `<server>/game.<id>`.
3. The server's pick, the context's `profile`, when the player follows this server (`<server>/theirs`).
4. The era on this server: `<server>/era.<hint>`.
5. The era everywhere: `era.<hint>`.
6. Nothing bound, or a binding to a profile that is gone: the player's own looks.

- A bound profile is used the way a server's loan is: as a session base. The file keeps the player's own looks and base.
  On leave, or when no binding applies, theirs come back. This reuses `Setting.borrow` / `giveBack`, generalized from "a
  server lent this" to "a binding chose this", with the source kept for display.
- **No unsaved changes.** Profiles save themselves (user, 2026-12-22), so a switch never loses anything. An edit while a
  bound preset is in use copies it to the player's own, and the binding follows the copy.
- Nothing is bound at first, so nothing switches until the player says so. Profiles' "Games..." (or `/cf games`) shows
  a "Server Choices" switch when the server lists profiles, one row per era ("1.8 Based: Use 1.8 pvp"), the game in
  progress, and "All Games..." for every game the server lists ("Sumo: Use 1.8 Based"); a row opens a list of profiles. An era row lists only the server's profiles of
  that era. Picking a server's own profile keeps it for that server; anything else is the era's pick everywhere.
- The server lists its games on join (`:games`, protocol 4) and the mod keeps the last list per server, so a game can be
  bound before it is played. Opened from the title screen, the screen lists every remembered server's games under the
  server's name.

### 3. Why a value is what it is

`Why.look(Setting)` and `Why.rule(Rule)`, null where the player's own profile or pick decides:

- Looks: "From Custom 1.8 while playing Bridge", "From 1.8 while on this server", "From the profile this server sent".
- Rules: "Set by this server", "Required in Bridge", "Required in Bridge, so it stays on until the game ends",
  "Off because Allow Server Rules is off" (or Allow Server Looks, for a visual rule).

Customize and the rules page show it in gray under the row's hint; `/cf why <id>` prints the value with it, or where
nothing else decides, "From <profile>", "Changed from <profile>", "Your choice" or "Not used on this server". An id that is
both a look and a rule explains the rule while the look is left on "Server".

### 4. One owner per feature on the client

- A small table of what other known mods also do, by look or rule: Animatium's features first, since we read its code
  for behavior.
- An advanced setting per overlapping feature: **Auto** (Cuttlefish unless a known mod that does it is loaded),
  **Cuttlefish**, **Other mod**.
- **Rules:** Other mod takes that capability out of Cuttlefish's hello, so Polyp's arbiter gives it to the other mod if
  it offers it, and otherwise falls back on the server. A required rule cannot be dodged this way: the server sees no
  mod taking it, and the game's requirement still applies.
- **Looks:** Other mod turns our hook off. We cannot turn the other mod's off, so a look both draw gets a warning in the
  row, not a claim that it's handled.
- Lunar: on Lunar, Fabric mods run only on the versions Lunar supports, and we can't see its features. No detection.
  Players choose Other mod by hand.

### 5. Other sources of a game's name

- An entrypoint, `cuttlefish:context`: a mod gives us a `ContextProvider` that reports context changes. Ours (the want)
  is one provider; a provider's context outranks the server address but not our protocol.
- Optional integrations, each in its own class and loaded only when its mod is present. The first worth trying is
  Hypixel's own Mod API, which I believe reports the server type and mode; that needs checking before anything is built.
  No scoreboard parsing.

### 6. Bug reports

`/cf report`: three boxes (what happened, what you expected, how to make it happen again), then a page that shows
everything attached before sending: versions, the game, the bound profile, every look and rule with its source, loaded
mods we know, owners, warnings. Copy to clipboard everywhere; on our servers a `cuttlefish:report` channel that Tennacle
stores. Polyp adds nothing to it.

## Stages

Each ships alone, with tests on all four versions.

1. **Context in the want.** Protocol bump, Polyp field, Tennacle per game, `/cf` and F3 show it. Small.
2. **Bindings.** Session base from a binding, the order above, two era slots on a plain Profiles
   section until Home is built. The biggest stage.
3. **Explain.** Sources on hover and `/cf why`.
4. **Owners.** The known-mod table, the advanced setting, hello offers that follow it, warnings.
5. **Context providers.** The entrypoint, then the Hypixel integration if its API checks out.
6. **Reports.** The screen and clipboard first, the channel and Tennacle's store after.

UI phases 3 to 6 from [cuttlefish-ui.md](cuttlefish-ui.md) fit around these. Home's era slots belong to stage 2.

## Open questions

1. Settled: profiles save themselves, so a switch has nothing to pause for.
2. First run: nothing bound (proposed), or bind 1.8 games to the built-in 1.8 look until the player picks?
3. Hypixel Mod API integration: wanted?
4. Apollo: leave out for now (proposed)?
