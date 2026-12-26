# Level Stats (Fabric, Minecraft 1.21.11)

Tausche XP-Level gegen dauerhafte Skills. Sprache: folgt der Spielsprache (Deutsch / Englisch, sonst Englisch).

## Fertige Mod bekommen
Dieses Zip ist der Quellcode. Die fertige `.jar` baut GitHub automatisch:
Dateien ins Repository hochladen (Add file -> Upload files, vorhandene Dateien werden ersetzt),
dann unter **Actions** den neuesten Lauf abwarten und bei **Artifacts** `levelstats-mod` herunterladen.
Darin liegt `levelstats-1.8.0.jar`. Alte Version aus dem Ordner *Custom Mods* loeschen, neue hineinlegen.
Zusaetzlich wird die **Fabric API fuer 1.21.11** im Profil benoetigt.

## Bedienung
- **F10** oeffnet den Skilltree. Er sieht aus wie das Advancement-Menue von Minecraft (gleiches Fenster, gleicher Hintergrund,
  gleiche Rahmen, Linien und Beschreibungsbox). Links die Wurzel "Skilltree", rechts die Aeste, nur Symbole.
  Mit der Maus ueber ein Symbol fahren zeigt Name, Beschreibung, Level, Effekt und Kosten. Mit dem Mausrad scrollst du nach oben und unten.
  Erstes Symbol eines Astes anklicken = +1 Level, die weiteren Symbole anklicken = so weit skillen, bis zu diesem Level.
- **G** loest den Boost aus (beide Tasten sind in den Steuerungseinstellungen aenderbar).
- Unten rechts: **Zuruecksetzen** (zweimal klicken zum Bestaetigen).

## Befehle
- `/stats` zeigt Level, Kosten und freie Skillpunkte
- `/stats reset` setzt alles zurueck
- `/levelup resistance|health|damage|speed|dodge|fall|water|saturation|fire|boost [anzahl]`

## Skills (von oben nach unten im Menue)
- Resistenz: -0,5 % erlittener Schaden pro Level bei jeder Schadensart (Level 100 = halber Schaden)
- Leben: +0,5 Herz pro Level
- Schaden: +0,25 pro Level
- Tempo: +0,5 % pro Level
- Ausweichen: +0,5 % Chance pro Level (max 50 %), gilt fuer Angriffe und Explosionen
- Fallschaden: -1 % pro Level (Level 100 = kein Fallschaden)
- Wasseratmung: +1 Sekunde Atemluft pro Level (Level 100 = +100 s)
- Saettigung: +1 % mehr Hungerpunkte und Saettigung aus Essen pro Level (Level 100 = doppelt)
- Feuerresistenz: einmalig fuer 300 Level, danach immun gegen Feuer und Lava
- Boost (max. Level 20): Super-Sprung. Level 1 = 3 Bloecke, Level 20 = 15 Bloecke. Nur am Boden, 30 Sekunden Abklingzeit.
  Alle 100-Level-Skills gehen bis Level 100.

## Kosten
Normale Skills: round(1,029 ^ aktuelles Level) XP-Level (Level 0 = 1, Level 50 = 4, Level 99 = 17), 565 fuer einen kompletten Skill.
Boost: round(3 * 1,09 ^ Level), insgesamt 153. Feuerresistenz: 300.
Alles auf Maximum kostet zusammen 4973 XP-Level.

## Zuruecksetzen
Alle bezahlten Kosten kommen als **Skillpunkte** zurueck (nicht als XP-Level). Beim Skillen werden zuerst
Skillpunkte verbraucht, der Rest wird mit XP-Leveln bezahlt.

## Anpassen
Skills, Boni, Maximallevel und Kosten in `StatType.java`, Texte in `assets/levelstats/lang`.
