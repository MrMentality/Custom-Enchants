package com.mentality.customenchants.gametest;

import com.mentality.customenchants.config.ModConfig;
import com.mentality.customenchants.enchantment.ModEnchantments;
import com.mentality.customenchants.enchantment.SecondWindHandler;
import com.mentality.customenchants.enchantment.SkyRageEnchantment;
import com.mentality.customenchants.enchantment.TetherMasterEnchantment;
import com.mentality.customenchants.projectile.ProjectileEnchantmentContext;
import com.mentality.customenchants.projectile.ProjectileEnchantmentContextHolder;

import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;

import java.util.List;
import java.util.Comparator;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;
import java.util.UUID;

/** Actual server-world regressions for combat scope and tick lifecycle. */
public final class CombatRegressionGameTests implements FabricGameTest {
    private static final UUID OWNED_MODIFIER = UUID.fromString("b3f7c466-7c2a-4c3f-9e1a-1d2f3a4b5c6d");

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void secondWindKnockbackUsesRealTickDeadline(GameTestHelper helper) {
        ServerPlayer first = player(helper);
        ServerPlayer refreshed = player(helper);
        AttributeInstance firstAttr = first.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        AttributeInstance refreshedAttr = refreshed.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        AttributeModifier foreign = new AttributeModifier(UUID.fromString("1e39e40f-4e8d-4c33-9dcf-2ac550403d67"), "fixture", 0.25, AttributeModifier.Operation.ADD_VALUE);
        firstAttr.addTransientModifier(foreign);
        refreshedAttr.addTransientModifier(foreign);
        helper.assertTrue(!first.isCreative() && !first.isSpectator() && first.isAlive(),
                "fixture must be a living survival ServerPlayer");
        long start = helper.getLevel().getServer().getTickCount();
        beginKnockback(first, start, 8);
        beginKnockback(refreshed, start, 5);
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(firstAttr.getModifier(OWNED_MODIFIER) != null,
                    "real server work queue must not remove immunity before its deadline");
            beginKnockback(refreshed, helper.getLevel().getServer().getTickCount(), 8);
        });
        helper.runAfterDelay(6, () -> {
            helper.assertTrue(firstAttr.getModifier(OWNED_MODIFIER) != null
                            && refreshedAttr.getModifier(OWNED_MODIFIER) != null,
                    "neither initial nor refreshed immunity may disappear early");
        });
        helper.runAfterDelay(9, () -> {
            try {
                helper.assertTrue(firstAttr.getModifier(OWNED_MODIFIER) == null,
                        "the first real tick deadline must remove the owned modifier");
                helper.assertTrue(refreshedAttr.getModifier(OWNED_MODIFIER) != null,
                        "the original deadline must not remove refreshed immunity");
                SecondWindHandler.clear(refreshed.getUUID());
                helper.assertTrue(refreshedAttr.getModifier(OWNED_MODIFIER) == null,
                        "disconnect/clear must remove the owned modifier immediately");
                helper.assertTrue(Math.abs(firstAttr.getValue()-0.25)<1e-6
                                && Math.abs(refreshedAttr.getValue()-0.25)<1e-6,
                        "unrelated transient knockback resistance must survive both cleanup paths");
                helper.succeed();
            } finally {
                SecondWindHandler.clear(first.getUUID());
                SecondWindHandler.clear(refreshed.getUUID());
            }
        });
    }

    // Invoke the exact activation routine; expiry is exercised by the real registered END_SERVER_TICK.
    private static void beginKnockback(ServerPlayer player, long tick, int duration) {
        try {
            Method method = SecondWindHandler.class.getDeclaredMethod("beginKnockback", ServerPlayer.class, long.class, int.class);
            method.setAccessible(true);
            method.invoke(null, player, tick, duration);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void tetherMasterOnlyAugmentsSuccessfulVanillaPull(GameTestHelper helper) {
        ServerPlayer owner = player(helper);
        ServerLevel level = helper.getLevel();
        Pig caught = helper.spawn(EntityType.PIG, new BlockPos(2, 2, 1));
        ItemStack rod = new ItemStack(Items.FISHING_ROD);
        rod.enchant(ModEnchantments.TETHER_MASTER, 3);
        owner.setItemSlot(EquipmentSlot.MAINHAND, rod);
        Vec3 origin = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1,2,1)));
        owner.setPos(origin);
        caught.setPos(origin.add(4,0,0));
        Vec3 initial = new Vec3(0.20,0.10,0.30);
        caught.setDeltaMovement(initial);
        HookProbe valid = new HookProbe(owner, level);
        valid.setPos(caught.position());
        valid.catchEntity(caught);
        int wear = valid.retrieve(rod);
        double bonus = TetherMasterEnchantment.getPullMultiplier(3) - 1.0;
        Vec3 expected = initial.add(-0.4*(1.0+bonus), 0.1*bonus, 0);
        helper.assertTrue(wear == 5 && caught.getDeltaMovement().distanceToSqr(expected) < 1e-10,
                "valid retrieval must preserve native + historical bonus motion, actual="+caught.getDeltaMovement());
        caught.setDeltaMovement(initial);
        HookProbe invalid = new HookProbe(owner, level);
        invalid.setPos(caught.position());
        invalid.catchEntity(caught);
        owner.setPos(origin.add(40,0,0));
        helper.assertTrue(invalid.retrieve(rod) == 0, "fixture must trigger vanilla rejected retrieval");
        helper.assertTrue(caught.getDeltaMovement().equals(initial),
                "rejected native retrieval must not change caught entity velocity");
        helper.succeed();
    }

    private static final class HookProbe extends FishingHook {
        HookProbe(Player owner, ServerLevel level) { super(owner, level, 0, 0); }
        void catchEntity(Entity target) { super.onHitEntity(new EntityHitResult(target)); }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void skyRageRespectsActualRoofAndOpenTopFace(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer owner = player(helper);
        BlockPos floor = helper.absolutePos(new BlockPos(1,20,1));
        BlockPos roof = floor.above(4);
        var oldFloor = level.getBlockState(floor);
        var oldRoof = level.getBlockState(roof);
        float rain = level.getRainLevel(1.0F);
        float thunder = level.getThunderLevel(1.0F);
        boolean enabled = ModConfig.get().skyRageEnabled;
        var zone = new AABB(floor).inflate(8);
        try {
            level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(roof, Blocks.STONE.defaultBlockState());
            level.setRainLevel(1.0F);
            level.setThunderLevel(1.0F);
            ModConfig.get().skyRageEnabled = true;
            helper.assertTrue(level.isThundering() && level.isRainingAt(roof.above())
                            && !level.isRainingAt(floor.above()),
                    "fixture requires exposed rainy top and roof-hidden lower impact");
            // Select a deterministic seed whose first level RNG draw is a successful III proc.
            long seed = 0;
            boolean found = false;
            for (int i = 0; i < 256; i++) {
                // Consecutive small LegacyRandomSource seeds yield strongly
                // correlated first floats. Spread the bounded deterministic seeds.
                seed = i * 0x9E3779B97F4A7C15L;
                level.getRandom().setSeed(seed);
                if (level.getRandom().nextFloat() < SkyRageEnchantment.getChance(3)) {
                    found = true;
                    break;
                }
            }
            helper.assertTrue(found, "fixture needs qualifying deterministic roll");
            shootAtTop(owner, level, floor, seed);
            helper.assertTrue(!SkyRageEnchantment.lastLightningTime.containsKey(owner.getUUID())
                            && level.getEntitiesOfClass(LightningBolt.class, zone).isEmpty(),
                    "a roof-hidden block impact must not spawn lightning or consume cooldown");
            shootAtTop(owner, level, roof, seed);
            helper.assertTrue(SkyRageEnchantment.lastLightningTime.containsKey(owner.getUUID())
                            && level.getEntitiesOfClass(LightningBolt.class, zone).size() == 1,
                    "equivalent exposed top-face impact during thunder must trigger the qualifying proc");
            helper.succeed();
        } finally {
            level.getEntitiesOfClass(LightningBolt.class, zone).forEach(Entity::discard);
            SkyRageEnchantment.clear(owner.getUUID());
            level.setBlockAndUpdate(floor, oldFloor);
            level.setBlockAndUpdate(roof, oldRoof);
            level.setRainLevel(rain);
            level.setThunderLevel(thunder);
            ModConfig.get().skyRageEnabled = enabled;
        }
    }

    private static void shootAtTop(ServerPlayer owner, ServerLevel level, BlockPos block, long seed) {
        ArrowProbe arrow = new ArrowProbe(level);
        Vec3 hit = Vec3.atCenterOf(block).add(0,0.5,0);
        arrow.setPos(hit.add(0,0.5,0));
        arrow.setOwner(owner);
        arrow.setDeltaMovement(new Vec3(0,-1,0));
        ((ProjectileEnchantmentContextHolder)(Object)arrow).customEnchants$setProjectileContext(
                new ProjectileEnchantmentContext(3,0,0,0,"bow"));
        // Reset after construction, immediately before native hit dispatch.
        level.getRandom().setSeed(seed);
        arrow.hit(new BlockHitResult(hit, Direction.UP, block, false));
    }

    private static final class ArrowProbe extends Arrow {
        ArrowProbe(ServerLevel level) { super(EntityType.ARROW, level); }
        void hit(BlockHitResult hit) { super.onHitBlock(hit); }
        // Audio has no bearing on lightning eligibility; suppress sound packet
        // seed consumption so the world RNG test roll is exact and repeatable.
        @Override public void playSound(net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {}
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void actualCrossbowLastDurabilityKeepsOnlyActualShotContext(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        owner.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 2, 2))));
        AABB zone = owner.getBoundingBox().inflate(4);
        ProjectileEnchantmentContext expected = new ProjectileEnchantmentContext(3, 2, 0, 0, "crossbow");
        helper.assertTrue(!owner.isCreative() && !owner.isSpectator(), "Must exercise native survival durability");
        try {
            for (boolean lastDurability : List.of(false, true)) {
                ItemStack weapon = new ItemStack(Items.CROSSBOW);
                weapon.enchant(ModEnchantments.SKY_RAGE, 3);
                weapon.enchant(ModEnchantments.VULNERABILITY, 2);
                weapon.enchant(Enchantments.MULTISHOT, 1);
                // Install the exact native charged-ammo component; shooting, per-shot wear,
                // construction, context attachment and entity addition use vanilla code.
                weapon.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(List.of(
                        new ItemStack(Items.ARROW), new ItemStack(Items.ARROW), new ItemStack(Items.ARROW))));
                if (lastDurability) weapon.setDamageValue(weapon.getMaxDamage() - 1);
                owner.setItemInHand(InteractionHand.MAIN_HAND, weapon);
                ((CrossbowItem) Items.CROSSBOW).performShooting(level, owner, InteractionHand.MAIN_HAND,
                        weapon, 3.15f, 0.0f, null);

                var arrows = level.getEntitiesOfClass(Arrow.class, zone).stream()
                        .filter(arrow -> arrow.getOwner() == owner).sorted(Comparator.comparingInt(Entity::getId)).toList();
                helper.assertTrue(arrows.size() == 3, "Native charged multishot must still spawn three arrows");
                helper.assertTrue(expected.equals(((ProjectileEnchantmentContextHolder)(Object) arrows.getFirst())
                                .customEnchants$getProjectileContext()),
                        "First actual shot must keep its pre-wear enchantment context even when it breaks the crossbow");
                for (Arrow arrow : arrows.subList(1, arrows.size())) {
                    var context = ((ProjectileEnchantmentContextHolder)(Object) arrow).customEnchants$getProjectileContext();
                    helper.assertTrue((lastDurability ? ProjectileEnchantmentContext.EMPTY : expected).equals(context),
                            "Later native shots must not inherit context from an already broken weapon");
                }
                helper.assertTrue(lastDurability ? weapon.isEmpty() : weapon.getDamageValue() == 3,
                        "Native per-projectile durability behavior must remain unchanged");
                arrows.forEach(Entity::discard);
            }

            ItemStack rocketCrossbow = new ItemStack(Items.CROSSBOW);
            rocketCrossbow.enchant(ModEnchantments.SKY_RAGE, 3);
            rocketCrossbow.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(new ItemStack(Items.FIREWORK_ROCKET)));
            owner.setItemInHand(InteractionHand.MAIN_HAND, rocketCrossbow);
            ((CrossbowItem) Items.CROSSBOW).performShooting(level, owner, InteractionHand.MAIN_HAND,
                    rocketCrossbow, 1.6f, 0.0f, null);
            var rockets = level.getEntitiesOfClass(FireworkRocketEntity.class, zone).stream()
                    .filter(rocket -> rocket.getOwner() == owner).toList();
            helper.assertTrue(rockets.size() == 1 && !(rockets.getFirst() instanceof ProjectileEnchantmentContextHolder),
                    "Rocket must remain a native projectile without arrow enchantment context");
            helper.succeed();
        } finally {
            level.getEntitiesOfClass(Arrow.class, zone).stream().filter(arrow -> arrow.getOwner() == owner).forEach(Entity::discard);
            level.getEntitiesOfClass(FireworkRocketEntity.class, zone).stream().filter(rocket -> rocket.getOwner() == owner).forEach(Entity::discard);
        }
    }

    private static ServerPlayer player(GameTestHelper helper) {
        ServerLevel level=helper.getLevel();
        UUID uuid=UUID.randomUUID();
        GameProfile profile=new GameProfile(uuid, "ce-combat-"+uuid.toString().substring(0,6));
        ServerPlayer player = GameTestCompat.createPlayer(level.getServer(), level, profile);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1,2,1))));
        return player;
    }
}
