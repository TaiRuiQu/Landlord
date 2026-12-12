package dev.rivervalley.landlord.mixin;

import dev.rivervalley.landlord.Protection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.MangrovePropaguleBlock;
import net.minecraft.world.level.block.state.BlockState;

@Mixin({CropBlock.class,SaplingBlock.class,MangrovePropaguleBlock.class})
abstract class GrowthMixin {
    @Inject(method="randomTick",at=@At("HEAD"),cancellable=true)
    private void landlord$clock(BlockState state,ServerLevel level,BlockPos pos,RandomSource random,CallbackInfo ci) {
        if (Protection.registered(level,pos,state)) ci.cancel();
    }
}
