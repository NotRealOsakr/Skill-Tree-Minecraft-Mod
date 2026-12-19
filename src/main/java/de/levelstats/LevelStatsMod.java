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
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class LevelStatsMod implements ModInitializer {

    public static final String MOD_ID = "levelstats";
    /** Maximales Level pro Stat. */
    public static final int MAX_LEVEL = 100;

    public static final AttachmentType<PlayerStats> STATS = AttachmentRegistry.create(
            Identifier.of(MOD_ID, "stats"),
            builder -> builder
                    .persistent(PlayerStats.CODEC)
                    .copyOnDeath()
                    .initializer(() -> PlayerStats.EMPTY));

    /** Letzter bekannter Hunger- und Sättigungswert pro Spieler: {foodLevel, saturation} (für den Hunger-Stat). */
    private static final Map<UUID, float[]> LAST_FOOD = new HashMap<>();

    @Override
    public void onInitialize() {
        // Netzwerk: Skill-Menü (Client) <-> Server
        PayloadTypeRegistry.playC2S().register(UpgradePayload.ID, UpgradePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(StatsPayload.ID, StatsPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(UpgradePayload.ID, (payload, context) -> {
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
            applyStats(newPlayer);
            newPlayer.setHealth(newPlayer.getMaxHealth());
            sendStats(newPlayer);
        });

        // Ausweichen-Stat: gegnerische Angriffe und Explosionen können komplett verfehlen
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayerEntity player)) return true;
            if (source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return true; // z. B. Void, /kill

            boolean hostile = source.getAttacker() != null
                    || source.getSource() != null
                    || source.isIn(DamageTypeTags.IS_EXPLOSION);
            if (!hostile) return true; // Fallschaden, Feuer, Hunger usw. bleiben bestehen

            int level = player.getAttachedOrCreate(STATS).get(StatType.DODGE);
            if (level <= 0) return true;

            if (player.getRandom().nextDouble() < StatType.dodgeChance(level)) {
                player.sendMessage(Text.literal("Ausgewichen!").formatted(Formatting.AQUA), true);
                return false; // kein Schaden
            }
            return true;
        });

        // Hunger-Stat: Hunger- und Sättigungsverlust pro Tick teilweise zurückgeben
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                reduceHunger(player);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                LAST_FOOD.remove(handler.getPlayer().getUuid()));

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            // /levelup <health|damage|speed|hunger|dodge> [anzahl]
            LiteralArgumentBuilder<ServerCommandSource> levelup = CommandManager.literal("levelup");
            for (StatType type : StatType.values()) {
                levelup.then(CommandManager.literal(type.id)
                        .executes(ctx -> commandUpgrade(ctx, type, 1))
                        .then(CommandManager.argument("anzahl", IntegerArgumentType.integer(1, MAX_LEVEL))
                                .executes(ctx -> commandUpgrade(ctx, type, IntegerArgumentType.getInteger(ctx, "anzahl")))));
            }
            dispatcher.register(levelup);

            // /stats
            dispatcher.register(CommandManager.literal("stats").executes(this::showStats));
        });
    }

    private int commandUpgrade(CommandContext<ServerCommandSource> ctx, StatType type, int amount) {
        ServerPlayerEntity player = ctx.getSource().getPlayer();
        if (player == null) return 0;
        return upgrade(player, type, amount, false) ? 1 : 0;
    }

    /** Kauft bis zu {@code amount} Level eines Stats. Nachricht im Chat (Befehl) oder in der Action-Bar (Menü). */
    public static boolean upgrade(ServerPlayerEntity player, StatType type, int amount, boolean overlay) {
        PlayerStats stats = player.getAttachedOrCreate(STATS);
        int level = stats.get(type);
        int bought = 0;
        int spent = 0;

        while (bought < amount && level < MAX_LEVEL) {
            int cost = StatType.costFor(level);
            if (player.experienceLevel < cost) break;
            player.addExperienceLevels(-cost);
            spent += cost;
            level++;
            bought++;
        }

        if (bought == 0) {
            String reason = level >= MAX_LEVEL
                    ? type.displayName + " ist bereits auf dem Maximum (" + MAX_LEVEL + ")."
                    : "Du brauchst mindestens " + StatType.costFor(level) + " XP-Level.";
            player.sendMessage(Text.literal(reason).formatted(Formatting.RED), overlay);
            return false;
        }

        player.setAttached(STATS, stats.with(type, level));
        applyStats(player);
        if (type == StatType.HEALTH) {
            player.heal((float) (type.bonusPerLevel * bought));
        }
        sendStats(player);

        player.sendMessage(Text.literal(type.displayName + " +" + bought + " → Level " + level + "/" + MAX_LEVEL
                + "  (" + spent + " XP-Level ausgegeben)").formatted(Formatting.GREEN), overlay);
        return true;
    }

    /** Schickt die aktuellen Level an das Skill-Menü des Spielers (nur wenn die Mod auch dort installiert ist). */
    public static void sendStats(ServerPlayerEntity player) {
        if (!ServerPlayNetworking.canSend(player, StatsPayload.ID)) return;
        PlayerStats s = player.getAttachedOrCreate(STATS);
        ServerPlayNetworking.send(player, new StatsPayload(s.health(), s.damage(), s.speed(), s.hunger(), s.dodge()));
    }

    private int showStats(CommandContext<ServerCommandSource> ctx) {
        ServerPlayerEntity player = ctx.getSource().getPlayer();
        if (player == null) return 0;

        PlayerStats stats = player.getAttachedOrCreate(STATS);
        player.sendMessage(Text.literal("=== Deine Stats ===").formatted(Formatting.GOLD), false);
        for (StatType type : StatType.values()) {
            int level = stats.get(type);
            String next = level >= MAX_LEVEL ? "MAX" : "nächstes Level: " + StatType.costFor(level) + " XP-Level";
            player.sendMessage(Text.literal(type.displayName + ": " + level + "/" + MAX_LEVEL + "  [" + type.describe(level) + "]  (" + next + ")")
                    .formatted(Formatting.YELLOW), false);
        }
        player.sendMessage(Text.literal("Skill-Menü: Taste F10  |  oder /levelup <health|damage|speed|hunger|dodge> [anzahl]")
                .formatted(Formatting.GRAY), false);
        return 1;
    }

    /**
     * Verringert den Hunger: Verlorene Hungerpunkte werden mit der Bonus-Wahrscheinlichkeit zurückgegeben,
     * verlorene Sättigung zum Bonus-Anteil. Im Schnitt sinkt der Verbrauch also um den Bonus.
     */
    private static void reduceHunger(ServerPlayerEntity player) {
        int level = player.getAttachedOrCreate(STATS).get(StatType.HUNGER);
        HungerManager hunger = player.getHungerManager();
        int food = hunger.getFoodLevel();
        float sat = hunger.getSaturationLevel();
        float[] last = LAST_FOOD.get(player.getUuid());

        if (level > 0 && last != null) {
            double reduction = StatType.hungerReduction(level);
            int newFood = food;
            float newSat = sat;

            int lostFood = (int) last[0] - food;
            for (int i = 0; i < lostFood; i++) {
                if (player.getRandom().nextDouble() < reduction) newFood++;
            }
            if (sat < last[1]) {
                newSat += (float) ((last[1] - sat) * reduction);
            }
            newSat = Math.min(newSat, newFood);

            if (newFood != food) hunger.setFoodLevel(newFood);
            if (newSat != sat) hunger.setSaturationLevel(newSat);
            food = newFood;
            sat = newSat;
        }
        LAST_FOOD.put(player.getUuid(), new float[]{food, sat});
    }

    /** Setzt die Attribut-Modifier anhand der gespeicherten Level. */
    public static void applyStats(ServerPlayerEntity player) {
        PlayerStats stats = player.getAttachedOrCreate(STATS);
        for (StatType type : StatType.values()) {
            if (type.attribute == null) continue; // z. B. Hunger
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
