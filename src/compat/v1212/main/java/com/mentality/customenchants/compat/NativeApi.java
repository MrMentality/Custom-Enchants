package com.mentality.customenchants.compat;

import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.LevelHeightAccessor;

import java.util.Optional;
import java.util.Set;

/** Exact 1.21.2–1.21.4 native API equivalents (no gameplay policy). */
public final class NativeApi {
    private NativeApi() {}

    public static Optional<Holder.Reference<Enchantment>> resolveEnchantment(RegistryAccess access, ResourceKey<Enchantment> key) {
        return access.lookupOrThrow(Registries.ENCHANTMENT).get(key);
    }

    public static RecipeManager recipeManager(ServerLevel level) { return level.getServer().getRecipeManager(); }

    public static ItemStack createBook(EnchantmentInstance instance) { return EnchantmentHelper.createBook(instance); }

    public static void scheduleTickTask(MinecraftServer server, TickTask task) { server.schedule(task); }

    public static LightningBolt createLightning(ServerLevel level) { return EntityType.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED); }

    public static int minBuildHeight(LevelHeightAccessor level) { return level.getMinY(); }
    // getMaxY is inclusive in 1.21.2+, unlike the old exclusive getMaxBuildHeight.
    public static int maxBuildHeightExclusive(LevelHeightAccessor level) { return level.getMaxY() + 1; }

    public static void teleport(ServerPlayer player, ServerLevel level, double x, double y, double z, float yaw, float pitch) {
        // The new final flag resets the camera; the legacy call did not request that.
        player.teleportTo(level, x, y, z, Set.of(), yaw, pitch, false);
    }
}
