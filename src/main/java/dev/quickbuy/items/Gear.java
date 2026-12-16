package dev.quickbuy.items;

import static dev.quickbuy.shop.Groups.mask;
import static net.minecraft.enchantment.Enchantments.*;
import static net.minecraft.item.Items.*;

import dev.quickbuy.config.Settings;
import dev.quickbuy.shop.Catalog;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.item.*;
import net.minecraft.potion.*;
import net.minecraft.text.LiteralText;

public final class Gear {
  private final Catalog shop;
  private final Settings s;

  public Gear(Catalog shop, Settings s) {
    this.shop = shop;
    this.s = s;
  }

  private ItemStack gear(Item item, String name, Object... pairs) {
    ItemStack stack = new ItemStack(item).setCustomName(new LiteralText(name));
    stack.addEnchantment(UNBREAKING, Math.min(5, s.maxEnchant));
    stack.addEnchantment(MENDING, 1);
    for (int i = 0; i < pairs.length; i += 2)
      stack.addEnchantment((Enchantment) pairs[i], Math.min(s.maxEnchant, (int) pairs[i + 1]));
    return stack;
  }

  private void armor(String id, String name, int protection, int blast, int price, boolean budget) {
    Item[] items =
        budget
            ? new Item[] {DIAMOND_HELMET, DIAMOND_CHESTPLATE, DIAMOND_LEGGINGS, DIAMOND_BOOTS}
            : new Item[] {
              NETHERITE_HELMET, NETHERITE_CHESTPLATE, NETHERITE_LEGGINGS, NETHERITE_BOOTS
            };
    ItemStack[] set = new ItemStack[4];
    String[] pieces = {"Capacete", "Peitoral", "Calças", "Botas"};
    for (int i = 0; i < 4; i++) {
      ItemStack piece =
          gear(
              items[i],
              pieces[i] + " · " + name,
              PROTECTION,
              protection,
              BLAST_PROTECTION,
              blast,
              FIRE_PROTECTION,
              protection,
              PROJECTILE_PROTECTION,
              protection,
              THORNS,
              3);
      if (i == 0) {
        piece.addEnchantment(AQUA_AFFINITY, 1);
        piece.addEnchantment(RESPIRATION, Math.min(s.maxEnchant, 3));
      }
      if (i == 3) {
        piece.addEnchantment(FEATHER_FALLING, Math.min(s.maxEnchant, 6));
        piece.addEnchantment(DEPTH_STRIDER, Math.min(s.maxEnchant, 3));
        piece.addEnchantment(SOUL_SPEED, Math.min(s.maxEnchant, 3));
      }
      set[i] = piece;
      shop.add("armor_" + id + "_" + i, "", price / 4, mask(7, 8 + i, 22, 24), piece);
    }
    shop.add("armor_" + id, "Armadura · " + name, price, mask(7, 22, 24), set);
  }

  private void potion(String id, Potion potion) {
    shop.add(id, "", 300, mask(13, 22, 23), PotionUtil.setPotion(new ItemStack(POTION), potion));
  }

  public void register() {
    armor("pvp", "PvP", 6, 4, 18000, false);
    armor("crystal", "Crystal", 6, 8, 25000, false);
    armor("blast", "Explosões", 4, 10, 20000, false);
    armor("ultra", "Ultra", 10, 10, 50000, false);
    armor("budget", "Econômica", 4, 4, 5000, true);
    shop.add(
        "supreme",
        "",
        16000,
        mask(5, 22, 24),
        gear(
            NETHERITE_SWORD,
            "Espada Suprema",
            SHARPNESS,
            9,
            FIRE_ASPECT,
            2,
            LOOTING,
            5,
            SWEEPING,
            3,
            SMITE,
            5));
    shop.add(
        "combat",
        "",
        6500,
        mask(5, 22, 24),
        gear(NETHERITE_SWORD, "Espada de combate", SHARPNESS, 6, LOOTING, 3, FIRE_ASPECT, 2));
    shop.add(
        "budget",
        "",
        1500,
        mask(5, 22, 24),
        gear(DIAMOND_SWORD, "Espada econômica", SHARPNESS, 5, LOOTING, 3));
    shop.add(
        "axe",
        "",
        7000,
        mask(4, 6, 22, 24),
        gear(NETHERITE_AXE, "Machado PvP", SHARPNESS, 7, EFFICIENCY, 6));
    shop.add(
        "bow", "", 6000, mask(17, 24), gear(BOW, "Arco poderoso", POWER, 7, FLAME, 1, INFINITY, 1));
    shop.add(
        "crossbow",
        "",
        5000,
        mask(17, 24),
        gear(CROSSBOW, "Besta aprimorada", PIERCING, 5, QUICK_CHARGE, 3, MULTISHOT, 1));
    String[] ids = {"fast", "faster", "extreme", "instant"};
    String[] names = {"Rápida", "Muito rápida", "Extrema", "Instantânea"};
    for (int i = 0; i < (s.instant ? 4 : 3); i++)
      for (boolean silk : new boolean[] {false, true}) {
        ItemStack pick =
            gear(
                NETHERITE_PICKAXE,
                "3×3 · " + names[i] + (silk ? " · Toque suave" : " · Fortuna"),
                silk ? SILK_TOUCH : FORTUNE,
                silk ? 1 : 4);
        pick.addEnchantment(EFFICIENCY, s.efficiency[Math.min(i, 2)]);
        pick.getOrCreateNbt().putInt("QuickMine", i + 1);
        shop.add(ids[i] + (silk ? "_silk" : ""), "", 5000L << (i * 2), mask(4, 22, 24, 25), pick);
      }
    ItemStack breaker = gear(NETHERITE_PICKAXE, "Bedrock Breaker", EFFICIENCY, 8);
    breaker.getOrCreateNbt().putBoolean("QuickBreaker", true);
    breaker.getOrCreateNbt().putBoolean("Unbreakable", true);
    shop.add("breaker", "", 50000000, mask(4, 24, 25), breaker);
    potion("heal", Potions.STRONG_HEALING);
    potion("strength", Potions.STRONG_STRENGTH);
    potion("speed", Potions.STRONG_SWIFTNESS);
    potion("fire", Potions.LONG_FIRE_RESISTANCE);
  }
}
