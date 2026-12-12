package dev.rivervalley.landlord.client;

import dev.rivervalley.landlord.*;
import dev.rivervalley.landlord.core.*;
import dev.rivervalley.landlord.core.War.Command;
import dev.rivervalley.landlord.ui.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.*;
import com.mojang.blaze3d.platform.InputConstants;

final class TacticsScreen extends Screen {
    private final TacticsLayout layout=new TacticsLayout();
    private final int match;

    TacticsScreen(int match) {
        super(Component.literal("战术轮盘"));
        this.match=match;
    }

    private ContestData current() {
        var data=LandlordClient.contest;
        return data!=null && data.battle()==match && minecraft.player!=null ? data : null;
    }

    @Override public void tick() {
        var data=current();
        if (data==null) onClose();
        else if (!TacticsLayout.available(data)) layout.confirming=false;
    }

    @Override public void extractBackground(GuiGraphicsExtractor g,int x,int y,float delta) {}
    @Override public boolean isPauseScreen() { return false; }

    @Override public void extractRenderState(GuiGraphicsExtractor g,int x,int y,float delta) {
        var data=current();
        if (data==null) return;
        var player=minecraft.player;
        var canvas=new GameCanvas(g,font);
        String key=LandlordClient.tacticsKey.getTranslatedKeyMessage().getString();
        ContestLayout.paint(canvas,data,width,player.getX(),player.getY(),player.getZ(),player.getYRot(),key);
        // This is just a preview. The order packet contains no client-supplied location.
        String target="当前站位";
        if (player.pick(24,1,false) instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK) {
            Pos pos=Content.pos(hit.getBlockPos().above());
            if (pos.flat2(data.center())<=32*32) target=pos.label();
        }
        layout.paint(canvas,data,width,height,x,y,key,target);
    }

    private void order(Command command) {
        if (command==null) return;
        var data=current();
        if (data==null) { onClose(); return; }
        if (!TacticsLayout.available(data) || !ClientPlayNetworking.canSend(Network.Tactic.TYPE)) {
            LandlordClient.play(Cue.BLOCKED);
            return;
        }
        if (command==Command.RETREAT && !layout.confirming) {
            layout.confirming=true;
            LandlordClient.play(Cue.LEAF);
            return;
        }
        ClientPlayNetworking.send(new Network.Tactic(match,command.ordinal()));
        LandlordClient.play(Cue.SEAL);
        onClose();
    }

    private void back() {
        if (!layout.confirming) onClose();
        else { layout.confirming=false; layout.cancel=layout.accept=null; }
    }

    @Override public boolean mouseClicked(MouseButtonEvent event,boolean twice) {
        if (Pointer.secondary(event)) { back(); return true; }
        if (!Pointer.primary(event)) return false;
        double x=event.x(),y=event.y();
        if (!layout.confirming) order(layout.pick(x,y));
        else if (layout.accept!=null && layout.accept.contains(x,y)) order(Command.RETREAT);
        else if (layout.cancel!=null && layout.cancel.contains(x,y)) back();
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.isEscape() || LandlordClient.tacticsKey.matches(event)) { back(); return true; }
        if (layout.confirming) {
            if (layout.accept!=null && event.isConfirmation())
                order(Command.RETREAT);
            return true;
        }
        int index=event.key()-InputConstants.KEY_1;
        if (index>=0 && index<Command.values().length) { order(Command.values()[index]); return true; }
        return super.keyPressed(event);
    }
}
