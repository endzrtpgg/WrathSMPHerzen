# WrathSMPHerzen

Paper plugin for Minecraft **1.21.11**, built with **Java 21** and Maven.

## Features
- Two red hearts by each player's name (custom font glyphs).
- Zero red hearts permanently bans the player.
- Secret purple heart: unlocked by killing a configured special friend or reaching more than 1,000 player kills.
- If another player kills a purple-heart owner, the purple heart is transferred to the killer if they do not already own one. A successful transfer costs the killer one red heart.
- Heart counts, kill counts and purple-heart ownership are saved in `plugins/WrathSMPHerzen/players.yml`.

## Commands
| Command | Description |
|---|---|
| `/heart set <player> <amount>` | Set red hearts |
| `/heart give <player> <amount>` | Give red hearts |
| `/heart remove <player> <amount>` | Remove red hearts |
| `/purpleheart give <player>` | Give the purple heart with a sound |
| `/unban <player>` | Unban and reset that player's hearts |
| `/unban all` | Unban everyone and reset known players' hearts |

All commands require `wrathsmp.herzen.admin` (OP by default).

## Install
1. Download the `WrathSMPHerzen` artifact from the latest successful GitHub Actions run.
2. Put `WrathSMPHerzen.jar` in the Paper server's `plugins` folder.
3. Start the server. The plugin sends the bundled heart resource pack automatically.
4. Edit `plugins/WrathSMPHerzen/config.yml` and replace the example names under `special-friends` with the actual Minecraft usernames, then restart.

## Custom heart resource pack
The pack source is in `resource-pack/`; the ready-to-use ZIP is `WrathSMPHerzen-ResourcePack.zip`. Its public raw GitHub URL is already configured in the default config. If you fork or move the repository, update `resource-pack-url` to the new direct HTTPS ZIP URL.

The hearts are rendered using the scoreboard team prefix/suffix. This can conflict with other plugins that also manage scoreboard teams.

## Build locally
With JDK 21 and Maven installed:
```bash
mvn clean package
```
Output: `target/WrathSMPHerzen.jar`.
