# Level Stats (Fabric, Minecraft 1.21.11)

Tausche XP-Level gegen dauerhafte Stats.

## Skill-Menü
Taste **F10** öffnet den Skill-Baum (Taste im Steuerungsmenü änderbar). Klick auf das Symbol = +1 Level, "+10" = bis zu 10 Level.
Die Mod muss dafür auch auf dem Client installiert sein (auf Servern: auf beiden Seiten).

## Befehle
- `/stats` – zeigt deine Level und die Kosten
- `/levelup health [anzahl]` – +0,5 Herz pro Level
- `/levelup damage [anzahl]` – +0,25 Angriffsschaden pro Level
- `/levelup speed [anzahl]` – +0,5 % Lauftempo pro Level
- `/levelup hunger [anzahl]` – -0,75 % Hungerverbrauch pro Level (Level 100 = -75 %)
- `/levelup dodge [anzahl]` – +0,5 % Ausweichchance pro Level (Level 100 = 50 %): bei einem Ausweichen gibt es keinen Schaden,
  auch nicht durch Creeper-Explosionen. Fallschaden, Feuer, Hunger usw. lassen sich nicht ausweichen.

Maximal Level 100 pro Stat. Kosten steigen exponentiell: round(1,04 ^ aktuelles Level) XP-Level
(Level 0 = 1, Level 25 = 3, Level 50 = 7, Level 75 = 19, Level 99 = 49).
Stats bleiben nach Tod und Neustart erhalten.

## Bauen (Java 21)
1. Am einfachsten: auf https://fabricmc.net/develop ein Template für 1.21.11 mit Yarn-Mappings erzeugen
   (liefert den passenden Gradle-Wrapper) und `src/` aus diesem Projekt darüberkopieren.
   Alternativ in diesem Ordner `gradle wrapper` ausführen.
2. `./gradlew build` (Windows: `gradlew build`)
3. `build/libs/levelstats-1.4.0.jar` in den `mods`-Ordner legen
   (Fabric Loader + Fabric API für 1.21.11 nötig).

Anpassen: Boni und `COST_GROWTH` in `StatType.java`, `MAX_LEVEL` in `LevelStatsMod.java`.
