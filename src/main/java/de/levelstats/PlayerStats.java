package de.levelstats;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.List;

/** Gespeicherte Stat-Level eines Spielers (bleibt nach Tod und Neustart erhalten). */
public record PlayerStats(int health, int damage, int speed, int hunger, int dodge, int water, int fall) {

    public static final PlayerStats EMPTY = new PlayerStats(0, 0, 0, 0, 0, 0, 0);

    public static final Codec<PlayerStats> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("health", 0).forGetter(PlayerStats::health),
            Codec.INT.optionalFieldOf("damage", 0).forGetter(PlayerStats::damage),
            Codec.INT.optionalFieldOf("speed", 0).forGetter(PlayerStats::speed),
            Codec.INT.optionalFieldOf("hunger", 0).forGetter(PlayerStats::hunger),
            Codec.INT.optionalFieldOf("dodge", 0).forGetter(PlayerStats::dodge),
            Codec.INT.optionalFieldOf("water", 0).forGetter(PlayerStats::water),
            Codec.INT.optionalFieldOf("fall", 0).forGetter(PlayerStats::fall)
    ).apply(i, PlayerStats::new));

    public int get(StatType type) {
        return switch (type) {
            case HEALTH -> health;
            case DAMAGE -> damage;
            case SPEED -> speed;
            case HUNGER -> hunger;
            case DODGE -> dodge;
            case WATER -> water;
            case FALL -> fall;
        };
    }

    public PlayerStats with(StatType type, int level) {
        return switch (type) {
            case HEALTH -> new PlayerStats(level, damage, speed, hunger, dodge, water, fall);
            case DAMAGE -> new PlayerStats(health, level, speed, hunger, dodge, water, fall);
            case SPEED -> new PlayerStats(health, damage, level, hunger, dodge, water, fall);
            case HUNGER -> new PlayerStats(health, damage, speed, level, dodge, water, fall);
            case DODGE -> new PlayerStats(health, damage, speed, hunger, level, water, fall);
            case WATER -> new PlayerStats(health, damage, speed, hunger, dodge, level, fall);
            case FALL -> new PlayerStats(health, damage, speed, hunger, dodge, water, level);
        };
    }

    /** Level in der Reihenfolge von {@link StatType#values()} (für das Netzwerk-Paket). */
    public List<Integer> toList() {
        List<Integer> list = new ArrayList<>();
        for (StatType type : StatType.values()) {
            list.add(get(type));
        }
        return list;
    }

    public static PlayerStats fromList(List<Integer> list) {
        PlayerStats stats = EMPTY;
        StatType[] types = StatType.values();
        for (int i = 0; i < types.length && i < list.size(); i++) {
            stats = stats.with(types[i], list.get(i));
        }
        return stats;
    }
}
