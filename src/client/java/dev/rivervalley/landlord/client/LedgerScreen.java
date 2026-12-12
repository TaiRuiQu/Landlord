package dev.rivervalley.landlord.client;

import dev.rivervalley.landlord.Page;
import dev.rivervalley.landlord.core.Cue;
import dev.rivervalley.landlord.ui.PanelLayout;
import dev.rivervalley.landlord.ui.Skin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import static dev.rivervalley.landlord.ui.PanelLayout.*;

final class LedgerScreen extends Screen {
    private Page page;
    private Page.Button dialog;
    private EditBox edit;
    private final PanelLayout layout=new PanelLayout();
    private boolean dragging, waiting;
    private int dragY,dragStart,ticks,focus=-1;
    private String typed="";

    LedgerScreen(Page page) {
        super(Component.literal("河谷争矿 · 领地"));
        this.page=page;
    }

    void update(Page next) {
        if (next.replyTo!=0 && next.replyTo!=page.revision) return;
        if (next.passive && busy()) return;
        if (!next.passive) LandlordClient.play(next.message.startsWith("§c") ? Cue.BLOCKED :
                next.committed ? Cue.SEAL : Cue.TAP);
        if (!next.route.equals(page.route) || next.page!=page.page) layout.scroll=0;
        page=next;
        ticks=0;
        waiting=dragging=false;
        layout.hits.clear();
        focus=-1;
        closeDialog();
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor g,int x,int y,float delta) {}

    @Override protected void init() {
        if (edit!=null) typed=edit.getValue();
        edit=null;
        layout.panelKey=LandlordClient.panelKey.getTranslatedKeyMessage().getString();
        layout.mapKey=LandlordClient.mapKey.getTranslatedKeyMessage().getString();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g,int x,int y,float delta) {
        GameCanvas c=new GameCanvas(g,font);
        layout.paint(c,page,width,height,x,y,dialog);
        if (layout.input!=null) {
            var field=layout.input;
            if (edit==null) {
                edit=new EditBox(font,field.x()+5,field.y()+5,field.w()-10,11,Component.literal(dialog.prompt()));
                edit.setBordered(false);
                edit.setTextShadow(false);
                edit.setMaxLength(128);
                edit.setTextColor(Skin.PAPER);
                edit.setValue(typed);
                edit.setHighlightPos(0);
                edit.setCanLoseFocus(false);
                addRenderableWidget(edit);
                setInitialFocus(edit);
            }
        }
        if (focus>=0 && focus<layout.hits.size()) {
            var box=layout.hits.get(focus).box();
            c.border(box.x(),box.y(),box.w(),box.h(),Skin.BRASS);
        }
        super.extractRenderState(g,x,y,delta);
    }

    @Override public void tick() {
        super.tick();
        if (++ticks>100 && waiting) waiting=false;
        int interval=page.route.equals("war")?20:60;
        if (page.live && ticks>=interval && !busy()) {
            LandlordClient.send(page.revision,-6,"");
            ticks=0;
        }
    }

    private boolean busy() { return waiting || dialog!=null || dragging || focus>=0; }

    private void closeDialog() {
        dialog=null;
        layout.hits.clear();
        focus=-1;
        if (edit!=null) {
            clearFocus();
            removeWidget(edit);
            edit=null;
        }
    }

    private void choose(Page.Button button) {
        if (button==null) return;
        int action=button.action();
        if (action==CLOSE) { LandlordClient.play(Cue.TAP); onClose(); return; }
        if (waiting) return;
        if (action==CANCEL) { LandlordClient.play(Cue.TAP); closeDialog(); return; }
        if (action==ACCEPT && dialog!=null) {
            send(dialog.action(),edit==null?"":edit.getValue());
            closeDialog();
            return;
        }
        if (!button.prompt().isEmpty() || !button.warning().isEmpty()) {
            LandlordClient.play(Cue.TAP);
            typed=button.initial();
            dialog=button;
            layout.hits.clear();
            focus=-1;
            return;
        }
        send(action,"");
        if (waiting && action==-4) LandlordClient.mapFocus=button.focus();
    }

    private void send(int ref,String text) {
        waiting=LandlordClient.send(page.revision,ref,text);
        ticks=0;
    }

    @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice) {
        focus=-1;
        if (Pointer.secondary(e)) {
            if (dialog!=null) closeDialog();
            else if (!waiting && page.back>=0) send(page.back,"");
            return true;
        }
        if (Pointer.primary(e)) {
            if (layout.thumb!=null && layout.thumb.contains(e.x(),e.y())) {
                dragging=true;
                dragY=(int)e.y();
                dragStart=layout.scroll;
                return true;
            }
            var button=layout.buttonAt(e.x(),e.y());
            if (button!=null) { choose(button); return true; }
        }
        return super.mouseClicked(e,twice);
    }

    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy) {
        if (dragging && Pointer.primary(e) && layout.thumb!=null) {
            int range=Math.max(1,layout.body.h()-layout.thumb.h());
            layout.scroll=Math.clamp(dragStart+((int)e.y()-dragY)*layout.maxScroll/range,0,layout.maxScroll);
            return true;
        }
        return super.mouseDragged(e,dx,dy);
    }

    @Override public boolean mouseReleased(MouseButtonEvent e) {
        dragging=false;
        return super.mouseReleased(e);
    }

    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        if (dialog==null) {
            layout.scroll=Math.clamp(layout.scroll-(int)Math.round(dy*30),0,layout.maxScroll);
            focus=-1;
        }
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (dialog!=null) {
            if (event.isEscape()) { closeDialog(); return true; }
            if (event.isConfirmation() && (edit!=null || dialog.prompt().isBlank())) {
                choose(new Page.Button(ACCEPT,"","","",""));
                return true;
            }
            return super.keyPressed(event);
        }
        if (LandlordClient.panelKey.matches(event)) { onClose(); return true; }
        if (LandlordClient.mapKey.matches(event)) { send(-4,""); return true; }
        if (event.isUp() || event.isDown()) {
            layout.scroll=Math.clamp(layout.scroll+(event.isUp()?-30:30),0,layout.maxScroll);
            focus=-1;
            return true;
        }
        if (event.isCycleFocus() && !layout.hits.isEmpty()) {
            focus=Math.floorMod(focus+(event.hasShiftDown()?-1:1),layout.hits.size());
            return true;
        }
        if (event.isConfirmation() && focus>=0 && focus<layout.hits.size()) {
            choose(layout.hits.get(focus).button());
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public void onClose() {
        LandlordClient.send(page.revision,-2,"");
        super.onClose();
    }
}
