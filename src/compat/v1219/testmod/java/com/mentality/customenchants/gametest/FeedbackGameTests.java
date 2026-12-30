package com.mentality.customenchants.gametest;

import com.mentality.customenchants.enchantment.EnchantmentAccess;
import com.mentality.customenchants.config.ModConfig;
import com.mentality.customenchants.enchantment.ModEnchantments;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

public final class FeedbackGameTests {
    @GameTest(structure = "fabric-gametest-api-v1:empty", maxTicks = 100)
    public void feedbackBlocksOnlyNewHarmfulEffectsWhileRaised(GameTestHelper helper) {
        Holder<Enchantment> feedback = EnchantmentAccess
                .resolve(ModEnchantments.FEEDBACK, helper.getLevel().registryAccess())
                .orElseThrow();

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        boolean poisonApplied = player.addEffect(new MobEffectInstance(MobEffects.POISON, 200));
        NativeGameTestAssertions.assertTrue(helper, poisonApplied && player.hasEffect(MobEffects.POISON),
                "fixture must begin with a pre-existing harmful effect");

        ItemStack shield = new ItemStack(Items.SHIELD);
        shield.enchant(feedback, 1);
        player.setItemInHand(InteractionHand.OFF_HAND, shield);
        player.startUsingItem(InteractionHand.OFF_HAND);

        helper.onEachTick(() -> {
            player.tick();
            if (!player.isBlocking()) return;

            MobEffectInstance existingPoison = player.getEffect(MobEffects.POISON);
            NativeGameTestAssertions.assertTrue(helper, existingPoison != null,
                    "raising Feedback must not remove a harmful effect that was already active");
            int poisonDuration = existingPoison.getDuration();
            int poisonAmplifier = existingPoison.getAmplifier();

            boolean sourceLessApplied = player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200));
            NativeGameTestAssertions.assertFalse(helper, sourceLessApplied,
                    "Feedback must reject a new source-less harmful effect while raised");
            NativeGameTestAssertions.assertFalse(helper, player.hasEffect(MobEffects.WEAKNESS),
                    "Weakness must not become active while Feedback is raised");

            boolean sourcedApplied = player.addEffect(new MobEffectInstance(MobEffects.WITHER, 200), player);
            NativeGameTestAssertions.assertFalse(helper, sourcedApplied,
                    "Feedback must reject a new sourced harmful effect while raised");
            NativeGameTestAssertions.assertFalse(helper, player.hasEffect(MobEffects.WITHER),
                    "Wither must not become active while Feedback is raised");

            // The alternate native effect-application entry must not bypass the raised shield.
            player.forceAddEffect(new MobEffectInstance(MobEffects.WITHER, 200), player);
            NativeGameTestAssertions.assertFalse(helper, player.hasEffect(MobEffects.WITHER),
                    "Feedback must reject a new forced harmful effect while raised");

            MobEffectInstance poisonAfterRejectedEffects = player.getEffect(MobEffects.POISON);
            NativeGameTestAssertions.assertTrue(helper, poisonAfterRejectedEffects != null,
                    "rejecting new harmful effects must not remove the pre-existing Poison");
            NativeGameTestAssertions.assertTrue(helper, poisonAfterRejectedEffects.getDuration() == poisonDuration,
                    "Feedback must not change the duration of a pre-existing harmful effect");
            NativeGameTestAssertions.assertTrue(helper, poisonAfterRejectedEffects.getAmplifier() == poisonAmplifier,
                    "Feedback must not change the amplifier of a pre-existing harmful effect");

            NativeGameTestAssertions.assertTrue(helper, MobEffects.REGENERATION.value().getCategory() == MobEffectCategory.BENEFICIAL,
                    "fixture must use a beneficial effect");
            boolean beneficialApplied = player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200));
            NativeGameTestAssertions.assertTrue(helper, beneficialApplied && player.hasEffect(MobEffects.REGENERATION),
                    "Feedback must not interfere with beneficial effects");

            NativeGameTestAssertions.assertTrue(helper, MobEffects.GLOWING.value().getCategory() == MobEffectCategory.NEUTRAL,
                    "fixture must use a neutral effect");
            boolean neutralApplied = player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200));
            NativeGameTestAssertions.assertTrue(helper, neutralApplied && player.hasEffect(MobEffects.GLOWING),
                    "Feedback must not interfere with neutral effects");

            helper.succeed();
        });
    }

    @GameTest(structure = "fabric-gametest-api-v1:empty", maxTicks = 100)
    public void feedbackCancelsActualInstantDamageWithoutTouchingExistingPoison(GameTestHelper helper) {
        var level = helper.getLevel();
        Holder<Enchantment> feedback = EnchantmentAccess
                .resolve(ModEnchantments.FEEDBACK, level.registryAccess())
                .orElseThrow();

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setHealth(player.getMaxHealth());
        boolean poisonApplied = player.addEffect(new MobEffectInstance(MobEffects.POISON, 200));
        NativeGameTestAssertions.assertTrue(helper, poisonApplied && player.hasEffect(MobEffects.POISON),
                "fixture must begin poisoned before the Feedback shield is raised");

        ItemStack shield = new ItemStack(Items.SHIELD);
        shield.enchant(feedback, 1);
        player.setItemInHand(InteractionHand.OFF_HAND, shield);
        player.startUsingItem(InteractionHand.OFF_HAND);

        LivingEntity potionSource = helper.spawn(EntityType.PIG, new BlockPos(1, 1, 1));

        helper.onEachTick(() -> {
            player.tick();
            if (!player.isBlocking()) return;

            MobEffectInstance poisonBeforeBlock = player.getEffect(MobEffects.POISON);
            NativeGameTestAssertions.assertTrue(helper, poisonBeforeBlock != null,
                    "pre-existing Poison must still exist after Feedback becomes active");
            int poisonDuration = poisonBeforeBlock.getDuration();
            int poisonAmplifier = poisonBeforeBlock.getAmplifier();

            float beforeHarming = player.getHealth();
            MobEffects.INSTANT_DAMAGE.value().applyInstantenousEffect(
                    level, potionSource, potionSource, player, 0, 1.0D);
            float afterHarming = player.getHealth();
            NativeGameTestAssertions.assertTrue(helper, afterHarming >= beforeHarming,
                    "Harming must not reduce health while Feedback is raised: before="
                            + beforeHarming + ", after=" + afterHarming);

            MobEffectInstance poisonAfterHarming = player.getEffect(MobEffects.POISON);
            NativeGameTestAssertions.assertTrue(helper, poisonAfterHarming != null,
                    "blocking Harming must not remove an already-active harmful effect");
            NativeGameTestAssertions.assertTrue(helper, poisonAfterHarming.getDuration() == poisonDuration,
                    "blocking Harming must not change existing Poison duration");
            NativeGameTestAssertions.assertTrue(helper, poisonAfterHarming.getAmplifier() == poisonAmplifier,
                    "blocking Harming must not change existing Poison amplifier");

            float beforeDirect = player.getHealth();
            DamageSource directMagic = level.damageSources().magic();
            NativeGameTestAssertions.assertTrue(helper, directMagic.is(DamageTypes.MAGIC),
                    "fixture must also exercise direct magic damage");
            boolean directApplied = player.hurtServer(level, directMagic, 6.0F);
            NativeGameTestAssertions.assertFalse(helper, directApplied,
                    "raised Feedback must cancel direct magic damage");
            NativeGameTestAssertions.assertTrue(helper, player.getHealth() >= beforeDirect,
                    "direct magic must not reduce health while Feedback is raised");

            MobEffectInstance poisonAfterDirectMagic = player.getEffect(MobEffects.POISON);
            NativeGameTestAssertions.assertTrue(helper, poisonAfterDirectMagic != null,
                    "blocking direct magic must not remove existing Poison");
            NativeGameTestAssertions.assertTrue(helper, poisonAfterDirectMagic.getDuration() == poisonDuration,
                    "blocking direct magic must not change existing Poison duration");
            NativeGameTestAssertions.assertTrue(helper, poisonAfterDirectMagic.getAmplifier() == poisonAmplifier,
                    "blocking direct magic must not change existing Poison amplifier");

            helper.succeed();
        });
    }

    @GameTest(structure = "fabric-gametest-api-v1:empty", maxTicks = 100)
    public void actualConfirmedShieldBlockTriggersGuardianGraceOnly(GameTestHelper helper) {
        var level = helper.getLevel();
        var guardian = EnchantmentAccess.resolve(ModEnchantments.GUARDIANS_GRACE, level.registryAccess())
                .orElseThrow();
        // Fresh, distinct survival defenders eliminate hurt cooldown and previous
        // shield-use state as explanations for the front/back comparison.
        Player front = helper.makeMockPlayer(GameType.SURVIVAL);
        Player back = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack frontShield = new ItemStack(Items.SHIELD);
        ItemStack backShield = new ItemStack(Items.SHIELD);
        frontShield.enchant(guardian, 1);
        backShield.enchant(guardian, 1);
        front.setItemInHand(InteractionHand.OFF_HAND, frontShield);
        back.setItemInHand(InteractionHand.OFF_HAND, backShield);
        front.startUsingItem(InteractionHand.OFF_HAND);
        back.startUsingItem(InteractionHand.OFF_HAND);

        LivingEntity attacker = helper.spawn(EntityType.PIG, new BlockPos(1, 1, 1));
        helper.onEachTick(() -> {
            front.tick();
            back.tick();
            if (!front.isBlocking() || !back.isBlocking()) return;
            Vec3 origin = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 4, 2)));
            front.setPos(origin);
            back.setPos(origin.add(4, 0, 0));
            for (Player defender : new Player[] {front, back}) {
                defender.setHealth(defender.getMaxHealth());
                defender.getFoodData().setFoodLevel(10);
                defender.setYRot(0.0F);
                defender.setYHeadRot(0.0F);
                defender.setXRot(0.0F);
            }
            NativeGameTestAssertions.assertTrue(helper, front.isBlocking() && back.isBlocking()
                            && !front.isCreative() && !back.isCreative(),
                    "both genuine survival shields must be raised before the native damage calls");

            var config = ModConfig.get();
            boolean oldEnabled = config.guardiansGraceEnabled;
            int oldChance = config.guardiansGraceChanceL1;
            try {
                config.guardiansGraceEnabled = true;
                config.guardiansGraceChanceL1 = 100;
                // Vanilla computes the horizontal angle from source position and actual
                // defender head rotation. Yaw zero looks toward +Z.
                attacker.setPos(front.position().add(0, 0, 2));
                float healthBeforeBlock = front.getHealth();
                int wearBeforeBlock = frontShield.getDamageValue();
                front.hurtServer(level, level.damageSources().mobAttack(attacker), 6.0F);
                NativeGameTestAssertions.assertTrue(helper, front.getHealth() == healthBeforeBlock
                                && frontShield.getDamageValue() > wearBeforeBlock,
                        "frontal native hit must be blocked and wear the actual shield");
                NativeGameTestAssertions.assertTrue(helper, front.getFoodData().getFoodLevel() == 11,
                        "confirmed native block must trigger level-I Guardian's Grace exactly once");

                attacker.setPos(back.position().add(0, 0, -2));
                float healthBeforeUnblocked = back.getHealth();
                int wearBeforeUnblocked = backShield.getDamageValue();
                boolean unblocked = back.hurtServer(level, level.damageSources().mobAttack(attacker), 6.0F);
                NativeGameTestAssertions.assertTrue(helper, unblocked && back.getHealth() < healthBeforeUnblocked
                                && backShield.getDamageValue() == wearBeforeUnblocked,
                        "rear native hit must bypass the raised shield, damage health, and not wear the shield");
                NativeGameTestAssertions.assertTrue(helper, back.getFoodData().getFoodLevel() == 10,
                        "raised shield without a confirmed native block must not trigger Guardian's Grace");
                helper.succeed();
            } finally {
                config.guardiansGraceEnabled = oldEnabled;
                config.guardiansGraceChanceL1 = oldChance;
                attacker.discard();
            }
        });
    }
}
