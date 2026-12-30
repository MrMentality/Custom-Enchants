package com.mentality.customenchants.gametest;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.GameRules;

/** Native test-only access to the exact vanilla leaf loot sequence and gamerules. */
final class NativeTreeTestApi {
    private NativeTreeTestApi() {}
    record Rules(int randomTicks, boolean blockDrops) {}

    static RandomSource oakLeavesRandom(ServerLevel level) {
        return level.getRandomSequence(ResourceLocation.fromNamespaceAndPath("minecraft", "blocks/oak_leaves"));
    }

    static Rules getRules(ServerLevel level) {
        var rules = level.getGameRules();
        return new Rules(rules.getInt(GameRules.RULE_RANDOMTICKING), rules.getBoolean(GameRules.RULE_DOBLOCKDROPS));
    }

    static void setRules(ServerLevel level, Rules value) {
        var rules = level.getGameRules();
        rules.getRule(GameRules.RULE_RANDOMTICKING).set(value.randomTicks(), level.getServer());
        rules.getRule(GameRules.RULE_DOBLOCKDROPS).set(value.blockDrops(), level.getServer());
    }
}
