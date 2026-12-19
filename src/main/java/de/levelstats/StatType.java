package de.levelstats;

import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier.Operation;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.registry.entry.RegistryEntry;

/** Alle aufwertbaren Stats. Hier kannst du Boni und neue Stats leicht anpassen. */
public enum StatType {
    HEALTH("health", "Leben", EntityAttributes.MAX_HEALTH, 1.0, Operation.ADD_VALUE),                      // +0,5 Herz pro Level (max +50 Herzen)
    DAMAGE("damage", "Schaden", EntityAttributes.ATTACK_DAMAGE, 0.25, Operation.ADD_VALUE),                // +0,25 Schaden pro Level (max +25)
    SPEED("speed", "Tempo", EntityAttributes.MOVEMENT_SPEED, 0.005, Operation.ADD_MULTIPLIED_BASE),        // +0,5 % Tempo pro Level (max +50 %)
    HUNGER("hunger", "Hunger", null, 0.0075, null),                                                         // -0,75 % Hungerverbrauch pro Level (max -75 %)
    DODGE("dodge", "Ausweichen", null, 0.005, null),                                                        // +0,5 % Ausweichchance pro Level (max 50 %)
    WATER("water", "Wasseratmung", EntityAttributes.OXYGEN_BONUS, 1.0 / 15.0, Operation.ADD_VALUE),         // +1 Sekunde Luft pro Level (max +100 s)
    FALL("fall", "Fallschaden", EntityAttributes.FALL_DAMAGE_MULTIPLIER, -0.01, Operation.ADD_MULTIPLIED_BASE); // -1 % Fallschaden pro Level (Level 100 = kein Fallschaden)

    /**
     * Kostenwachstum pro Level. 1.03 => Level 50 kostet 4, Level 99 kostet 19 XP-Level.
     * Alle 100 Level eines Stats kosten zusammen 607 XP-Level, alle 7 Stats zusammen 4249.
     */
    public static final double COST_GROWTH = 1.03;

    public final String id;
    public final String displayName;
    /** null bei Stats ohne Attribut (Hunger und Ausweichen werden in LevelStatsMod berechnet). */
    public final RegistryEntry<EntityAttribute> attribute;
    public final double bonusPerLevel;
    public final Operation operation;

    StatType(String id, String displayName, RegistryEntry<EntityAttribute> attribute,
             double bonusPerLevel, Operation operation) {
        this.id = id;
        this.displayName = displayName;
        this.attribute = attribute;
        this.bonusPerLevel = bonusPerLevel;
        this.operation = operation;
    }

    /** Exponentielle Kosten in XP-Leveln für das nächste Level: round(1.03 ^ aktuellesLevel), mindestens 1. */
    public static int costFor(int currentLevel) {
        return Math.max(1, (int) Math.round(Math.pow(COST_GROWTH, currentLevel)));
    }

    /** Anteil des Hungerverbrauchs, der bei diesem Level eingespart wird (0.0 bis 0.75). */
    public static double hungerReduction(int level) {
        return Math.min(0.75, HUNGER.bonusPerLevel * level);
    }

    /** Wahrscheinlichkeit, einem Angriff auszuweichen (0.0 bis 0.5). */
    public static double dodgeChance(int level) {
        return Math.min(0.5, DODGE.bonusPerLevel * level);
    }

    /** Kurzbeschreibung des aktuellen Bonus für die Anzeige. */
    public String describe(int level) {
        return switch (this) {
            case HEALTH -> "+" + String.format("%.1f", level * bonusPerLevel / 2.0) + " Herzen";
            case DAMAGE -> "+" + String.format("%.2f", level * bonusPerLevel) + " Schaden";
            case SPEED -> "+" + String.format("%.1f", level * bonusPerLevel * 100) + " % Tempo";
            case HUNGER -> "-" + String.format("%.2f", hungerReduction(level) * 100) + " % Hunger";
            case DODGE -> "+" + String.format("%.1f", dodgeChance(level) * 100) + " % Ausweichen";
            case WATER -> "+" + level + " Sek. Atemluft";
            case FALL -> "-" + level + " % Fallschaden";
        };
    }
}
