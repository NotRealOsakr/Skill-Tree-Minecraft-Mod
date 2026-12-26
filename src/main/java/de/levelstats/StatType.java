package de.levelstats;

import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier.Operation;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.text.Text;

import java.util.Locale;

/**
 * Alle aufwertbaren Skills. Die Reihenfolge hier ist auch die Reihenfolge im Skill-Menü (von oben nach unten).
 * Hier kannst du Boni, Maximallevel und Kosten leicht anpassen oder neue Skills hinzufügen.
 */
public enum StatType {
    RESISTANCE("resistance", null, 0.005, null, 100),                                              // -0,5 % erlittener Schaden pro Level (Level 100 = -50 %)
    HEALTH("health", EntityAttributes.MAX_HEALTH, 1.0, Operation.ADD_VALUE, 100),                   // +0,5 Herz pro Level (max +50 Herzen)
    DAMAGE("damage", EntityAttributes.ATTACK_DAMAGE, 0.25, Operation.ADD_VALUE, 100),               // +0,25 Schaden pro Level (max +25)
    SPEED("speed", EntityAttributes.MOVEMENT_SPEED, 0.005, Operation.ADD_MULTIPLIED_BASE, 100),     // +0,5 % Tempo pro Level (max +50 %)
    DODGE("dodge", null, 0.005, null, 100),                                                         // +0,5 % Ausweichchance pro Level (max 50 %)
    FALL("fall", EntityAttributes.FALL_DAMAGE_MULTIPLIER, -0.01, Operation.ADD_MULTIPLIED_BASE, 100), // -1 % Fallschaden pro Level (Level 100 = keiner)
    WATER("water", EntityAttributes.OXYGEN_BONUS, 1.0 / 15.0, Operation.ADD_VALUE, 100),             // +1 Sekunde Luft pro Level (max +100 s)
    SATURATION("saturation", null, 0.01, null, 100),                                                // +1 % Hunger/Sättigung aus Essen pro Level (max +100 %)
    FIRE("fire", null, 0.0, null, 1),                                                               // einmalig freischalten: immun gegen Feuer und Lava
    BOOST("boost", null, 0.0, null, 20);                                                            // Super-Sprung auf Tastendruck (3 bis 15 Blöcke)

    /**
     * Kostenwachstum pro Level der normalen Stats. 1.029 => Level 50 kostet 4, Level 99 kostet 17 XP-Level.
     * Ein Stat komplett (100 Level) kostet 565, 8 Stats zusammen 4520.
     * Dazu Feuerresistenz (300) und Boost (153): alles zusammen 4973 XP-Level.
     */
    public static final double COST_GROWTH = 1.029;
    /** Einmaliger Preis der Feuerresistenz. */
    public static final int FIRE_COST = 300;

    public final String id;
    /** null bei Skills ohne Attribut (diese werden in LevelStatsMod berechnet). */
    public final RegistryEntry<EntityAttribute> attribute;
    public final double bonusPerLevel;
    public final Operation operation;
    public final int maxLevel;

    StatType(String id, RegistryEntry<EntityAttribute> attribute, double bonusPerLevel, Operation operation, int maxLevel) {
        this.id = id;
        this.attribute = attribute;
        this.bonusPerLevel = bonusPerLevel;
        this.operation = operation;
        this.maxLevel = maxLevel;
    }

    /** Name in der Sprache des Spielers (siehe assets/levelstats/lang). */
    public Text displayText() {
        return Text.translatable("levelstats.stat." + id);
    }

    /** Kosten für das nächste Level, wenn man aktuell auf {@code currentLevel} steht. */
    public int costFor(int currentLevel) {
        return switch (this) {
            case FIRE -> FIRE_COST;
            case BOOST -> Math.max(1, (int) Math.round(3.0 * Math.pow(1.09, currentLevel)));
            default -> Math.max(1, (int) Math.round(Math.pow(COST_GROWTH, currentLevel)));
        };
    }

    /** Kosten, um von Level {@code from} auf Level {@code to} zu kommen. */
    public int costBetween(int from, int to) {
        int sum = 0;
        for (int l = from; l < to; l++) {
            sum += costFor(l);
        }
        return sum;
    }

    /** Summe aller bis zu diesem Level bezahlten Kosten (für das Zurücksetzen). */
    public int totalCost(int level) {
        return costBetween(0, level);
    }

    /** Extra-Anteil an Hungerpunkten und Sättigung aus Essen (0.0 bis 1.0). */
    public static double saturationBonus(int level) {
        return Math.min(1.0, SATURATION.bonusPerLevel * level);
    }

    /** Wahrscheinlichkeit, einem Angriff auszuweichen (0.0 bis 0.5). */
    public static double dodgeChance(int level) {
        return Math.min(0.5, DODGE.bonusPerLevel * level);
    }

    /** Anteil des Schadens, der durch Resistenz wegfällt (0.0 bis 0.5). */
    public static double resistanceReduction(int level) {
        return Math.min(0.5, RESISTANCE.bonusPerLevel * level);
    }

    /** Sprunghöhe des Boosts in Blöcken: Level 1 = 3 Blöcke, Level 20 = 15 Blöcke (gleichmäßig dazwischen). */
    public static double boostHeight(int level) {
        if (level <= 0) return 0;
        return 3.0 + (level - 1) * 12.0 / 19.0;
    }

    /** Höchste Höhe, die ein Sprung mit Startgeschwindigkeit v erreicht (Minecraft-Physik: Gravitation 0,08, Luftwiderstand 0,98). */
    private static double peakHeight(double v) {
        double y = 0;
        double vy = v;
        for (int t = 0; t < 400 && vy > 0; t++) {
            y += vy;
            vy = (vy - 0.08) * 0.98;
        }
        return y;
    }

    /** Startgeschwindigkeit nach oben (Blöcke pro Tick), damit der Boost die gewünschte Höhe erreicht. */
    public static double boostVelocity(int level) {
        double target = boostHeight(level);
        double lo = 0;
        double hi = 5;
        for (int i = 0; i < 40; i++) {
            double mid = (lo + hi) / 2;
            if (peakHeight(mid) < target) lo = mid; else hi = mid;
        }
        return hi;
    }

    private static String f(String format, double value) {
        return String.format(Locale.ROOT, format, value);
    }

    /** Kurzbeschreibung des Effekts auf einem bestimmten Level, in der Sprache des Spielers. */
    public Text describe(int level) {
        if (this == FIRE) {
            return Text.translatable("levelstats.desc.fire." + (level > 0 ? "on" : "off"));
        }
        if (this == BOOST) {
            return level > 0
                    ? Text.translatable("levelstats.desc.boost", f("%.1f", boostHeight(level)))
                    : Text.translatable("levelstats.desc.boost_off");
        }
        String value = switch (this) {
            case HEALTH -> f("%.1f", level * bonusPerLevel / 2.0);
            case DAMAGE -> f("%.2f", level * bonusPerLevel);
            case SPEED -> f("%.1f", level * bonusPerLevel * 100);
            case SATURATION -> f("%.0f", saturationBonus(level) * 100);
            case DODGE -> f("%.1f", dodgeChance(level) * 100);
            case WATER, FALL -> String.valueOf(level);
            case RESISTANCE -> f("%.1f", resistanceReduction(level) * 100);
            default -> "";
        };
        return Text.translatable("levelstats.desc." + id, value);
    }
}
