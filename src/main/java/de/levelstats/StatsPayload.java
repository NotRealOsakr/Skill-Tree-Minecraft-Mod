package de.levelstats;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

import java.util.List;

/** Server -> Client: Stat-Level in der Reihenfolge von StatType, danach die freien Skillpunkte. */
public record StatsPayload(List<Integer> levels) implements CustomPayload {

    public static final Id<StatsPayload> ID = new Id<>(Identifier.of(LevelStatsMod.MOD_ID, "stats"));

    public static final PacketCodec<ByteBuf, StatsPayload> CODEC = PacketCodecs.VAR_INT
            .collect(PacketCodecs.toList())
            .xmap(StatsPayload::new, StatsPayload::levels);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
