package dev.quickbuy.mining;

import static dev.quickbuy.quickbuy.QuickBuy.config;

import java.util.*;
import net.fabricmc.fabric.api.event.player.*;
import net.minecraft.block.*;
import net.minecraft.item.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.*;
import net.minecraft.world.GameMode;

public final class Mining {
  private static final Map<ServerPlayerEntity, Hit> hits = new WeakHashMap<>();

  private static final class Hit {
    final BlockPos pos;
    final Direction.Axis axis;
    final ItemStack tool;

    Hit(BlockPos pos, Direction face, ItemStack tool) {
      this.pos = pos.toImmutable();
      this.axis = face.getAxis();
      this.tool = tool;
    }
  }

  public static List<BlockPos> plane(BlockPos center, Direction.Axis axis) {
    List<BlockPos> out = new ArrayList<>(9);
    out.add(center);
    for (int u = -1; u <= 1; u++)
      for (int v = -1; v <= 1; v++)
        if (u != 0 || v != 0) {
          out.add(
              axis == Direction.Axis.Y
                  ? center.add(u, 0, v)
                  : axis == Direction.Axis.X ? center.add(0, u, v) : center.add(u, v, 0));
        }
    return out;
  }

  public static boolean allowed(ServerPlayerEntity p, BlockPos pos) {
    return p.isAlive()
        && p.interactionManager.getGameMode() == GameMode.SURVIVAL
        && p.world.getWorldBorder().contains(pos)
        && p.world.canPlayerModifyAt(p, pos)
        && !p.isBlockBreakingRestricted(p.world, pos, GameMode.SURVIVAL)
        && p.squaredDistanceTo(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) <= 36;
  }

  public static int tier(ItemStack stack) {
    return stack.getItem() == Items.NETHERITE_PICKAXE && stack.hasNbt()
        ? stack.getNbt().getInt("QuickMine")
        : 0;
  }

  public static void register() {
    // AFTER can skip neighbors, but only BEFORE can protect the block under the crosshair.
    PlayerBlockBreakEvents.BEFORE.register(
        (world, player, pos, state, entity) ->
            !config.mining
                || tier(player.getMainHandStack()) == 0
                || !(entity instanceof net.minecraft.inventory.Inventory));
    AttackBlockCallback.EVENT.register(
        (player, world, hand, pos, face) -> {
          if (player instanceof ServerPlayerEntity) {
            ServerPlayerEntity p = (ServerPlayerEntity) player;
            hits.remove(p);
            ItemStack tool = p.getMainHandStack();
            if (config.mining && tier(tool) > 0 && tool.isSuitableFor(world.getBlockState(pos)))
              hits.put(p, new Hit(pos, face, tool));
          }
          return ActionResult.PASS;
        });
    PlayerBlockBreakEvents.AFTER.register(
        (world, player, pos, state, entity) -> {
          if (!(player instanceof ServerPlayerEntity)) return;
          ServerPlayerEntity p = (ServerPlayerEntity) player;
          Hit hit =
              hits.remove(
                  p); // consume before calling tryBreakBlock: nested events must not fan out
          if (hit == null
              || !hit.pos.equals(pos)
              || !config.mining
              || entity != null
              || !allowed(p, pos)) return;
          for (BlockPos next : plane(pos, hit.axis)) {
            if (next.equals(pos) || !allowed(p, next)) continue;
            if (hit.tool != p.getMainHandStack() || hit.tool.isEmpty()) break;
            BlockState block = world.getBlockState(next);
            if (block.isAir()
                || block.getHardness(world, next) < 0
                || block.hasBlockEntity()
                || world.getBlockEntity(next) != null
                || !hit.tool.isSuitableFor(block)
                || !p.canHarvest(block)) continue;
            p.interactionManager.tryBreakBlock(next);
          }
        });
  }
}
