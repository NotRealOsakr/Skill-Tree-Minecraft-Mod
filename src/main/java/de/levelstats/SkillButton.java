package de.levelstats;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.ItemStack;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Flacher, goldumrandeter Knopf im Stil eines Skill-Knotens.
 * Hinweis: Innerhalb von ButtonWidget gibt es einen eigenen Typ namens "Text",
 * deshalb wird net.minecraft.text.Text hier immer vollständig ausgeschrieben.
 */
public class SkillButton extends ButtonWidget {

    private final Supplier<net.minecraft.text.Text> label;
    private final ItemStack icon;
    private final BooleanSupplier glowing;

    public SkillButton(int x, int y, int w, int h, Supplier<net.minecraft.text.Text> label, ItemStack icon,
                       BooleanSupplier glowing, PressAction onPress) {
        super(x, y, w, h, net.minecraft.text.Text.empty(), onPress, DEFAULT_NARRATION_SUPPLIER);
        this.label = label;
        this.icon = icon;
        this.glowing = glowing;
    }

    @Override
    public void drawIcon(DrawContext ctx, int mouseX, int mouseY, float delta) {
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        boolean hover = isHovered();
        boolean active = glowing.getAsBoolean();

        // Deckt den Standard-Knopf komplett ab
        int border = !active ? 0xFF4A4332 : hover ? 0xFFFFE9A0 : 0xFFC8A951;
        int inner = hover && active ? 0xFF2E2819 : 0xFF14110B;
        ctx.fill(x, y, x + w, y + h, border);
        ctx.fill(x + 1, y + 1, x + w - 1, y + h - 1, inner);

        if (icon != null) {
            ctx.drawItem(icon, x + (w - 16) / 2, y + (h - 16) / 2);
        }
        if (label != null) {
            net.minecraft.text.Text text = label.get();
            TextRenderer tr = MinecraftClient.getInstance().textRenderer;
            int color = active ? 0xFFE8E0C8 : 0xFF6E664F;
            ctx.drawTextWithShadow(tr, text, x + (w - tr.getWidth(text)) / 2, y + (h - 8) / 2, color);
        }
    }
}
