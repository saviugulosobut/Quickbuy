package dev.quickbuy;

import static dev.quickbuy.Scenarios.check;

import dev.quickbuy.economy.Ledger;
import dev.quickbuy.gui.ShopScreen;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.*;
import net.minecraft.client.network.*;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;

/** Optional two-JVM test, confined to a disposable world and the loopback interface. */
final class LocalPair {
  private static final String GUEST = "QuickBuyPeer";
  private static Process guest;
  private static int state, delay;
  private static volatile boolean finished;

  static void host(MinecraftServer server) {
    try {
      var address = InetAddress.getByName("127.0.0.1");
      int port;
      try (ServerSocket socket = new ServerSocket(0, 1, address)) {
        port = socket.getLocalPort();
      }
      server.setOnlineMode(false);
      server.getNetworkIo().bind(address, port);
      Path dir = Files.createTempDirectory(Path.of("."), "peer-");
      Files.writeString(
          dir.resolve("options.txt"),
          "version:2975\n"
              + "renderDistance:2\n"
              + "simulationDistance:5\n"
              + "maxFps:20\n"
              + "guiScale:2\n"
              + "pauseOnLostFocus:false\n");
      List<String> cmd =
          new ArrayList<>(
              List.of(
                  Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                  "-Xmx1200m",
                  "-XX:ActiveProcessorCount=2",
                  "-Dquickbuy.guest=" + port,
                  "-cp",
                  System.getProperty("java.class.path")));
      cmd.add("-Dfabric.dli.config=" + System.getProperty("quickbuy.launch"));
      cmd.add("-Dfabric.dli.env=client");
      cmd.add("-Dfabric.dli.main=net.fabricmc.loader.impl.launch.knot.KnotClient");
      cmd.addAll(
          List.of(
              "net.fabricmc.devlaunchinjector.Main",
              "--username",
              GUEST,
              "--width",
              "760",
              "--height",
              "540"));
      guest = new ProcessBuilder(cmd).directory(dir.toFile()).inheritIO().start();
      Runtime.getRuntime().addShutdownHook(new Thread(() -> guest.destroy()));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  static void hostTick(MinecraftClient c) {
    if (!guest.isAlive()) {
      check(guest.exitValue() == 0 && finished, "both client processes");
      c.world.disconnect();
      c.disconnect();
      c.scheduleStop();
      System.out.println("QB_PAIR completed");
      return;
    }
    var server = c.getServer();
    if (c.player.age % 10 != 0 || finished) return;
    server.execute(
        () -> {
          var second = server.getPlayerManager().getPlayer(GUEST);
          if (second == null) return;
          var first = server.getPlayerManager().getPlayer("QuickBuyTester");
          if (second.age > 240 && state == 0) {
            state = 1;
            check(
                server
                        .getCommandManager()
                        .execute(first.getCommandSource(), "pay " + GUEST + " 1234")
                    == 1,
                "multiplayer pay");
          }
          if (state == 1 && Ledger.of(first).balance == 24000) {
            check(
                Ledger.of(second).balance == 21500
                    && second.getInventory().count(Items.NETHERITE_HELMET) == 1,
                "two real inventories, debits and transfers");
            // Isolate team/position checks from the random roll and preparation timer.
            var config = dev.quickbuy.quickbuy.QuickBuy.config;
            config.heistTeamSize = 2;
            config.preparation = 1000;
            config.robberyChance = 100;
            var account = Ledger.of(first);
            var commands = server.getCommandManager();
            var source = first.getCommandSource();
            check(
                commands.execute(source, "robbery prepare") == 1 && account.balance == 23000,
                "team heist preparation");
            account.readyAt = 1;
            check(
                commands.execute(source, "robbery run") == 0 && account.readyAt == 1,
                "missing teammate refused");
            var console = server.getCommandSource();
            commands.execute(console, "team add donuts");
            commands.execute(console, "team join donuts @a");
            commands.execute(console, "execute at QuickBuyTester run tp QuickBuyPeer ~32 ~ ~");
            check(
                commands.execute(source, "robbery run") == 0 && account.readyAt == 1,
                "distant teammate refused");
            commands.execute(console, "tp QuickBuyPeer QuickBuyTester");
            check(
                commands.execute(source, "robbery run") == 1
                    && account.balance == 1000023000L
                    && account.readyAt == 0
                    && Ledger.of(second).balance == 21500,
                "nearby team heist paid once to organizer");
            finished = true;
          }
        });
  }

  static void join(int port) {
    ClientTickEvents.END_CLIENT_TICK.register(
        c -> {
          if (delay-- > 0) return;
          if (state == 0 && c.currentScreen instanceof TitleScreen && c.getOverlay() == null) {
            String address = "127.0.0.1:" + port;
            ConnectScreen.connect(
                c.currentScreen,
                c,
                ServerAddress.parse(address),
                new ServerInfo("QuickBuyTest", address, false));
            state = 1;
          } else if (state == 1 && c.player != null && c.currentScreen == null) {
            c.player.sendChatMessage("/shop");
            state = 2;
            delay = 15;
          } else if (state == 2
              && c.currentScreen instanceof ShopScreen shop
              && balance(shop) == 26234) {
            check(true, "remote shop displays paid balance");
            int width = Math.min(524, c.currentScreen.width - 12),
                height = Math.min(342, c.currentScreen.height - 12);
            c.currentScreen.mouseClicked(
                (c.currentScreen.width - width) / 2 + 150,
                (c.currentScreen.height - height) / 2 + height - 40,
                0);
            state = 3;
          } else if (state == 3
              && c.currentScreen instanceof ShopScreen shop
              && balance(shop) == 21734
              && c.player.getInventory().count(Items.NETHERITE_HELMET) == 1) {
            check(true, "remote shop purchase synchronized");
            c.setScreen(null);
            c.player.sendChatMessage("/pay QuickBuyTester 234");
            state = 4;
            delay = 45;
          } else if (state == 4) {
            state = 5;
            c.world.disconnect();
            c.disconnect();
            c.scheduleStop();
          }
        });
  }

  private static long balance(ShopScreen screen) {
    try {
      var field = ShopScreen.class.getDeclaredField("money");
      field.setAccessible(true);
      return field.getLong(screen);
    } catch (ReflectiveOperationException ex) {
      throw new AssertionError(ex);
    }
  }
}
