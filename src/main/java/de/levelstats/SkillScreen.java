package de.levelstats;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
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
    /** Bis zu diesem Zeitpunkt (ms) gilt der nächste Klick auf "Zurücksetzen" als Bestätigung. */
    private long confirmUntil = 0;

    public SkillScreen() {
        super(Text.translatable("levelstats.ui.title"));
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
            case SATURATION -> Items.GOLDEN_CARROT;
            case DODGE -> Items.ENDER_PEARL;
            case WATER -> Items.HEART_OF_THE_SEA;
            case FALL -> Items.SLIME_BLOCK;
            case RESISTANCE -> Items.IRON_CHESTPLATE;
        };
    }

    private int xpLevel() {
        return client != null && client.player != null ? client.player.experienceLevel : 0;
    }

    /** XP-Level plus freie Skillpunkte: beides kann bezahlen. */
    private int available() {
        return xpLevel() + LevelStatsClient.stats.points();
    }

    private boolean canBuy(StatType type) {
        int level = LevelStatsClient.stats.get(type);
        return level < LevelStatsMod.MAX_LEVEL && available() >= StatType.costFor(level);
    }

    private void send(int stat, int amount) {
        ClientPlayNetworking.send(new UpgradePayload(stat, amount));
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
                    new ItemStack(iconFor(type)), () -> canBuy(type), b -> send(type.ordinal(), 1)));
            tenNodes[i] = addDrawableChild(new SkillButton(cx - 20, NODE_Y + 44, 40, 14, () -> Text.literal("+10"),
                    null, () -> canBuy(type), b -> send(type.ordinal(), 10)));
        }

        addDrawableChild(new SkillButton(width / 2 - 40, height - 22, 80, 16,
                () -> Text.translatable("levelstats.ui.close"), null, () -> true, b -> close()));

        addDrawableChild(new SkillButton(width / 2 + 50, height - 22, 130, 16,
                () -> System.currentTimeMillis() < confirmUntil
                        ? Text.translatable("levelstats.ui.reset_confirm")
                        : Text.translatable("levelstats.ui.reset"),
                null, () -> true, b -> {
                    long now = System.currentTimeMillis();
                    if (now < confirmUntil) {
                        confirmUntil = 0;
                        send(LevelStatsMod.RESET_ID, 0);
                    } else {
                        confirmUntil = now + 4000;
                    }
                }));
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

    private void centered(DrawContext c, Text t, int cx, int y, int color) {
        c.drawTextWithShadow(textRenderer, t, cx - textRenderer.getWidth(t) / 2, y, color);
    }

    @Override
    public void render(DrawContext c, int mouseX, int mouseY, float delta) {
        super.render(c, mouseX, mouseY, delta); // Hintergrund + Knöpfe

        StatType[] types = StatType.values();
        PlayerStats stats = LevelStatsClient.stats;
        int cx0 = width / 2;

        // Titel, XP-Level und Skillpunkte
        centered(c, Text.translatable("levelstats.ui.title"), cx0, 10, GOLD_BRIGHT);
        Text xp = Text.translatable("levelstats.ui.xp", xpLevel());
        c.drawTextWithShadow(textRenderer, xp, width - 10 - textRenderer.getWidth(xp), 10, GREEN);
        Text points = Text.translatable("levelstats.ui.points", stats.points());
        c.drawTextWithShadow(textRenderer, points, width - 10 - textRenderer.getWidth(points), 21, GOLD_BRIGHT);

        // Wurzel
        c.fill(cx0 - 36, ROOT_Y, cx0 + 36, ROOT_Y + 22, GOLD);
        c.fill(cx0 - 35, ROOT_Y + 1, cx0 + 35, ROOT_Y + 21, PANEL);
        centered(c, Text.translatable("levelstats.ui.root"), cx0, ROOT_Y + 7, GOLD_BRIGHT);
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
            centered(c, type.displayText(), cx, NODE_Y + 62, GOLD_BRIGHT);
            centered(c, Text.translatable("levelstats.ui.level", level, LevelStatsMod.MAX_LEVEL), cx, NODE_Y + 73,
                    level >= LevelStatsMod.MAX_LEVEL ? GREEN : TEXT);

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
            centered(c, Text.translatable("levelstats.ui.hint1"), cx0, panelTop + 6, TEXT);
            centered(c, Text.translatable("levelstats.ui.hint2"), cx0, panelTop + 17, DIM);
        } else {
            StatType type = types[hovered];
            int level = stats.get(type);
            centered(c, Text.translatable("levelstats.ui.info_title", type.displayText(), level, LevelStatsMod.MAX_LEVEL),
                    cx0, panelTop + 5, GOLD_BRIGHT);
            if (level >= LevelStatsMod.MAX_LEVEL) {
                centered(c, Text.translatable("levelstats.ui.info_max", type.describe(level)), cx0, panelTop + 17, GREEN);
            } else {
                int cost = StatType.costFor(level);
                boolean ok = available() >= cost;
                centered(c, Text.translatable("levelstats.ui.info_next", type.describe(level), type.describe(level + 1), cost),
                        cx0, panelTop + 17, ok ? TEXT : RED);
            }
        }
    }
}
