package com.mentality.customenchants.gametest;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.gamerules.GameRules;

/** Native test-only access to the exact vanilla leaf loot sequence and gamerules. */
final class NativeTreeTestApi {
    private NativeTreeTestApi() {}
    record Rules(int randomTicks, boolean blockDrops) {}

    static RandomSource oakLeavesRandom(ServerLevel level) {
        return level.getRandomSequence(Identifier.withDefaultNamespace("blocks/oak_leaves"));
    }

    static Rules getRules(ServerLevel level) {
        var rules = level.getGameRules();
        return new Rules(rules.get(GameRules.RANDOM_TICK_SPEED), rules.get(GameRules.BLOCK_DROPS));
    }

    static void setRules(ServerLevel level, Rules value) {
        var rules = level.getGameRules();
        rules.set(GameRules.RANDOM_TICK_SPEED, value.randomTicks(), level.getServer());
        rules.set(GameRules.BLOCK_DROPS, value.blockDrops(), level.getServer());
    }
}
