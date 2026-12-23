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
3. Start the server and edit `plugins/WrathSMPHerzen/config.yml`.
4. Configure `special-friends` using pairs of Minecraft usernames, then restart.

## Custom heart resource pack
The resource-pack source is in `resource-pack/`. The GitHub Actions build creates a separate ZIP artifact. Host that ZIP at a direct HTTPS URL and set `resource-pack-url` in the plugin config so the server can send it to players. Without the pack, custom heart glyphs show as missing-character boxes.

The hearts are rendered using the scoreboard team prefix/suffix. This can conflict with other plugins that also manage scoreboard teams.

## Build locally
With JDK 21 and Maven installed:
```bash
mvn clean package
```
Output: `target/WrathSMPHerzen.jar`.
