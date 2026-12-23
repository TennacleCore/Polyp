# One client handshake

Status: stage 1 built, 2026-12-22 (user: "go for it now"). The rest is a proposal.

## Why now

What Polyp knows about a client arrives in pieces, at different times, through different doors:

| Fact | Arrives | Read by |
|---|---|---|
| Protocol version | Via's details message, a mark from the app, or a guess (the server's own) until then | fixes, compat levers, item stamps, Canvas (`viewerProtocol`) |
| Mods and what each took | each mod's hello, then an ack per want | `ClientFact`, compat levers, item stamps |
| Brand | `minecraft:brand` | nothing yet |
| Later: Apollo (Lunar), other mods' channels | their own handshakes, often per protocol | |

Each consumer catches changes on its own. `ClientInfoTracker.rescopeCompat` re-sends items when the protocol lands.
`ClientMods.onMessage` re-sends them after a hello, and since today after an ack. `PlayerConfigApplier` does the same
for a profile swap. Canvas has no hook at all, so a menu drawn under the guessed protocol stays drawn that way.
Today's lobby bug was one of these hooks missing (the ack). The next fact we add will miss one too.

`ClientFact` already merges version and mods into one question ("does this client do X?"). What is missing is the
other half: **one place that says the answer changed.**

## Design

### One record per player

`Client` holds everything known, each part with where it came from:

- protocol: `guessed` | `via` | `marked`
- brand
- mod sessions: offered, given, acked (as now in `ClientModState`)
- preferences a client declares (for example "legacy text palette"; see below)

Sources write through one method, `Client.update(change)`. It bumps a revision and fires `ClientChanged(player,
before, after)` on the player's node, on the player's thread.

### Sources behind an interface

`ClientSource`: Via details, the app's mark, the brand, each `ClientMod` (Cuttlefish, Animatium), later Apollo. A source
parses its own channel and reports facts. It never re-sends anything itself. Today's sources become implementations;
`ClientMods` keeps its arbitration and becomes the mod source's owner.

### Views that re-derive themselves

Anything drawn from client facts registers a view: a key function and a refresh.

```
views.register("mods", p -> p.compat().mods().sessions(), this::apply);                     // ClientMods
views.register("items", p -> p.compat().itemViewKey(), PlayerConfigApplier::resendItemView); // PlayerConfigApplier
views.register("canvas", ...);                                                               // stage 2
```

Built as `ClientInfoTracker.views()` (`tracking/ClientViews`). Every source's message, `setConnectionDetails`,
`setProtocol` and the config applier's compat pass run inside `views().update(player, change)`; `Client` is the record
and `api.event.client.ClientChangedEvent` fires when it moved. Sources are `ClientSource` (Via's details is one;
`onPluginMessage` wraps a bare handler as one).

On `ClientChanged`, each view compares its key and refreshes only on a change. That is the rule today's three hooks
each half-follow, made one thing. A lib registers through a callback it is handed, as `viewerProtocol` already is, so
no lib depends on Polyp.

### Settle before the join

The surest fix for a race is not having one. Most of these facts can arrive during **configuration**, before the first
inventory exists:

- Cuttlefish: Fabric can exchange payloads in configuration, and the server knows the spawn instance by then
  (`AsyncPlayerConfigurationEvent`), so the hello, the want and the ack can all finish before play. Cuttlefish already
  listens for configuration.
- Brand arrives in configuration.
- Via's details: not in our hands; they stay a play-phase change, which the views above handle.

So: Polyp lists our channels in configuration, waits a short bounded time for known hellos (a few hundred ms, never
blocking a vanilla client, which says nothing), then lets the player in. A late fact still flows through the same
views.

### Preferences a client declares

The handshake can carry what the player chose, not only what the client can do. The first use: a Cuttlefish player
who picks the **1.8 text palette** could be sent the legacy palette Canvas already builds for 1.8 clients. Snapping RGB
on the client alone turns a server's gradient into stepped bands. Cuttlefish would still snap colors on servers that
don't listen.

## What it replaces

- `ClientInfoTracker.rescopeCompat`'s re-send, `ClientMods.onMessage`'s re-send, the item part of
  `PlayerConfigApplier`: all become the `items` view.
- `Canvas.viewerProtocol` stays, plus a redraw callback.

## Stages

1. `Client` record and `ClientChanged`, with today's sources moved behind `ClientSource`. Views for items and mods.
   Tests: each source's change re-sends exactly once; no change, no re-send.
2. Canvas redraw view.
3. Cuttlefish handshake in configuration, with the bounded wait.
4. Declared preferences, starting with the palette.
5. More sources (Apollo) only when one is wanted.

## Open questions

1. The bounded wait in configuration: how long? It delays every modded join by at most that much; vanilla joins never
   wait.
2. Apollo: Lunar's protocol is versioned and I haven't read it. Add a source only when a feature needs it.
