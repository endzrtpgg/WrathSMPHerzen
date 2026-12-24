# WrathSMPHerzen

Paper plugin for Minecraft **1.21.11**, Java 21.

## Das Sieben-Sünden-System

Ein Spieler kann ein Sündenherz erhalten und das dazugehörige Bundle tragen. **Das Bundle allein verwandelt niemanden.** Erst wenn ein Spieler das passende Herz besitzt und das markierte Bundle mit Rechtsklick benutzt, wird er zum Symbol dieser Sünde. Erst als Symbol sind die Fähigkeiten freigeschaltet.

| Sünde | Originales Minecraft-Item | Herzfarbe |
|---|---|---|
| Wrath (Zorn) | Lila Bundle | Lila |
| Gluttony (Völlerei) | Oranges Bundle | Orange |
| Greed (Gier) | Gelbes Bundle | Gold |
| Envy (Neid) | Grünes/Limettengrünes Bundle | Giftgrün |
| Pride (Hochmut) | Weißes Bundle | Weiß/Silber |
| Lust (Wollust) | Pinkes Bundle | Knallpink |
| Sloth (Trägheit) | Schwarzes Bundle | Schwarz |

Die Items sind die originalen gefärbten Minecraft-Bundle-Varianten. Die sieben Herz-PNGs sind als 7×7-Bitmaps im Resource Pack eingebunden; die Namensanzeige zeigt das passende Sündenherz links und rechts neben dem Spielernamen. Das leere Herz bleibt grau. Das Envy-Herz wurde passend zur Vorlage in Giftgrün eingefärbt.

## Fähigkeiten

Tastensteuerung für jedes Symbol:
- **Rechtsklick:** Fähigkeit 1
- **Linksklick:** Fähigkeit 2
- **Shift + Rechtsklick:** Fähigkeit 3

Jede aktive Fähigkeit hat standardmäßig **30 Sekunden Cooldown** (in `config.yml` änderbar).

### Wrath – Zorn
1. **Raumtausch:** Tauscht mit einem anvisierten Spieler oder teleportiert dich zur Position eines anvisierten Projektils; wenn du niemanden anvisierst, wird der nächste Spieler gesucht.
2. **Unsichtbarkeit:** Du wirst für 5 Sekunden für alle anderen Spieler unsichtbar; Spieler im Umkreis von 10 Blöcken erhalten 5 Sekunden Blindheit. Keine Unsichtbarkeit-Partikel.
3. **Zorn-Modus:** Kurzzeitig erhöhter Angriffsschaden.

### Gluttony – Völlerei
1. **Verschlingen:** Regeneration.
2. **Unersättlich:** Heilt etwas und gibt kurz Widerstand.
3. **Fressrausch:** Kurzzeitig Stärke und Hast.

### Greed – Gier
1. **Gieriger Blick:** Markiert den anvisierten Gegner und schwächt ihn.
2. **Goldene Rüstung:** Kurzzeitig Widerstand und Stärke.
3. **Gieriger Sprint:** Kurzzeitig Absorption und Geschwindigkeit.
   
   **Fluch der Gier:** Wird ein Spieler mit dem Greed-Herz getötet, verliert der Täter automatisch ein eigenes normales Herz – unabhängig davon, welche Sünde oder welchen Symbolstatus der Täter besitzt.

### Envy – Neid
1. **Nachahmung:** Kopiert einen positiven Statuseffekt des anvisierten Spielers.
2. **Spiegelbild:** Kurzzeitig Unsichtbarkeit und Geschwindigkeit als Ausweichmanöver.
3. **Eifersucht:** Markiert und verlangsamt den anvisierten Gegner.

### Pride – Hochmut
1. **Königliche Aura:** Kurzzeitig Widerstand.
2. **Überlegenheit:** Verlangsamt Gegner in deiner Nähe.
3. **Königsschlag:** Kurzzeitig stark erhöhter Angriffsschaden.

### Lust – Wollust
1. **Anziehung:** Zieht den anvisierten Gegner zu dir.
2. **Betörung:** Verlangsamt Gegner in deiner Nähe.
3. **Verführung:** Kurzzeitig Geschwindigkeit und Stärke.

### Sloth – Trägheit
1. **Zeitlupe:** Verlangsamt Gegner in deiner Nähe.
2. **Tiefenruhe:** Regeneration und Widerstand.
3. **Stillstand:** Verlangsamt einen anvisierten Gegner besonders stark.

## Admin-Befehle

Alle Befehle benötigen die Permission `wrathsmp.herzen.admin` (OP standardmäßig).

| Befehl | Funktion |
|---|---|
| `/heart set <spieler> <anzahl>` | Setzt normale Herzen (maximal 2) |
| `/heart give <spieler> <anzahl>` | Gibt normale Herzen (maximal 2) |
| `/heart remove <spieler> <anzahl>` | Entfernt normale Herzen |
| `/sinheart give <spieler> <sünde>` | Gibt ein Sündenherz |
| `/sinheart set <spieler> <sünde>` | Setzt das Sündenherz |
| `/sinheart remove <spieler> <sünde>` | Entfernt Sündenherz und Symbolstatus |
| `/sinbundle give <spieler> <sünde>` | Gibt das passende Bundle (Spieler muss online sein) |
| `/symbol reset <spieler>` | Entfernt nur den Symbolstatus |
| `/unban <spieler>` | Entbannt und setzt Herzen/Sündenstatus zurück |
| `/unban all` | Entbannt alle und setzt bekannte Spieler zurück |

Neue Spieler starten mit zwei normalen Herzen. Bei jedem Tod verliert man ein normales Herz. Bei null Herzen wird der Spieler permanent gebannt. Herzstände und Sündenstatus werden in `plugins/WrathSMPHerzen/players.yml` gespeichert.

## Installation und Build

1. Lade `WrathSMPHerzen.jar` aus einem erfolgreichen GitHub-Actions-Build herunter.
2. Lege die JAR-Datei in den `plugins`-Ordner deines Paper-Servers.
3. Starte den Server.

Lokal bauen (JDK 21 + Maven):

```bash
mvn clean package
```

Die JAR liegt unter `target/WrathSMPHerzen.jar`.


Hinweis: Die Herz-PNG-Dateien wurden neu kodiert und auf gültige PNG-Daten geprüft. Das Resource Pack ist für Minecraft Java 1.21.11 (Format 75) vorgesehen.
