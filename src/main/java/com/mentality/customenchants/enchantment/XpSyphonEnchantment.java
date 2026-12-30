package com.mentality.customenchants.enchantment;

import com.mentality.customenchants.config.ModConfig;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.Enchantment;

public class XpSyphonEnchantment extends CompatibleEnchantment {

    public XpSyphonEnchantment() {
        super(EnchantmentProfile.Rarity.UNCOMMON, EnchantmentProfile.Category.WEAPON, 3, 1, 10, 15, new EquipmentSlot[]{EquipmentSlot.MAINHAND});
    }

    public static void applyXpSyphon(Player attacker, Entity target, int level) {
        if (!ModConfig.get().xpSyphonEnabled) return;
        if (!(target instanceof LivingEntity)) return;
        if (!(attacker.level() instanceof ServerLevel serverLevel)) return;

        if (!XpSyphonPolicy.triggers(level, serverLevel.getRandom().nextFloat())) return;

        // Drop XP orbs at the target's position (1/2/3 XP per level)
        serverLevel.addFreshEntity(new ExperienceOrb(
                serverLevel,
                target.getX(), target.getY() + 0.5, target.getZ(),
                XpSyphonPolicy.orbValue(level)
        ));
    }
}
