# Collection Challenge

A Fabric mod for Minecraft 26.4 (Java 25) that turns item collection into a
multiplayer race: solo or in teams, everyone starts from zero, far apart,
and the first side to collect the target number of different items wins.

## How a match works

- The host configures the match in game: goal (1–10,000 different items),
  solo or 2–8 teams, minimum distance between groups, PvP on/off, same
  spawn for everyone, keep inventory, night vision, starting elytra,
  difficulty, and which rare variants count (potion variants, enchanted
  books per enchantment, music discs, goat horns, banner patterns,
  smithing templates).
- Players wait in a lobby, pick their team color in chat, and confirm they
  are ready with clickable buttons. The host can also start anyway if
  someone is AFK.
- Each group spawns on a ring around 0,0 — 25,000 blocks out in the first
  match in a world, 5,000 further every following match, in a secret
  random direction. New spawns are always at least 5,000 blocks from every
  spawn of previous matches, so nobody loots old bases. With very many
  solo players the ring grows so neighbours still respect the configured
  minimum distance.
- Vanilla strongholds are disabled. Instead, the mod generates a real
  stronghold (library, chests, portal room guaranteed) about 1,500 blocks
  from each group's spawn and announces the coordinates only to that
  group. Eyes of ender thrown during the match point to your own group's
  stronghold.
- Inventories, ender chests and XP are wiped at the start. Respawn points
  are set to the group spawn.
- Progress is tracked per player/team, with a sidebar scoreboard, a boss
  bar showing the leader, and a progress screen (`/collection progress`)
  listing what is still missing by category.
- Names show as `[wins] Name` in chat and in the tab list, coloured by
  team during team matches. Wins are stored per account (UUID) in the
  world, and matches are numbered.
- When a match ends (or is stopped), the Nether and the End are marked
  for reset: reopening the world regenerates them from scratch — dragon
  alive, End cities untouched, loot restored — with a one-generation
  backup kept next to the dimension folders. Close and reopen the world
  between matches.

Works in singleplayer, LAN, and on dedicated servers (an operator starts
the match with `/collection start`).

## Commands

Both Portuguese and English work: `/colecao ...` and `/collection ...`.

| Command | What it does |
| --- | --- |
| `start [goal] [solo\|teams]` | Open the setup screen (host/operator) |
| `ready` / `not-ready` | Answer the ready check |
| `force-start` | Start without waiting for everyone (host/operator) |
| `stop` | Stop the match (moderator) |
| `reset-dimensions` | Mark Nether/End for reset on next world open (moderator) |
| `status` | Your progress |
| `progress` | Open the progress screen |
| `teams` / `choose <color>` | Pick a team in the lobby |

## Requirements

- Minecraft 26.4, Fabric Loader 0.20.1+, Fabric API
- The mod is required on **both client and server** — every player needs it

## Building

Requires JDK 25.

```
./gradlew build
```

The jar lands in `build/libs/`.

## Languages

English (`en_us`) and Brazilian Portuguese (`pt_br`) are included.
Translations follow the language selected in Minecraft. To contribute a
new language, copy `en_us.json` in
`src/main/resources/assets/survivalcollection/lang/`, translate the values
and keep the keys and placeholders such as `%1$s`.

## License

MIT — see [LICENSE](LICENSE).
