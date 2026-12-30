package com.mentality.customenchants.gametest;

import com.mentality.customenchants.enchantment.ModEnchantments;
import com.mentality.customenchants.enchantment.XpSyphonEnchantment;
import com.mentality.customenchants.enchantment.XpSyphonPolicy;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public final class LegacyMeleeDispatchGameTests implements FabricGameTest {
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void directAttackUsesActualMainhandOnceAndThrownUsesSnapshot(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        Vec3 origin = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1,2,1)));
        owner.setPos(origin);
        CountingPig main = target(level, origin);
        ItemStack glow = new ItemStack(Items.WOODEN_SWORD);
        glow.enchant(ModEnchantments.GLOW_STRIKE, 2);
        owner.setItemSlot(EquipmentSlot.MAINHAND, glow);
        owner.attack(main);
        helper.assertTrue(main.getHealth() < main.getMaxHealth() && main.glow == 1,
                "actual direct melee mainhand must apply once, count="+main.glow+" health="+main.getHealth());

        CountingPig off = target(level, origin);
        owner.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.WOODEN_SWORD));
        owner.setItemSlot(EquipmentSlot.OFFHAND, glow);
        owner.attack(off);
        helper.assertTrue(off.getHealth() < off.getMaxHealth() && off.glow == 0,
                "actual offhand enchant must not affect a mainhand attack, count="+off.glow);

        CountingPig thrown = target(level, origin);
        ItemStack poison = new ItemStack(Items.WOODEN_SWORD);
        poison.enchant(ModEnchantments.POISON_BLADE, 2);
        owner.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        owner.setItemSlot(EquipmentSlot.MAINHAND, poison);
        TridentProbe clean = new TridentProbe(level, owner, new ItemStack(Items.TRIDENT));
        clean.hit(thrown);
        helper.assertTrue(thrown.getHealth() < thrown.getMaxHealth() && thrown.poison == 0,
                "clean projectile must not acquire unrelated later held poison, count="+thrown.poison);

        CountingPig snapshotTarget = target(level, origin);
        ItemStack enchanted = new ItemStack(Items.TRIDENT);
        enchanted.enchant(ModEnchantments.GLOW_STRIKE, 2);
        TridentProbe captured = new TridentProbe(level, owner, enchanted);
        owner.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        captured.hit(snapshotTarget);
        helper.assertTrue(snapshotTarget.getHealth() < snapshotTarget.getMaxHealth() && snapshotTarget.glow == 1,
                "actual thrown Glow Strike snapshot must still apply exactly once, count="+snapshotTarget.glow);
        System.out.printf("CE_MELEE_REGRESSION mainhand=%d offhand=%d cleanTridentHeldPoison=%d snapshotGlow=%d%n",
                main.glow,off.glow,thrown.poison,snapshotTarget.glow);
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 100)
    public void xpSyphonSingleProcAndNoEquipmentDispatch(GameTestHelper helper) {
        ServerLevel level=helper.getLevel();
        Player owner=helper.makeMockPlayer(GameType.SURVIVAL);
        Vec3 origin=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1,2,1)));
        owner.setPos(origin);
        CountingPig selected=target(level,origin);
        ItemStack sword=new ItemStack(Items.WOODEN_SWORD);
        sword.enchant(ModEnchantments.XP_SYPHON,3);
        owner.setItemSlot(EquipmentSlot.MAINHAND,sword);
        long seed=0;
        boolean found=false;
        for (int i=0;i<1000;i++) {
            seed=i*0x9E3779B97F4A7C15L;
            level.getRandom().setSeed(seed);
            if (XpSyphonPolicy.triggers(3,level.getRandom().nextFloat())
                && XpSyphonPolicy.triggers(3,level.getRandom().nextFloat())) {found=true; break;}
        }
        helper.assertTrue(found,"seeded two-proc fixture");
        AABB box=new AABB(selected.position(),selected.position()).inflate(2);
        helper.assertTrue(level.getEntitiesOfClass(ExperienceOrb.class,box).isEmpty(),"empty fixture");
        level.getRandom().setSeed(seed);
        EnchantmentHelper.doPostDamageEffects(owner,selected);
        helper.assertTrue(level.getEntitiesOfClass(ExperienceOrb.class,box).isEmpty(),
                "native equipment callback must not perform melee-only XP Syphon");
        level.getRandom().setSeed(seed);
        XpSyphonEnchantment.applyXpSyphon(owner,selected,3);
        var spawned=level.getEntitiesOfClass(ExperienceOrb.class,box);
        helper.assertTrue(spawned.size()==1 && spawned.get(0).getValue()==3,
                "single explicit canonical proc must retain 3 XP");
        spawned.forEach(Entity::discard);

        // A bounded deterministic scenario matrix, not a random pass-until-green
        // loop: every real accepted melee attack must emit at most one orb.
        int procCount=0;
        for(int i=0;i<64;i++) {
            CountingPig victim=target(level,origin);
            ItemStack fresh=sword.copy();
            owner.setItemSlot(EquipmentSlot.MAINHAND,fresh);
            level.getRandom().setSeed(i*0x9E3779B97F4A7C15L);
            owner.attack(victim);
            helper.assertTrue(victim.getHealth()<victim.getMaxHealth(),"matrix attack must deal actual damage");
            var orbs=level.getEntitiesOfClass(ExperienceOrb.class,box);
            helper.assertTrue(orbs.size()<=1 && orbs.stream().allMatch(orb->orb.getValue()==3),
                    "one real attack must never produce duplicate XP Syphon orbs");
            procCount+=orbs.size();
            orbs.forEach(Entity::discard);
        }
        helper.assertTrue(procCount>0,"matrix must encounter at least one actual proc");
        System.out.printf("CE_XP_REGRESSION attacks=64 qualifying=%d maxOneOrb=true value=3 chance=0.15%n",procCount);
        helper.succeed();
    }

    private static CountingPig target(ServerLevel level, Vec3 origin) {
        var p=new CountingPig(level);
        p.setPos(origin.add(1,0,0));
        p.setHealth(p.getMaxHealth());
        return p;
    }
    private static final class CountingPig extends Pig {
        int glow,poison;
        CountingPig(ServerLevel level){super(EntityType.PIG,level);}
        @Override public boolean addEffect(MobEffectInstance e,Entity source) {
            if(e.getEffect()==MobEffects.GLOWING) glow++;
            if(e.getEffect()==MobEffects.POISON) poison++;
            return super.addEffect(e,source);
        }
    }
    private static final class TridentProbe extends ThrownTrident {
        TridentProbe(ServerLevel level,Player owner,ItemStack weapon){super(level,owner,weapon);}
        void hit(Entity entity){super.onHitEntity(new EntityHitResult(entity));}
    }
}
