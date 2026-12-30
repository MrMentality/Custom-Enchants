package com.mentality.customenchants.enchantment;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import java.util.Optional;

/** Minecraft 1.20.1 RecipeManager returns the recipe itself. */
final class SmeltingLookup {
    private SmeltingLookup() {}

    static ItemStack resolve(ServerLevel level, ItemStack input) {
        SimpleContainer recipeInput = new SimpleContainer(input.copy());
        Optional<SmeltingRecipe> recipe = level.getRecipeManager()
                .getRecipeFor(RecipeType.SMELTING, recipeInput, level);
        return recipe.map(value -> value.assemble(recipeInput, level.registryAccess()))
                .orElse(ItemStack.EMPTY);
    }
}
