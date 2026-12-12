package dev.rivervalley.landlord.mixin;

import dev.rivervalley.landlord.Protection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import dev.rivervalley.landlord.Content;
import dev.rivervalley.landlord.core.Kind;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;

@Mixin(CraftingMenu.class)
abstract class CraftingMixin {
    @Inject(method="slotChangedCraftingGrid",at=@At("TAIL"))
    private static void landlord$checkAccess(AbstractContainerMenu menu, ServerLevel level, Player player,
            CraftingContainer container, ResultContainer output, RecipeHolder<CraftingRecipe> hint, CallbackInfo ci) {
        if (output.getItem(0).getItem()!=Content.ITEMS.get(Kind.MONUMENT)) return;
        if (player instanceof ServerPlayer p && !Protection.canCraft(p)) {
            output.setItem(0,ItemStack.EMPTY);
            menu.setRemoteSlot(0,ItemStack.EMPTY);
            p.connection.send(new ClientboundContainerSetSlotPacket(menu.containerId,menu.incrementStateId(),0,ItemStack.EMPTY));
        }
    }
}
