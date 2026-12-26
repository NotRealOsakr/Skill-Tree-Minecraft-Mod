package de.levelstats;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;

/**
 * Unsichtbarer Knopf, der nur das Klicken übernimmt. Das Aussehen (Rahmen, Symbol) zeichnet der SkillScreen selbst,
 * damit es genau wie im Advancement-Menü von Minecraft aussieht.
 * Hinweis: Innerhalb von ButtonWidget gibt es einen eigenen Typ namens "Text",
 * deshalb wird net.minecraft.text.Text hier vollständig ausgeschrieben.
 */
public class HitButton extends ButtonWidget {

    public HitButton(int x, int y, int w, int h, PressAction onPress) {
        super(x, y, w, h, net.minecraft.text.Text.empty(), onPress, DEFAULT_NARRATION_SUPPLIER);
        setAlpha(0.0f); // der Standard-Knopf-Hintergrund bleibt dadurch unsichtbar
    }

    @Override
    public void drawIcon(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // bewusst leer
    }
}
