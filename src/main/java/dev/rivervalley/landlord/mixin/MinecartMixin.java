package dev.rivervalley.landlord.mixin;

import dev.rivervalley.landlord.Protection;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractMinecart.class)
abstract class MinecartMixin {
    @Inject(method="createMinecart",at=@At("RETURN"))
    private static void landlord$owner(Level level,double x,double y,double z,EntityType<?> type,EntitySpawnReason reason,
            ItemStack stack,Player player,CallbackInfoReturnable<AbstractMinecart> cir) {
        if (cir.getReturnValue()!=null) Protection.registerCargo(cir.getReturnValue(),player);
    }
}
