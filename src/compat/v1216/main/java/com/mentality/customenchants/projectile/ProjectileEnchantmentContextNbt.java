package com.mentality.customenchants.projectile;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public final class ProjectileEnchantmentContextNbt {
    private ProjectileEnchantmentContextNbt() {}
    public static void save(CompoundTag tag, ProjectileEnchantmentContext context) { context.save(tag); }
    public static ProjectileEnchantmentContext load(CompoundTag tag) { return ProjectileEnchantmentContext.load(tag); }

    // Entity persistence from 1.21.6 uses ValueInput/Output. Keep exactly
    // the same on-disk child and keys as the old CompoundTag path.
    public static void save(ValueOutput parent, ProjectileEnchantmentContext context) {
        ValueOutput tag = parent.child(ProjectileEnchantmentContext.NBT_KEY);
        tag.putInt("version", ProjectileEnchantmentContext.SCHEMA_VERSION);
        tag.putInt("sky_rage", context.skyRage());
        tag.putInt("vulnerability", context.vulnerability());
        tag.putInt("shadow_blade", context.shadowBlade());
        tag.putInt("glow_strike", context.glowStrike());
        tag.putString("weapon_type", context.weaponType());
    }

    public static ProjectileEnchantmentContext load(ValueInput parent) {
        if (parent == null) return ProjectileEnchantmentContext.EMPTY;
        ValueInput tag = parent.childOrEmpty(ProjectileEnchantmentContext.NBT_KEY);
        if (tag.getIntOr("version", -1) != ProjectileEnchantmentContext.SCHEMA_VERSION) return ProjectileEnchantmentContext.EMPTY;
        return new ProjectileEnchantmentContext(tag.getIntOr("sky_rage", 0), tag.getIntOr("vulnerability", 0),
                tag.getIntOr("shadow_blade", 0), tag.getIntOr("glow_strike", 0), tag.getStringOr("weapon_type", "none"));
    }
}
