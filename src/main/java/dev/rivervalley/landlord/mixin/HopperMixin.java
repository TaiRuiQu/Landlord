package dev.rivervalley.landlord.mixin;

import dev.rivervalley.landlord.Protection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(HopperBlockEntity.class)
abstract class HopperMixin {
    // Cancel the transfer itself before the Fabric transfer fallback can query a second storage.
    @Inject(method="ejectItems",at=@At("HEAD"),cancellable=true)
    private static void landlord$push(Level level,BlockPos pos,HopperBlockEntity hopper,CallbackInfoReturnable<Boolean> cir) {
        BlockPos target=pos.relative(hopper.getBlockState().getValue(HopperBlock.FACING));
        if (Protection.crosses(level,pos,target)) cir.setReturnValue(false);
    }
    @Inject(method="suckInItems",at=@At("HEAD"),cancellable=true)
    private static void landlord$pull(Level level,Hopper hopper,CallbackInfoReturnable<Boolean> cir) {
        BlockPos source=BlockPos.containing(hopper.getLevelX(),hopper.getLevelY(),hopper.getLevelZ());
        if (Protection.crosses(level,source,source.above()) || Protection.foreignCargo(level,source,hopper)) cir.setReturnValue(false);
    }
    @Inject(method="getAttachedContainer",at=@At("RETURN"),cancellable=true)
    private static void landlord$cartTarget(Level level,BlockPos pos,HopperBlockEntity hopper,CallbackInfoReturnable<Container> cir) {
        if (Protection.foreignCargo(level,pos,cir.getReturnValue())) cir.setReturnValue(new net.minecraft.world.SimpleContainer(0));
    }
    @Inject(method="getSourceContainer",at=@At("RETURN"),cancellable=true)
    private static void landlord$cartSource(Level level,Hopper hopper,BlockPos pos,BlockState state,CallbackInfoReturnable<Container> cir) {
        if (Protection.foreignCargo(level,pos,cir.getReturnValue())) cir.setReturnValue(new net.minecraft.world.SimpleContainer(0));
    }
}
