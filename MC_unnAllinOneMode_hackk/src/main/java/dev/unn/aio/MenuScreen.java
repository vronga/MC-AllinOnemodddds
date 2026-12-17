package dev.unn.aio;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.*;
import java.util.function.*;

/** Dark card-based menu drawn entirely by the mod. */
public final class MenuScreen extends Screen {
    private static final String[] TABS = {"Visuals", "Auto Refill", "Durability Guard"};
    private static final int ACCENT = 0xFF7C6CFF, ROW = 24;

    private interface Row {
        String label();
        void draw(GuiGraphicsExtractor g, int x, int y, int w);
        default void click(double mx, int x, int w) {}
        default void drag(double mx, int x, int w) {}
    }

    private static int tab;
    private final List<Row> rows = new ArrayList<>();
    private final float[] hover = new float[128];
    private double scroll;
    private Row dragging;
    private IntConsumer capture;
    private Ore editing;
    private boolean editLava;

    public MenuScreen() {
        super(Component.literal("MC_unnAllinOneMode_hackk"));
    }

    @Override
    protected void init() {
        build();
    }

    private int panelW() { return Math.min(360, width - 16); }
    private int left() { return (width - panelW()) / 2; }
    private int top() { return 58; }
    private int bottom() { return height - 12; }

    private void build() {
        rows.clear();
        Config c = Config.get();
        if (tab == 0) {
            toggle("Ore ESP", () -> c.oreEsp, v -> c.oreEsp = v);
            slider("Радиус руд", 8, 128, () -> c.oreRadius, v -> c.oreRadius = v);
            slider("Лимит рамок", 100, 5000, () -> c.maxBoxes, v -> c.maxBoxes = v);
            for (Ore o : Ore.values()) {
                toggle(o.title + "  [цвет ▸]", () -> c.oreEnabled.get(o.name()), v -> c.oreEnabled.put(o.name(), v),
                        () -> c.oreColors.get(o.name()), () -> { editing = editing == o ? null : o; build(); });
                if (editing == o) rgb(() -> c.oreColors.get(o.name()), v -> c.oreColors.put(o.name(), v));
            }
            toggle("Lava Finder", () -> c.lavaFinder, v -> c.lavaFinder = v,
                    () -> c.lavaColor, () -> { editLava = !editLava; build(); });
            if (editLava) rgb(() -> c.lavaColor, v -> c.lavaColor = v);
            slider("Радиус лавы", 8, 96, () -> c.lavaRadius, v -> c.lavaRadius = v);
            toggle("Предупреждение о лаве", () -> c.lavaWarning, v -> c.lavaWarning = v);
            slider("Дистанция предупреждения", 2, 16, () -> c.lavaWarnDistance, v -> c.lavaWarnDistance = v);
            key("Клавиша меню", () -> c.menuKey, v -> c.menuKey = v);
        } else if (tab == 1) {
            toggle("Auto Refill", () -> c.autoRefill, v -> c.autoRefill = v);
            toggle("Брать из других слотов хотбара", () -> c.refillFromHotbar, v -> c.refillFromHotbar = v);
            slider("Задержка (тики)", 0, 20, () -> c.refillDelay, v -> c.refillDelay = v);
        } else {
            toggle("Durability Guard", () -> c.guard, v -> c.guard = v);
            slider("Порог прочности", 1, 100, () -> c.guardThreshold, v -> c.guardThreshold = v);
            for (String s : DurabilityGuard.CATEGORIES) {
                toggle(s, () -> c.guardCategories.get(s), v -> c.guardCategories.put(s, v));
            }
            key("Модификатор (+ ЛКМ по предмету)", () -> c.modifierKey, v -> c.modifierKey = v);
            for (String id : new ArrayList<>(c.guardItems.keySet())) {
                toggle(id.replace("minecraft:", ""), () -> c.guardItems.getOrDefault(id, false), v -> c.guardItems.put(id, v));
            }
        }
    }

    private void toggle(String label, BooleanSupplier get, Consumer<Boolean> set) {
        toggle(label, get, set, null, null);
    }

    private void toggle(String label, BooleanSupplier get, Consumer<Boolean> set, IntSupplier swatch, Runnable expand) {
        rows.add(new Row() {
            public String label() { return label; }
            public void draw(GuiGraphicsExtractor g, int x, int y, int w) {
                boolean on = get.getAsBoolean();
                int sx = x + w - 34;
                g.fill(sx, y + 6, sx + 26, y + 16, on ? ACCENT : 0xFF3A3D48);
                int k = on ? sx + 17 : sx + 1;
                g.fill(k, y + 7, k + 8, y + 15, 0xFFFFFFFF);
                if (swatch != null) g.fill(sx - 18, y + 6, sx - 8, y + 16, 0xFF000000 | swatch.getAsInt());
            }
            public void click(double mx, int x, int w) {
                if (expand != null && mx < x + w - 40) expand.run();
                else set.accept(!get.getAsBoolean());
            }
        });
    }

    private void slider(String label, int min, int max, IntSupplier get, IntConsumer set) {
        rows.add(new Row() {
            public String label() { return label + ": " + get.getAsInt(); }
            public void draw(GuiGraphicsExtractor g, int x, int y, int w) {
                int sx = x + w - 108;
                int fill = (get.getAsInt() - min) * 100 / (max - min);
                g.fill(sx, y + 10, sx + 100, y + 12, 0xFF3A3D48);
                g.fill(sx, y + 10, sx + fill, y + 12, ACCENT);
                g.fill(sx + fill - 2, y + 6, sx + fill + 2, y + 16, 0xFFFFFFFF);
            }
            public void click(double mx, int x, int w) { drag(mx, x, w); }
            public void drag(double mx, int x, int w) {
                double t = Math.clamp((mx - (x + w - 108)) / 100.0, 0.0, 1.0);
                set.accept(min + (int) Math.round(t * (max - min)));
            }
        });
    }

    private void rgb(IntSupplier get, IntConsumer set) {
        String[] names = {"    R", "    G", "    B"};
        for (int i = 0; i < 3; i++) {
            int shift = 16 - i * 8;
            slider(names[i], 0, 255, () -> get.getAsInt() >> shift & 255,
                    v -> set.accept(get.getAsInt() & ~(255 << shift) | v << shift));
        }
    }

    private void key(String label, IntSupplier get, IntConsumer set) {
        rows.add(new Row() {
            public String label() { return label; }
            public void draw(GuiGraphicsExtractor g, int x, int y, int w) {
                String name = capture != null ? "нажмите клавишу..." : "код " + get.getAsInt();
                if (get.getAsInt() == 39 && capture == null) name = "' (Э)";
                if (get.getAsInt() == 342 && capture == null) name = "Левый Alt";
                g.text(font, name, x + w - 8 - font.width(name), y + 7, ACCENT, false);
            }
            public void click(double mx, int x, int w) { capture = set; }
        });
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        int x = left(), w = panelW();
        g.fill(0, 0, width, height, 0xA0050609);
        g.fill(x - 6, 8, x + w + 6, bottom() + 4, 0xF0111319);
        g.text(font, "MC_unnAllinOneMode_hackk", x + 2, 16, 0xFFFFFFFF, false);
        int tw = w / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            int tx = x + i * tw;
            boolean over = mx >= tx && mx < tx + tw && my >= 32 && my < 50;
            g.fill(tx + 2, 32, tx + tw - 2, 50, i == tab ? ACCENT : over ? 0xFF2A2D38 : 0xFF1B1E27);
            g.centeredText(font, TABS[i], tx + tw / 2, 37, 0xFFFFFFFF);
        }
        g.enableScissor(x, top(), x + w, bottom());
        for (int i = 0; i < rows.size(); i++) {
            int y = top() + i * ROW - (int) scroll;
            boolean over = mx >= x && mx < x + w && my >= y && my < y + ROW - 2 && my >= top() && my < bottom();
            int a = i % hover.length;
            hover[a] += ((over ? 1F : 0F) - hover[a]) * 0.25F; // smooth hover fade
            int v = (int) (hover[a] * 14);
            g.fill(x, y, x + w, y + ROW - 2, 0xFF000000 | (0x1B + v) << 16 | (0x1E + v) << 8 | (0x27 + v));
            if (hover[a] > 0.05F) g.fill(x, y, x + 2, y + ROW - 2, ACCENT);
            g.text(font, rows.get(i).label(), x + 9, y + 7, 0xFFE6E8EF, false);
            rows.get(i).draw(g, x, y, w);
        }
        g.disableScissor();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double mx = event.x(), my = event.y();
        int x = left(), w = panelW();
        if (event.button() != 0 || mx < x || mx >= x + w) return false;
        if (my >= 32 && my < 50) {
            tab = Math.min(TABS.length - 1, (int) ((mx - x) / (w / TABS.length)));
            scroll = 0;
            build();
            return true;
        }
        if (my < top() || my >= bottom()) return false;
        int i = (int) ((my - top() + scroll) / ROW);
        if (i >= 0 && i < rows.size()) {
            dragging = rows.get(i);
            dragging.click(mx, x, w);
        }
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging != null) dragging.drag(event.x(), left(), panelW());
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = null;
        Config.save();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll = Math.clamp(scroll - sy * ROW, 0, Math.max(0, rows.size() * ROW - (bottom() - top())));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (capture != null) {
            if (event.key() != 256) capture.accept(event.key()); // 256 = Escape cancels
            capture = null;
            return true;
        }
        if (event.key() == Config.get().menuKey) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void removed() {
        Config.save();
        Scanner.invalidate();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
