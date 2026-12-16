package dev.quickbuy;

import static dev.quickbuy.Scenarios.check;

import dev.quickbuy.economy.Ledger;
import java.io.File;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.*;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.render.entity.*;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.registry.Registry;

public final class VanillaMobsClient {
  private int stage, delay, blaze, skeleton, enderman;
  private volatile boolean checked;

  static void start() {
    new VanillaMobsClient().run();
  }

  private void run() {
    ClientTickEvents.END_CLIENT_TICK.register(this::tick);
  }

  private void tick(MinecraftClient client) {
    if (delay-- > 0) return;
    if (stage == 0 && client.currentScreen instanceof TitleScreen && client.getOverlay() == null) {
      stage = 1;
      client.startIntegratedServer("MigracaoQuickBuy");
    } else if (stage == 1
        && (client.currentScreen instanceof BackupPromptScreen
            || client.currentScreen instanceof ConfirmScreen)) {
      var buttons =
          client.currentScreen.children().stream()
              .filter(ButtonWidget.class::isInstance)
              .map(ButtonWidget.class::cast)
              .toList();
      if (!buttons.isEmpty())
        buttons.get(client.currentScreen instanceof BackupPromptScreen ? 1 : 0).onPress();
      delay = 10;
    } else if (stage == 1 && client.player != null && client.currentScreen == null) {
      stage = 2;
      client
          .getServer()
          .execute(
              () -> {
                var player = client.getServer().getPlayerManager().getPlayerList().get(0);
                var world = player.getWorld();
                check(Ledger.of(player).balance == 25000, "balance preserved from previous world");
                check(
                    !Registry.ITEM.containsId(new net.minecraft.util.Identifier("quickbuy:kiss")),
                    "removed item unavailable");
                var pos = player.getBlockPos();
                player.refreshPositionAndAngles(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
                var b = EntityType.BLAZE.create(world);
                b.refreshPositionAndAngles(
                    player.getX(), player.getY() + .4, player.getZ() + 3.5, 180, 0);
                b.setAiDisabled(true);
                b.setNoGravity(true);
                world.spawnEntity(b);
                blaze = b.getId();
                var s = EntityType.SKELETON.create(world);
                s.refreshPositionAndAngles(
                    player.getX() - 1.7, player.getY(), player.getZ() + 4.5, 180, 0);
                s.setAiDisabled(true);
                s.setNoGravity(true);
                s.equipStack(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
                world.spawnEntity(s);
                skeleton = s.getId();
                var e = EntityType.ENDERMAN.create(world);
                e.refreshPositionAndAngles(
                    player.getX() + 1.8, player.getY(), player.getZ() + 4.5, 180, 0);
                e.setAiDisabled(true);
                e.setNoGravity(true);
                world.spawnEntity(e);
                enderman = e.getId();
                checked = true;
              });
      delay = 45;
    } else if (stage == 2 && checked) {
      var b = client.world.getEntityById(blaze);
      var s = client.world.getEntityById(skeleton);
      var e = client.world.getEntityById(enderman);
      if (b == null || s == null || e == null) return;
      var dispatcher = client.getEntityRenderDispatcher();
      check(
          dispatcher.getRenderer(b).getClass() == BlazeEntityRenderer.class,
          "vanilla blaze renderer");
      check(
          dispatcher.getRenderer(s).getClass() == SkeletonEntityRenderer.class,
          "vanilla skeleton renderer");
      check(
          dispatcher.getRenderer(e).getClass() == EndermanEntityRenderer.class,
          "vanilla enderman renderer");
      ScreenshotRecorder.saveScreenshot(
          new File("."), "mobs-vanilla.png", client.getFramebuffer(), System.out::println);
      System.out.println("QB_VANILLA completed");
      stage = 3;
      delay = 20;
    } else if (stage == 3) {
      client.player.sendChatMessage("/quickbuy");
      stage = 4;
      delay = 25;
    } else if (stage == 4 && client.currentScreen instanceof dev.quickbuy.gui.ShopScreen) {
      int w = Math.min(524, client.currentScreen.width - 12);
      int h = Math.min(342, client.currentScreen.height - 12);
      client.currentScreen.mouseClicked(
          (client.currentScreen.width - w) / 2 + 150,
          (client.currentScreen.height - h) / 2 + h - 40,
          0);
      stage = 5;
      delay = 30;
    } else if (stage == 5) {
      check(
          client.player.getInventory().count(Items.NETHERITE_HELMET) == 1,
          "shop purchase delivered in migrated world");
      long balance =
          java.util.concurrent.CompletableFuture.supplyAsync(
                  () ->
                      Ledger.of(client.getServer().getPlayerManager().getPlayerList().get(0))
                          .balance,
                  client.getServer())
              .join();
      check(balance == 20500, "shop debit correct in migrated world");
      System.out.println("QB_SHOP completed");
      client.world.disconnect();
      client.disconnect();
      client.scheduleStop();
      stage = 6;
    }
  }
}
