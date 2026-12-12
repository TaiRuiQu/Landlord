package dev.rivervalley.landlord.mixin;

import dev.rivervalley.landlord.Protection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoubleBlockCombiner.NeighborCombineResult;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A newly founded border can bisect a double chest that predates the monument.
 * Expose only the local half, without breaking or moving either block. */
@Mixin(ChestBlock.class)
abstract class ChestMixin {
    @Inject(method="combine",at=@At("HEAD"),cancellable=true)
    private void landlord$separate(BlockState state,Level level,BlockPos pos,boolean ignoreBlocking,
            CallbackInfoReturnable<NeighborCombineResult<? extends ChestBlockEntity>> cir) {
        if (state.getValue(ChestBlock.TYPE)==ChestType.SINGLE
                || !Protection.crosses(level,pos,ChestBlock.getConnectedBlockPos(pos,state))) return;
        if ((ignoreBlocking || !ChestBlock.isChestBlockedAt(level,pos))
                && level.getBlockEntity(pos) instanceof ChestBlockEntity half) {
            cir.setReturnValue(new NeighborCombineResult.Single<>(half));
        } else cir.setReturnValue(net.minecraft.world.level.block.DoubleBlockCombiner.Combiner::acceptNone);
    }
}
