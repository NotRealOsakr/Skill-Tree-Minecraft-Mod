package de.levelstats;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Server -> Client: aktuelle Stat-Level des Spielers. */
public record StatsPayload(int health, int damage, int speed, int hunger, int dodge) implements CustomPayload {

    public static final Id<StatsPayload> ID = new Id<>(Identifier.of(LevelStatsMod.MOD_ID, "stats"));

    public static final PacketCodec<RegistryByteBuf, StatsPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, StatsPayload::health,
            PacketCodecs.VAR_INT, StatsPayload::damage,
            PacketCodecs.VAR_INT, StatsPayload::speed,
            PacketCodecs.VAR_INT, StatsPayload::hunger,
            PacketCodecs.VAR_INT, StatsPayload::dodge,
            StatsPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
