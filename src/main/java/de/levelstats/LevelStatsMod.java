package de.levelstats;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.player.HungerManager;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class LevelStatsMod implements ModInitializer {

    public static final String MOD_ID = "levelstats";
    /** Obergrenze für die Anzahl im Befehl /levelup (jeder Skill hat sein eigenes Maximallevel). */
    public static final int MAX_LEVEL = 100;
    /** Spezielle Werte im Netzwerk-Paket statt einer Skill-Nummer. */
    public static final int RESET_ID = -1;
    public static final int BOOST_ID = -2;
    /** Abklingzeit des Boosts in Millisekunden. */
    public static final long BOOST_COOLDOWN_MS = 30_000;

    public static final AttachmentType<PlayerStats> STATS = AttachmentRegistry.create(
            Identifier.of(MOD_ID, "stats"),
            builder -> builder
                    .persistent(PlayerStats.CODEC)
                    .copyOnDeath()
                    .initializer(() -> PlayerStats.EMPTY));

    /** Letzter Wert pro Spieler: {Hungerpunkte, Sättigung, Übertrag} (für den Sättigungs-Stat). */
    private static final Map<UUID, float[]> LAST_FOOD = new HashMap<>();
    /** Spieler, deren Schaden gerade neu berechnet wird (verhindert Endlosschleifen). */
    private static final Set<UUID> DAMAGE_GUARD = new HashSet<>();
    /** Zeitpunkt des letzten Boosts pro Spieler. */
    private static final Map<UUID, Long> LAST_BOOST = new HashMap<>();

    @Override
    public void onInitialize() {
        // Netzwerk: Skill-Menü und Tasten (Client) <-> Server
        PayloadTypeRegistry.playC2S().register(UpgradePayload.ID, UpgradePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(StatsPayload.ID, StatsPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(UpgradePayload.ID, (payload, context) -> {
            if (payload.stat() == RESET_ID) {
                resetAll(context.player(), true);
                return;
            }
            if (payload.stat() == BOOST_ID) {
                tryBoost(context.player());
                return;
            }
            StatType[] types = StatType.values();
            if (payload.stat() < 0 || payload.stat() >= types.length) return;
            int amount = Math.max(1, Math.min(MAX_LEVEL, payload.amount()));
            upgrade(context.player(), types[payload.stat()], amount, true);
        });

        // Stats beim Beitritt und nach dem Respawn anwenden und zum Client schicken
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            applyStats(handler.getPlayer());
            sendStats(handler.getPlayer());
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            LAST_FOOD.remove(newPlayer.getUuid()); // Respawn zählt nicht als "gegessen"
            applyStats(newPlayer);
            newPlayer.setHealth(newPlayer.getMaxHealth());
            sendStats(newPlayer);
        });

        // Feuerresistenz, Ausweichen und Resistenz
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayerEntity player)) return true;
            if (DAMAGE_GUARD.contains(player.getUuid())) return true;
            if (source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return true; // z. B. Void, /kill

            PlayerStats stats = player.getAttachedOrCreate(STATS);

            // Feuerresistenz: Feuer, Lava und heiße Böden richten keinen Schaden an
            if (stats.get(StatType.FIRE) > 0 && source.isIn(DamageTypeTags.IS_FIRE)) {
                player.extinguish();
                return false;
            }

            // Ausweichen: gegnerische Angriffe und Explosionen können komplett verfehlen
            boolean hostile = source.getAttacker() != null
                    || source.getSource() != null
                    || source.isIn(DamageTypeTags.IS_EXPLOSION);
            int dodge = stats.get(StatType.DODGE);
            if (hostile && dodge > 0 && player.getRandom().nextDouble() < StatType.dodgeChance(dodge)) {
                player.sendMessage(Text.translatable("levelstats.msg.dodged").formatted(Formatting.AQUA), true);
                return false; // kein Schaden
            }

            // Resistenz: jeder Schaden wird anteilig verringert (Feuer, Explosion, Drache, ...)
            int resistance = stats.get(StatType.RESISTANCE);
            if (resistance > 0 && amount > 0) {
                float reduced = amount * (1.0f - (float) StatType.resistanceReduction(resistance));
                DAMAGE_GUARD.add(player.getUuid());
                try {
                    player.damage((ServerWorld) player.getEntityWorld(), source, reduced);
                } finally {
                    DAMAGE_GUARD.remove(player.getUuid());
                }
                return false; // der ursprüngliche (volle) Schaden wird ersetzt
            }
            return true;
        });

        // Pro Tick: Sättigungs-Stat und Feuerresistenz (Flammen löschen)
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                boostFood(player);
                if (player.isOnFire() && player.getAttachedOrCreate(STATS).get(StatType.FIRE) > 0) {
                    player.extinguish();
                }
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID id = handler.getPlayer().getUuid();
            LAST_FOOD.remove(id);
            DAMAGE_GUARD.remove(id);
            LAST_BOOST.remove(id);
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            // /levelup <skill> [anzahl]
            LiteralArgumentBuilder<ServerCommandSource> levelup = CommandManager.literal("levelup");
            for (StatType type : StatType.values()) {
                levelup.then(CommandManager.literal(type.id)
                        .executes(ctx -> commandUpgrade(ctx, type, 1))
                        .then(CommandManager.argument("anzahl", IntegerArgumentType.integer(1, MAX_LEVEL))
                                .executes(ctx -> commandUpgrade(ctx, type, IntegerArgumentType.getInteger(ctx, "anzahl")))));
            }
            dispatcher.register(levelup);

            // /stats und /stats reset
            dispatcher.register(CommandManager.literal("stats")
                    .executes(this::showStats)
                    .then(CommandManager.literal("reset").executes(ctx -> {
                        ServerPlayerEntity player = ctx.getSource().getPlayer();
                        if (player == null) return 0;
                        return resetAll(player, false) ? 1 : 0;
                    })));
        });
    }

    private int commandUpgrade(CommandContext<ServerCommandSource> ctx, StatType type, int amount) {
        ServerPlayerEntity player = ctx.getSource().getPlayer();
        if (player == null) return 0;
        return upgrade(player, type, amount, false) ? 1 : 0;
    }

    /**
     * Kauft bis zu {@code amount} Level eines Skills. Bezahlt wird zuerst mit freien Skillpunkten,
     * der Rest mit XP-Leveln. Nachricht im Chat (Befehl) oder in der Action-Bar (Menü).
     */
    public static boolean upgrade(ServerPlayerEntity player, StatType type, int amount, boolean overlay) {
        PlayerStats stats = player.getAttachedOrCreate(STATS);
        int level = stats.get(type);
        int points = stats.points();
        int bought = 0;
        int spentPoints = 0;
        int spentXp = 0;

        while (bought < amount && level < type.maxLevel) {
            int cost = type.costFor(level);
            int fromPoints = Math.min(points, cost);
            int fromXp = cost - fromPoints;
            if (player.experienceLevel < fromXp) break;
            if (fromXp > 0) player.addExperienceLevels(-fromXp);
            points -= fromPoints;
            spentPoints += fromPoints;
            spentXp += fromXp;
            level++;
            bought++;
        }

        if (bought == 0) {
            Text reason = level >= type.maxLevel
                    ? Text.translatable("levelstats.msg.max", type.displayText(), type.maxLevel)
                    : Text.translatable("levelstats.msg.need", type.costFor(level));
            player.sendMessage(reason.copy().formatted(Formatting.RED), overlay);
            return false;
        }

        player.setAttached(STATS, stats.with(type, level).withPoints(points));
        applyStats(player);
        if (type == StatType.HEALTH) {
            player.heal((float) (type.bonusPerLevel * bought));
        }
        sendStats(player);

        player.sendMessage(Text.translatable("levelstats.msg.bought", type.displayText(), bought, level, type.maxLevel,
                spentXp, spentPoints).formatted(Formatting.GREEN), overlay);
        return true;
    }

    /** Setzt alle Skills zurück. Die bezahlten Kosten kommen als Skillpunkte zurück (nicht als XP-Level). */
    public static boolean resetAll(ServerPlayerEntity player, boolean overlay) {
        PlayerStats stats = player.getAttachedOrCreate(STATS);
        int refund = 0;
        for (StatType type : StatType.values()) {
            refund += type.totalCost(stats.get(type));
        }
        if (refund <= 0) {
            player.sendMessage(Text.translatable("levelstats.msg.reset_none").formatted(Formatting.RED), overlay);
            return false;
        }

        player.setAttached(STATS, new PlayerStats(Map.of(), stats.points() + refund));
        applyStats(player);
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
        sendStats(player);

        player.sendMessage(Text.translatable("levelstats.msg.reset_done", refund).formatted(Formatting.GREEN), overlay);
        return true;
    }

    /** Boost (Super-Sprung): nur am Boden, mit Abklingzeit. Die Höhe hängt vom Boost-Level ab. */
    public static void tryBoost(ServerPlayerEntity player) {
        int level = player.getAttachedOrCreate(STATS).get(StatType.BOOST);
        if (level <= 0) {
            player.sendMessage(Text.translatable("levelstats.msg.boost_locked").formatted(Formatting.RED), true);
            return;
        }

        long now = System.currentTimeMillis();
        Long last = LAST_BOOST.get(player.getUuid());
        if (last != null && now - last < BOOST_COOLDOWN_MS) {
            long seconds = (BOOST_COOLDOWN_MS - (now - last) + 999) / 1000;
            player.sendMessage(Text.translatable("levelstats.msg.boost_cooldown", seconds).formatted(Formatting.RED), true);
            return;
        }

        if (!player.isOnGround()) {
            player.sendMessage(Text.translatable("levelstats.msg.boost_ground").formatted(Formatting.RED), true);
            return;
        }

        LAST_BOOST.put(player.getUuid(), now);
        Vec3d velocity = player.getVelocity();
        player.setVelocity(velocity.x, StatType.boostVelocity(level), velocity.z);
        // Der Client bekommt die neue Geschwindigkeit per Paket (so funktioniert auch Rückstoß)
        player.networkHandler.sendPacket(new EntityVelocityUpdateS2CPacket(player));
    }

    /** Schickt die aktuellen Level an das Skill-Menü des Spielers (nur wenn die Mod auch dort installiert ist). */
    public static void sendStats(ServerPlayerEntity player) {
        if (!ServerPlayNetworking.canSend(player, StatsPayload.ID)) return;
        PlayerStats s = player.getAttachedOrCreate(STATS);
        ServerPlayNetworking.send(player, new StatsPayload(s.toList()));
    }

    private int showStats(CommandContext<ServerCommandSource> ctx) {
        ServerPlayerEntity player = ctx.getSource().getPlayer();
        if (player == null) return 0;

        PlayerStats stats = player.getAttachedOrCreate(STATS);
        player.sendMessage(Text.translatable("levelstats.msg.stats_header").formatted(Formatting.GOLD), false);
        for (StatType type : StatType.values()) {
            int level = stats.get(type);
            Text next = level >= type.maxLevel
                    ? Text.translatable("levelstats.msg.max_short")
                    : Text.translatable("levelstats.msg.next_cost", type.costFor(level));
            player.sendMessage(Text.translatable("levelstats.msg.stats_line", type.displayText(), level, type.maxLevel,
                    type.describe(level), next).formatted(Formatting.YELLOW), false);
        }
        player.sendMessage(Text.translatable("levelstats.msg.points_line", stats.points()).formatted(Formatting.GREEN), false);
        player.sendMessage(Text.translatable("levelstats.msg.hint").formatted(Formatting.GRAY), false);
        return 1;
    }

    /**
     * Sättigungs-Stat: Wenn Hungerpunkte oder Sättigung steigen (also beim Essen), wird der Gewinn
     * um den Bonus erhöht. Bruchteile von Hungerpunkten werden gesammelt und später ausgezahlt.
     */
    private static void boostFood(ServerPlayerEntity player) {
        int level = player.getAttachedOrCreate(STATS).get(StatType.SATURATION);
        HungerManager hunger = player.getHungerManager();
        int food = hunger.getFoodLevel();
        float sat = hunger.getSaturationLevel();
        float[] last = LAST_FOOD.get(player.getUuid());
        float carry = 0f;

        if (last != null) {
            carry = last[2];
            if (level > 0) {
                double bonus = StatType.saturationBonus(level);
                int gainedFood = food - (int) last[0];
                float gainedSat = sat - last[1];
                int newFood = food;
                float newSat = sat;

                if (gainedFood > 0) {
                    carry += (float) (gainedFood * bonus);
                    int extra = (int) carry;
                    carry -= extra;
                    newFood = Math.min(20, food + extra);
                }
                if (gainedSat > 0) {
                    newSat += (float) (gainedSat * bonus);
                }
                newSat = Math.min(newSat, newFood);

                if (newFood != food) hunger.setFoodLevel(newFood);
                if (newSat != sat) hunger.setSaturationLevel(newSat);
                food = newFood;
                sat = newSat;
            }
        }
        LAST_FOOD.put(player.getUuid(), new float[]{food, sat, carry});
    }

    /** Setzt die Attribut-Modifier anhand der gespeicherten Level. */
    public static void applyStats(ServerPlayerEntity player) {
        PlayerStats stats = player.getAttachedOrCreate(STATS);
        for (StatType type : StatType.values()) {
            if (type.attribute == null) continue; // Skills ohne Attribut
            EntityAttributeInstance instance = player.getAttributeInstance(type.attribute);
            if (instance == null) continue;

            Identifier id = Identifier.of(MOD_ID, type.id + "_bonus");
            instance.removeModifier(id);
            int level = stats.get(type);
            if (level > 0) {
                instance.addTemporaryModifier(
                        new EntityAttributeModifier(id, type.bonusPerLevel * level, type.operation));
            }
        }
    }
}
