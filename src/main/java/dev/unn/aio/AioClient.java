package dev.unn.aio;

import com.mojang.blaze3d.platform.InputConstants;
import dev.unn.aio.mixin.ContainerScreenAccessor;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.inventory.Slot;

public final class AioClient implements ClientModInitializer {
    private boolean menuWasDown, comboWasDown;

    @Override
    public void onInitializeClient() {
        Config.get();
        DurabilityGuard.register();
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("mc_unnallinonemode_hackk", "hud"), Hud::render);
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> Scanner.render());
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(() -> {
            Scanner.reset();
            AutoRefill.reset();
            Config.save();
        }));
        ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
            if (!(screen instanceof AbstractContainerScreen<?>)) return;
            ContainerScreenAccessor access = (ContainerScreenAccessor) screen;
            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                Slot slot = access.aio$hoveredSlot();
                if (event.button() != 0 || !InputConstants.isKeyDown(mc.getWindow(), Config.get().modifierKey)
                        || slot == null || !slot.getItem().isDamageableItem()) return true;
                DurabilityGuard.toggle(slot.getItem());
                return false; // do not pick the item up
            });
            ScreenEvents.afterExtract(screen).register((s, g, mouseX, mouseY, delta) -> {
                if (!Config.get().guard) return;
                for (Slot slot : ((AbstractContainerScreen<?>) s).getMenu().slots) {
                    if (!DurabilityGuard.isProtected(slot.getItem())) continue;
                    int x = access.aio$leftPos() + slot.x, y = access.aio$topPos() + slot.y;
                    g.fill(x + 11, y, x + 16, y + 5, 0xFF000000);
                    g.fill(x + 12, y + 1, x + 15, y + 4, 0xFF3DFF8B);
                }
            });
        });
    }

    private void tick(Minecraft mc) {
        boolean inGame = mc.player != null && mc.level != null && mc.gui.screen() == null;

        boolean menu = inGame && InputConstants.isKeyDown(mc.getWindow(), Config.get().menuKey);
        if (menu && !menuWasDown) mc.gui.setScreen(new MenuScreen());
        menuWasDown = menu;

        boolean combo = inGame && mc.options.keyShift.isDown() && mc.options.keyUse.isDown()
                && mc.player.getMainHandItem().is(ItemTags.PICKAXES);
        if (combo && !comboWasDown) {
            Config cfg = Config.get();
            cfg.oreEsp = !cfg.oreEsp;
            Config.save();
            Scanner.invalidate();
            Hud.notify("Ore ESP: " + (cfg.oreEsp ? "включён" : "выключен"));
        }
        comboWasDown = combo;

        DurabilityGuard.tick(mc);
        AutoRefill.tick(mc);
        Scanner.tick(mc);
    }
}
