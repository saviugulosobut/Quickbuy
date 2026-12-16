package dev.quickbuy.enchantments;

import java.util.Map;
import net.minecraft.enchantment.*;
import net.minecraft.item.*;

public final class Upgrades {
  public static boolean apply(ItemStack stack, Enchantment enchant, int level) {
    if (stack.isEmpty() || !enchant.isAcceptableItem(stack)) return false;
    Map<Enchantment, Integer> all = EnchantmentHelper.get(stack);
    if (all.getOrDefault(enchant, 0) >= level) return false;
    // Vanilla reads this map for effects, including mutually exclusive protections.
    all.put(enchant, level);
    EnchantmentHelper.set(all, stack);
    return true;
  }
}
