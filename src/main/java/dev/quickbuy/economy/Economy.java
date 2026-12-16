package dev.quickbuy.economy;

import static dev.quickbuy.quickbuy.QuickBuy.*;

import dev.quickbuy.economy.Ledger.Account;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.registry.Registry;

public final class Economy {
  public static String pay(ServerPlayerEntity from, ServerPlayerEntity to, long amount) {
    Account a = Ledger.of(from), b = Ledger.of(to);
    if (a == b || !b.accepts(amount) || amount > a.balance)
      return "!Transferência inválida ou sem saldo";
    a.record(-amount, "Para " + to.getEntityName());
    b.record(amount, "De " + from.getEntityName());
    notifyPlayer(to, "Recebido: $" + amount);
    return "Transferido: $" + amount;
  }

  public static String exchange(ServerPlayerEntity p, int points) {
    if (!config.exchange || p.isCreative() || p.isSpectator()) return "!Conversão indisponível";
    boolean levels = points == 0;
    long value = levels ? config.tenLevels : (long) points * config.xpPoint;
    Account a = Ledger.of(p);
    if (!a.accepts(value) || !Experience.spend(p, points))
      return "!XP insuficiente ou limite de saldo";
    a.record(value, "XP");
    return "XP convertido: +$" + value;
  }

  public static int multiplier(int hour) {
    int start = config.eventStartHour, end = config.eventEndHour;
    boolean active = start < end ? hour >= start && hour < end : hour >= start || hour < end;
    return active ? config.eventMultiplier : 1;
  }

  public static int currentMultiplier() {
    return multiplier(java.time.LocalTime.now(java.time.ZoneOffset.UTC).getHour());
  }

  public static void reward(ServerPlayerEntity p, MobEntity mob) {
    if (!config.rewards || p.isCreative() || p.isSpectator()) return;
    Account a = Ledger.of(p);
    long minute = System.currentTimeMillis() / 60000;
    if (a.minute != minute) {
      a.minute = minute;
      a.paid = 0;
    }
    if (a.paid >= config.mobLimitPerMinute) return;
    String id = Registry.ENTITY_TYPE.getId(mob.getType()).toString();
    long base = config.mobs.getOrDefault(id, Math.max(1, (int) mob.getMaxHealth()));
    if (base == 0) return;
    boolean challenge = (a.kills + 1) % config.challengeKills == 0;
    long amount = base * currentMultiplier() + (challenge ? config.challengeReward : 0);
    if (!a.accepts(amount)) return;
    a.paid++;
    a.kills++;
    a.record(amount, id);
    notifyPlayer(
        p,
        (challenge ? "Desafio concluído! " : "")
            + "+$"
            + amount
            + " · "
            + a.kills % config.challengeKills
            + "/"
            + config.challengeKills);
  }
}
