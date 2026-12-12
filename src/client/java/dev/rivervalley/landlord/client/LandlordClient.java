package dev.rivervalley.landlord.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.rivervalley.landlord.*;
import dev.rivervalley.landlord.core.*;
import dev.rivervalley.landlord.ui.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.*;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.world.level.Level;

import static dev.rivervalley.landlord.ui.Skin.*;

public final class LandlordClient implements ClientModInitializer {
    private static final Surveyor SURVEYOR=new Surveyor();
    private static Survey preview;
    static ContestData contest;
    static Pos mapFocus;
    private static long busyUntil;
    static KeyMapping panelKey,mapKey,tacticsKey;

    @Override public void onInitializeClient() {
        var category=KeyMapping.Category.register(Content.id("valley"));
        panelKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.landlord.panel",InputConstants.KEY_K,category));
        mapKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.landlord.atlas",InputConstants.KEY_M,category));
        tacticsKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.landlord.tactics",InputConstants.KEY_G,category));
        ClientPlayNetworking.registerGlobalReceiver(Network.Sound.TYPE,(packet,ctx)->play(packet.cue()));
        ClientPlayNetworking.registerGlobalReceiver(Network.View.TYPE,(packet,ctx)->{
            Page page=Archive.JSON.fromJson(packet.json(),Page.class);
            var gui=ctx.client().gui;
            if (gui.screen() instanceof LedgerScreen ledger) ledger.update(page);
            else if (page.replyTo==0) {
                gui.setScreen(new LedgerScreen(page));
                play(Cue.LEAF);
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(Network.Contest.TYPE,(packet,ctx)->
                contest=Archive.JSON.fromJson(packet.json(),ContestData.class));
        ClientPlayNetworking.registerGlobalReceiver(Network.Outline.TYPE,(packet,ctx)->{
            preview=Archive.JSON.fromJson(packet.json(),Survey.class);
            SURVEYOR.preview(preview);
        });
        ClientPlayNetworking.registerGlobalReceiver(Network.Atlas.TYPE,(packet,ctx)->{
            SURVEYOR.update(ctx.client(),Archive.JSON.fromJson(packet.json(),AtlasData.class));
            if (packet.open() && mapFocus!=null) {
                SURVEYOR.layout.focus(mapFocus,SURVEYOR.data);
                mapFocus=null;
            }
            if (packet.open() && !(ctx.client().gui.screen() instanceof AtlasScreen)) {
                ctx.client().gui.setScreen(new AtlasScreen(SURVEYOR));
                play(Cue.ATLAS);
            }
        });
        ClientChunkEvents.CHUNK_LOAD.register(SURVEYOR::load);
        ClientChunkEvents.CHUNK_UNLOAD.register(SURVEYOR::unload);
        ClientPlayConnectionEvents.DISCONNECT.register((listener,client)->{
            preview=null;
            contest=null;
            mapFocus=null;
            busyUntil=0;
            SURVEYOR.close();
        });
        ClientTickEvents.END_CLIENT_TICK.register(client->{
            SURVEYOR.tick(client);
            while (panelKey.consumeClick()) if (client.gui.screen()==null) send(0,-1,"");
            while (mapKey.consumeClick()) if (client.gui.screen()==null) send(0,-4,"");
            while (tacticsKey.consumeClick()) if (client.gui.screen()==null && contest!=null) {
                client.gui.setScreen(new TacticsScreen(contest.battle()));
                play(Cue.TAP);
            }
        });
        HudElementRegistry.addLast(Content.id("survey"),(g,delta)->{
            Minecraft client=Minecraft.getInstance();
            if (client.player==null || client.level==null || client.gui.screen()!=null
                    || client.level.dimension()!=Level.OVERWORLD) return;
            GameCanvas painter=new GameCanvas(g,client.font);
            if (contest!=null) {
                ContestLayout.paint(painter,contest,g.guiWidth(),client.player.getX(),client.player.getY(),client.player.getZ(),
                        client.player.getYRot(),tacticsKey.getTranslatedKeyMessage().getString());
                return;
            }
            if (preview!=null && client.player.getMainHandItem().getItem()==Content.ITEMS.get(Kind.MONUMENT))
                founding(painter,g.guiWidth(),preview);
            if (SURVEYOR.layout.pin!=null) waypoint(painter,client,SURVEYOR.layout.pin,g.guiWidth());
        });
    }

    static boolean send(long token,int action,String value) {
        if (action==-4) mapFocus=null;
        if (Minecraft.getInstance().getConnection()==null || !ClientPlayNetworking.canSend(Network.Choose.TYPE)) return false;
        ClientPlayNetworking.send(new Network.Choose(token,action,value));
        return true;
    }
    static void play(Cue cue) {
        long now=System.nanoTime();
        // One trade can complete multiple orders in the same tick. Let the event take
        // precedence over a response click, even if both packets arrive together.
        if (now<busyUntil && cue!=Cue.BLOCKED && cue!=Cue.BANNER && cue!=Cue.MUSTER) return;
        int rest=switch (cue) {
            case TRADE,STUDY,MUSTER,BANNER -> 480;
            case LEAF,ATLAS -> 125;
            case TAP -> 38;
            default -> 85;
        };
        busyUntil=now+rest*1_000_000L;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(Content.SOUNDS.get(cue),1f,cue.volume));
    }

    private static void founding(Canvas c,int width,Survey view) {
        int x=width-132,y=9;
        frame(c,x,y,123,102);
        c.text("国都预览",x+8,y+8,PAPER);
        c.right("5×5 + 预留",x+114,y+8,BRASS);
        for (int i=0;i<Survey.WIDTH*Survey.WIDTH;i++) {
            int col=i%Survey.WIDTH,row=i/Survey.WIDTH;
            int color=(view.blocked()&(1L<<i))!=0 ? CORAL :
                    Math.max(Math.abs(col-Survey.RADIUS),Math.abs(row-Survey.RADIUS))<=Realm.BASE_RADIUS ? MINT:BRASS;
            c.rect(x+8+col*8,y+23+row*8,7,7,color);
        }
        c.rect(x+34,y+49,3,3,INK);
        c.text("■ 国都",x+72,y+28,MINT);
        c.text("■ 预留",x+72,y+44,BRASS);
        c.text("■ 冲突",x+72,y+60,CORAL);
        String label=view.reason().isEmpty()?"可立碑  "+view.chunkX()+", "+view.chunkZ():view.reason();
        c.text(c.shorten(label,109),x+7,y+85,view.reason().isEmpty()?MINT:CORAL);
    }

    private static void waypoint(Canvas c,Minecraft client,Pos target,int width) {
        var player=client.player;
        double dx=target.x()+0.5-player.getX(),dz=target.z()+0.5-player.getZ();
        long distance=Math.round(Math.hypot(dx,dz));
        String heading=ContestLayout.bearing(dx,dz,player.getYRot());
        String text=distance<4?"已抵达路标":heading+"  "+distance+" 格";
        int size=c.width(text)+27;
        int x=width/2-size/2,y=7;
        c.rect(x,y,size,18,0xd80c2127);
        c.border(x,y,size,18,FRAME);
        c.icon(12,x+2,y+1);
        c.text(text,x+20,y+5,PAPER);
    }

}
