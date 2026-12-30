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
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.LevelHeightAccessor;

import java.util.Optional;
import java.util.Set;

/** Exact 1.21/1.21.1 native API calls, with no gameplay policy. */
public final class NativeApi {
    private NativeApi() {}

    public static Optional<Holder.Reference<Enchantment>> resolveEnchantment(RegistryAccess access, ResourceKey<Enchantment> key) {
        return access.registryOrThrow(Registries.ENCHANTMENT).getHolder(key);
    }

    public static RecipeManager recipeManager(ServerLevel level) { return level.getRecipeManager(); }

    public static ItemStack createBook(EnchantmentInstance instance) { return EnchantedBookItem.createForEnchantment(instance); }

    public static void scheduleTickTask(MinecraftServer server, TickTask task) { server.tell(task); }

    public static LightningBolt createLightning(ServerLevel level) { return EntityType.LIGHTNING_BOLT.create(level); }

    public static int minBuildHeight(LevelHeightAccessor level) { return level.getMinBuildHeight(); }
    public static int maxBuildHeightExclusive(LevelHeightAccessor level) { return level.getMaxBuildHeight(); }

    public static void teleport(ServerPlayer player, ServerLevel level, double x, double y, double z, float yaw, float pitch) {
        player.teleportTo(level, x, y, z, Set.of(), yaw, pitch);
    }
}
