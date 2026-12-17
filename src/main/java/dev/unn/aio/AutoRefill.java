package dev.unn.aio;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/** Refills the selected hotbar slot after its last block was placed. Uses a single atomic SWAP, so items cannot be duplicated. */
public final class AutoRefill {
    private static ItemStack last = ItemStack.EMPTY;
    private static ItemStack pending = ItemStack.EMPTY;
    private static int slot = -1, delay, recentUse;

    public static void reset() {
        last = ItemStack.EMPTY;
        pending = ItemStack.EMPTY;
        slot = -1;
        recentUse = 0;
    }

    public static void tick(Minecraft mc) {
        Config cfg = Config.get();
        if (!cfg.autoRefill || mc.player == null || mc.gameMode == null || mc.gui.screen() != null
                || mc.player.containerMenu != mc.player.inventoryMenu) {
            reset();
            return;
        }
        Inventory inv = mc.player.getInventory();
        int selected = inv.getSelectedSlot();
        ItemStack now = inv.getItem(selected);
        if (mc.options.keyUse.isDown()) recentUse = 10;
        else if (recentUse > 0) recentUse--;

        if (selected != slot) {
            pending = ItemStack.EMPTY;
        } else if (now.isEmpty() && last.getItem() instanceof BlockItem && last.getCount() == 1
                && recentUse > 0 && !mc.options.keyDrop.isDown()) {
            pending = last.copy();
            delay = cfg.refillDelay;
        }
        slot = selected;
        last = now.copy();

        if (pending.isEmpty()) return;
        if (!now.isEmpty()) {
            pending = ItemStack.EMPTY;
            return;
        }
        if (delay-- > 0 || !mc.player.inventoryMenu.getCarried().isEmpty()) return;

        int source = find(inv, pending, 9, 36);
        if (source < 0 && cfg.refillFromHotbar) source = find(inv, pending, 0, 9);
        if (source < 0) {
            Hud.notify("Нет запасных блоков: " + pending.getHoverName().getString());
        } else {
            int menuSlot = source < 9 ? 36 + source : source;
            mc.gameMode.handleContainerInput(mc.player.inventoryMenu.containerId, menuSlot, selected, ContainerInput.SWAP, mc.player);
        }
        pending = ItemStack.EMPTY;
    }

    private static int find(Inventory inv, ItemStack wanted, int from, int to) {
        for (int i = from; i < to; i++) {
            if (ItemStack.isSameItemSameComponents(inv.getItem(i), wanted)) return i;
        }
        return -1;
    }
}
