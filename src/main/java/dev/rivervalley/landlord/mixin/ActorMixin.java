package dev.rivervalley.landlord.mixin;

import dev.rivervalley.landlord.Protection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.world.entity.Entity;

@Mixin(Entity.class)
abstract class ActorMixin {
    @Inject(method="push(Lnet/minecraft/world/entity/Entity;)V",at=@At("HEAD"),cancellable=true)
    private void landlord$noInterference(Entity other,CallbackInfo ci) {
        Entity self=(Entity)(Object)this;
        if (Protection.actor(self) || Protection.actor(other)
                || self instanceof net.minecraft.world.entity.player.Player && Protection.competing(self)
                || other instanceof net.minecraft.world.entity.player.Player && Protection.competing(other)) ci.cancel();
    }

    @Inject(method="handlePortal",at=@At("HEAD"),cancellable=true)
    private void landlord$keepInArena(CallbackInfo ci) {
        Entity e=(Entity)(Object)this;
        if (Protection.actor(e) || e instanceof net.minecraft.world.entity.player.Player && Protection.competing(e)) ci.cancel();
    }

    @Inject(method="shouldBeSaved",at=@At("HEAD"),cancellable=true)
    private void landlord$ephemeral(CallbackInfoReturnable<Boolean> cir) {
        if (Protection.actor((Entity)(Object)this)) cir.setReturnValue(false);
    }
}
