Level Stats (Fabric, Minecraft 1.21.11)
Tausche XP-Level gegen dauerhafte Stats. Sprache: folgt automatisch der Spielsprache (Deutsch / Englisch, sonst Englisch).
Fertige Mod bekommen
Dieses Zip ist der Quellcode. Die fertige `.jar` baut GitHub automatisch:
Dateien ins Repository hochladen (Add file -> Upload files, vorhandene Dateien werden ersetzt),
dann unter Actions den neuesten Lauf abwarten und bei Artifacts `levelstats-mod` herunterladen.
Darin liegt `levelstats-1.6.0.jar`. Alte Version aus dem Ordner Custom Mods loeschen, neue hineinlegen.
Zusaetzlich wird die Fabric API fuer 1.21.11 im Profil benoetigt.
Bedienung
Taste F10 oeffnet den Skill-Baum (Taste im Steuerungsmenue aenderbar).
Klick auf das Symbol = +1 Level, "+10" = bis zu 10 Level. Unten rechts: Zuruecksetzen (zweimal klicken zum Bestaetigen).
Befehle
`/stats` zeigt Level, Kosten und freie Skillpunkte
`/stats reset` setzt alles zurueck
`/levelup health|damage|speed|saturation|dodge|water|fall|resistance [anzahl]`
Stats (alle bis Level 100)
Leben: +0,5 Herz pro Level
Schaden: +0,25 pro Level
Tempo: +0,5 % pro Level
Saettigung: +1 % mehr Hungerpunkte und Saettigung aus Essen pro Level (Level 100 = doppelt)
Ausweichen: +0,5 % Chance pro Level (max 50 %), gilt fuer Angriffe und Explosionen
Wasseratmung: +1 Sekunde Atemluft pro Level (Level 100 = +100 s)
Fallschaden: -1 % pro Level (Level 100 = kein Fallschaden)
Resistenz: -0,5 % erlittener Schaden pro Level bei jeder Schadensart (Level 100 = halber Schaden)
Kosten
Pro Level: round(1,03 ^ aktuelles Level) XP-Level (Level 0 = 1, Level 50 = 4, Level 99 = 19).
Ein Stat auf 100 kostet 607, alle 8 Stats zusammen 4856 XP-Level.
Zuruecksetzen
Alle bezahlten Kosten kommen als Skillpunkte zurueck (nicht als XP-Level). Beim Skillen werden zuerst
Skillpunkte verbraucht, der Rest wird mit XP-Leveln bezahlt.
Anpassen
Boni und `COST_GROWTH` in `StatType.java`, `MAX_LEVEL` in `LevelStatsMod.java`, Texte in `assets/levelstats/lang`.
