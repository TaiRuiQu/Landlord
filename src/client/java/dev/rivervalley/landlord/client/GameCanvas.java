package dev.rivervalley.landlord.client;

import dev.rivervalley.landlord.Content;
import dev.rivervalley.landlord.InventoryStock;
import dev.rivervalley.landlord.ui.Canvas;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.world.item.*;
import java.util.*;

final class GameCanvas implements Canvas {
    private static final Map<String,ItemStack> ICONS=new HashMap<>();
    final GuiGraphicsExtractor graphics;
    final Font font;
    GameCanvas(GuiGraphicsExtractor graphics,Font font) { this.graphics=graphics; this.font=font; }

    @Override public void rect(int x,int y,int width,int height,int color) {
        if (width>0 && height>0) graphics.fill(x,y,x+width,y+height,color);
    }
    @Override public void text(String value,int x,int y,int color) {
        graphics.text(font,value,x,y,color,false);
    }
    @Override public int width(String value) { return font.width(value); }
    @Override public void item(String id,int x,int y) {
        ItemStack icon=ICONS.computeIfAbsent(id,k->{
            Item item=InventoryStock.item(k);
            return (item==Items.AIR?Items.PAPER:item).getDefaultInstance();
        });
        graphics.fakeItem(icon,x,y);
    }
    @Override public void image(String name,int x,int y,int w,int h,int u,int v,int sw,int sh,int tw,int th) {
        graphics.blit(RenderPipelines.GUI_TEXTURED,Content.id("textures/gui/"+name+".png"),x,y,u,v,w,h,sw,sh,tw,th);
    }
    @Override public void clip(int x,int y,int w,int h) { graphics.enableScissor(x,y,x+w,y+h); }
    @Override public void unclip() { graphics.disableScissor(); }
}
