package com.mentality.customenchants.projectile;

import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** Verify the actual new native entity persistence API preserves the old on-disk schema. */
class ProjectileValueIoTest {
    private static ValueInput input(CompoundTag tag) {
        return TagValueInput.create(ProblemReporter.DISCARDING, RegistryAccess.EMPTY, tag);
    }

    @Test
    void valueOutputMatchesExactLegacyNbtAndBothReadersUnderstandIt() {
        var original = new ProjectileEnchantmentContext(-4, 9, 2, 1, "trident");
        CompoundTag legacy = new CompoundTag();
        ProjectileEnchantmentContextNbt.save(legacy, original);
        TagValueOutput output = TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
        ProjectileEnchantmentContextNbt.save(output, original);
        CompoundTag nativeTag = output.buildResult();
        assertEquals(legacy, nativeTag, "Native ValueOutput must retain exact old key names, types and values");
        assertEquals(original, ProjectileEnchantmentContextNbt.load(input(nativeTag)));
        assertEquals(original, ProjectileEnchantmentContextNbt.load(input(legacy)));
        assertEquals(original, ProjectileEnchantmentContextNbt.load(nativeTag));
    }

    @Test
    void missingWrongTypeOrUnknownSchemaFailsClosed() {
        assertSame(ProjectileEnchantmentContext.EMPTY, ProjectileEnchantmentContextNbt.load(input(new CompoundTag())));
        CompoundTag malformed = new CompoundTag();
        malformed.putString(ProjectileEnchantmentContext.NBT_KEY, "not a compound");
        assertSame(ProjectileEnchantmentContext.EMPTY, ProjectileEnchantmentContextNbt.load(input(malformed)));
        CompoundTag parent = new CompoundTag();
        CompoundTag unknown = new CompoundTag();
        unknown.putInt("version", 999);
        unknown.putInt("sky_rage", 3);
        parent.put(ProjectileEnchantmentContext.NBT_KEY, unknown);
        assertSame(ProjectileEnchantmentContext.EMPTY, ProjectileEnchantmentContextNbt.load(input(parent)));
    }

    @Test
    void olderSchemaFieldsDefaultAndClampExactlyAsCompoundReader() {
        CompoundTag parent = new CompoundTag();
        CompoundTag child = new CompoundTag();
        child.putInt("version", ProjectileEnchantmentContext.SCHEMA_VERSION);
        child.putInt("sky_rage", -9);
        child.putInt("shadow_blade", 20);
        child.putString("weapon_type", "invalid");
        parent.put(ProjectileEnchantmentContext.NBT_KEY, child);
        var expected = new ProjectileEnchantmentContext(0, 0, 3, 0, "none");
        assertEquals(expected, ProjectileEnchantmentContextNbt.load(input(parent)));
        assertEquals(expected, ProjectileEnchantmentContextNbt.load(parent));
        // Valid but sparse version-1 records also retain the exact historical defaults.
        CompoundTag sparseParent = new CompoundTag();
        CompoundTag sparse = new CompoundTag();
        sparse.putInt("version", ProjectileEnchantmentContext.SCHEMA_VERSION);
        sparseParent.put(ProjectileEnchantmentContext.NBT_KEY, sparse);
        assertEquals(ProjectileEnchantmentContext.EMPTY, ProjectileEnchantmentContextNbt.load(input(sparseParent)));
        assertEquals(ProjectileEnchantmentContext.EMPTY, ProjectileEnchantmentContextNbt.load(sparseParent));
    }
}
