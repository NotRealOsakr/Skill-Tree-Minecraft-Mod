package de.levelstats;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Client -> Server: "Skille Stat Nr. X um Y Level". Mit stat = RESET werden alle Skills zurückgesetzt. */
public record UpgradePayload(int stat, int amount) implements CustomPayload {

    /** Spezialwert für "alle Skills zurücksetzen". */
    public static final int RESET = -1;

    public static final Id<UpgradePayload> ID = new Id<>(Identifier.of(LevelStatsMod.MOD_ID, "upgrade"));

    public static final PacketCodec<RegistryByteBuf, UpgradePayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, UpgradePayload::stat,
            PacketCodecs.VAR_INT, UpgradePayload::amount,
            UpgradePayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
