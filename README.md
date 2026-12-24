# WrathSMPHerzen

Paper plugin for Minecraft **1.21.11**, built with **Java 21** and Maven.

## Die sieben Sünden

Jede Sünde bekommt ein eigenes Herz und ein passendes Minecraft-Bundle. Die Bundles sind **nur das Zeichen/Item für den Aufstieg**: Das Bundle allein verwandelt niemanden. Erst wenn ein Spieler das passende Bundle besitzt **und** das dazugehörige Sündenherz hat, kann er zum Symbol dieser Sünde werden. Erst dann sind die Fähigkeiten dieses Herzens nutzbar.

![Übersicht: Name → originales Minecraft-Bundle → Sündenherz](docs/sieben-suenden-vorschau.svg)

| Sünde | Item | Herzfarbe |
|---|---|---|
| Wrath (Zorn) | Lila Bundle | Echtes Lila mit Flammen-Shading |
| Gluttony (Völlerei) | Oranges Bundle | Orange |
| Greed (Gier) | Gelbes Bundle | Gold |
| Envy (Neid) | Grünes Bundle | Giftgrün |
| Pride (Hochmut) | Weißes Bundle | Weiß/Silber |
| Lust (Wollust) | Pinkes Bundle | Knallpink |
| Sloth (Trägheit) | Graues Bundle | Dunkelgrau |

Die Bundle-Abbildungen in der Übersicht verwenden die originalen Minecraft-1.21.11-Itemtexturen. Für die Herzen wird die vorhandene Herzform aus dem Resource Pack als Grundlage verwendet und nur farblich angepasst. Die endgültigen sieben Herzdateien und ihre Fähigkeiten müssen noch in das Plugin und Resource Pack eingebaut werden.

## Grundfunktionen des Herz-Plugins

- Spieler-Herzen werden neben dem Namen angezeigt.
- Bei null normalen Herzen wird ein Spieler gebannt.
- Herzstände werden gespeichert.
- Das frühere separate Purple-Heart-System wird durch die sieben Sündenherzen ersetzt.

## Admin-Befehle

| Befehl | Beschreibung |
|---|---|
| `/heart set <player> <amount>` | Setzt die Anzahl roter Herzen |
| `/heart give <player> <amount>` | Gibt rote Herzen |
| `/heart remove <player> <amount>` | Entfernt rote Herzen |
| `/unban <player>` | Entbannt einen Spieler und setzt seine Herzen zurück |
| `/unban all` | Entbannt alle und setzt bekannte Spieler zurück |

Alle Befehle benötigen `wrathsmp.herzen.admin` (OP standardmäßig).

## Installation

1. Lade das Plugin-Artefakt `WrathSMPHerzen.jar` aus einem erfolgreichen GitHub-Actions-Build herunter.
2. Lege die JAR-Datei in den `plugins`-Ordner deines Paper-Servers.
3. Starte den Server.

## Resource Pack

Der Resource-Pack-Quellcode liegt unter `resource-pack/`; das ZIP heißt `WrathSMPHerzen-ResourcePack.zip`.

## Lokal bauen

Mit JDK 21 und Maven:

```bash
mvn clean package
```

Die Ausgabe liegt unter `target/WrathSMPHerzen.jar`.
