package com.mentality.customenchants.gametest;

import com.mentality.customenchants.enchantment.EnchantmentAccess;
import com.mentality.customenchants.enchantment.ModEnchantments;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameType;

import java.util.List;
import java.util.stream.Stream;

public final class SpearAcquisitionGameTests {
    @GameTest(structure = "fabric-gametest-api-v1:empty", maxTicks = 100)
    public void poisonBladePreservesDocumentedSpearSupport(GameTestHelper helper) {
        Holder<Enchantment> holder = EnchantmentAccess.resolve(ModEnchantments.POISON_BLADE,
                helper.getLevel().registryAccess()).orElseThrow();
        Enchantment enchantment = holder.value();
        for (String material : List.of("wooden", "stone", "iron", "golden", "diamond", "netherite", "copper")) {
            for (String kind : List.of("sword", "axe", "spear")) {
                String id = material + "_" + kind;
                Item item = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id));
                NativeGameTestAssertions.assertTrue(helper, item != Items.AIR, "Missing real vanilla item " + id);
                ItemStack stack = new ItemStack(item);
                NativeGameTestAssertions.assertTrue(helper, enchantment.isSupportedItem(stack) && enchantment.canEnchant(stack),
                        "Poison Blade supported-item parity (sword+axe+spear) violated for " + id);
                NativeGameTestAssertions.assertTrue(helper, enchantment.isPrimaryItem(stack) == kind.equals("sword"),
                        "Primary item parity (sword only) violated for " + id);
                NativeGameTestAssertions.assertTrue(helper, !EnchantmentHelper.getAvailableEnchantmentResults(11, stack, Stream.of(holder)).isEmpty()
                                == kind.equals("sword"),
                        "Level-based selection must retain sword-only primary applicability for " + id);
            }
        }
        NativeGameTestAssertions.assertTrue(helper, !EnchantmentHelper.getAvailableEnchantmentResults(11, new ItemStack(Items.BOOK), Stream.of(holder)).isEmpty(),
                "Poison Blade must remain available on enchanted books");
        // Both normal spear jabs (PiercingWeapon.attack) and kinetic contact simulation
        // dispatch through Player.stabAttack. Test the actual successful damage routine,
        // not an isolated enchantment hook; ray tracing/client input isn't asserted here.
        Player attacker = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack spear = new ItemStack(Items.IRON_SPEAR);
        spear.enchant(holder, 1);
        attacker.setItemInHand(InteractionHand.MAIN_HAND, spear);
        LivingEntity target = helper.spawn(EntityType.PIG, new BlockPos(1, 1, 1));
        float startingHealth = target.getHealth();
        NativeGameTestAssertions.assertTrue(helper, !target.hasEffect(MobEffects.POISON), "fresh target has no poison");
        boolean hit = attacker.stabAttack(EquipmentSlot.MAINHAND, target, 4.0F, true, false, false);
        NativeGameTestAssertions.assertTrue(helper, hit && target.getHealth() < startingHealth, "real spear stab must cause damage");
        NativeGameTestAssertions.assertTrue(helper, target.hasEffect(MobEffects.POISON), "documented enchanted spear must apply Poison Blade on the real stab damage path");
        attacker.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SPEAR));
        LivingEntity other = helper.spawn(EntityType.PIG, new BlockPos(2, 1, 2));
        float otherHealth = other.getHealth();
        NativeGameTestAssertions.assertTrue(helper, attacker.stabAttack(EquipmentSlot.MAINHAND, other, 4.0F, true, false, false)
                        && other.getHealth() < otherHealth && !other.hasEffect(MobEffects.POISON),
                "ordinary spear hit must not acquire poison");
        helper.succeed();
    }
}
