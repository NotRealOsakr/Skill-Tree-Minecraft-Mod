package de.levelstats;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Gespeicherte Daten eines Spielers (bleiben nach Tod und Neustart erhalten):
 * Level pro Stat (nach Stat-ID) und freie Skillpunkte aus dem Zurücksetzen.
 */
public record PlayerStats(Map<String, Integer> levels, int points) {

    public static final PlayerStats EMPTY = new PlayerStats(Map.of(), 0);

    public static final Codec<PlayerStats> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("levels", Map.of()).forGetter(PlayerStats::levels),
            Codec.INT.optionalFieldOf("points", 0).forGetter(PlayerStats::points)
    ).apply(i, PlayerStats::new));

    public int get(StatType type) {
        return levels.getOrDefault(type.id, 0);
    }

    public PlayerStats with(StatType type, int level) {
        Map<String, Integer> copy = new HashMap<>(levels);
        copy.put(type.id, level);
        return new PlayerStats(Map.copyOf(copy), points);
    }

    public PlayerStats withPoints(int newPoints) {
        return new PlayerStats(levels, newPoints);
    }

    /** Level in der Reihenfolge von {@link StatType#values()}, danach die Skillpunkte (für das Netzwerk-Paket). */
    public List<Integer> toList() {
        List<Integer> list = new ArrayList<>();
        for (StatType type : StatType.values()) {
            list.add(get(type));
        }
        list.add(points);
        return list;
    }

    public static PlayerStats fromList(List<Integer> list) {
        StatType[] types = StatType.values();
        Map<String, Integer> map = new HashMap<>();
        for (int i = 0; i < types.length && i < list.size(); i++) {
            map.put(types[i].id, list.get(i));
        }
        int points = list.size() > types.length ? list.get(types.length) : 0;
        return new PlayerStats(Map.copyOf(map), points);
    }
}
