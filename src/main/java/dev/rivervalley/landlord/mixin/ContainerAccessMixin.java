package dev.rivervalley.landlord.mixin;

import dev.rivervalley.landlord.Protection;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Called by vanilla for every click as well as each tick, on both halves of a double chest.
 * A UI opened before a boundary moved must not retain the old access rights. */
@Mixin(Container.class)
interface ContainerAccessMixin {
    @Inject(method="stillValidBlockEntity(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/player/Player;F)Z",
            at=@At("HEAD"),cancellable=true)
    private static void landlord$access(BlockEntity block,Player player,float buffer,CallbackInfoReturnable<Boolean> cir) {
        if (!Protection.permitted(block.getLevel(),player,block.getBlockPos())) cir.setReturnValue(false);
    }
}
