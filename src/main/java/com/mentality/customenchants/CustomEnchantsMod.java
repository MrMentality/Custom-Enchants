package com.mentality.customenchants;

import com.mentality.customenchants.config.ModConfig;
import com.mentality.customenchants.enchantment.DoubleJumpServerHandler;
import com.mentality.customenchants.enchantment.DrillHandler;
import com.mentality.customenchants.enchantment.KineticDischargeHandler;
import com.mentality.customenchants.enchantment.LumberjackHandler;
import com.mentality.customenchants.enchantment.MagnetHandler;
import com.mentality.customenchants.enchantment.ModEnchantments;
import com.mentality.customenchants.enchantment.SculkBloomHandler;
import com.mentality.customenchants.enchantment.SecondWindHandler;
import com.mentality.customenchants.enchantment.VegetationHandler;
import com.mentality.customenchants.lifecycle.ServerStateLifecycle;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CustomEnchantsMod implements ModInitializer {

    public static final String MOD_ID = "custom-enchants";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        ModConfig.load();
        ModEnchantments.register();
        DoubleJumpServerHandler.register();
        DrillHandler.register();
        LumberjackHandler.register();
        MagnetHandler.register();
        VegetationHandler.register();
        SecondWindHandler.register();
        KineticDischargeHandler.register();
        SculkBloomHandler.register();
        ServerStateLifecycle.register();
        LOGGER.info("Mentalitys | Custom Enchantments initialized!");
    }

}
