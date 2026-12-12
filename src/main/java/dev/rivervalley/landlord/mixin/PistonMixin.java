package dev.rivervalley.landlord.mixin;

import dev.rivervalley.landlord.Protection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import java.util.List;

@Mixin(PistonStructureResolver.class)
abstract class PistonMixin {
    @Shadow @Final private Level level;
    @Shadow @Final private BlockPos pistonPos;
    @Shadow @Final private Direction pushDirection;
    @Shadow @Final private List<BlockPos> toPush;
    @Shadow @Final private List<BlockPos> toDestroy;

    @Inject(method="resolve",at=@At("RETURN"),cancellable=true)
    private void landlord$limit(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue()) return;
        for (BlockPos p : toDestroy) if (Protection.crosses(level,pistonPos,p)) { cir.setReturnValue(false); return; }
        for (BlockPos p : toPush) {
            if (Protection.crosses(level,pistonPos,p) || Protection.crosses(level,p,p.relative(pushDirection))) {
                cir.setReturnValue(false);
                return;
            }
        }
        for (BlockPos p : toPush) Protection.placed(level,p.relative(pushDirection),level.getBlockState(p));
    }
}
