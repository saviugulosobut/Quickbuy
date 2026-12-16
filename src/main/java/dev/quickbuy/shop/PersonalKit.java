package dev.quickbuy.shop;

import static dev.quickbuy.quickbuy.QuickBuy.*;

import dev.quickbuy.config.Settings;
import dev.quickbuy.economy.Ledger;
import java.util.*;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Saved recipes contain only catalog IDs and quantities. Prices and stacks never come from a
 * player.
 */
public final class PersonalKit {
  public static String edit(ServerPlayerEntity player, String id, int quantity) {
    Ledger.Account account = Ledger.of(player);
    var next = new LinkedHashMap<>(account.kit);
    if (quantity < 0 || quantity > Math.min(64, config.maxBatch))
      return "!Quantidade inválida para o kit";
    if (quantity == 0) {
      if (id.isEmpty()) next.clear();
      else if (next.remove(id) == null) return "!Item ausente";
    } else if (id.startsWith("kit/") && catalog.offers.containsKey(id)) {
      var preset = config.kits.get(id.substring(4));
      if (preset == null) return "!Kit ausente";
      next.clear();
      preset.forEach(
          (name, count) ->
              next.merge(
                  catalog.offers.containsKey(name) ? name : "minecraft:" + name,
                  count,
                  Integer::sum));
    } else next.put(id, quantity);
    if (!next.isEmpty() && quote(next) == null) return "!Kit inválido ou maior que o inventário";
    account.kit = next;
    account.kitRevision++;
    return "Meu kit · " + next.size() + " itens";
  }

  public static Offer quote(Map<String, Integer> recipe) {
    if (recipe.isEmpty() || recipe.size() > 36) return null;
    List<ItemStack> goods = new ArrayList<>();
    long total = 0;
    int slots = 0;
    for (var entry : recipe.entrySet()) {
      Offer o = catalog.offers.get(entry.getKey());
      int n = entry.getValue();
      if (o == null
          || o.upgrade != null
          || o.id.startsWith("kit/")
          || n < 1
          || n > Math.min(config.maxBatch, 64)
          || o.price > (Settings.LIMIT - total) / n) return null;
      total += o.price * n;
      for (ItemStack unit : o.stacks) {
        var stack = unit.copy();
        stack.setCount(unit.getCount() * n);
        slots += (stack.getCount() + stack.getMaxCount() - 1) / stack.getMaxCount();
        if (slots > 36) return null;
        goods.add(stack);
      }
    }
    return new Offer(
        "personal", "Meu kit", total, 0, Groups.mask(30), goods.toArray(ItemStack[]::new));
  }
}
