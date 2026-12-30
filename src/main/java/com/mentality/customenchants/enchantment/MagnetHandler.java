package com.mentality.customenchants.enchantment;

import com.mentality.customenchants.CustomEnchantsMod;
import com.mentality.customenchants.config.ModConfig;
import com.mentality.customenchants.magnet.MagnetBreakDropContext;
import com.mentality.customenchants.magnet.MagnetPickupPolicy;
import com.mentality.customenchants.mixin.ItemEntityPickupDelayAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

public final class MagnetHandler {
    private MagnetHandler() { }

    /**
     * Only the final entity emitted inside the actual block-drop pipeline is linked to this
     * mining action. Nearby items that appear later are NOT evidence of a current drop.
     * Never infer such a link from position, age, or an earlier snapshot of entity UUIDs.
     */
    public static void captureFinalSpawn(ServerLevel level, ItemEntity item) {
        MagnetBreakDropContext.Context context = MagnetBreakDropContext.current(level);
        if (context == null || !ModConfig.get().magnetEnabled
                || EnchantmentAccess.getLevel(context.tool(), ModEnchantments.MAGNET) <= 0) return;

        ServerPlayer player = context.player();
        // Native Block.popResource spawns inside the source block. Even inside the
        // exact child scope, a different-position item cannot gain the exception.
        boolean linkedFarLog = context.lumberjackChild() && new AABB(context.pos()).contains(item.position());
        if (item.isRemoved() || item.getItem().isEmpty() || item.level() != level
                || !MagnetPickupPolicy.eligibleCurrentDrop(item, player, ModConfig.get().magnetRadius, linkedFarLog)) return;
        int originalDelay = ((ItemEntityPickupDelayAccessor) item).customEnchants$getPickupDelay();
        ItemStack before = item.getItem().copy();
        item.setPickUpDelay(0);
        try {
            // Vanilla inventory insertion honors capacity, ownership and partial pickup.
            item.playerTouch(player);
        } finally {
            // An uncollected remainder is still a normal item; do not strip its delay.
            if (!item.isRemoved() && !item.getItem().isEmpty()) item.setPickUpDelay(originalDelay);
        }
        if (Boolean.getBoolean("customenchants.debug.magnet")) {
            CustomEnchantsMod.LOGGER.info("[Magnet debug] spawn capture block={} uuid={} stackBefore={} stackAfter={} removed={}",
                    context.pos(), item.getUUID(), before, item.getItem(), item.isRemoved());
        }
    }
}
