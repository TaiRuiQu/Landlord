package dev.rivervalley.landlord.mixin;

import dev.rivervalley.landlord.Protection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.world.entity.Mob;

@Mixin(Mob.class)
abstract class MobMixin {
    @Inject(method="checkDespawn",at=@At("HEAD"),cancellable=true)
    private void landlord$keepActors(CallbackInfo ci) {
        if (Protection.actor((Mob)(Object)this)) ci.cancel();
    }

    @Inject(method="isSunBurnTick",at=@At("HEAD"),cancellable=true)
    private void landlord$day(CallbackInfoReturnable<Boolean> cir) {
        if (Protection.actor((Mob)(Object)this)) cir.setReturnValue(false);
    }
}
