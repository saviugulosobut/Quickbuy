package dev.quickbuy.shop;

import static dev.quickbuy.shop.Groups.mask;

import dev.quickbuy.config.Settings;
import dev.quickbuy.items.Gear;
import java.util.*;
import net.minecraft.enchantment.*;
import net.minecraft.item.*;
import net.minecraft.potion.*;
import net.minecraft.util.Identifier;
import net.minecraft.util.registry.Registry;

public final class Catalog {
  private final Settings settings;
  public final Map<String, Offer> offers = new LinkedHashMap<>();

  public Catalog(Settings s) {
    settings = s;
    new Gear(this, s).register();
    for (Item item : Registry.ITEM) {
      if (item == Items.AIR) continue;
      Identifier key = Registry.ITEM.getId(item);
      String id = key.toString();
      long price = s.prices.getOrDefault(id, s.defaultPrice);
      // Only trade raw materials for cash. Avoid loops involving compressed blocks or crafted gear.
      long sale =
          id.matches(
                  "minecraft:(cobblestone|dirt|gravel|sand|netherrack|rotten_flesh|gunpowder|bone|ender_pearl|blaze_rod|ghast_tear|ancient_debris)")
              ? price / 5
              : 0;
      sale =
          Math.min(price, item == Items.BEDROCK ? s.bedrockSell : s.sales.getOrDefault(id, sale));
      put(id, "", price, sale, Groups.classify(item, key.getPath()), new ItemStack(item));
    }
    for (Potion potion : Registry.POTION)
      if (potion != Potions.EMPTY) {
        for (Item item :
            new Item[] {
              Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION, Items.TIPPED_ARROW
            }) {
          add(
              Registry.ITEM.getId(item) + "/" + Registry.POTION.getId(potion),
              "",
              300,
              mask(13, 22),
              PotionUtil.setPotion(new ItemStack(item), potion));
        }
      }
    for (Enchantment e : Registry.ENCHANTMENT)
      if (!e.isCursed()) {
        int level = Math.min(s.maxEnchant, e.getMaxLevel() == 1 ? 1 : e.getMaxLevel() + 1);
        if (e == Enchantments.QUICK_CHARGE) level = Math.min(3, level);
        String id = "upgrade/" + Registry.ENCHANTMENT.getId(e);
        ItemStack book = EnchantedBookItem.forEnchantment(new EnchantmentLevelEntry(e, level));
        add(id, "", 1000L * level, mask(12), book);
        Offer offer = offers.get(id);
        if (offer != null) {
          offer.upgrade = e;
          offer.level = level;
        }
      }
    s.kits.forEach(this::kit);
  }

  public void add(String id, String label, long price, int groups, ItemStack... stacks) {
    if (settings.enchantments.containsKey(id)) {
      for (ItemStack stack : stacks) {
        var enchants = EnchantmentHelper.get(stack);
        for (var entry : settings.enchantments.get(id).entrySet()) {
          Enchantment e =
              Registry.ENCHANTMENT.getOrEmpty(new Identifier(entry.getKey())).orElseThrow();
          if (!e.isAcceptableItem(stack) || e.isCursed())
            throw new IllegalArgumentException("Encantamento inválido: " + id);
          int cap =
              e == Enchantments.QUICK_CHARGE
                  ? Math.min(3, settings.maxEnchant)
                  : settings.maxEnchant;
          if (entry.getValue() == 0) enchants.remove(e);
          else enchants.put(e, Math.min(entry.getValue(), cap));
        }
        EnchantmentHelper.set(enchants, stack);
      }
    }
    put(id, label, settings.prices.getOrDefault(id, price), 0, groups, stacks);
  }

  private void put(
      String id, String label, long price, long sale, int groups, ItemStack... stacks) {
    if (settings.disabled.contains(id)) return;
    if (settings.categories.containsKey(id)) {
      groups = 0;
      for (int n : settings.categories.get(id)) groups |= mask(n);
    }
    if (id.length() > 160
        || groups == 0
        || stacks.length == 0
        || offers.put(id, new Offer(id, label, price, sale, groups, stacks)) != null)
      throw new IllegalArgumentException("Oferta inválida: " + id);
  }

  private void kit(String name, Map<String, Integer> contents) {
    if (!name.matches("[a-z0-9_]{1,32}"))
      throw new IllegalArgumentException("Kit inválido: " + name);
    List<ItemStack> stacks = new ArrayList<>();
    if (settings.disabled.contains("kit/" + name)) return;
    if (contents.containsKey(dev.quickbuy.migration.LegacyItems.REMOVED_ITEM)
        && !Registry.ITEM.containsId(
            new Identifier(dev.quickbuy.migration.LegacyItems.REMOVED_ITEM))) {
      org.slf4j.LoggerFactory.getLogger("quickbuy")
          .warn("Kit {} desativado: contém item removido de uma versão anterior", name);
      return;
    }
    long price = 0, resale = 0;
    int slots = 0;
    for (Map.Entry<String, Integer> entry : contents.entrySet()) {
      String id = entry.getKey();
      if (settings.disabled.contains(id) || settings.disabled.contains("minecraft:" + id)) return;
      Offer o = offers.getOrDefault(id, offers.get("minecraft:" + id));
      int n = entry.getValue();
      if (o == null || o.upgrade != null || o.id.startsWith("kit/") || n < 1 || n > 64)
        throw new IllegalArgumentException("Item de kit inválido: " + id);
      price = Math.addExact(price, Math.multiplyExact(o.price, n));
      resale = Math.addExact(resale, Math.multiplyExact(o.sale, n));
      for (ItemStack stack : o.stacks) {
        ItemStack copy = stack.copy();
        copy.setCount(stack.getCount() * n);
        slots += (copy.getCount() + copy.getMaxCount() - 1) / copy.getMaxCount();
        stacks.add(copy);
      }
    }
    if (settings.prices.getOrDefault("kit/" + name, price) < resale)
      throw new IllegalArgumentException("Revenda superior ao preço do kit: " + name);
    if (price > Settings.LIMIT || slots > 36)
      throw new IllegalArgumentException("Kit muito grande");
    String label =
        switch (name) {
          case "crystal" -> "Kit Crystal PvP";
          case "anchor" -> "Kit Anchor PvP";
          case "full" -> "Kit Full PvP";
          case "survival" -> "Kit de sobrevivência";
          default -> "Kit · " + name.replace('_', ' ');
        };
    add("kit/" + name, label, price, mask(22, 23, 24, 29), stacks.toArray(new ItemStack[0]));
  }
}
