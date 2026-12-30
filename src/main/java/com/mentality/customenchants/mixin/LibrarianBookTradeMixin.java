package com.mentality.customenchants.mixin;

import com.mentality.customenchants.trade.LibrarianEnchantTrade;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keep vanilla's trade pool, candidate selection, level selection and slot count. */
@Mixin(targets = "net.minecraft.world.entity.npc.VillagerTrades$EnchantBookForEmeralds")
public abstract class LibrarianBookTradeMixin {
    @Inject(method = "getOffer(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/util/RandomSource;)Lnet/minecraft/world/item/trading/MerchantOffer;",
            at = @At("RETURN"), cancellable = true)
    private void customEnchants$priceSelectedBook(Entity trader, RandomSource random,
                                                  CallbackInfoReturnable<MerchantOffer> cir) {
        if (!(trader instanceof Villager villager)
                || villager.getVillagerData().getProfession() != VillagerProfession.LIBRARIAN) return;
        MerchantOffer original = cir.getReturnValue();
        MerchantOffer repriced = LibrarianEnchantTrade.repriceSelectedBook(original);
        if (repriced != original) cir.setReturnValue(repriced);
    }
}
