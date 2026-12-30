package com.mentality.customenchants.mixin;

import com.mentality.customenchants.trade.LibrarianEnchantTrade;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Only adjust the existing vanilla book factory, after it has consumed its normal RNG. */
@Mixin(targets = "net.minecraft.world.entity.npc.villager.VillagerTrades$EnchantBookForEmeralds")
public abstract class LibrarianEnchantBookOfferMixin {
    @Inject(method = "getOffer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/util/RandomSource;)Lnet/minecraft/world/item/trading/MerchantOffer;",
            at = @At("RETURN"), cancellable = true)
    private void customEnchants$priceSelectedBook(ServerLevel level, Entity trader, RandomSource random,
                                                    CallbackInfoReturnable<MerchantOffer> cir) {
        if (!(trader instanceof Villager villager)
                || !villager.getVillagerData().profession().is(VillagerProfession.LIBRARIAN)) return;
        MerchantOffer original = cir.getReturnValue();
        MerchantOffer result = LibrarianEnchantTrade.repriceVanillaBook(original);
        if (result != original) cir.setReturnValue(result);
    }
}
