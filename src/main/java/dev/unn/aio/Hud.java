package dev.unn.aio;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class Hud {
    private static String message = "";
    private static long until;

    public static void notify(String text) {
        message = text;
        until = System.currentTimeMillis() + 2500;
    }

    public static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.hud.isHidden()) return;
        if (Scanner.nearestLava >= 0 && Config.get().lavaFinder && Config.get().lavaWarning) {
            boolean blink = System.currentTimeMillis() / 300 % 2 == 0;
            box(g, mc, String.format("⚠ ЛАВА РЯДОМ: %.1f м ⚠", Scanner.nearestLava), 30, blink ? 0xE0C02000 : 0xE0701000);
        }
        if (System.currentTimeMillis() < until) box(g, mc, message, 52, 0xD0101218);
    }

    private static void box(GuiGraphicsExtractor g, Minecraft mc, String text, int y, int color) {
        int w = mc.font.width(text) + 16;
        int x = (g.guiWidth() - w) / 2;
        g.fill(x, y, x + w, y + 18, color);
        g.text(mc.font, text, x + 8, y + 5, 0xFFFFFFFF, true);
    }
}
