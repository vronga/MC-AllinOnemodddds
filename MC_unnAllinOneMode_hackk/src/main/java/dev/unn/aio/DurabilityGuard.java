package dev.unn.aio;

import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.fabricmc.fabric.api.event.player.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.List;

public final class DurabilityGuard {
    public static final List<String> CATEGORIES = List.of("Кирки", "Топоры", "Лопаты", "Мотыги", "Мечи", "Прочее");
    private static int warnCooldown;

    private static String category(ItemStack s) {
        if (s.is(ItemTags.PICKAXES)) return CATEGORIES.get(0);
        if (s.is(ItemTags.AXES)) return CATEGORIES.get(1);
        if (s.is(ItemTags.SHOVELS)) return CATEGORIES.get(2);
        if (s.is(ItemTags.HOES)) return CATEGORIES.get(3);
        if (s.is(ItemTags.SWORDS)) return CATEGORIES.get(4);
        return CATEGORIES.get(5);
    }

    private static String id(ItemStack s) {
        return BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
    }

    public static boolean isProtected(ItemStack s) {
        if (s.isEmpty() || !s.isDamageableItem()) return false;
        Boolean own = Config.get().guardItems.get(id(s));
        return own != null ? own : Config.get().guardCategories.get(category(s));
    }

    public static void toggle(ItemStack s) {
        boolean value = !isProtected(s);
        Config.get().guardItems.put(id(s), value);
        Config.save();
        Hud.notify(s.getHoverName().getString() + (value ? ": защита включена" : ": защита выключена"));
    }

    private static boolean critical(ItemStack s) {
        return Config.get().guard && isProtected(s)
                && s.getMaxDamage() - s.getDamageValue() <= Config.get().guardThreshold;
    }

    private static void warn(String text) {
        if (warnCooldown > 0) return;
        warnCooldown = 40;
        Hud.notify(text);
    }

    public static void tick(Minecraft mc) {
        if (warnCooldown > 0) warnCooldown--;
        if (mc.player == null || mc.gameMode == null || mc.gui.screen() != null
                || mc.player.containerMenu != mc.player.inventoryMenu
                || !mc.player.inventoryMenu.getCarried().isEmpty()) return;
        var inv = mc.player.getInventory();
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = mc.player.getItemInHand(hand);
            if (!critical(stack)) continue;
            int free = -1;
            for (int i = 9; i < 36; i++) {
                if (inv.getItem(i).isEmpty()) {
                    free = i;
                    break;
                }
            }
            if (free < 0) {
                warn("Нет места! Использование заблокировано: " + stack.getHoverName().getString());
                continue;
            }
            // button 0..8 = hotbar slot, 40 = offhand
            int button = hand == InteractionHand.MAIN_HAND ? inv.getSelectedSlot() : 40;
            Hud.notify("Убран изношенный предмет: " + stack.getHoverName().getString());
            mc.gameMode.handleContainerInput(mc.player.inventoryMenu.containerId, free, button, ContainerInput.SWAP, mc.player);
            return;
        }
    }

    private static InteractionResult check(Player player, Level level, InteractionHand hand) {
        if (!level.isClientSide() || !critical(player.getItemInHand(hand))) return InteractionResult.PASS;
        warn("Предмет почти сломан, использование заблокировано");
        return InteractionResult.FAIL;
    }

    public static void register() {
        UseItemCallback.EVENT.register((player, level, hand) -> check(player, level, hand));
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> check(player, level, hand));
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> check(player, level, hand));
        AttackBlockCallback.EVENT.register((player, level, hand, pos, dir) -> check(player, level, hand));
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> check(player, level, hand));
        ClientPreAttackCallback.EVENT.register((mc, player, clicks) -> {
            if (!critical(player.getMainHandItem())) return false;
            warn("Предмет почти сломан, использование заблокировано");
            return true;
        });
    }
}
