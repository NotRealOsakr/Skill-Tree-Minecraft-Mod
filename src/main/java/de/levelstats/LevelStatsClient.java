package de.levelstats;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

/** Client-Teil: Taste F10 öffnet das Skill-Menü, Taste G löst den Boost aus (beide in den Steuerungseinstellungen änderbar). */
public class LevelStatsClient implements ClientModInitializer {

    /** Vom Server zuletzt gemeldete Level (für die Anzeige im Menü). */
    public static PlayerStats stats = PlayerStats.EMPTY;

    private static KeyBinding openMenuKey;
    private static KeyBinding boostKey;

    @Override
    public void onInitializeClient() {
        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of(LevelStatsMod.MOD_ID, "main"));
        openMenuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.levelstats.open_menu",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_F10,
                category));
        boostKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.levelstats.boost",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_G,
                category));

        ClientPlayNetworking.registerGlobalReceiver(StatsPayload.ID, (payload, context) ->
                stats = PlayerStats.fromList(payload.levels()));

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> stats = PlayerStats.EMPTY);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openMenuKey.wasPressed()) {
                if (client.player != null && client.currentScreen == null) {
                    client.setScreen(new SkillScreen());
                }
            }
            while (boostKey.wasPressed()) {
                if (client.player != null && client.currentScreen == null) {
                    ClientPlayNetworking.send(new UpgradePayload(LevelStatsMod.BOOST_ID, 0));
                }
            }
        });
    }
}
