package com.mentality.customenchants.trade;

import com.mentality.customenchants.enchantment.EnchantmentAccess;
import com.mentality.customenchants.enchantment.ModEnchantments;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

import java.util.List;
import java.util.Optional;

/**
 * Canonical, single-source librarian enchanted-book offers.
 *
 * <p>The legacy villager-level field is retained as economy metadata. Vanilla chooses its
 * existing book factory, enchantment and level from the applicable tag; we only apply this
 * table's economy to an exact custom match. No new factory, random roll or tier gate is added.
 */
public record LibrarianEnchantTrade(ResourceKey<Enchantment> enchantment, int bookLevel, int villagerLevel,
                                    int emeralds, int maxUses, int villagerXp, float priceMultiplier) {

    /** Builds the offer, or {@code null} if the enchantment registry entry is missing (fail-closed). */
    public MerchantOffer createOffer(RegistryAccess access) {
        Optional<Holder.Reference<Enchantment>> holder = EnchantmentAccess.resolve(enchantment, access);
        if (holder.isEmpty()) {
            return null;
        }
        ItemStack book = EnchantmentHelper.createBook(new EnchantmentInstance(holder.get(), bookLevel));
        return createOfferForBook(book);
    }

    private MerchantOffer createOfferForBook(ItemStack book) {
        return new MerchantOffer(new ItemCost(Items.EMERALD, emeralds),
                Optional.of(new ItemCost(Items.BOOK, 1)), book,
                maxUses, villagerXp, priceMultiplier);
    }

    /** Exact economy lookup; no fallback to another level or enchantment. */
    public static Optional<LibrarianEnchantTrade> find(ResourceKey<Enchantment> enchantment, int bookLevel) {
        return all().stream().filter(offer -> offer.enchantment().equals(enchantment)
                && offer.bookLevel() == bookLevel).findFirst();
    }

    /**
     * Receives only a freshly generated vanilla book-factory result for a librarian.
     * Keep non-custom, unknown, multi-enchantment and non-book results by identity.
     * In particular, keep the exact book chosen by vanilla (including its stored components).
     */
    public static MerchantOffer repriceVanillaBook(MerchantOffer original) {
        if (original == null) return null;
        ItemStack book = original.getResult();
        // This is the exact shape of a newly created vanilla 1.21.11 factory offer.
        // Do not reprice a previously used/discounted or structurally modified result.
        ItemCost emeraldCost = original.getItemCostA();
        ItemCost bookCost = original.getItemCostB().orElse(null);
        if (!book.is(Items.ENCHANTED_BOOK) || book.getCount() != 1
                || !emeraldCost.item().is(Items.EMERALD.builtInRegistryHolder())
                || emeraldCost.count() < 1 || emeraldCost.count() > 64
                || !emeraldCost.components().alwaysMatches()
                || bookCost == null || !bookCost.item().is(Items.BOOK.builtInRegistryHolder())
                || bookCost.count() != 1 || !bookCost.components().alwaysMatches()
                || original.getUses() != 0 || original.getDemand() != 0 || original.getSpecialPriceDiff() != 0
                || original.getMaxUses() != 12 || original.getPriceMultiplier() != 0.2f
                || !original.shouldRewardExp()) {
            return original;
        }
        ItemEnchantments stored = book.get(DataComponents.STORED_ENCHANTMENTS);
        if (stored == null || stored.size() != 1) return original;
        var entry = stored.entrySet().iterator().next();
        return entry.getKey().unwrapKey()
                .flatMap(key -> find(key, entry.getIntValue()))
                .map(offer -> offer.createOfferForBook(book))
                .orElse(original);
    }

    private static LibrarianEnchantTrade t(ResourceKey<Enchantment> e, int bookLevel, int villagerLevel,
                                           int emeralds, int maxUses, int villagerXp) {
        return new LibrarianEnchantTrade(e, bookLevel, villagerLevel, emeralds, maxUses, villagerXp, 0.2f);
    }

    /** The complete librarian offer table (44 offers), preserving the existing 3.2.x economy. */
    private static final List<LibrarianEnchantTrade> OFFERS = List.of(
                t(ModEnchantments.GLOW_STRIKE, 1, 1, 10, 12, 5),
                t(ModEnchantments.GLOW_STRIKE, 2, 3, 28, 6, 15),
                t(ModEnchantments.GLOW_STRIKE, 3, 5, 48, 3, 30),
                t(ModEnchantments.DOUBLE_JUMP, 1, 4, 38, 3, 25),
                t(ModEnchantments.DRILL, 1, 5, 50, 2, 30),
                t(ModEnchantments.POISON_BLADE, 1, 1, 12, 12, 5),
                t(ModEnchantments.POISON_BLADE, 2, 3, 30, 6, 15),
                t(ModEnchantments.POISON_BLADE, 3, 5, 50, 3, 30),
                t(ModEnchantments.LUMBERJACK, 1, 2, 14, 12, 5),
                t(ModEnchantments.LUMBERJACK, 2, 4, 32, 6, 15),
                t(ModEnchantments.LUMBERJACK, 3, 5, 52, 3, 30),
                t(ModEnchantments.SHADOW_BLADE, 1, 2, 16, 12, 5),
                t(ModEnchantments.SHADOW_BLADE, 2, 4, 34, 6, 15),
                t(ModEnchantments.SHADOW_BLADE, 3, 5, 54, 3, 30),
                t(ModEnchantments.MAGNET, 1, 3, 24, 6, 15),
                t(ModEnchantments.AUTO_SMELT, 1, 4, 32, 6, 15),
                t(ModEnchantments.VEGETATION, 1, 2, 14, 12, 5),
                t(ModEnchantments.VEGETATION, 2, 4, 30, 6, 15),
                t(ModEnchantments.VEGETATION, 3, 5, 48, 3, 30),
                t(ModEnchantments.REBOUND, 1, 2, 16, 12, 5),
                t(ModEnchantments.REBOUND, 2, 4, 32, 6, 15),
                t(ModEnchantments.REBOUND, 3, 5, 50, 3, 30),
                t(ModEnchantments.FEEDBACK, 1, 3, 22, 6, 15),
                t(ModEnchantments.GUARDIANS_GRACE, 1, 2, 16, 12, 5),
                t(ModEnchantments.GUARDIANS_GRACE, 2, 4, 32, 6, 15),
                t(ModEnchantments.GUARDIANS_GRACE, 3, 5, 50, 3, 30),
                t(ModEnchantments.SECOND_WIND, 1, 5, 52, 2, 30),
                t(ModEnchantments.VULNERABILITY, 1, 2, 18, 12, 5),
                t(ModEnchantments.VULNERABILITY, 2, 4, 36, 6, 15),
                t(ModEnchantments.VULNERABILITY, 3, 5, 52, 3, 30),
                t(ModEnchantments.TETHER_MASTER, 1, 1, 10, 12, 5),
                t(ModEnchantments.TETHER_MASTER, 2, 3, 22, 6, 15),
                t(ModEnchantments.TETHER_MASTER, 3, 4, 36, 6, 15),
                t(ModEnchantments.SKY_RAGE, 1, 3, 22, 8, 15),
                t(ModEnchantments.SKY_RAGE, 2, 4, 38, 5, 20),
                t(ModEnchantments.SKY_RAGE, 3, 5, 55, 3, 30),
                t(ModEnchantments.XP_SYPHON, 1, 2, 14, 12, 5),
                t(ModEnchantments.XP_SYPHON, 2, 3, 26, 6, 15),
                t(ModEnchantments.XP_SYPHON, 3, 4, 40, 6, 20),
                t(ModEnchantments.KINETIC_DISCHARGE, 1, 4, 28, 5, 20),
                t(ModEnchantments.KINETIC_DISCHARGE, 2, 5, 44, 3, 30),
                t(ModEnchantments.KINETIC_DISCHARGE, 3, 5, 62, 2, 30),
                t(ModEnchantments.SCULK_BLOOM, 1, 4, 30, 5, 20),
                t(ModEnchantments.SCULK_BLOOM, 2, 5, 50, 3, 30));

    public static List<LibrarianEnchantTrade> all() {
        return OFFERS;
    }

    public static List<LibrarianEnchantTrade> shieldOffers() {
        return all().stream()
                .filter(o -> o.enchantment().equals(ModEnchantments.REBOUND)
                        || o.enchantment().equals(ModEnchantments.FEEDBACK)
                        || o.enchantment().equals(ModEnchantments.GUARDIANS_GRACE))
                .toList();
    }
}
