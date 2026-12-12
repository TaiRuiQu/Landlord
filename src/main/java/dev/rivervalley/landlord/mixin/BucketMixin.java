package dev.rivervalley.landlord.mixin;

import dev.rivervalley.landlord.Protection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BucketItem.class)
abstract class BucketMixin {
    @Inject(method="emptyContents",at=@At("HEAD"),cancellable=true)
    private void landlord$liquid(LivingEntity user,Level level,BlockPos pos,BlockHitResult hit,CallbackInfoReturnable<Boolean> cir) {
        if (user instanceof Player player && !Protection.permitted(level,player,pos)) cir.setReturnValue(false);
    }
}
