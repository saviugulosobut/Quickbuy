package dev.quickbuy.commands;

import static dev.quickbuy.quickbuy.QuickBuy.*;
import static net.minecraft.server.command.CommandManager.*;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.*;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.quickbuy.config.Settings;
import dev.quickbuy.economy.*;
import dev.quickbuy.networking.Network;
import dev.quickbuy.robbery.Robbery;
import dev.quickbuy.shop.Trade;
import net.fabricmc.fabric.api.command.v1.CommandRegistrationCallback;
import net.minecraft.command.CommandSource;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.LiteralText;

public final class Commands {
  private static ServerPlayerEntity player(CommandContext<ServerCommandSource> c)
      throws CommandSyntaxException {
    return c.getSource().getPlayer();
  }

  private static ServerPlayerEntity target(CommandContext<ServerCommandSource> c)
      throws CommandSyntaxException {
    return EntityArgumentType.getPlayer(c, "jogador");
  }

  private static int reply(CommandContext<ServerCommandSource> c, String message) {
    boolean error = message.startsWith("!");
    if (error) c.getSource().sendError(new LiteralText(message.substring(1)));
    else c.getSource().sendFeedback(new LiteralText("§bQuick Buy §8· §f" + message), false);
    return error ? 0 : 1;
  }

  private static String history(java.util.List<String> entries) {
    return entries.isEmpty() ? "Nenhum registro" : String.join("\n", entries);
  }

  public static void register() {
    CommandRegistrationCallback.EVENT.register((d, dedicated) -> install(d));
  }

  private static void install(CommandDispatcher<ServerCommandSource> d) {
    d.register(
        literal("quickbuy")
            .executes(c -> Network.open(player(c), 0))
            .then(
                literal("help")
                    .executes(
                        c ->
                            reply(
                                c,
                                "/shop · /balance · /pay <jogador> <valor> · /sell [qtd] ·"
                                    + " /xpconvert [pontos] · /kits · /rob <jogador> · /robbery"
                                    + " prepare | run | history · /quickbuy history | orders |"
                                    + " progress")))
            .then(
                literal("progress")
                    .executes(
                        c -> {
                          var account = Ledger.of(player(c));
                          return reply(
                              c,
                              "Desafios: "
                                  + account.kills / config.challengeKills
                                  + " · Abates: "
                                  + account.kills % config.challengeKills
                                  + "/"
                                  + config.challengeKills
                                  + " · Prêmio: $"
                                  + config.challengeReward
                                  + " · Evento de mobs: ×"
                                  + Economy.currentMultiplier());
                        }))
            .then(literal("orders").executes(c -> reply(c, history(Ledger.of(player(c)).orders))))
            .then(literal("history").executes(c -> Network.open(player(c), 28)))
            .then(
                literal("reload")
                    .requires(s -> s.hasPermissionLevel(2))
                    .executes(
                        c -> {
                          if (!reload()) return reply(c, "!Configuração inválida. Consulte o log.");
                          c.getSource()
                              .getServer()
                              .getPlayerManager()
                              .getPlayerList()
                              .forEach(Network::speed);
                          return reply(c, "Configuração recarregada. Reabra a loja.");
                        })));
    d.register(literal("shop").executes(c -> Network.open(player(c), 0)));
    d.register(literal("kits").executes(c -> Network.open(player(c), 29)));
    for (String name : new String[] {"balance", "money"})
      d.register(literal(name).executes(c -> reply(c, "Saldo: $" + Ledger.of(player(c)).balance)));
    d.register(
        literal("pay")
            .then(
                argument("jogador", EntityArgumentType.player())
                    .then(
                        argument("valor", LongArgumentType.longArg(1, Settings.LIMIT))
                            .executes(
                                c ->
                                    reply(
                                        c,
                                        Economy.pay(
                                            player(c),
                                            target(c),
                                            LongArgumentType.getLong(c, "valor")))))));
    d.register(
        literal("sell")
            .executes(
                c -> reply(c, Trade.sellHand(player(c), player(c).getMainHandStack().getCount())))
            .then(
                argument("quantidade", IntegerArgumentType.integer(1, 2304))
                    .executes(
                        c ->
                            reply(
                                c,
                                Trade.sellHand(
                                    player(c), IntegerArgumentType.getInteger(c, "quantidade"))))));
    d.register(
        literal("xpconvert")
            .executes(c -> reply(c, Economy.exchange(player(c), 0)))
            .then(
                argument("pontos", IntegerArgumentType.integer(1))
                    .executes(
                        c ->
                            reply(
                                c,
                                Economy.exchange(
                                    player(c), IntegerArgumentType.getInteger(c, "pontos"))))));
    d.register(
        literal("rob")
            .then(
                argument("jogador", EntityArgumentType.player())
                    .executes(c -> reply(c, Robbery.attempt(player(c), target(c), false)))));
    d.register(
        literal("robbery")
            .then(literal("history").executes(c -> reply(c, history(Ledger.of(player(c)).thefts))))
            .then(
                literal("prepare").executes(c -> reply(c, Robbery.attempt(player(c), null, true))))
            .then(literal("run").executes(c -> reply(c, Robbery.attempt(player(c), null, false)))));
    d.register(
        literal("givekit")
            .requires(s -> s.hasPermissionLevel(2))
            .then(
                argument("jogador", EntityArgumentType.player())
                    .then(
                        argument("kit", StringArgumentType.word())
                            .suggests(
                                (c, b) -> CommandSource.suggestMatching(config.kits.keySet(), b))
                            .executes(
                                c -> {
                                  var p = target(c);
                                  String result =
                                      Trade.buy(
                                          p,
                                          "kit/" + StringArgumentType.getString(c, "kit"),
                                          1,
                                          true);
                                  notifyPlayer(p, result);
                                  return reply(c, result);
                                }))));
    d.register(
        literal("adminmoney")
            .requires(s -> s.hasPermissionLevel(2))
            .then(
                argument("jogador", EntityArgumentType.player())
                    .then(
                        argument("saldo", LongArgumentType.longArg(0, Settings.LIMIT))
                            .executes(
                                c -> {
                                  var p = target(c);
                                  var a = Ledger.of(p);
                                  a.record(
                                      LongArgumentType.getLong(c, "saldo") - a.balance, "Admin");
                                  notifyPlayer(p, "Saldo: $" + a.balance);
                                  return reply(c, "Saldo atualizado");
                                }))));
  }
}
