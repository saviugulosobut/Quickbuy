package dev.quickbuy;

import static dev.quickbuy.quickbuy.QuickBuy.*;
import static net.minecraft.enchantment.Enchantments.*;

import com.mojang.authlib.GameProfile;
import dev.quickbuy.economy.*;
import dev.quickbuy.mining.*;
import dev.quickbuy.robbery.Robbery;
import dev.quickbuy.shop.Groups;
import dev.quickbuy.shop.Trade;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.block.*;
import net.minecraft.enchantment.*;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.item.*;
import net.minecraft.network.*;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.server.network.*;
import net.minecraft.util.Hand;
import net.minecraft.util.math.*;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.GameMode;

final class Scenarios {
  static void check(boolean condition, String name) {
    if (!condition) throw new AssertionError(name);
    System.out.println("QB_PASS " + name);
  }

  static ItemStack item(String id) {
    return catalog.offers.get(id).stacks[0].copy();
  }

  // Capture the effective prices and localized names seen by the integrated client.
  private static void exportOffers() {
    var rows = new ArrayList<Map<String, Object>>();
    for (var o : catalog.offers.values()) {
      var row = new LinkedHashMap<String, Object>();
      row.put("id", o.id);
      row.put(
          "nome",
          o.upgrade != null
              ? o.upgrade.getName(o.level).getString()
              : o.label.isEmpty() ? o.stacks[0].getName().getString() : o.label);
      row.put("compra", o.price);
      row.put("venda", o.sale);
      var groups = new ArrayList<String>();
      for (int i = 1; i < Groups.NAMES.length; i++)
        if ((o.groups & Groups.mask(i)) != 0) groups.add(i + " · " + Groups.NAMES[i]);
      row.put("categorias", groups);
      rows.add(row);
    }
    try {
      Files.writeString(Path.of("catalog.json"), dev.quickbuy.config.Settings.JSON.toJson(rows));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  static void economy(ServerPlayerEntity p) {
    exportOffers();
    var server = p.getServer();
    var world = p.getWorld();
    var a = Ledger.of(p);
    var inv = p.getInventory();
    check(
        inv.count(Items.NETHERITE_HELMET) == 1 && a.balance == config.initial - 4500,
        "network GUI purchase and debit");
    check(
        Registry.ITEM.stream()
            .allMatch(
                i ->
                    i == Items.AIR
                        || catalog.offers.containsKey(Registry.ITEM.getId(i).toString())),
        "all registry items");
    for (int n = 1; n <= 25; n++) {
      int bit = 1 << n;
      check(catalog.offers.values().stream().anyMatch(o -> (o.groups & bit) != 0), "category " + n);
    }
    long before = a.balance;
    check(
        Trade.buy(p, "breaker", 1, false).startsWith("!") && a.balance == before,
        "insufficient funds");
    check(
        Trade.buy(p, "minecraft:dirt", 0, false).startsWith("!")
            && Trade.buy(p, "minecraft:dirt", 65, false).startsWith("!"),
        "invalid quantities");
    check(
        !Trade.buy(p, "minecraft:dirt", 16, false).startsWith("!") && inv.count(Items.DIRT) == 16,
        "batch purchase");
    check(
        !Trade.sell(p, "minecraft:dirt", 16).startsWith("!")
            && inv.count(Items.DIRT) == 0
            && a.balance == before - 1280,
        "sale and exact balance");
    check(Trade.sell(p, "minecraft:dirt", 1).startsWith("!"), "no second sale");
    inv.clear();
    for (int i = 0; i < 35; i++) inv.setStack(i, new ItemStack(Items.STONE, 64));
    before = a.balance;
    check(
        Trade.buy(p, "kit/crystal", 1, false).startsWith("!")
            && inv.main.get(35).isEmpty()
            && a.balance == before,
        "full inventory atomic refusal");
    inv.clear();
    check(
        !Trade.buy(p, "kit/crystal", 1, false).startsWith("!")
            && inv.count(Items.TOTEM_OF_UNDYING) == 2
            && inv.count(Items.END_CRYSTAL) == 16,
        "crystal kit and totems");
    inv.clear();
    p.setExperienceLevel(10);
    p.setExperiencePoints(0);
    before = a.balance;
    Economy.exchange(p, 0);
    Economy.exchange(p, 0);
    check(
        p.experienceLevel == 0 && a.balance == before + config.tenLevels,
        "XP levels cannot repeat");
    p.setExperiencePoints(5);
    before = a.balance;
    Economy.exchange(p, 5);
    Economy.exchange(p, 5);
    check(a.balance == before + 10 && p.experienceProgress < 0.001, "XP points cannot repeat");
    before = a.balance;
    p.setExperienceLevel(32);
    p.setExperiencePoints(0);
    p.totalExperience = Integer.MAX_VALUE;
    check(Economy.exchange(p, 1629).startsWith("!"), "stale XP counter ignored");
    check(
        !Economy.exchange(p, 1628 - 352).startsWith("!")
            && p.experienceLevel == 16
            && p.experienceProgress == 0,
        "XP crosses both curve boundaries");
    check(
        !Economy.exchange(p, 352).startsWith("!")
            && p.experienceLevel == 0
            && p.totalExperience == 0,
        "all earned XP consumed");
    before = a.balance;
    ZombieEntity mob = new ZombieEntity(world);
    mob.refreshPositionAndAngles(p.getX(), p.getY(), p.getZ(), 0, 0);
    mob.damage(DamageSource.player(p), 1000);
    mob.onDeath(DamageSource.player(p));
    check(a.balance == before + 35, "zombie reward exactly once");
    var other =
        new ServerPlayerEntity(server, world, new GameProfile(UUID.randomUUID(), "QuickBuyPeer"));
    new ServerPlayNetworkHandler(server, new ClientConnection(NetworkSide.SERVERBOUND), other);
    other.refreshPositionAndAngles(p.getX(), p.getY(), p.getZ(), 0, 0);
    var b = Ledger.of(other);
    before = a.balance + b.balance;
    check(
        !Economy.pay(p, other, 99).startsWith("!")
            && a.balance + b.balance == before
            && b.balance == config.initial + 99,
        "transfer two accounts");
    config.robberyChance = 100;
    check(
        !Robbery.attempt(p, other, false).startsWith("!")
            && a.balance + b.balance == before
            && b.balance < config.initial + 99,
        "theft conserved");
    check(Robbery.attempt(p, other, false).startsWith("!"), "robbery cooldown");
    a.nextAttempt = 0;
    check(Robbery.attempt(p, other, false).startsWith("!"), "victim protection");
    b.protectedUntil = 0;
    config.robberyChance = 0;
    before = a.balance;
    Robbery.attempt(p, other, false);
    check(a.balance == before - config.penalty, "failed robbery penalty");
    a.nextAttempt = 0;
    config.robberyChance = 100;
    a.record(100000, "fixture");
    before = a.balance;
    Robbery.attempt(p, null, true);
    check(
        Robbery.attempt(p, null, false).startsWith("!") && a.balance == before - config.preparation,
        "heist preparation");
    a.readyAt = 1;
    Robbery.attempt(p, null, false);
    check(
        a.balance == before - config.preparation + config.heistReward && a.readyAt == 0,
        "billion heist");
    check(
        server.getCommandManager().execute(p.getCommandSource(), "quickbuy reload") == 1
            && config.robberyChance == 30,
        "reload");
    for (String cmd :
        "quickbuy shop balance money pay sell xpconvert rob robbery kits givekit adminmoney"
            .split(" "))
      check(
          server.getCommandManager().getDispatcher().getRoot().getChild(cmd) != null,
          "command " + cmd);
    ItemStack boots = catalog.offers.get("armor_ultra").stacks[3];
    check(
        EnchantmentHelper.getLevel(PROTECTION, boots) >= 4
            && EnchantmentHelper.getLevel(BLAST_PROTECTION, boots) >= 4
            && EnchantmentHelper.getLevel(FEATHER_FALLING, boots) > 0
            && EnchantmentHelper.getLevel(DEPTH_STRIDER, boots) > 0,
        "combined boots protections");
    ItemStack helmet = new ItemStack(Items.DIAMOND_HELMET);
    p.setStackInHand(Hand.MAIN_HAND, helmet);
    Trade.buy(p, "upgrade/minecraft:protection", 1, false);
    Trade.buy(p, "upgrade/minecraft:blast_protection", 1, false);
    check(
        EnchantmentHelper.getLevel(PROTECTION, helmet) == 5
            && EnchantmentHelper.getLevel(BLAST_PROTECTION, helmet) == 5,
        "direct incompatible upgrades");
    inv.clear();
  }

  static void mining(ServerPlayerEntity p) {
    var world = p.getWorld();
    int x = p.getBlockX(), z = p.getBlockZ();
    BlockPos base = new BlockPos(x, 100, z);
    world.setBlockState(base, Blocks.OBSIDIAN.getDefaultState());
    p.teleport(world, x + .5, 101, z + .5, 0, 0);
    p.setOnGround(true);
    p.changeGameMode(GameMode.SURVIVAL);
    BlockPos ore = base.up(2).south(3);
    world.setBlockState(ore, Blocks.DEEPSLATE.getDefaultState());
    float previous = 0;
    for (String name : List.of("fast", "faster", "extreme")) {
      p.setStackInHand(Hand.MAIN_HAND, item(name));
      float speed = world.getBlockState(ore).calcBlockBreakingDelta(p, world, ore);
      System.out.println("QB_SPEED " + name + " " + speed);
      check(speed > previous, "deepslate tier " + name);
      previous = speed;
    }
    BlockPos protectedPos = ore.east();
    PlayerBlockBreakEvents.BEFORE.register(
        (w, player, pos, state, entity) -> !pos.equals(protectedPos));
    for (Direction face : List.of(Direction.NORTH, Direction.WEST, Direction.UP)) {
      var center =
          switch (face) {
            case NORTH -> ore;
            case WEST -> base.up(2).east(3);
            default -> base.down(2);
          };
      List<BlockPos> plane = Mining.plane(center, face.getAxis());
      check(new HashSet<>(plane).size() == 9, "plane " + face);
      for (BlockPos pos : plane) world.setBlockState(pos, Blocks.DEEPSLATE.getDefaultState());
      if (face == Direction.NORTH) {
        world.setBlockState(ore.west(), Blocks.CHEST.getDefaultState());
        world.setBlockState(ore.up(), Blocks.BEDROCK.getDefaultState());
      }
      ItemStack pick = item("extreme_silk");
      var ench = EnchantmentHelper.get(pick);
      ench.remove(UNBREAKING);
      EnchantmentHelper.set(ench, pick);
      p.setStackInHand(Hand.MAIN_HAND, pick);
      p.interactionManager.processBlockBreakingAction(
          center, PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, face, world.getTopY());
      int expected = face == Direction.NORTH ? 6 : 9;
      long broken = plane.stream().filter(world::isAir).count();
      check(
          broken == expected && pick.getDamage() == expected,
          "actual 3x3 and durability "
              + face
              + " broken="
              + broken
              + " damage="
              + pick.getDamage());
      if (face == Direction.NORTH)
        check(
            world.getBlockState(ore.west()).isOf(Blocks.CHEST)
                && world.getBlockState(ore.up()).isOf(Blocks.BEDROCK)
                && world.getBlockState(protectedPos).isOf(Blocks.DEEPSLATE),
            "chest, unbreakable and protected neighbor");
      var drops =
          world.getEntitiesByClass(
              ItemEntity.class, new Box(center).expand(2), e -> e.getStack().isOf(Items.DEEPSLATE));
      check(
          drops.stream().mapToInt(e -> e.getStack().getCount()).sum() == expected,
          "exact Silk Touch drops " + face);
      drops.forEach(ItemEntity::discard);
    }
  }

  static void fortune(ServerPlayerEntity p) {
    var w = p.getWorld();
    var center = p.getBlockPos().up(2).north(3);
    var positions = Mining.plane(center, Direction.Axis.Z);
    for (BlockPos pos : positions)
      w.setBlockState(pos, Blocks.DEEPSLATE_DIAMOND_ORE.getDefaultState());
    var pick = item("extreme");
    p.setStackInHand(Hand.MAIN_HAND, pick);
    p.interactionManager.processBlockBreakingAction(
        center, PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, Direction.SOUTH, w.getTopY());
    var items =
        w.getEntitiesByClass(
            ItemEntity.class, new Box(center).expand(2), e -> e.getStack().isOf(Items.DIAMOND));
    int count = items.stream().mapToInt(e -> e.getStack().getCount()).sum();
    check(
        positions.stream().allMatch(w::isAir)
            && EnchantmentHelper.getLevel(FORTUNE, pick) == 4
            && count >= 9
            && count <= 45,
        "Fortune IV vanilla ore drops: " + count);
    items.forEach(ItemEntity::discard);
  }

  static BlockPos prepare(ServerPlayerEntity p, int y, boolean area) {
    var world = p.getWorld();
    BlockPos center = new BlockPos(p.getBlockX(), y, p.getBlockZ());
    for (BlockPos pos : Mining.plane(center, Direction.Axis.Y)) {
      world.setBlockState(pos, Blocks.BEDROCK.getDefaultState());
      for (int h = 1; h <= 5; h++) world.setBlockState(pos.up(h), Blocks.AIR.getDefaultState());
    }
    world.setBlockState(center.up().north(), Blocks.STONE.getDefaultState());
    p.teleport(world, center.getX() + .5, y + 2, center.getZ() - .5, 0, 68);
    config.bedrockArea = area;
    p.setStackInHand(Hand.MAIN_HAND, item("breaker"));
    check(
        ((net.minecraft.util.hit.BlockHitResult) p.raycast(4.5, 1, false))
            .getBlockPos()
            .equals(center),
        "raycast " + y);
    return center;
  }
}
