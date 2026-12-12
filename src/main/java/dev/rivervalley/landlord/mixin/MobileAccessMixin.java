package dev.rivervalley.landlord.mixin;

import dev.rivervalley.landlord.Protection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractChestBoat;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecartContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({AbstractMinecartContainer.class,AbstractChestBoat.class})
abstract class MobileAccessMixin {
    @Inject(method="stillValid",at=@At("HEAD"),cancellable=true)
    private void landlord$access(Player player,CallbackInfoReturnable<Boolean> cir) {
        Entity carrier=(Entity)(Object)this;
        if (!Protection.permitted(carrier.level(),player,carrier.blockPosition())) cir.setReturnValue(false);
    }
}
