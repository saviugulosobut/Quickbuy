package dev.quickbuy;

import static dev.quickbuy.Scenarios.*;
import static dev.quickbuy.quickbuy.QuickBuy.*;

import com.mojang.authlib.GameProfile;
import dev.quickbuy.economy.*;
import dev.quickbuy.mining.Bedrock;
import dev.quickbuy.shop.PersonalKit;
import dev.quickbuy.shop.Trade;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.item.*;
import net.minecraft.network.*;
import net.minecraft.server.network.*;
import net.minecraft.test.*;
import net.minecraft.util.Hand;
import net.minecraft.util.math.*;
import net.minecraft.world.GameMode;

public final class ServerScenarios implements FabricGameTest {
  private ServerPlayerEntity player(TestContext ctx, String name, BlockPos pos) {
    var world = ctx.getWorld();
    var p =
        new ServerPlayerEntity(world.getServer(), world, new GameProfile(UUID.randomUUID(), name));
    new ServerPlayNetworkHandler(
        world.getServer(), new ClientConnection(NetworkSide.SERVERBOUND), p);
    p.changeGameMode(GameMode.SURVIVAL);
    p.refreshPositionAndAngles(pos.getX() + .5, pos.getY() + 1, pos.getZ() + .5, 0, 90);
    p.setStackInHand(Hand.MAIN_HAND, item("breaker"));
    return p;
  }

  @GameTest(structureName = EMPTY_STRUCTURE, tickLimit = 130)
  public void competingMiners(TestContext ctx) {
    BlockPos center = ctx.getAbsolutePos(new BlockPos(3, 2, 3));
    var w = ctx.getWorld();
    w.setBlockState(center, Blocks.BEDROCK.getDefaultState());
    var a = player(ctx, "First", center);
    var b = player(ctx, "Second", center);
    config.bedrockSeconds = 1;
    config.durability = 1;
    config.effects = false;
    for (int tick = 1; tick <= 100; tick++) {
      int n = tick;
      ctx.runAtTick(
          tick,
          () -> {
            if (n <= 15) Bedrock.signal(a, true);
            if (n == 16) Bedrock.signal(a, false);
            if (n >= 17 && n <= 30) Bedrock.signal(a, true);
            if (n == 31) a.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.NETHERITE_PICKAXE));
            if (n >= 31 && n < 55) Bedrock.signal(a, true);
            if (n == 55) {
              check(
                  w.getBlockState(center).isOf(Blocks.BEDROCK),
                  "release, swap and vanilla pick cannot finish");
              a.setStackInHand(Hand.MAIN_HAND, item("breaker"));
            }
            if (n >= 55 && n <= 74) {
              Bedrock.signal(a, true);
              Bedrock.signal(b, true);
            }
            if (n == 75) {
              check(w.isAir(center), "contested bedrock removed");
              var drops =
                  w.getEntitiesByClass(
                      ItemEntity.class,
                      new Box(center).expand(3),
                      e -> e.getStack().isOf(Items.BEDROCK));
              check(
                  drops.stream().mapToInt(e -> e.getStack().getCount()).sum() == 1,
                  "one drop across two miners");
              check(
                  a.getMainHandStack().isEmpty() != b.getMainHandStack().isEmpty(),
                  "only successful tool consumed");
              drops.forEach(ItemEntity::discard);
              w.setBlockState(center, Blocks.BEDROCK.getDefaultState());
              config.bedrockDrop = false;
              config.durability = 0;
              a.setStackInHand(Hand.MAIN_HAND, item("breaker"));
            }
            if (n >= 76 && n <= 95) Bedrock.signal(a, true);
            if (n == 96) {
              check(
                  w.isAir(center)
                      && w.getEntitiesByClass(
                              ItemEntity.class,
                              new Box(center).expand(3),
                              e -> e.getStack().isOf(Items.BEDROCK))
                          .isEmpty(),
                  "drop toggle");
              check(!a.getMainHandStack().isEmpty(), "unlimited uses");
              ctx.complete();
            }
          });
    }
  }

  @GameTest(structureName = EMPTY_STRUCTURE)
  public void progression(TestContext ctx) {
    var p = player(ctx, "Progress", ctx.getAbsolutePos(new BlockPos(3, 2, 3)));
    var a = Ledger.of(p);
    config.mobLimitPerMinute = 2;
    config.challengeKills = 2;
    config.challengeReward = 500;
    config.eventStartHour = 22;
    config.eventEndHour = 2;
    config.eventMultiplier = 3;
    check(
        Economy.multiplier(22) == 3 && Economy.multiplier(0) == 3 && Economy.multiplier(2) == 1,
        "event crosses midnight");
    config.eventStartHour = 0;
    config.eventEndHour = 0;
    for (int i = 0; i < 4; i++) Economy.reward(p, new ZombieEntity(ctx.getWorld()));
    check(a.kills == 2 && a.balance == config.initial + 710, "challenge event and farm cap");
    check(
        Trade.buy(p, "minecraft:stone", Integer.MAX_VALUE, false).startsWith("!"), "batch ceiling");
    check(
        !p.hasPermissionLevel(2)
            && p.getServer().getCommandManager().execute(p.getCommandSource(), "quickbuy reload")
                == 0,
        "non operator cannot reload");
    ctx.complete();
  }

  @GameTest(structureName = EMPTY_STRUCTURE)
  public void equipment(TestContext ctx) {
    var world = ctx.getWorld();
    BlockPos pos = ctx.getAbsolutePos(new BlockPos(3, 2, 3));
    var p = player(ctx, "Survival", pos);
    p.getInventory().clear();
    check(!Trade.buy(p, "minecraft:totem_of_undying", 1, false).startsWith("!"), "buy totem");
    // Simulated players are outside the player list: advance vanilla join invulnerability.
    for (int i = 0; i < 65; i++) p.tick();
    check(p.getMainHandStack().isOf(Items.TOTEM_OF_UNDYING), "totem in main hand");
    check(
        p.damage(net.minecraft.entity.damage.DamageSource.GENERIC, 100),
        "player received lethal hit");
    check(
        p.isAlive()
            && p.getHealth() == 1
            && p.getInventory().count(Items.TOTEM_OF_UNDYING) == 0
            && p.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.REGENERATION),
        "totem prevents lethal damage and is consumed");
    item("strength").finishUsing(world, p);
    check(
        p.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.STRENGTH),
        "potion applies real effect");
    var armor = catalog.offers.get("armor_ultra").stacks;
    for (var piece : armor) p.equipStack(((ArmorItem) piece.getItem()).getSlotType(), piece.copy());
    int protection =
        net.minecraft.enchantment.EnchantmentHelper.getProtectionAmount(
            p.getArmorItems(),
            net.minecraft.entity.damage.DamageSource.explosion(
                (net.minecraft.entity.LivingEntity) null));
    check(protection > 20, "vanilla enchantment calculation combines armor vs explosion");
    var target = pos.east(2);
    world.setBlockState(target, Blocks.OBSIDIAN.getDefaultState());
    world.setBlockState(target.up(), Blocks.AIR.getDefaultState());
    var hit =
        new net.minecraft.util.hit.BlockHitResult(
            Vec3d.ofCenter(target), Direction.UP, target, false);
    p.setStackInHand(Hand.MAIN_HAND, item("minecraft:end_crystal"));
    check(
        p.getMainHandStack().useOnBlock(new ItemUsageContext(p, Hand.MAIN_HAND, hit)).isAccepted()
            && !world
                .getEntitiesByClass(
                    net.minecraft.entity.decoration.EndCrystalEntity.class,
                    new Box(target.up()).expand(1),
                    e -> true)
                .isEmpty(),
        "crystal placement on obsidian");
    p.setStackInHand(Hand.MAIN_HAND, item("minecraft:bedrock"));
    BlockPos foundation = pos.west(2);
    world.setBlockState(foundation, Blocks.STONE.getDefaultState());
    hit =
        new net.minecraft.util.hit.BlockHitResult(
            Vec3d.ofCenter(foundation), Direction.UP, foundation, false);
    p.getMainHandStack().useOnBlock(new ItemUsageContext(p, Hand.MAIN_HAND, hit));
    check(world.getBlockState(foundation.up()).isOf(Blocks.BEDROCK), "bedrock placement");
    ctx.complete();
  }

  @GameTest(structureName = EMPTY_STRUCTURE)
  public void settings(TestContext ctx) {
    var settings = new dev.quickbuy.config.Settings();
    check(settings.bedrockSeconds == 5, "default bedrock duration five seconds");
    var breaker = item("breaker");
    var rapid = item("extreme");
    check(
        dev.quickbuy.mining.Bedrock.isBreaker(breaker)
            && dev.quickbuy.mining.Mining.tier(breaker) == 0
            && !dev.quickbuy.mining.Bedrock.isBreaker(rapid)
            && dev.quickbuy.mining.Mining.tier(rapid) == 3,
        "bedrock and rapid 3x3 tools have separate capabilities");
    var previous =
        dev.quickbuy.config.Settings.JSON.fromJson(
            "{\"bedrockArea\":true,\"bedrockSeconds\":5}", dev.quickbuy.config.Settings.class);
    check(
        previous.bedrockSeconds == 5
            && !dev.quickbuy.config.Settings.JSON.toJson(previous).contains("bedrockArea"),
        "legacy area setting ignored");
    settings.instant = true;
    settings.prices.put("minecraft:bedrock", 800L);
    settings.bedrockSell = 999;
    settings.disabled.add("minecraft:totem_of_undying");
    settings.categories.put("minecraft:bedrock", java.util.List.of(25));
    var offers = new dev.quickbuy.shop.Catalog(settings).offers;
    var rock = offers.get("minecraft:bedrock");
    check(
        rock.price == 800 && rock.sale == 800 && rock.groups == (1 << 25),
        "price, resale ceiling and category override");
    check(
        !offers.containsKey("kit/full") && !offers.containsKey("minecraft:totem_of_undying"),
        "dependent kits disabled");
    var pos = ctx.getAbsolutePos(new BlockPos(3, 2, 3));
    var p = player(ctx, "Instant", pos);
    p.setStackInHand(Hand.MAIN_HAND, offers.get("instant").stacks[0].copy());
    config.instant = true;
    try {
      check(
          Blocks.OBSIDIAN.getDefaultState().calcBlockBreakingDelta(p, p.world, pos) == 1,
          "instant obsidian");
      check(
          Blocks.BEDROCK.getDefaultState().calcBlockBreakingDelta(p, p.world, pos) == 0,
          "instant excludes bedrock");
    } finally {
      config.instant = false;
    }
    settings.kits.put("resale", java.util.Map.of("bedrock", 2));
    settings.prices.put("kit/resale", 500L);
    boolean rejected = false;
    try {
      new dev.quickbuy.shop.Catalog(settings);
    } catch (IllegalArgumentException invalid) {
      rejected = true;
    }
    check(rejected, "reject kit cheaper than direct resale");
    ctx.complete();
  }

  @GameTest(structureName = EMPTY_STRUCTURE)
  public void personalKit(TestContext ctx) {
    var player = player(ctx, "KitBuyer", ctx.getAbsolutePos(new BlockPos(3, 2, 3)));
    var account = Ledger.of(player);
    var bag = player.getInventory();
    long before = account.balance;
    PersonalKit.edit(player, "minecraft:dirt", 3);
    String old = "personal/" + account.kitRevision;
    PersonalKit.edit(player, "minecraft:stone", 2);
    String current = "personal/" + account.kitRevision;
    check(
        Trade.buy(player, old, 1, false).startsWith("!") && account.balance == before,
        "stale quote refused");
    check(
        PersonalKit.edit(player, "minecraft:totem_of_undying", 37).startsWith("!")
            && account.kit.size() == 2,
        "oversized edit rolled back");
    for (int i = 1; i < 36; i++) bag.setStack(i, new ItemStack(Items.GRAVEL, 64));
    bag.setStack(0, ItemStack.EMPTY);
    check(
        Trade.buy(player, current, 1, false).startsWith("!")
            && bag.getStack(0).isEmpty()
            && account.balance == before,
        "personal kit space check atomic");
    bag.clear();
    long total =
        catalog.offers.get("minecraft:dirt").price * 3
            + catalog.offers.get("minecraft:stone").price * 2;
    check(
        !Trade.buy(player, current, 1, false).startsWith("!")
            && bag.count(Items.DIRT) == 3
            && bag.count(Items.STONE) == 2
            && account.balance == before - total,
        "personal kit delivered and charged once");
    PersonalKit.edit(player, "minecraft:dirt", 0);
    check(
        account.kit.size() == 1 && account.kit.get("minecraft:stone") == 2,
        "remove one ingredient");
    PersonalKit.edit(player, "", 0);
    check(
        account.kit.isEmpty() && PersonalKit.quote(account.kit) == null, "cannot buy cleared kit");
    ctx.complete();
  }

  @GameTest(structureName = EMPTY_STRUCTURE)
  public void container(TestContext ctx) {
    var pos = ctx.getAbsolutePos(new BlockPos(3, 2, 3));
    var world = ctx.getWorld();
    var p = player(ctx, "Storage", pos);
    world.setBlockState(pos, Blocks.FURNACE.getDefaultState());
    var storage = (net.minecraft.inventory.Inventory) world.getBlockEntity(pos);
    storage.setStack(0, new ItemStack(Items.RAW_IRON, 6));
    p.setStackInHand(Hand.MAIN_HAND, item("extreme"));
    p.interactionManager.tryBreakBlock(pos);
    check(
        world.getBlockEntity(pos) == storage && storage.getStack(0).getCount() == 6,
        "direct 3x3 hit preserves furnace and contents");
    p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
    check(
        p.interactionManager.tryBreakBlock(pos) && world.isAir(pos),
        "ordinary pick can recover furnace");
    ctx.complete();
  }

  @GameTest(structureName = EMPTY_STRUCTURE)
  public void migrateOldAccount(TestContext ctx) throws Exception {
    String removed = dev.quickbuy.migration.LegacyItems.REMOVED_ITEM;
    check(
        !net.minecraft.util.registry.Registry.ITEM.containsId(
            new net.minecraft.util.Identifier(removed)),
        "removed item is not registered");
    var uuid = java.util.UUID.randomUUID();
    var tag = new net.minecraft.nbt.NbtCompound();
    String old =
        "{\"balance\":45678,\"nextKiss\":1234,\"kitRevision\":7,\"kit\":{\"quickbuy:kiss\":1,\"minecraft:dirt\":3},\"stars\":[\"quickbuy:kiss\",\"minecraft:stone\"],\"purchases\":{\"quickbuy:kiss\":1,\"minecraft:stone\":2}}";
    tag.putByteArray(uuid.toString(), old.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    var read = Ledger.class.getDeclaredMethod("read", net.minecraft.nbt.NbtCompound.class);
    read.setAccessible(true);
    var state = (Ledger) read.invoke(null, tag);
    var saved = new net.minecraft.nbt.NbtCompound();
    ((net.minecraft.world.PersistentState) state).writeNbt(saved);
    String json =
        new String(saved.getByteArray(uuid.toString()), java.nio.charset.StandardCharsets.UTF_8);
    var account = dev.quickbuy.config.Settings.JSON.fromJson(json, Ledger.Account.class);
    check(
        account.balance == 45678
            && account.kitRevision == 8
            && account.kit.size() == 1
            && account.kit.get("minecraft:dirt") == 3,
        "old personal kit migrated without changing balance or other ingredients");
    check(
        !account.stars.contains(removed)
            && account.stars.contains("minecraft:stone")
            && account.purchases.get("minecraft:stone") == 2
            && !account.purchases.containsKey(removed),
        "other favorites and purchase counts preserved");
    check(!json.contains("nextKiss"), "obsolete field not written");
    var settings = new dev.quickbuy.config.Settings();
    settings.kits.put("old", java.util.Map.of(removed, 1, "minecraft:dirt", 3));
    var offers = new dev.quickbuy.shop.Catalog(settings).offers;
    check(
        !offers.containsKey("kit/old") && offers.containsKey("kit/crystal"),
        "legacy preset skipped and unrelated kits retained");
    settings.kits.put("invalid", java.util.Map.of("quickbuy:no_such_item", 1));
    boolean rejected = false;
    try {
      new dev.quickbuy.shop.Catalog(settings);
    } catch (IllegalArgumentException e) {
      rejected = true;
    }
    check(rejected, "other invalid configured items still rejected");
    ctx.complete();
  }
}
