package dev.rivervalley.landlord.mixin;

import dev.rivervalley.landlord.Protection;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(LivingEntity.class)
abstract class ContestantMixin {
    @Inject(method="canBeAffected",at=@At("HEAD"),cancellable=true)
    private void landlord$isolated(MobEffectInstance effect,CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self=(LivingEntity)(Object)this;
        if (Protection.actor(self) || self instanceof Player && Protection.competing(self)) cir.setReturnValue(false);
    }

    @Inject(method="heal",at=@At("HEAD"),cancellable=true)
    private void landlord$health(float amount,CallbackInfo ci) {
        LivingEntity self=(LivingEntity)(Object)this;
        if (Protection.actor(self) || self instanceof Player && Protection.competing(self)) ci.cancel();
    }
}
