package com.mentality.customenchants.magnet;

import com.mentality.customenchants.mixin.ItemEntityOwnershipAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/** Ownership and eligibility policy applied before using vanilla ItemEntity pickup. */
public final class MagnetPickupPolicy {
    public static final int FOREIGN_OWNERSHIP_WINDOW_TICKS = 6_000;

    private MagnetPickupPolicy() {
    }

    public static boolean eligible(ItemEntity item, Player player, double radius) {
        if (item == null || player == null || item.level() != player.level()
                || !item.isAlive() || item.getItem().isEmpty() || item.hasPickUpDelay()
                || !Double.isFinite(radius) || radius < 0.0D
                || !Double.isFinite(item.distanceToSqr(player))
                || item.distanceToSqr(player) > radius * radius) return false;

        UUID thrower = item instanceof ItemEntityOwnershipAccessor accessor
                ? accessor.customEnchants$getThrowerUuid() : null;
        return foreignThrowerAllowed(thrower, player.getUUID(), item.getAge());
    }

    /** Eligibility for a drop from the currently scoped block break. */
    public static boolean eligibleCurrentDrop(ItemEntity item, Player player, double radius) {
        return eligibleCurrentDrop(item, player, radius, null);
    }

    /**
     * A native Lumberjack secondary block drop may exceed ordinary player
     * radius, but only with the exact current claimed block position. Vanilla
     * popResource places logs within that block. Other provenance-free or
     * custom distant emissions are not entitled to the exception.
     */
    public static boolean eligibleCurrentDrop(ItemEntity item, Player player, double radius,
                                              BlockPos lumberjackPosition) {
        if (item == null || player == null || item.level() != player.level()
                || !item.isAlive() || item.getItem().isEmpty()
                || !Double.isFinite(radius) || radius < 0.0D
                || !Double.isFinite(item.distanceToSqr(player))) return false;
        boolean exactTreeEmission = lumberjackPosition != null
                && lumberjackPosition.equals(BlockPos.containing(item.position()));
        if (!exactTreeEmission && item.distanceToSqr(player) > radius * radius) return false;
        UUID thrower = item instanceof ItemEntityOwnershipAccessor accessor
                ? accessor.customEnchants$getThrowerUuid() : null;
        return thrower == null || thrower.equals(player.getUUID());
    }

    public static boolean foreignThrowerAllowed(UUID thrower, UUID player, int age) {
        if (thrower == null || thrower.equals(player)) return true;
        return age >= FOREIGN_OWNERSHIP_WINDOW_TICKS;
    }
}
