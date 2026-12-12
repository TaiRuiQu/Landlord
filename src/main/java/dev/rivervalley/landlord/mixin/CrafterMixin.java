package dev.rivervalley.landlord.mixin;

import dev.rivervalley.landlord.Protection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import dev.rivervalley.landlord.Content;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.CrafterBlock;
import java.util.Optional;

@Mixin(CrafterBlock.class)
abstract class CrafterMixin {
    @Inject(method="getPotentialResults",at=@At("RETURN"),cancellable=true)
    private static void landlord$manualOnly(CallbackInfoReturnable<Optional<RecipeHolder<CraftingRecipe>>> cir) {
        if (cir.getReturnValue().filter(r -> r.id().identifier().equals(Content.id("monument"))).isPresent())
            cir.setReturnValue(Optional.empty());
    }
}
