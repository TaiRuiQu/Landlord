package dev.rivervalley.landlord.mixin;

import dev.rivervalley.landlord.Protection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ServerExplosion;
import java.util.*;

@Mixin(ServerExplosion.class)
abstract class ExplosionMixin {
    @Inject(method="calculateExplodedPositions",at=@At("RETURN"),cancellable=true)
    private void landlord$blocks(CallbackInfoReturnable<List<BlockPos>> cir) {
        ServerExplosion self=(ServerExplosion)(Object)this;
        List<BlockPos> list=new ArrayList<>(cir.getReturnValue());
        list.removeIf(p -> Protection.protectedBlock(self.level(),p));
        cir.setReturnValue(list);
    }
}
