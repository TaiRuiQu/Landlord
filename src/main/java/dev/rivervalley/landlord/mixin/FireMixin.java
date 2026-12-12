package dev.rivervalley.landlord.mixin;

import dev.rivervalley.landlord.Protection;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FireBlock.class)
abstract class FireMixin {
    @Inject(method="checkBurnOut",at=@At("HEAD"),cancellable=true)
    private void landlord$preserve(Level level,BlockPos pos,int chance,RandomSource random,int age,CallbackInfo ci) {
        if (Protection.protectedBlock(level,pos)) ci.cancel();
    }
}
