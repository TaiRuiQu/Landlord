package dev.rivervalley.landlord.mixin;

import dev.rivervalley.landlord.Protection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FarmlandBlock.class)
abstract class FarmlandMixin {
    // Prevent trampling by visitors without suppressing normal fall damage or soil drying.
    @Inject(method="turnToBaseBlock",at=@At("HEAD"),cancellable=true)
    private void landlord$trample(Entity actor,BlockState state,Level level,BlockPos pos,CallbackInfo ci) {
        if (actor!=null && (Protection.actor(actor)
                || actor instanceof Player player && !Protection.permitted(level,player,pos))) ci.cancel();
    }
}
