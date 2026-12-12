package dev.rivervalley.landlord.mixin;

import dev.rivervalley.landlord.Protection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FlowingFluid.class)
abstract class FluidMixin {
    @Inject(method="canMaybePassThrough",at=@At("HEAD"),cancellable=true)
    private void landlord$border(BlockGetter blocks,BlockPos source,BlockState sourceState,Direction direction,
            BlockPos to,BlockState state,FluidState fluid,CallbackInfoReturnable<Boolean> cir) {
        if (blocks instanceof Level level && Protection.incomingFlow(level,source,to)) cir.setReturnValue(false);
    }
}
