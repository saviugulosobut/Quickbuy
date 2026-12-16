package dev.quickbuy.events;

import dev.quickbuy.economy.Economy;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class MobDeath {
  @Unique private boolean quickbuy$paid;

  @Inject(method = "onDeath", at = @At("TAIL"))
  private void quickbuy$reward(DamageSource source, CallbackInfo ci) {
    Object self = this;
    if (!quickbuy$paid
        && self instanceof MobEntity
        && source.getAttacker() instanceof ServerPlayerEntity) {
      quickbuy$paid = true;
      Economy.reward((ServerPlayerEntity) source.getAttacker(), (MobEntity) self);
    }
  }
}
