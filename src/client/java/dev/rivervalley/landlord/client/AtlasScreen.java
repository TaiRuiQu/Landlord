package dev.rivervalley.landlord.client;

import dev.rivervalley.landlord.Content;
import dev.rivervalley.landlord.core.Pos;
import dev.rivervalley.landlord.core.Cue;
import dev.rivervalley.landlord.ui.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import static dev.rivervalley.landlord.ui.AtlasLayout.*;

final class AtlasScreen extends Screen {
    private static final Identifier MAP=Content.id("surveyed_terrain");
    private final Surveyor atlas;
    private final AtlasLayout layout;
    private int ticks;
    private final Pointer.MapDrag pointer=new Pointer.MapDrag();
    private boolean prevChart;
    private double prevX,prevZ,prevScale;
    private long revision=-1;
    private DynamicTexture texture;
    AtlasScreen(Surveyor atlas) {
        super(Component.literal("河谷舆图"));
        this.atlas=atlas;
        this.layout=atlas.layout;
    }

    private Pos player() {
        return minecraft.player!=null && minecraft.level!=null && minecraft.level.dimension()==Level.OVERWORLD ?
                Content.pos(minecraft.player.blockPosition()):null;
    }

    @Override public void tick() {
        if (++ticks%60==0) LandlordClient.send(0,-5,"");
    }

    @Override public void extractBackground(GuiGraphicsExtractor g,int x,int y,float delta) {}
    @Override public boolean isPauseScreen() { return false; }

    @Override public void extractRenderState(GuiGraphicsExtractor g,int x,int y,float delta) {
        if (atlas.data==null || minecraft.player==null) return;
        layout.paint(new GameCanvas(g,font),this::terrain,atlas.data,player(),minecraft.player.getYRot(),width,height,x,y);
    }

    private void terrain(Canvas painter,AtlasCamera cam) {
        var v=cam.view;
        if (texture==null || texture.getPixels().getWidth()!=v.w() || texture.getPixels().getHeight()!=v.h()) {
            if (texture!=null) minecraft.getTextureManager().release(MAP);
            texture=new DynamicTexture("Landlord world atlas",v.w(),v.h(),false);
            minecraft.getTextureManager().register(MAP,texture);
            revision=-1;
        }
        if (prevX!=cam.x || prevZ!=cam.z || prevScale!=cam.scale || revision!=atlas.store.revision || prevChart!=layout.chart) {
            int[] pixels=atlas.store.render(cam,atlas.palette,layout.chart ? atlas.relief : null);
            prevChart=layout.chart;
            var image=texture.getPixels();
            for (int row=0;row<v.h();row++) for (int col=0;col<v.w();col++)
                image.setPixel(col,row,pixels[row*v.w()+col]);
            texture.upload();
            prevX=cam.x;prevZ=cam.z;prevScale=cam.scale;
            revision=atlas.store.revision;
        }
        ((GameCanvas)painter).graphics.blit(RenderPipelines.GUI_TEXTURED,MAP,v.x(),v.y(),0,0,v.w(),v.h(),v.w(),v.h());
    }

    private void execute(Action action) {
        if (action==null || atlas.data==null) return;
        if (action.tool()!=Tool.LEDGER) LandlordClient.play(action.tool()==Tool.PIN ? Cue.PIN : Cue.TAP);
        switch (action.tool()) {
            case CLOSE -> onClose();
            case LEDGER -> LandlordClient.send(0,-1,"");
            default -> {
                layout.apply(action,atlas.data,player());
                if (action.tool()==Tool.PIN) atlas.savePin();
            }
        }
    }

    @Override public boolean mouseClicked(MouseButtonEvent event,boolean twice) {
        var action=pointer.press(layout,event);
        if (action!=null) execute(action);
        return action!=null || pointer.held();
    }

    @Override public boolean mouseReleased(MouseButtonEvent e) {
        return pointer.release(layout,e);
    }

    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy) {
        return pointer.move(layout,e);
    }

    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        if (layout.sidebar!=null && layout.sidebar.contains(x,y))
            layout.offset=Math.clamp(layout.offset-(int)Math.round(dy*25),0,layout.maximum);
        else if (layout.camera.view.contains(x,y)) layout.camera.zoom(x,y,Math.clamp(dy,-4,4));
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (LandlordClient.mapKey.matches(event)) { onClose(); return true; }
        if (LandlordClient.panelKey.matches(event)) { execute(new Action(Tool.LEDGER,null)); return true; }
        if (event.isLeft() || event.isRight() || event.isUp() || event.isDown()) {
            layout.camera.pan(event.isLeft()?32:event.isRight()?-32:0,event.isUp()?32:event.isDown()?-32:0);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public void removed() {
        layout.focus=null;
        if (texture!=null) {
            minecraft.getTextureManager().release(MAP);
            texture=null;
        }
        super.removed();
    }
}
