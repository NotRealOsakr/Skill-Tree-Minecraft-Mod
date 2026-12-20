package de.levelstats;

import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier.Operation;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.text.Text;

import java.util.Locale;

/** Alle aufwertbaren Stats. Hier kannst du Boni und neue Stats leicht anpassen. */
public enum StatType {
    HEALTH("health", EntityAttributes.MAX_HEALTH, 1.0, Operation.ADD_VALUE),                       // +0,5 Herz pro Level (max +50 Herzen)
    DAMAGE("damage", EntityAttributes.ATTACK_DAMAGE, 0.25, Operation.ADD_VALUE),                   // +0,25 Schaden pro Level (max +25)
    SPEED("speed", EntityAttributes.MOVEMENT_SPEED, 0.005, Operation.ADD_MULTIPLIED_BASE),         // +0,5 % Tempo pro Level (max +50 %)
    SATURATION("saturation", null, 0.01, null),                                                    // +1 % Hunger/Sättigung aus Essen pro Level (max +100 %)
    DODGE("dodge", null, 0.005, null),                                                             // +0,5 % Ausweichchance pro Level (max 50 %)
    WATER("water", EntityAttributes.OXYGEN_BONUS, 1.0 / 15.0, Operation.ADD_VALUE),                // +1 Sekunde Luft pro Level (max +100 s)
    FALL("fall", EntityAttributes.FALL_DAMAGE_MULTIPLIER, -0.01, Operation.ADD_MULTIPLIED_BASE),   // -1 % Fallschaden pro Level (Level 100 = keiner)
    RESISTANCE("resistance", null, 0.005, null);                                                   // -0,5 % erlittener Schaden pro Level (Level 100 = -50 %)

    /**
     * Kostenwachstum pro Level. 1.03 => Level 50 kostet 4, Level 99 kostet 19 XP-Level.
     * Alle 100 Level eines Stats kosten zusammen 607 XP-Level, alle 8 Stats zusammen 4856.
     */
    public static final double COST_GROWTH = 1.03;

    public final String id;
    /** null bei Stats ohne Attribut (Sättigung, Ausweichen und Resistenz werden in LevelStatsMod berechnet). */
    public final RegistryEntry<EntityAttribute> attribute;
    public final double bonusPerLevel;
    public final Operation operation;

    StatType(String id, RegistryEntry<EntityAttribute> attribute, double bonusPerLevel, Operation operation) {
        this.id = id;
        this.attribute = attribute;
        this.bonusPerLevel = bonusPerLevel;
        this.operation = operation;
    }

    /** Name des Stats in der Sprache des Spielers (siehe assets/levelstats/lang). */
    public Text displayText() {
        return Text.translatable("levelstats.stat." + id);
    }

    /** Exponentielle Kosten für das nächste Level: round(1.03 ^ aktuellesLevel), mindestens 1. */
    public static int costFor(int currentLevel) {
        return Math.max(1, (int) Math.round(Math.pow(COST_GROWTH, currentLevel)));
    }

    /** Summe aller bisher bezahlten Kosten bis zu diesem Level (für das Zurücksetzen). */
    public static int totalCost(int level) {
        int sum = 0;
        for (int l = 0; l < level; l++) {
            sum += costFor(l);
        }
        return sum;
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

    private static String f(String format, double value) {
        return String.format(Locale.ROOT, format, value);
    }

    /** Kurzbeschreibung des Bonus auf einem bestimmten Level, in der Sprache des Spielers. */
    public Text describe(int level) {
        String value = switch (this) {
            case HEALTH -> f("%.1f", level * bonusPerLevel / 2.0);
            case DAMAGE -> f("%.2f", level * bonusPerLevel);
            case SPEED -> f("%.1f", level * bonusPerLevel * 100);
            case SATURATION -> f("%.0f", saturationBonus(level) * 100);
            case DODGE -> f("%.1f", dodgeChance(level) * 100);
            case WATER -> String.valueOf(level);
            case FALL -> String.valueOf(level);
            case RESISTANCE -> f("%.1f", resistanceReduction(level) * 100);
        };
        return Text.translatable("levelstats.desc." + id, value);
    }
}
