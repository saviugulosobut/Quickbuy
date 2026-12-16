package dev.quickbuy.shop;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.item.ItemStack;

public final class Offer {
  public final String id, label;
  public final long price, sale;
  public final int groups;
  public final ItemStack[] stacks;
  public Enchantment upgrade;
  public int level;

  public Offer(String id, String label, long price, long sale, int groups, ItemStack... stacks) {
    this.id = id;
    this.label = label;
    this.price = price;
    this.sale = sale;
    this.groups = groups;
    this.stacks = stacks;
  }
}
