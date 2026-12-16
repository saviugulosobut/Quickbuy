package dev.quickbuy.robbery;

import static dev.quickbuy.quickbuy.QuickBuy.*;

import dev.quickbuy.economy.Ledger;
import dev.quickbuy.economy.Ledger.Account;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.server.network.ServerPlayerEntity;

public final class Robbery {
  public static String attempt(ServerPlayerEntity p, ServerPlayerEntity target, boolean prepare) {
    Account a = Ledger.of(p);
    boolean grand = target == null;
    long now = System.currentTimeMillis() / 1000;
    if (!p.isAlive()
        || p.isCreative()
        || p.isSpectator()
        || !(grand ? config.heist : config.robbery)) return "!Ação indisponível";
    if (now < a.nextAttempt) return "!Aguarde " + (a.nextAttempt - now) + " s";
    if (prepare) {
      if (a.readyAt != 0 || a.balance < config.preparation)
        return "!Já preparado ou saldo insuficiente";
      a.robbery(-config.preparation, "Preparação do assalto");
      a.readyAt = now + config.preparationSeconds;
      return "Assalto preparado · aguarde " + config.preparationSeconds + " s";
    }
    if (a.balance < config.penalty) return "!Sem saldo para a multa";
    Account victim = null;
    long amount = config.heistReward;
    if (grand) {
      if (config.heistTeamSize > 1) {
        long nearby =
            p.getServer().getPlayerManager().getPlayerList().stream()
                .filter(
                    other ->
                        other != p
                            && other.world == p.world
                            && other.isAlive()
                            && !other.isCreative()
                            && !other.isSpectator()
                            && p.isTeammate(other)
                            && p.squaredDistanceTo(other) <= 256)
                .count();
        if (nearby + 1 < config.heistTeamSize)
          return "!Equipe: reúna " + config.heistTeamSize + " membros a até 16 blocos";
      }
      if (a.readyAt == 0) return "!Use /robbery prepare";
      if (now < a.readyAt) return "!Preparação: " + (a.readyAt - now) + " s";
    } else {
      victim = Ledger.of(target);
      if (a == victim
          || !target.isAlive()
          || target.isSpectator()
          || p.world != target.world
          || p.squaredDistanceTo(target) > 64) return "!Escolha outro jogador a até 8 blocos";
      if (now < victim.protectedUntil) return "!Alvo protegido após o último roubo";
      long cap = Math.min(config.theftCap, victim.balance * config.theftPercent / 100);
      if (cap < 1) return "!Alvo sem saldo";
      amount = ThreadLocalRandom.current().nextLong(1, cap + 1);
    }
    if (!a.accepts(amount)) return "!Limite de saldo";
    a.nextAttempt = now + config.cooldownSeconds;
    if (grand) a.readyAt = 0;
    boolean success = ThreadLocalRandom.current().nextInt(100) < config.robberyChance;
    if (victim != null) {
      if (success) victim.protectedUntil = now + config.victimProtectionSeconds;
      victim.robbery(success ? -amount : 0, "Roubo por " + p.getEntityName());
      notifyPlayer(
          target, p.getEntityName() + (success ? " roubou $" + amount : " tentou roubar você"));
    }
    a.robbery(
        success ? amount : -config.penalty,
        (success ? "Sucesso: " : "Falha: ") + (grand ? "Grande Roubo" : target.getEntityName()));
    return success ? "Roubo concluído: +$" + amount : "!Falha · multa de $" + config.penalty;
  }
}
