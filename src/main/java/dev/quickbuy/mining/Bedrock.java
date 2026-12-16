package dev.quickbuy.mining;

import static dev.quickbuy.quickbuy.QuickBuy.config;

import java.util.*;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.block.*;
import net.minecraft.item.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.*;
import net.minecraft.text.LiteralText;
import net.minecraft.util.hit.*;
import net.minecraft.util.math.*;

public final class Bedrock {
  private static final Map<ServerPlayerEntity, Bedrock> active = new HashMap<>();
  private final ServerWorld world;
  private final BlockPos center;
  private final ItemStack tool;
  private final Map<BlockPos, Integer> progress = new LinkedHashMap<>();
  private int lastSignal, lastTick = -1;

  private Bedrock(ServerPlayerEntity p, BlockHitResult hit) {
    center = hit.getBlockPos().toImmutable();
    world = p.getWorld();
    tool = p.getMainHandStack();
    for (BlockPos pos :
        config.bedrockArea
            ? Mining.plane(center, hit.getSide().getAxis())
            : Collections.singletonList(center)) {
      if (world.getBlockState(pos).isOf(Blocks.BEDROCK) && Mining.allowed(p, pos))
        progress.put(pos, 0);
    }
  }

  public static boolean isBreaker(ItemStack stack) {
    return stack.getItem() == Items.NETHERITE_PICKAXE
        && stack.hasNbt()
        && stack.getNbt().getBoolean("QuickBreaker");
  }

  private static BlockHitResult target(ServerPlayerEntity p) {
    if (!config.bedrock
        || !isBreaker(p.getMainHandStack())
        || (config.operatorsOnly && !p.hasPermissionLevel(2))) return null;
    HitResult hit = p.raycast(4.5, 1, false);
    if (hit.getType() != HitResult.Type.BLOCK) return null;
    BlockHitResult block = (BlockHitResult) hit;
    return p.world.getBlockState(block.getBlockPos()).isOf(Blocks.BEDROCK)
            && Mining.allowed(p, block.getBlockPos())
        ? block
        : null;
  }

  public static void signal(ServerPlayerEntity p, boolean held) {
    if (!held) {
      cancel(p);
      return;
    }
    int tick = p.getServer().getTicks();
    Bedrock job = active.get(p);
    if (job == null) {
      BlockHitResult hit = target(p);
      if (hit == null) return;
      job = new Bedrock(p, hit);
      active.put(p, job);
    }
    job.lastSignal = tick;
  }

  public static void cancel(ServerPlayerEntity p) {
    if (active.remove(p) != null) p.sendMessage(new LiteralText(""), true);
  }

  public static void reset() {
    active.clear();
  }

  public static void tick(int tick) {
    for (Iterator<Map.Entry<ServerPlayerEntity, Bedrock>> it = active.entrySet().iterator();
        it.hasNext(); ) {
      Map.Entry<ServerPlayerEntity, Bedrock> entry = it.next();
      ServerPlayerEntity p = entry.getKey();
      if (p.isDisconnected() || !entry.getValue().advance(p, tick)) {
        it.remove();
        if (!p.isDisconnected()) p.sendMessage(new LiteralText(""), true);
      }
    }
  }

  private boolean advance(ServerPlayerEntity p, int tick) {
    if (tick - lastSignal > 5 || tool != p.getMainHandStack() || p.world != world) return false;
    BlockHitResult hit = target(p);
    if (hit == null || !center.equals(hit.getBlockPos())) return false;
    if (lastTick == tick) return true;
    lastTick = tick;
    int duration = config.bedrockSeconds * 20;
    for (Iterator<Map.Entry<BlockPos, Integer>> it = progress.entrySet().iterator();
        it.hasNext(); ) {
      Map.Entry<BlockPos, Integer> entry = it.next();
      BlockPos pos = entry.getKey();
      BlockState state = world.getBlockState(pos);
      if (!state.isOf(Blocks.BEDROCK) || !Mining.allowed(p, pos)) {
        it.remove();
        continue;
      }
      int elapsed = entry.getValue() + 1;
      entry.setValue(elapsed);
      if (elapsed < duration) continue;
      // Wait for a fresh input sample on completion, even with packet jitter.
      if (tick - lastSignal > 1) continue;
      it.remove();
      if (!PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(world, p, pos, state, null)) {
        if (pos.equals(center)) return false;
        continue;
      }
      if (tool != p.getMainHandStack() || !Mining.allowed(p, pos)) return false;
      if (!world.getBlockState(pos).isOf(Blocks.BEDROCK) || !world.removeBlock(pos, false))
        continue;
      if (config.bedrockDrop) {
        // At the world floor the removed block opens straight into the void.
        // Spawn the real drop within pickup range, above the miner's feet.
        var drop =
            new net.minecraft.entity.ItemEntity(
                world, p.getX(), p.getY() + .4, p.getZ(), new ItemStack(Items.BEDROCK));
        drop.setVelocity(0, .1, 0);
        drop.resetPickupDelay();
        world.spawnEntity(drop);
      }
      if (config.effects) world.syncWorldEvent(2001, pos, Block.getRawIdFromState(state));
      PlayerBlockBreakEvents.AFTER.invoker().afterBlockBreak(world, p, pos, state, null);
      if (config.durability > 0) {
        int used = tool.getOrCreateNbt().getInt("QuickUses") + 1;
        tool.getOrCreateNbt().putInt("QuickUses", used);
        if (used >= config.durability) {
          tool.decrement(1);
          return false;
        }
      }
      if (tool != p.getMainHandStack()) return false;
    }
    if (!progress.containsKey(center)) return false;
    int n = progress.get(center);
    if (n == 1 || n % 4 == 0) {
      int percent = Math.min(100, n * 100 / duration);
      String bar = "██████████";
      p.sendMessage(
          new LiteralText(
              "§b"
                  + bar.substring(0, percent / 10)
                  + "§8"
                  + bar.substring(percent / 10)
                  + " §f"
                  + percent
                  + "% · "
                  + Math.max(0, (duration - n + 19) / 20)
                  + "s · "
                  + progress.size()
                  + " blocos"),
          true);
      if (config.effects && n % 40 == 0)
        world.playSound(null, center, SoundEvents.BLOCK_STONE_HIT, SoundCategory.BLOCKS, .5f, .6f);
    }
    return true;
  }
}
