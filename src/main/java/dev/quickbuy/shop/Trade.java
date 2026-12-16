package dev.quickbuy.shop;

import static dev.quickbuy.quickbuy.QuickBuy.*;

import dev.quickbuy.economy.Ledger;
import dev.quickbuy.economy.Ledger.Account;
import dev.quickbuy.enchantments.Upgrades;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.registry.Registry;

public final class Trade {
  public static String buy(ServerPlayerEntity p, String id, int count, boolean gift) {
    Account a = Ledger.of(p);
    boolean personal = id.equals("personal/" + a.kitRevision) && !gift && count == 1;
    Offer offer = personal ? PersonalKit.quote(a.kit) : catalog.offers.get(id);
    if (offer == null
        || count < 1
        || count > config.maxBatch
        || !p.isAlive()
        || p.isSpectator()
        || (gift ? !id.startsWith("kit/") : !config.shop)) return "!Compra indisponível";
    long price = gift ? 0 : offer.price;
    if (price > a.balance / count) return "!Saldo insuficiente";
    if (offer.upgrade != null) {
      if (count != 1 || !Upgrades.apply(p.getMainHandStack(), offer.upgrade, offer.level))
        return "!Segure um item compatível sem esse nível";
    } else if (!deliver(p, offer.stacks, count)) return "!Sem espaço para o lote inteiro";
    if (personal) a.kit.forEach((key, n) -> a.purchases.merge(key, n.longValue(), Long::sum));
    else if (!gift) a.purchases.merge(id, (long) count, Long::sum);
    a.order(-price * count, count + "× " + (personal ? "Meu kit" : id));
    p.getInventory().markDirty();
    p.currentScreenHandler.sendContentUpdates();
    return (gift ? "Recebido" : "Compra concluída") + " · " + count + "×";
  }

  // Stage every slot before touching the live inventory. A rejected kit leaves no partial items.
  private static boolean deliver(ServerPlayerEntity p, ItemStack[] goods, int count) {
    ItemStack[] slots = p.getInventory().main.toArray(new ItemStack[0]);
    for (ItemStack stack : goods) {
      int left = stack.getCount() * count;
      for (int pass = 0; pass < 2 && left > 0; pass++)
        for (int i = 0; i < slots.length && left > 0; i++) {
          ItemStack old = slots[i];
          if (pass == 0 ? (old.isEmpty() || !same(old, stack)) : !old.isEmpty()) continue;
          int n = Math.min(left, Math.min(64, stack.getMaxCount()) - old.getCount());
          if (n <= 0) continue;
          slots[i] = stack.copy();
          slots[i].setCount(old.getCount() + n);
          left -= n;
        }
      if (left != 0) return false;
    }
    for (int i = 0; i < slots.length; i++)
      if (p.getInventory().main.get(i) != slots[i]) p.getInventory().setStack(i, slots[i]);
    return true;
  }

  private static boolean same(ItemStack a, ItemStack b) {
    return a.isItemEqual(b) && ItemStack.areNbtEqual(a, b);
  }

  public static String sell(ServerPlayerEntity p, String id, int n) {
    Offer o = catalog.offers.get(id);
    if (!config.shop
        || p.isCreative()
        || p.isSpectator()
        || !p.isAlive()
        || o == null
        || o.sale <= 0
        || n < 1
        || n > config.maxBatch) return "!Venda indisponível";
    Account a = Ledger.of(p);
    if (o.sale > (dev.quickbuy.config.Settings.LIMIT - a.balance) / n) return "!Limite de saldo";
    int total = 0;
    for (ItemStack stack : p.getInventory().main)
      if (same(stack, o.stacks[0])) total += stack.getCount();
    if (total < n) return "!Itens insuficientes";
    int left = n;
    for (ItemStack stack : p.getInventory().main)
      if (same(stack, o.stacks[0])) {
        int take = Math.min(stack.getCount(), left);
        stack.decrement(take);
        left -= take;
        if (left == 0) break;
      }
    a.record(o.sale * n, "Venda " + n + "× " + id);
    p.getInventory().markDirty();
    p.currentScreenHandler.sendContentUpdates();
    return "Venda: +$" + o.sale * n;
  }

  public static String sellHand(ServerPlayerEntity p, int n) {
    return sell(p, Registry.ITEM.getId(p.getMainHandStack().getItem()).toString(), n);
  }
}
