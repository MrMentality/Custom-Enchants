package com.mentality.customenchants.gametest;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;

/** Native hook probe for the real Tether Master retrieval test. */
final class FishingHookFixture extends FishingHook {
    // 1.21.2/1.21.3 vanilla FishingRodItem.use passes the actual rod as its
    // fifth constructor argument. No invented weapon, owner, luck or lure.
    FishingHookFixture(Player owner, ServerLevel level, ItemStack rod) {
        super(owner, level, 0, 0, rod);
    }

    void catchEntity(Entity target) { super.onHitEntity(new EntityHitResult(target)); }
}
