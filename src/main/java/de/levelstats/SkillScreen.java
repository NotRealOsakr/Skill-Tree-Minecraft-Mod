package de.levelstats;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;

/** Skill-Baum im Stil von Elden Ring: dunkler Hintergrund, goldene Linien, Meilenstein-Knoten. */
public class SkillScreen extends Screen {

    private static final int GOLD = 0xFFC8A951;
    private static final int GOLD_BRIGHT = 0xFFFFE9A0;
    private static final int DIM = 0xFF4A4332;
    private static final int TEXT = 0xFFE8E0C8;
    private static final int PANEL = 0xFF14110B;
    private static final int RED = 0xFFD05050;
    private static final int GREEN = 0xFF9ACD6A;

    private static final int MAX_COL_W = 90;
    private static final int ROOT_Y = 30;
    private static final int BAR_Y = 72;
    private static final int NODE_Y = 90;
    private static final int CHAIN_TOP = 184;

    private SkillButton[] mainNodes;
    private SkillButton[] tenNodes;

    public SkillScreen() {
        super(Text.literal("Skill-Baum"));
    }

    private int colX(int i) {
        int n = StatType.values().length;
        int colW = Math.min(MAX_COL_W, (width - 40) / n);
        return width / 2 + (int) ((i - (n - 1) / 2.0) * colW);
    }

    private static Item iconFor(StatType type) {
        return switch (type) {
            case HEALTH -> Items.TOTEM_OF_UNDYING;
            case DAMAGE -> Items.DIAMOND_SWORD;
            case SPEED -> Items.FEATHER;
            case HUNGER -> Items.COOKED_BEEF;
            case DODGE -> Items.ENDER_PEARL;
            case WATER -> Items.HEART_OF_THE_SEA;
            case FALL -> Items.SLIME_BLOCK;
        };
    }

    private int xpLevel() {
        return client != null && client.player != null ? client.player.experienceLevel : 0;
    }

    private boolean canBuy(StatType type) {
        int level = LevelStatsClient.stats.get(type);
        return level < LevelStatsMod.MAX_LEVEL && xpLevel() >= StatType.costFor(level);
    }

    private void send(StatType type, int amount) {
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
                new UpgradePayload(type.ordinal(), amount));
    }

    @Override
    protected void init() {
        StatType[] types = StatType.values();
        mainNodes = new SkillButton[types.length];
        tenNodes = new SkillButton[types.length];

        for (int i = 0; i < types.length; i++) {
            StatType type = types[i];
            int cx = colX(i);
            mainNodes[i] = addDrawableChild(new SkillButton(cx - 20, NODE_Y, 40, 40, null,
                    new ItemStack(iconFor(type)), () -> canBuy(type), b -> send(type, 1)));
            tenNodes[i] = addDrawableChild(new SkillButton(cx - 20, NODE_Y + 44, 40, 14, Text.literal("+10"),
                    null, () -> canBuy(type), b -> send(type, 10)));
        }

        addDrawableChild(new SkillButton(width / 2 - 40, height - 22, 80, 16, Text.literal("Schließen"),
                null, () -> true, b -> close()));
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, width, height, 0xF00B0906);
    }

    private void hLine(DrawContext c, int x1, int x2, int y, int color) {
        c.fill(Math.min(x1, x2), y - 1, Math.max(x1, x2) + 1, y + 1, color);
    }

    private void vLine(DrawContext c, int x, int y1, int y2, int color) {
        c.fill(x - 1, y1, x + 1, y2, color);
    }

    private void centered(DrawContext c, String s, int cx, int y, int color) {
        c.drawTextWithShadow(textRenderer, Text.literal(s), cx - textRenderer.getWidth(s) / 2, y, color);
    }

    @Override
    public void render(DrawContext c, int mouseX, int mouseY, float delta) {
        super.render(c, mouseX, mouseY, delta); // Hintergrund + Knöpfe

        StatType[] types = StatType.values();
        PlayerStats stats = LevelStatsClient.stats;
        int cx0 = width / 2;

        // Titel und XP-Anzeige
        centered(c, "S K I L L - B A U M", cx0, 10, GOLD_BRIGHT);
        String xp = "XP-Level: " + xpLevel();
        c.drawTextWithShadow(textRenderer, Text.literal(xp), width - 10 - textRenderer.getWidth(xp), 10, GREEN);

        // Wurzel
        c.fill(cx0 - 22, ROOT_Y, cx0 + 22, ROOT_Y + 22, GOLD);
        c.fill(cx0 - 21, ROOT_Y + 1, cx0 + 21, ROOT_Y + 21, PANEL);
        centered(c, "SEELE", cx0, ROOT_Y + 7, GOLD_BRIGHT);
        vLine(c, cx0, ROOT_Y + 22, BAR_Y, GOLD);

        int chainBottom = height - 70;
        int step = Math.max(10, (chainBottom - CHAIN_TOP) / 9);

        for (int i = 0; i < types.length; i++) {
            StatType type = types[i];
            int level = stats.get(type);
            int cx = colX(i);
            int lineColor = level > 0 ? GOLD : DIM;

            // Verbindungen: Wurzel -> Ast -> Hauptknoten
            hLine(c, cx0, cx, BAR_Y, lineColor);
            vLine(c, cx, BAR_Y, NODE_Y, lineColor);

            // Name und Level
            centered(c, type.displayName, cx, NODE_Y + 62, GOLD_BRIGHT);
            centered(c, "Lv " + level + "/" + LevelStatsMod.MAX_LEVEL, cx, NODE_Y + 73, level >= LevelStatsMod.MAX_LEVEL ? GREEN : TEXT);

            // Meilenstein-Kette (10 Knoten à 10 Level)
            int prevBottom = NODE_Y + 86;
            for (int k = 1; k <= 10; k++) {
                int ny = CHAIN_TOP + (k - 1) * step;
                boolean reached = level >= k * 10;
                vLine(c, cx, prevBottom, ny, reached ? GOLD : DIM);

                c.fill(cx - 5, ny, cx + 5, ny + 10, reached ? GOLD : DIM);
                c.fill(cx - 4, ny + 1, cx + 4, ny + 9, reached ? GOLD : PANEL);
                if (!reached && level > (k - 1) * 10) {
                    int part = (level - (k - 1) * 10) * 8 / 10; // Teilfortschritt im aktuellen Abschnitt
                    c.fill(cx - 4, ny + 9 - part, cx + 4, ny + 9, GOLD);
                }
                c.drawTextWithShadow(textRenderer, Text.literal(String.valueOf(k * 10)), cx + 9, ny + 1,
                        reached ? GOLD_BRIGHT : DIM);
                prevBottom = ny + 10;
            }
        }

        // Info-Leiste
        int panelTop = height - 58;
        c.fill(20, panelTop, width - 20, panelTop + 32, GOLD);
        c.fill(21, panelTop + 1, width - 21, panelTop + 31, PANEL);

        int hovered = -1;
        for (int i = 0; i < types.length; i++) {
            if (mainNodes[i].isMouseOver(mouseX, mouseY) || tenNodes[i].isMouseOver(mouseX, mouseY)) {
                hovered = i;
            }
        }

        if (hovered < 0) {
            centered(c, "Klicke ein Symbol, um 1 Level zu skillen - mit \"+10\" bis zu 10 Level auf einmal.",
                    cx0, panelTop + 6, TEXT);
            centered(c, "Kosten steigen mit jedem Level exponentiell.", cx0, panelTop + 17, DIM);
        } else {
            StatType type = types[hovered];
            int level = stats.get(type);
            centered(c, type.displayName + "  -  Level " + level + "/" + LevelStatsMod.MAX_LEVEL, cx0, panelTop + 5, GOLD_BRIGHT);
            if (level >= LevelStatsMod.MAX_LEVEL) {
                centered(c, "Jetzt: " + type.describe(level) + "   (MAXIMUM erreicht)", cx0, panelTop + 17, GREEN);
            } else {
                int cost = StatType.costFor(level);
                boolean ok = xpLevel() >= cost;
                centered(c, "Jetzt: " + type.describe(level) + "   ->   Nächstes: " + type.describe(level + 1)
                        + "   |   Kosten: " + cost + " XP-Level", cx0, panelTop + 17, ok ? TEXT : RED);
            }
        }
    }
}
