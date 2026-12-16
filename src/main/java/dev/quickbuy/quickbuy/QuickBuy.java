package dev.quickbuy.quickbuy;

import dev.quickbuy.commands.Commands;
import dev.quickbuy.config.Settings;
import dev.quickbuy.mining.*;
import dev.quickbuy.networking.Network;
import dev.quickbuy.shop.Catalog;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.LiteralText;
import org.slf4j.*;

public final class QuickBuy implements ModInitializer {
  public static Settings config = new Settings();
  public static Catalog catalog;
  public static boolean clientInstant;
  private static final Logger LOG = LoggerFactory.getLogger("quickbuy");

  public static boolean reload() {
    try {
      Settings next = Settings.read();
      Catalog offers = new Catalog(next);
      catalog = offers;
      config = next;
      Bedrock.reset();
      Network.reset();
      LOG.info("Quick Buy: {} ofertas", offers.offers.size());
      return true;
    } catch (Exception ex) {
      LOG.error("Configuração Quick Buy inválida", ex);
      return false;
    }
  }

  public static void notifyPlayer(ServerPlayerEntity player, String message) {
    player.sendMessage(new LiteralText("§bQuick Buy §8· §f" + message), false);
    Network.update(player, message);
  }

  @Override
  public void onInitialize() {
    ServerLifecycleEvents.SERVER_STARTING.register(
        server -> {
          if (!reload()) throw new IllegalStateException("Revise config/quickbuy.json");
        });
    ServerLifecycleEvents.SERVER_STOPPED.register(
        server -> {
          Bedrock.reset();
          Network.reset();
        });
    ServerTickEvents.END_SERVER_TICK.register(server -> Bedrock.tick(server.getTicks()));
    Mining.register();
    Network.register();
    Commands.register();
  }
}
