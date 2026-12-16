package dev.quickbuy;

import static dev.quickbuy.Scenarios.check;
import static dev.quickbuy.quickbuy.QuickBuy.config;

import dev.quickbuy.economy.Ledger;
import dev.quickbuy.gui.ShopScreen;
import dev.quickbuy.mining.Bedrock;
import java.io.File;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.*;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Items;
import net.minecraft.resource.DataPackSettings;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.*;
import net.minecraft.util.registry.*;
import net.minecraft.world.*;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.chunk.*;
import net.minecraft.world.level.LevelInfo;

public final class Smoke implements ClientModInitializer {
  private final String world = "QuickBuySmoke-" + System.currentTimeMillis();
  private volatile int stage;
  private int wait, elapsed, heldTicks;
  private BlockPos center;
  private long balance;

  @Override
  public void onInitializeClient() {
    if (Boolean.getBoolean("quickbuy.visual")) {
      VanillaMobsClient.start();
      return;
    }
    System.out.println("QB_TEST started");
    if (System.getProperty("quickbuy.guest") != null) {
      LocalPair.join(Integer.getInteger("quickbuy.guest"));
      return;
    }
    ClientTickEvents.END_CLIENT_TICK.register(this::step);
    ServerTickEvents.START_SERVER_TICK.register(
        s -> {
          if (s.getPlayerManager().getPlayerList().isEmpty()) return;
          ServerPlayerEntity p = s.getPlayerManager().getPlayerList().get(0);
          if (stage == 4) {
            check(Ledger.of(p).stars.contains("armor_pvp_0"), "GUI favorite");
            check(Ledger.of(p).stars.contains("kit/crystal"), "cached menu after resize");
            Scenarios.economy(p);
            Scenarios.mining(p);
            Scenarios.fortune(p);
            center = Scenarios.prepare(p, -64, false);
            elapsed = 0;
            stage = 5;
          }
          if (stage == 5 || stage == 6) {
            var w = p.getWorld();
            int duration = config.bedrockSeconds * 20;
            if (stage == 6 && !w.isAir(center)) {
              if (elapsed == duration - 1)
                check(
                    dev.quickbuy.mining.Mining.plane(center, Direction.Axis.Y).stream()
                        .allMatch(pos -> w.getBlockState(pos).isOf(Blocks.BEDROCK)),
                    "all nine present before 700 ticks");
              if (++elapsed > duration + 240)
                throw new AssertionError("Client attack input did not reach server");
            } else if (stage == 5 && elapsed < duration) {
              if (elapsed == duration - 1)
                check(w.getBlockState(center).isOf(Blocks.BEDROCK), "not early " + duration);
              Bedrock.signal(p, true);
              Bedrock.signal(p, true);
              elapsed++;
            } else {
              int expected = stage == 5 ? 1 : 9;
              long broken =
                  dev.quickbuy.mining.Mining.plane(center, Direction.Axis.Y).stream()
                      .filter(w::isAir)
                      .count();
              check(broken == expected, "bedrock count " + broken + " at " + center);
              var drops =
                  w.getEntitiesByClass(
                      ItemEntity.class,
                      new Box(center).expand(6),
                      e -> e.getStack().isOf(Items.BEDROCK));
              int count = drops.stream().mapToInt(e -> e.getStack().getCount()).sum();
              check(count == expected, "bedrock drops " + count);
              drops.forEach(e -> e.onPlayerCollision(p));
              if (stage == 5) {
                center = Scenarios.prepare(p, 80, true);
                elapsed = 0;
                stage = 6;
              } else {
                check(p.getInventory().count(Items.BEDROCK) == 10, "real bedrock pickup");
                w.setBlockState(center.east(3), Blocks.CHEST.getDefaultState());
                var chest =
                    (net.minecraft.block.entity.ChestBlockEntity) w.getBlockEntity(center.east(3));
                int slot =
                    p.getInventory()
                        .getSlotWithStack(new net.minecraft.item.ItemStack(Items.BEDROCK));
                chest.setStack(0, p.getInventory().removeStack(slot, 1));
                chest.setStack(1, Scenarios.item("armor_ultra_3"));
                chest.markDirty();
                balance = Ledger.of(p).balance;
                s.save(false, true, true);
                stage = 7;
              }
            }
          } else if (stage == 9 && p.age > 10) {
            var chest =
                (net.minecraft.block.entity.ChestBlockEntity)
                    p.world.getBlockEntity(center.east(3));
            check(
                chest != null
                    && chest.getStack(0).isOf(Items.BEDROCK)
                    && chest.getStack(0).getCount() == 1,
                "persistent chest bedrock");
            check(
                p.getInventory().count(Items.BEDROCK) == 9 && Ledger.of(p).balance == balance,
                "rejoin inventory and money");
            check(p.world.isAir(center), "saved bedrock removal");
            var boots = chest.getStack(1);
            check(
                net.minecraft.enchantment.EnchantmentHelper.getLevel(
                            net.minecraft.enchantment.Enchantments.PROTECTION, boots)
                        == 10
                    && net.minecraft.enchantment.EnchantmentHelper.getLevel(
                            net.minecraft.enchantment.Enchantments.BLAST_PROTECTION, boots)
                        == 10,
                "combined protection persisted");
            check(
                p.getMainHandStack().getOrCreateNbt().getInt("QuickUses") == 9,
                "breaker durability persisted");
            check(
                Ledger.of(p).stars.contains("armor_pvp_0")
                    && Ledger.of(p).purchases.get("armor_pvp_0") == 1L,
                "favorites and purchases after rejoin");
            check(Ledger.of(p).kit.get("minecraft:end_crystal") == 16, "copied kit persisted");
            stage = 10;
          } else if (stage == 20) {
            check(Ledger.of(p).balance == balance - 8000, "expensive buy and resale net debit");
            stage = 22;
          } else if (stage == 28) {
            check(
                Ledger.of(p).balance == balance - 8000 - 13300
                    && p.getInventory().count(Items.END_CRYSTAL) == 16
                    && p.getInventory().count(Items.POTION) == 3,
                "personal kit debit and contents");
            stage = 21;
          }
        });
  }

  private void step(MinecraftClient c) {
    if (wait-- > 0) return;
    if (stage == 14) {
      LocalPair.hostTick(c);
      return;
    }
    if (stage == 1
        && Boolean.getBoolean("quickbuy.pair")
        && c.player != null
        && c.currentScreen == null) {
      stage = 14;
      LocalPair.host(c.getServer());
      return;
    }
    if ((stage == 1 && c.currentScreen instanceof ConfirmScreen)
        || (stage == 9 && c.currentScreen instanceof BackupPromptScreen)) {
      // Only this freshly generated disposable test world uses the custom flat generator.
      var buttons =
          c.currentScreen.children().stream()
              .filter(ButtonWidget.class::isInstance)
              .map(ButtonWidget.class::cast)
              .toList();
      buttons.get(stage == 1 ? 0 : 1).onPress();
      return;
    }
    if (stage == 0 && c.currentScreen instanceof TitleScreen && c.getOverlay() == null) {
      stage = 1;
      var registry = DynamicRegistryManager.createAndLoad();
      var info =
          new LevelInfo(
              world,
              GameMode.SURVIVAL,
              false,
              Boolean.getBoolean("quickbuy.pair") ? Difficulty.PEACEFUL : Difficulty.NORMAL,
              true,
              new GameRules(),
              DataPackSettings.SAFE_MODE);
      var sets = registry.get(Registry.STRUCTURE_SET_KEY);
      var flat =
          new FlatChunkGenerator(
              sets,
              FlatChunkGeneratorConfig.getDefaultConfig(registry.get(Registry.BIOME_KEY), sets));
      var defaults = GeneratorOptions.getDefaultOptions(registry);
      var dimensions =
          GeneratorOptions.getRegistryWithReplacedOverworldGenerator(
              registry.get(Registry.DIMENSION_TYPE_KEY), defaults.getDimensions(), flat);
      c.createWorld(
          world,
          info,
          registry,
          new GeneratorOptions(defaults.getSeed(), false, false, dimensions));
    } else if (stage == 1 && c.player != null && c.currentScreen == null) {
      stage = 2;
      wait = 15;
      net.minecraft.client.option.KeyBinding.onKeyPressed(
          net.minecraft.client.util.InputUtil.Type.KEYSYM.createFromCode(
              org.lwjgl.glfw.GLFW.GLFW_KEY_B));
    } else if (stage == 2 && c.currentScreen instanceof ShopScreen) {
      stage = 3;
      wait = 15;
      ScreenshotRecorder.saveScreenshot(
          new File("."), "shop.png", c.getFramebuffer(), System.out::println);
      int width = Math.min(524, c.currentScreen.width - 12),
          height = Math.min(342, c.currentScreen.height - 12);
      int x = (c.currentScreen.width - width) / 2, y = (c.currentScreen.height - height) / 2;
      c.currentScreen.mouseClicked(x + width - 19, y + 58, 0);
      c.currentScreen.mouseClicked(x + 150, y + height - 40, 0);
      System.out.println("QB_TEST opened");
    } else if (stage == 3) {
      check(c.player.getInventory().count(Items.NETHERITE_HELMET) == 1, "client inventory sync");
      c.setScreen(null);
      c.options.guiScale = 3;
      c.onResolutionChanged();
      c.player.sendChatMessage("/kits");
      stage = 12;
      wait = 14;
    } else if (stage == 12 && c.currentScreen instanceof ShopScreen) {
      ScreenshotRecorder.saveScreenshot(
          new File("."), "kits.png", c.getFramebuffer(), System.out::println);
      int width = Math.min(524, c.currentScreen.width - 12),
          height = Math.min(342, c.currentScreen.height - 12);
      c.currentScreen.mouseClicked(
          (c.currentScreen.width - width) / 2 + width - 19,
          (c.currentScreen.height - height) / 2 + 58,
          0);
      c.currentScreen.mouseClicked(
          (c.currentScreen.width - width) / 2 + width - 24,
          (c.currentScreen.height - height) / 2 + height - 19,
          0);
      wait = 10;
      stage = 13;
    } else if (stage == 13) {
      c.setScreen(null);
      c.options.guiScale = 2;
      c.onResolutionChanged();
      stage = 4;
    } else if (stage == 6) {
      c.options.attackKey.setPressed(true);
      if (++heldTicks == 352)
        ScreenshotRecorder.saveScreenshot(
            new File("."), "breaker.png", c.getFramebuffer(), System.out::println);
    } else if (stage == 7) {
      c.options.attackKey.setPressed(false);
      stage = 8;
      c.world.disconnect();
      c.disconnect(new TitleScreen());
      wait = 10;
    } else if (stage == 8) {
      stage = 9;
      c.startIntegratedServer(world);
    } else if (stage == 10 && c.player != null && c.currentScreen == null) {
      c.player.sendChatMessage("/quickbuy");
      stage = 15;
      wait = 15;
    } else if (stage >= 15 && stage <= 19 && c.currentScreen instanceof ShopScreen) {
      int width = Math.min(524, c.currentScreen.width - 12),
          height = Math.min(342, c.currentScreen.height - 12);
      int x = (c.currentScreen.width - width) / 2, y = (c.currentScreen.height - height) / 2;
      switch (stage) {
        case 15 -> {
          c.currentScreen.mouseClicked(x + width - 45, y + 35, 0);
          for (char letter : "minecraft:bedrock".toCharArray())
            c.currentScreen.charTyped(letter, 0);
        }
        case 16 -> c.currentScreen.mouseClicked(x + 150, y + height - 40, 0);
        case 17 -> {
          check(
              c.player.getInventory().count(Items.BEDROCK) == 9,
              "first click only requests confirmation");
          ScreenshotRecorder.saveScreenshot(
              new File("."), "confirm.png", c.getFramebuffer(), System.out::println);
          c.currentScreen.mouseClicked(x + 150, y + height - 40, 0);
        }
        case 18 -> {
          check(
              c.player.getInventory().count(Items.BEDROCK) == 10, "search and confirmed purchase");
          c.currentScreen.mouseClicked(x + width - 40, y + height - 40, 0);
        }
        case 19 -> check(c.player.getInventory().count(Items.BEDROCK) == 9, "GUI resale");
      }
      stage++;
      wait = 10;
    } else if (stage >= 22 && stage <= 27 && c.currentScreen instanceof ShopScreen) {
      int width = Math.min(524, c.currentScreen.width - 12),
          height = Math.min(342, c.currentScreen.height - 12);
      int x = (c.currentScreen.width - width) / 2, y = (c.currentScreen.height - height) / 2;
      switch (stage) {
        case 22 -> c.currentScreen.mouseClicked(x + 37, y + 130, 0);
        case 23 -> c.currentScreen.mouseClicked(x + 70, y + height - 40, 0);
        case 24 -> c.currentScreen.mouseClicked(x + width - 24, y + height - 19, 0);
        case 25 -> {
          ScreenshotRecorder.saveScreenshot(
              new File("."), "personal.png", c.getFramebuffer(), System.out::println);
          c.currentScreen.mouseClicked(x + 150, y + height - 40, 0);
        }
        case 26 -> c.currentScreen.mouseClicked(x + 150, y + height - 40, 0);
        case 27 ->
            check(
                c.player.getInventory().count(Items.END_CRYSTAL) == 16, "personal kit client sync");
      }
      stage++;
      wait = 10;
    } else if (stage == 21) {
      stage = 11;
      c.world.disconnect();
      c.disconnect();
      c.scheduleStop();
      System.out.println("QB_TEST completed");
    }
  }
}
