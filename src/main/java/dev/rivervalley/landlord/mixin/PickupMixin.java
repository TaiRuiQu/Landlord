package dev.rivervalley.landlord.mixin;

import dev.rivervalley.landlord.Protection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;

@Mixin(ItemEntity.class)
abstract class PickupMixin {
    @Inject(method="playerTouch",at=@At("HEAD"),cancellable=true)
    private void landlord$noPickup(Player p,CallbackInfo ci) {
        if (Protection.competing(p)) ci.cancel();
    }
}
