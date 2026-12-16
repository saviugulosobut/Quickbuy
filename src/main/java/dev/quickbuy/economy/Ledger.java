package dev.quickbuy.economy;

import static dev.quickbuy.quickbuy.QuickBuy.config;

import dev.quickbuy.config.Settings;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.PersistentState;

public final class Ledger extends PersistentState {
  private final Map<UUID, Account> accounts = new HashMap<>();

  public static Account of(ServerPlayerEntity player) {
    Ledger ledger =
        player
            .getServer()
            .getOverworld()
            .getPersistentStateManager()
            .getOrCreate(Ledger::read, Ledger::new, "quickbuy");
    Account account = ledger.accounts.computeIfAbsent(player.getUuid(), id -> new Account());
    account.owner = ledger;
    ledger.markDirty();
    return account;
  }

  private static Ledger read(NbtCompound tag) {
    Ledger ledger = new Ledger();
    for (String id : tag.getKeys()) {
      String json =
          tag.contains(id, 7)
              ? new String(tag.getByteArray(id), StandardCharsets.UTF_8)
              : tag.getString(id);
      Account account = Settings.JSON.fromJson(json, Account.class);
      if (account.kit.remove(dev.quickbuy.migration.LegacyItems.REMOVED_ITEM) != null)
        account.kitRevision++;
      account.stars.remove(dev.quickbuy.migration.LegacyItems.REMOVED_ITEM);
      account.purchases.remove(dev.quickbuy.migration.LegacyItems.REMOVED_ITEM);
      ledger.accounts.put(UUID.fromString(id), account);
    }
    return ledger;
  }

  @Override
  public NbtCompound writeNbt(NbtCompound tag) {
    accounts.forEach(
        (id, a) ->
            tag.putByteArray(
                id.toString(), Settings.JSON.toJson(a).getBytes(StandardCharsets.UTF_8)));
    return tag;
  }

  public static final class Account {
    private transient Ledger owner;
    public long balance = config.initial, nextAttempt, readyAt, protectedUntil, minute;
    public int kills, paid;
    public Map<String, Integer> kit = new LinkedHashMap<>();
    public long kitRevision;
    public Set<String> stars = new HashSet<>();
    public Map<String, Long> purchases = new HashMap<>();
    public LinkedList<String> history = new LinkedList<>(),
        orders = new LinkedList<>(),
        thefts = new LinkedList<>();

    public void order(long delta, String reason) {
      record(delta, reason);
      remember(orders, history.getFirst());
    }

    public void robbery(long delta, String reason) {
      record(delta, reason);
      remember(thefts, history.getFirst());
    }

    private void remember(LinkedList<String> list, String line) {
      list.addFirst(line);
      if (list.size() > 24) list.removeLast();
    }

    public boolean accepts(long amount) {
      return amount > 0 && amount <= Settings.LIMIT - balance;
    }

    public void record(long delta, String reason) {
      if (delta < -balance || delta > Settings.LIMIT - balance)
        throw new IllegalArgumentException("Saldo inválido");
      balance += delta;
      remember(history, (delta >= 0 ? "+" : "") + delta + " · " + reason);
      if (owner != null) owner.markDirty();
    }
  }
}
