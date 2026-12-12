package dev.rivervalley.landlord.mixin;

import dev.rivervalley.landlord.Protection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FoodData.class)
abstract class FoodMixin {
    @Inject(method="tick",at=@At("HEAD"),cancellable=true)
    private void landlord$temporaryStats(ServerPlayer player,CallbackInfo ci) {
        if (Protection.competing(player)) ci.cancel();
    }
}
