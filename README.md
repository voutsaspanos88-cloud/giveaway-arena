# Giveaway Arena - stages 1-2 (Fabric, Minecraft 26.2)

Minigame-style giveaways. Players join a list, an admin starts a round, everyone competes in an
arena built on the spot, and the winner is announced with the prize.

## What's in it so far
- `/giveaway join | leave | list | scenarios`  (everyone)
- `/giveaway prize <text> | open | close | add <name> | remove <name> | clear | start [scenario] | stop`  (admins)
- `/giveaway twitch connect [channel] | disconnect | status`  (admins)
- **Twitch entries:** viewers type `!join <their Minecraft name>` in chat (and `!leave`). One entry per viewer;
  joining again with a new name replaces the old one. Entries only count while they are `open`.
  Entrants must be online on the server with that exact name when the round starts.
- Round flow: 5 s countdown -> round -> winner announcement -> 10 s later the arena is removed
- Actionbar HUD: remaining players + timer
- First scenario: **Glass Bridge** (7 pairs of panes, one safe and one fake per pair)

## Build
Requirements: JDK 25 and Gradle 9.5+ (or the wrapper from the Fabric template).

1. Create the Gradle wrapper once:  `gradle wrapper --gradle-version 9.5.1`
   (or generate a template at https://fabricmc.net/develop/template and copy its `gradlew`,
   `gradlew.bat` and `gradle/` folder here)
2. Check the versions in `gradle.properties` against https://fabricmc.net/develop
3. Build:  `./gradlew build`
4. Your mod is `build/libs/giveaway-arena-0.1.0.jar` (not the `-sources` one).
   Put it in the `mods` folder together with Fabric API for 26.2.

## No installs: let GitHub build the .jar
1. Make a free account at github.com and create a new repository (any name).
2. Upload everything from this folder (including the hidden `.github` folder) to it.
3. Open the repository's **Actions** tab, click the latest "Build mod" run, wait for the green check.
4. Scroll to **Artifacts** and download `giveaway-arena-jar`. Unzip it: your .jar is inside.
If the run fails, open it and copy the red error text.

## Twitch setup
```
/giveaway twitch connect yourchannel     (saved to config/giveaway_arena.json)
/giveaway prize 1 Diamond Block
/giveaway open
```
then viewers type `!join Steve` in chat. When ready: `/giveaway start glass_bridge`.
Starting a round closes entries automatically.

The mod only reads chat. By default it connects anonymously. If Twitch rejects that, put a `bot_nick`
and `oauth_token` (chat:read scope) in `config/giveaway_arena.json`. Set `auto_connect` to true to connect on
server start, and `announce_joins` to true to show joins in Minecraft chat.

## Try it
Stand somewhere with open sky above you, then:
```
/giveaway prize 1 Diamond Block
/giveaway join
/giveaway start glass_bridge
```
The arena is built 8 blocks above where you stand, along +Z (south).

## Untested - likely fix points
This code was written without being able to compile it. If the build fails, the most likely spots:
- `GiveawayCommands.admin()`: the permission API changed in recent versions (`Commands.hasPermission(...)`).
- `ServerPlayer.teleportTo(x, y, z)` and `setGameMode(...)`: signatures may differ in 26.x.
- `Entity.onGround()` and `level.destroyBlock(...)`.
- `PlayerList.getPlayerByName(...)` and `MinecraftServer.execute(...)`.
Send me the compiler output and I'll fix them.
