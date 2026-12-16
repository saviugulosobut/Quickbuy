package dev.quickbuy.events;

import dev.quickbuy.mining.Mining;
import dev.quickbuy.quickbuy.QuickBuy;
import net.minecraft.block.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractBlock.class)
abstract class BlockSpeed {
  @Inject(method = "calcBlockBreakingDelta", at = @At("RETURN"), cancellable = true)
  private void quickbuy$speed(
      BlockState state,
      PlayerEntity p,
      BlockView world,
      BlockPos pos,
      CallbackInfoReturnable<Float> result) {
    if (result.getReturnValueF() <= 0 || Mining.tier(p.getMainHandStack()) != 4) return;
    if ((p.world.isClient
            ? QuickBuy.clientInstant
            : QuickBuy.config.instant && QuickBuy.config.mining)
        && p.getMainHandStack().isSuitableFor(state)) result.setReturnValue(1f);
  }
}
