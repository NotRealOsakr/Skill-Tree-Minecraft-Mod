package de.levelstats;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Gespeicherte Stat-Level eines Spielers (bleibt nach Tod und Neustart erhalten). */
public record PlayerStats(int health, int damage, int speed, int hunger, int dodge) {

    public static final PlayerStats EMPTY = new PlayerStats(0, 0, 0, 0, 0);

    public static final Codec<PlayerStats> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("health", 0).forGetter(PlayerStats::health),
            Codec.INT.optionalFieldOf("damage", 0).forGetter(PlayerStats::damage),
            Codec.INT.optionalFieldOf("speed", 0).forGetter(PlayerStats::speed),
            Codec.INT.optionalFieldOf("hunger", 0).forGetter(PlayerStats::hunger),
            Codec.INT.optionalFieldOf("dodge", 0).forGetter(PlayerStats::dodge)
    ).apply(i, PlayerStats::new));

    public int get(StatType type) {
        return switch (type) {
            case HEALTH -> health;
            case DAMAGE -> damage;
            case SPEED -> speed;
            case HUNGER -> hunger;
            case DODGE -> dodge;
        };
    }

    public PlayerStats with(StatType type, int level) {
        return switch (type) {
            case HEALTH -> new PlayerStats(level, damage, speed, hunger, dodge);
            case DAMAGE -> new PlayerStats(health, level, speed, hunger, dodge);
            case SPEED -> new PlayerStats(health, damage, level, hunger, dodge);
            case HUNGER -> new PlayerStats(health, damage, speed, level, dodge);
            case DODGE -> new PlayerStats(health, damage, speed, hunger, level);
        };
    }
}
