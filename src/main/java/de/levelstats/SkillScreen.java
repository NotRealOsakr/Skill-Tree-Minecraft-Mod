package de.levelstats;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Skill-Baum im Stil des Minecraft-Advancement-Menüs: Links die Wurzel "Skilltree", von dort gehen
 * die Äste nach rechts. Es gibt nur Symbole, Beschreibung und Namen erscheinen erst beim Drüberfahren.
 */
public class SkillScreen extends Screen {

    private static final int GOLD = 0xFFC8A951;
    private static final int GOLD_BRIGHT = 0xFFFFE9A0;
    private static final int DIM = 0xFF4A4332;
    private static final int PANEL = 0xFF14110B;
    private static final int GREEN = 0xFF9ACD6A;

    /** Ein anklickbarer Knoten. target = -1 bedeutet: Hauptsymbol (+1 Level), sonst: kaufe bis zu diesem Level. */
    private record Node(SkillButton button, StatType type, int target) {}

    private final List<Node> nodes = new ArrayList<>();
    /** Bis zu diesem Zeitpunkt (ms) gilt der nächste Klick auf "Zurücksetzen" als Bestätigung. */
    private long confirmUntil = 0;
    private int tooltipSig = Integer.MIN_VALUE;

    // Layout (wird in init() berechnet)
    private int rowH, startY, rootX, rootY, trunkX, mainX, mainSize, firstX, spacing;

    public SkillScreen() {
        super(Text.translatable("levelstats.ui.title"));
    }

    private static Item iconFor(StatType type) {
        return switch (type) {
            case RESISTANCE -> Items.IRON_CHESTPLATE;
            case HEALTH -> Items.TOTEM_OF_UNDYING;
            case DAMAGE -> Items.DIAMOND_SWORD;
            case SPEED -> Items.FEATHER;
            case DODGE -> Items.ENDER_PEARL;
            case FALL -> Items.SLIME_BLOCK;
            case WATER -> Items.HEART_OF_THE_SEA;
            case SATURATION -> Items.GOLDEN_CARROT;
            case FIRE -> Items.MAGMA_CREAM;
            case BOOST -> Items.FIREWORK_ROCKET;
        };
    }

    /** Anzahl der kleinen Meilenstein-Knoten rechts vom Hauptsymbol (bei Max-Level 1 gibt es keine). */
    private static int milestoneCount(StatType type) {
        return type.maxLevel > 1 ? Math.min(10, type.maxLevel) : 0;
    }

    private static int milestoneTarget(StatType type, int k) {
        int m = milestoneCount(type);
        return (int) Math.round(type.maxLevel * k / (double) m);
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
        return level < type.maxLevel && available() >= type.costFor(level);
    }

    private void send(int stat, int amount) {
        ClientPlayNetworking.send(new UpgradePayload(stat, amount));
    }

    private int rowCenter(int i) {
        return startY + i * rowH + rowH / 2;
    }

    @Override
    protected void init() {
        nodes.clear();
        tooltipSig = Integer.MIN_VALUE;

        StatType[] types = StatType.values();
        int n = types.length;
        int top = 34;
        int bottom = height - 46;
        rowH = Math.max(18, Math.min(28, (bottom - top) / n));
        startY = top + ((bottom - top) - rowH * n) / 2;
        mainSize = Math.min(24, rowH - 2);
        rootX = 38;
        rootY = startY + rowH * n / 2;
        trunkX = 70;
        mainX = 98;
        firstX = mainX + mainSize / 2 + 14;
        spacing = Math.max(14, Math.min(28, (width - 40 - firstX) / 10));

        for (int i = 0; i < n; i++) {
            StatType type = types[i];
            int cy = rowCenter(i);

            // Hauptsymbol: Klick = +1 Level
            SkillButton main = new SkillButton(mainX - mainSize / 2, cy - mainSize / 2, mainSize, mainSize,
                    null, new ItemStack(iconFor(type)),
                    () -> canBuy(type), () -> false,
                    b -> send(type.ordinal(), 1));
            register(main, type, -1);

            // Kleine Knoten: Klick = so weit skillen, wie es bis zu diesem Level geht
            int m = milestoneCount(type);
            for (int k = 1; k <= m; k++) {
                int target = milestoneTarget(type, k);
                int nx = firstX + (k - 1) * spacing;
                SkillButton node = new SkillButton(nx - 5, cy - 5, 10, 10, null, null,
                        () -> LevelStatsClient.stats.get(type) < target && canBuy(type),
                        () -> LevelStatsClient.stats.get(type) >= target,
                        b -> {
                            int amount = target - LevelStatsClient.stats.get(type);
                            if (amount > 0) send(type.ordinal(), amount);
                        });
                register(node, type, target);
            }
        }

        addDrawableChild(new SkillButton(width / 2 - 40, height - 22, 80, 16,
                () -> Text.translatable("levelstats.ui.close"), null, () -> true, () -> false, b -> close()));

        addDrawableChild(new SkillButton(width / 2 + 50, height - 22, 130, 16,
                () -> System.currentTimeMillis() < confirmUntil
                        ? Text.translatable("levelstats.ui.reset_confirm")
                        : Text.translatable("levelstats.ui.reset"),
                null, () -> true, () -> false, b -> {
                    long now = System.currentTimeMillis();
                    if (now < confirmUntil) {
                        confirmUntil = 0;
                        send(LevelStatsMod.RESET_ID, 0);
                    } else {
                        confirmUntil = now + 4000;
                    }
                }));
    }

    private void register(SkillButton button, StatType type, int target) {
        button.setTooltipDelay(Duration.ZERO); // Beschreibung sofort beim Drüberfahren
        addDrawableChild(button);
        nodes.add(new Node(button, type, target));
    }

    private static void line(MutableText base, Text next) {
        base.append(Text.literal("\n")).append(next);
    }

    /** Beschreibung, die beim Drüberfahren erscheint: Name, Erklärung, Level, Effekt, Ziel und Kosten. */
    private Text buildTooltip(StatType type, int target) {
        int level = LevelStatsClient.stats.get(type);
        MutableText t = type.displayText().copy().formatted(Formatting.GOLD);
        line(t, Text.translatable("levelstats.info." + type.id).formatted(Formatting.GRAY));
        line(t, Text.translatable("levelstats.ui.level_long", level, type.maxLevel).formatted(Formatting.WHITE));
        line(t, Text.translatable("levelstats.ui.now", type.describe(level)).formatted(Formatting.YELLOW));

        if (level >= type.maxLevel) {
            line(t, Text.translatable("levelstats.ui.maxed").formatted(Formatting.GREEN));
        } else {
            int goal = target < 0 ? level + 1 : Math.max(level + 1, target);
            goal = Math.min(goal, type.maxLevel);
            int cost = type.costBetween(level, goal);
            boolean ok = available() >= cost;
            line(t, Text.translatable("levelstats.ui.goal", goal, type.describe(goal)).formatted(Formatting.AQUA));
            line(t, Text.translatable("levelstats.ui.cost", cost).formatted(ok ? Formatting.GREEN : Formatting.RED));
        }
        return t;
    }

    /** Baut die Beschreibungen neu, sobald sich Level, Skillpunkte oder XP-Level ändern. */
    private void refreshTooltips() {
        PlayerStats stats = LevelStatsClient.stats;
        int sig = Objects.hash(stats.levels(), stats.points(), xpLevel());
        if (sig == tooltipSig) return;
        tooltipSig = sig;
        for (Node node : nodes) {
            node.button().setTooltip(Tooltip.of(buildTooltip(node.type(), node.target())));
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        refreshTooltips();
        super.render(context, mouseX, mouseY, delta);
    }

    /** Hintergrund, Rahmen, Linien und die Wurzel werden hinter den Knöpfen gezeichnet. */
    @Override
    public void renderBackground(DrawContext c, int mouseX, int mouseY, float delta) {
        c.fill(0, 0, width, height, 0xF00B0906);
        if (rowH == 0) return; // init() lief noch nicht

        StatType[] types = StatType.values();
        PlayerStats stats = LevelStatsClient.stats;
        int n = types.length;

        // Rahmen
        hLine(c, 10, width - 10, 28, DIM);
        hLine(c, 10, width - 10, height - 42, DIM);
        vLine(c, 10, 28, height - 42, DIM);
        vLine(c, width - 10, 28, height - 42, DIM);

        // XP-Level und Skillpunkte
        Text xp = Text.translatable("levelstats.ui.xp", xpLevel());
        c.drawTextWithShadow(textRenderer, xp, width - 14 - textRenderer.getWidth(xp), 7, GREEN);
        Text points = Text.translatable("levelstats.ui.points", stats.points());
        c.drawTextWithShadow(textRenderer, points, width - 14 - textRenderer.getWidth(points), 17, GOLD_BRIGHT);

        // Wurzel ganz links in der Mitte
        c.fill(rootX - 14, rootY - 14, rootX + 14, rootY + 14, GOLD);
        c.fill(rootX - 13, rootY - 13, rootX + 13, rootY + 13, PANEL);
        c.drawItem(new ItemStack(Items.NETHER_STAR), rootX - 8, rootY - 8);
        centered(c, Text.translatable("levelstats.ui.root"), rootX, rootY + 18, GOLD_BRIGHT);

        // Stamm und Äste
        hLine(c, rootX + 14, trunkX, rootY, GOLD);
        vLine(c, trunkX, rowCenter(0), rowCenter(n - 1), GOLD);

        for (int i = 0; i < n; i++) {
            StatType type = types[i];
            int level = stats.get(type);
            int cy = rowCenter(i);

            hLine(c, trunkX, mainX - mainSize / 2, cy, level > 0 ? GOLD : DIM);

            int prevX = mainX + mainSize / 2;
            int m = milestoneCount(type);
            for (int k = 1; k <= m; k++) {
                int nx = firstX + (k - 1) * spacing;
                int needed = k == 1 ? 1 : milestoneTarget(type, k - 1);
                hLine(c, prevX, nx - 5, cy, level >= needed ? GOLD : DIM);
                prevX = nx + 5;
            }
        }

        // Kurzer Hinweis unten
        centered(c, Text.translatable("levelstats.ui.hint"), width / 2, height - 36, DIM);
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
}
