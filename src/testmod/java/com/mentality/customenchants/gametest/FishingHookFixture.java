package com.mentality.customenchants.gametest;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;

/** Native hook probe for the real Tether Master retrieval test. */
final class FishingHookFixture extends FishingHook {
    // Older and 1.21.4 native constructors obtain everything they need without
    // an explicit weapon stack. The fixture call still passes its actual rod.
    FishingHookFixture(Player owner, ServerLevel level, ItemStack rod) {
        super(owner, level, 0, 0);
    }

    void catchEntity(Entity target) { super.onHitEntity(new EntityHitResult(target)); }
}
