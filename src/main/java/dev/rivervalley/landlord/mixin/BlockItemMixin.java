package dev.rivervalley.landlord.mixin;

import dev.rivervalley.landlord.Protection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.state.properties.ChestType;

@Mixin(BlockItem.class)
abstract class BlockItemMixin {
    @Inject(method="placeBlock",at=@At("HEAD"),cancellable=true)
    private void landlord$border(BlockPlaceContext ctx, BlockState state,CallbackInfoReturnable<Boolean> cir) {
        if (!Protection.permitted(ctx.getLevel(),ctx.getPlayer(),ctx.getClickedPos())
                || state.getBlock() instanceof AbstractBedBlock
                && !Protection.permitted(ctx.getLevel(),ctx.getPlayer(),ctx.getClickedPos().relative(state.getValue(AbstractBedBlock.FACING)))
                || state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE)!=ChestType.SINGLE
                && Protection.crosses(ctx.getLevel(),ctx.getClickedPos(),ChestBlock.getConnectedBlockPos(ctx.getClickedPos(),state)))
            cir.setReturnValue(false);
    }
    @Inject(method="placeBlock",at=@At("RETURN"))
    private void landlord$oreOrigin(BlockPlaceContext ctx, BlockState state,CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue()) Protection.placed(ctx.getLevel(),ctx.getClickedPos(),state);
    }
}
