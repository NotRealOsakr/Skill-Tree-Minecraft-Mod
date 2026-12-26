package de.levelstats;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Skilltree im Look des Minecraft-Advancement-Menüs: gleiches Fenster, gleicher Steinhintergrund, gleiche Rahmen,
 * gleiche weiße Linien und gleiche Beschreibungsbox beim Drüberfahren. Mit dem Mausrad scrollst du nach oben und unten.
 */
public class SkillScreen extends Screen {

    // Texturen des Advancement-Menüs (kommen direkt aus Minecraft)
    private static final Identifier WINDOW = Identifier.of("minecraft", "textures/gui/advancements/window.png");
    private static final Identifier BACKGROUND = Identifier.of("minecraft", "textures/gui/advancements/backgrounds/stone.png");
    private static final Identifier TITLE_BOX = Identifier.of("minecraft", "advancements/title_box");
    private static final Identifier BOX_OBTAINED = Identifier.of("minecraft", "advancements/box_obtained");
    private static final Identifier BOX_UNOBTAINED = Identifier.of("minecraft", "advancements/box_unobtained");

    // Maße wie im Original
    private static final int WINDOW_W = 252;
    private static final int WINDOW_H = 140;
    private static final int PAGE_X = 9;
    private static final int PAGE_Y = 18;
    private static final int PAGE_W = 234;
    private static final int PAGE_H = 113;
    private static final int COL_W = 28;
    private static final int ROW_H = 27;

    private static final int DESCRIPTION_GRAY = 0xFFAAAAAA;

    private enum Frame {
        TASK("task"), GOAL("goal"), CHALLENGE("challenge");

        private final String id;

        Frame(String id) {
            this.id = id;
        }

        Identifier sprite(boolean obtained) {
            return Identifier.of("minecraft", "advancements/" + id + "_frame_" + (obtained ? "obtained" : "unobtained"));
        }
    }

    /** Ein Knoten im Baum. target = -2: Wurzel, -1: Hauptknoten (+1 Level), sonst: bis zu diesem Level skillen. */
    private static final class Node {
        final StatType type;
        final int target;
        final int x;
        final int y;
        final Node parent;
        final Frame frame;
        final Item icon;
        HitButton button;

        Node(StatType type, int target, int x, int y, Node parent, Frame frame, Item icon) {
            this.type = type;
            this.target = target;
            this.x = x;
            this.y = y;
            this.parent = parent;
            this.frame = frame;
            this.icon = icon;
        }
    }

    private record Line(OrderedText text, int color) {}

    private final List<Node> nodes = new ArrayList<>();
    private ButtonWidget resetButton;
    /** Bis zu diesem Zeitpunkt (ms) gilt der nächste Klick auf "Zurücksetzen" als Bestätigung. */
    private long confirmUntil = 0;

    private int originX = 10;
    private int originY = 0;
    private boolean positioned = false;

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

    /** Anzahl der Meilenstein-Knoten rechts vom Hauptknoten (bei Max-Level 1 gibt es keine). */
    private static int milestoneCount(StatType type) {
        return type.maxLevel > 1 ? Math.min(5, type.maxLevel) : 0;
    }

    private static int milestoneTarget(StatType type, int k) {
        int m = milestoneCount(type);
        return (int) Math.round(type.maxLevel * k / (double) m);
    }

    private int windowX() {
        return (width - WINDOW_W) / 2;
    }

    private int windowY() {
        return (height - WINDOW_H) / 2;
    }

    private int xpLevel() {
        return client != null && client.player != null ? client.player.experienceLevel : 0;
    }

    /** XP-Level plus freie Skillpunkte: beides kann bezahlen. */
    private int available() {
        return xpLevel() + LevelStatsClient.stats.points();
    }

    private void send(int stat, int amount) {
        ClientPlayNetworking.send(new UpgradePayload(stat, amount));
    }

    private boolean obtained(Node node) {
        if (node.type == null) return true;
        int level = LevelStatsClient.stats.get(node.type);
        return node.target < 0 ? level >= 1 : level >= node.target;
    }

    private void onNodeClick(Node node) {
        if (node.type == null) return;
        if (node.target < 0) {
            send(node.type.ordinal(), 1);
        } else {
            int amount = node.target - LevelStatsClient.stats.get(node.type);
            if (amount > 0) send(node.type.ordinal(), amount);
        }
    }

    @Override
    protected void init() {
        nodes.clear();

        StatType[] types = StatType.values();
        int n = types.length;

        // Wurzel ganz links in der Mitte, von dort gehen die Äste nach rechts
        Node root = new Node(null, -2, 0, (int) ((n - 1) * ROW_H / 2.0), null, Frame.TASK, Items.NETHER_STAR);
        nodes.add(root);

        for (int i = 0; i < n; i++) {
            StatType type = types[i];
            int y = i * ROW_H;
            Node main = new Node(type, -1, COL_W, y, root,
                    type == StatType.FIRE ? Frame.CHALLENGE : Frame.TASK, iconFor(type));
            nodes.add(main);

            Node previous = main;
            int m = milestoneCount(type);
            for (int k = 1; k <= m; k++) {
                Node node = new Node(type, milestoneTarget(type, k), COL_W * (1 + k), y, previous,
                        k == m ? Frame.GOAL : Frame.TASK, iconFor(type));
                nodes.add(node);
                previous = node;
            }
        }

        // Unsichtbare Klickflächen über den Knoten
        for (Node node : nodes) {
            if (node.type == null) continue;
            node.button = addDrawableChild(new HitButton(0, 0, 26, 26, b -> onNodeClick(node)));
        }

        if (!positioned) {
            originY = PAGE_H / 2 - (root.y + 13); // Wurzel in die Mitte des Fensters
            positioned = true;
        }
        clampOrigin();

        resetButton = addDrawableChild(ButtonWidget.builder(Text.translatable("levelstats.ui.reset"), b -> {
                    long now = System.currentTimeMillis();
                    if (now < confirmUntil) {
                        confirmUntil = 0;
                        send(LevelStatsMod.RESET_ID, 0);
                    } else {
                        confirmUntil = now + 4000;
                    }
                })
                .dimensions(windowX() + WINDOW_W - 130, windowY() + WINDOW_H + 4, 130, 20)
                .build());
    }

    private void clampOrigin() {
        int n = StatType.values().length;
        int contentHeight = (n - 1) * ROW_H + 26;
        int min = PAGE_H - contentHeight - 6;
        int max = 6;
        originY = Math.max(min, Math.min(max, originY));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        originY += (int) Math.round(verticalAmount * 20);
        clampOrigin();
        return true;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    /** Setzt die unsichtbaren Klickflächen auf die aktuelle Position der Knoten. */
    private void layoutButtons(int px, int py) {
        for (Node node : nodes) {
            if (node.button == null) continue;
            int ax = px + originX + node.x;
            int ay = py + originY + node.y;
            node.button.setX(ax + 3);
            node.button.setY(ay);
            node.button.visible = ax + 29 > px && ax + 3 < px + PAGE_W && ay + 26 > py && ay < py + PAGE_H;
        }
    }

    @Override
    public void render(DrawContext c, int mouseX, int mouseY, float delta) {
        super.render(c, mouseX, mouseY, delta); // normaler Menü-Hintergrund + Zurücksetzen-Knopf

        int wx = windowX();
        int wy = windowY();
        int px = wx + PAGE_X;
        int py = wy + PAGE_Y;
        layoutButtons(px, py);

        resetButton.setMessage(System.currentTimeMillis() < confirmUntil
                ? Text.translatable("levelstats.ui.reset_confirm")
                : Text.translatable("levelstats.ui.reset"));

        // Baum innerhalb des Fensters
        c.enableScissor(px, py, px + PAGE_W, py + PAGE_H);

        int tileX = originX % 16;
        int tileY = originY % 16;
        for (int m = -1; m <= 15; m++) {
            for (int n = -1; n <= 8; n++) {
                c.drawTexture(RenderPipelines.GUI_TEXTURED, BACKGROUND,
                        px + tileX + 16 * m, py + tileY + 16 * n, 0.0f, 0.0f, 16, 16, 16, 16);
            }
        }

        drawLines(c, px, py, true);
        drawLines(c, px, py, false);

        Node hovered = null;
        boolean mouseInPage = mouseX >= px && mouseX < px + PAGE_W && mouseY >= py && mouseY < py + PAGE_H;
        for (Node node : nodes) {
            int ax = px + originX + node.x;
            int ay = py + originY + node.y;
            c.drawGuiTexture(RenderPipelines.GUI_TEXTURED, node.frame.sprite(obtained(node)), ax + 3, ay, 26, 26);
            c.drawItem(new ItemStack(node.icon), ax + 8, ay + 5);
            if (mouseInPage && mouseX >= ax + 3 && mouseX < ax + 29 && mouseY >= ay && mouseY < ay + 26) {
                hovered = node;
            }
        }

        c.disableScissor();

        // Fenster-Rahmen und Titel wie im Original
        c.drawTexture(RenderPipelines.GUI_TEXTURED, WINDOW, wx, wy, 0.0f, 0.0f, WINDOW_W, WINDOW_H, 256, 256);
        c.drawText(textRenderer, Text.translatable("levelstats.ui.title"), wx + 8, wy + 6, 0xFF404040, false);

        // XP-Level, Skillpunkte und Hinweis unter dem Fenster
        Text info = Text.translatable("levelstats.ui.xp", xpLevel())
                .append(Text.literal("   |   "))
                .append(Text.translatable("levelstats.ui.points", LevelStatsClient.stats.points()));
        c.drawTextWithShadow(textRenderer, info, wx, wy + WINDOW_H + 6, 0xFFFFFFFF);
        c.drawTextWithShadow(textRenderer, Text.translatable("levelstats.ui.scroll_hint"), wx, wy + WINDOW_H + 18, 0xFFAAAAAA);

        // Beschreibung beim Drüberfahren
        if (hovered != null) {
            drawTooltip(c, hovered, px + originX + hovered.x, py + originY + hovered.y);
        }
    }

    private static void hLine(DrawContext c, int x1, int x2, int y, int color) {
        c.fill(Math.min(x1, x2), y, Math.max(x1, x2) + 1, y + 1, color);
    }

    private static void vLine(DrawContext c, int x, int y1, int y2, int color) {
        c.fill(x, Math.min(y1, y2), x + 1, Math.max(y1, y2) + 1, color);
    }

    /** Verbindungslinien wie im Advancement-Menü: erst schwarzer Rand, dann weiße Linie. */
    private void drawLines(DrawContext c, int px, int py, boolean border) {
        int color = border ? 0xFF000000 : 0xFFFFFFFF;
        for (Node node : nodes) {
            Node p = node.parent;
            if (p == null) continue;

            int i = px + originX + p.x + 13;
            int j = px + originX + p.x + 26 + 4;
            int k = py + originY + p.y + 13;
            int l = px + originX + node.x + 13;
            int m = py + originY + node.y + 13;

            if (border) {
                hLine(c, j, i, k - 1, color);
                hLine(c, j + 1, i, k, color);
                hLine(c, j, i, k + 1, color);
                hLine(c, l, j - 1, m - 1, color);
                hLine(c, l, j - 1, m, color);
                hLine(c, l, j - 1, m + 1, color);
                vLine(c, j - 1, m, k, color);
                vLine(c, j + 1, m, k, color);
            } else {
                hLine(c, j, i, k, color);
                hLine(c, l, j, m, color);
                vLine(c, j, m, k, color);
            }
        }
    }

    private void addWrapped(List<Line> out, Text text, int color) {
        for (OrderedText line : textRenderer.wrapLines(text, 180)) {
            out.add(new Line(line, color));
        }
    }

    /** Beschreibungsbox wie im Advancement-Menü: Titelleiste mit Symbol, darunter der Beschreibungstext. */
    private void drawTooltip(DrawContext c, Node node, int ax, int ay) {
        boolean done = obtained(node);
        Text title = node.type == null ? Text.translatable("levelstats.ui.title") : node.type.displayText();

        List<Line> lines = new ArrayList<>();
        if (node.type == null) {
            addWrapped(lines, Text.translatable("levelstats.info.root"), DESCRIPTION_GRAY);
        } else {
            StatType type = node.type;
            int level = LevelStatsClient.stats.get(type);
            addWrapped(lines, Text.translatable("levelstats.info." + type.id), DESCRIPTION_GRAY);
            addWrapped(lines, Text.translatable("levelstats.ui.level_long", level, type.maxLevel), 0xFFFFFFFF);
            addWrapped(lines, Text.translatable("levelstats.ui.now", type.describe(level)), 0xFFFFFF55);
            if (level >= type.maxLevel) {
                addWrapped(lines, Text.translatable("levelstats.ui.maxed"), 0xFF55FF55);
            } else {
                int goal = node.target < 0 ? level + 1 : Math.max(level + 1, node.target);
                goal = Math.min(goal, type.maxLevel);
                int cost = type.costBetween(level, goal);
                boolean affordable = available() >= cost;
                addWrapped(lines, Text.translatable("levelstats.ui.goal", goal, type.describe(goal)), 0xFF55FFFF);
                addWrapped(lines, Text.translatable("levelstats.ui.cost", cost), affordable ? 0xFF55FF55 : 0xFFFF5555);
            }
        }

        int maxLine = 0;
        for (Line line : lines) {
            maxLine = Math.max(maxLine, textRenderer.getWidth(line.text()));
        }
        int boxW = Math.max(Math.max(textRenderer.getWidth(title) + 42, maxLine + 14), 120);
        int bodyH = 32 + lines.size() * 9;

        // Wie im Original: zu weit rechts -> Box nach links, zu weit unten -> Beschreibung nach oben
        boolean flipped = ax + boxW + 26 >= width;
        boolean bodyUp = ay + bodyH > height - 4;
        int bx = flipped ? ax - boxW + 26 + 6 : ax;
        int bodyTop = bodyUp ? ay + 26 - bodyH : ay;

        c.drawGuiTexture(RenderPipelines.GUI_TEXTURED, TITLE_BOX, bx, bodyTop, boxW, bodyH);
        c.drawGuiTexture(RenderPipelines.GUI_TEXTURED, done ? BOX_OBTAINED : BOX_UNOBTAINED, bx, ay, boxW, 26);
        c.drawGuiTexture(RenderPipelines.GUI_TEXTURED, node.frame.sprite(done), ax + 3, ay, 26, 26);
        c.drawItem(new ItemStack(node.icon), ax + 8, ay + 5);

        c.drawTextWithShadow(textRenderer, title, flipped ? bx + 5 : ax + 32, ay + 9, 0xFFFFFFFF);

        int textY = (bodyUp ? bodyTop : ay + 26) + 3;
        for (Line line : lines) {
            c.drawTextWithShadow(textRenderer, line.text(), bx + 5, textY, line.color());
            textY += 9;
        }
    }
}
