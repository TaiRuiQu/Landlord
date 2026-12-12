package dev.rivervalley.landlord;

import dev.rivervalley.landlord.core.Archive;
import dev.rivervalley.landlord.core.Cue;
import dev.rivervalley.landlord.core.Rule;
import dev.rivervalley.landlord.core.War;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

public final class Network {
    private Network() {}

    public record Sound(Cue cue) implements CustomPacketPayload {
        public static final Type<Sound> TYPE=new Type<>(Content.id("sound"));
        static final StreamCodec<RegistryFriendlyByteBuf,Sound> CODEC=
                StreamCodec.composite(ByteBufCodecs.VAR_INT,s->s.cue.ordinal(),id->new Sound(Cue.values()[id]));
        @Override public Type<Sound> type() { return TYPE; }
    }

    public record Tactic(int battle,int index) implements CustomPacketPayload {
        public static final Type<Tactic> TYPE=new Type<>(Content.id("tactic"));
        static final StreamCodec<RegistryFriendlyByteBuf,Tactic> CODEC=StreamCodec.composite(
                ByteBufCodecs.VAR_INT,Tactic::battle,ByteBufCodecs.VAR_INT,Tactic::index,Tactic::new);
        @Override public Type<Tactic> type() { return TYPE; }
    }

    public record View(String json) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(Content.id("panel"));
        static final StreamCodec<RegistryFriendlyByteBuf,View> CODEC =
                CustomPacketPayload.codec((msg,b)->b.writeUtf(msg.json,196608),b->new View(b.readUtf(196608)));
        @Override public Type<View> type() { return TYPE; }
    }

    public record Contest(String json) implements CustomPacketPayload {
        public static final Type<Contest> TYPE = new Type<>(Content.id("contest"));
        static final StreamCodec<RegistryFriendlyByteBuf,Contest> CODEC =
                CustomPacketPayload.codec((msg,b)->b.writeUtf(msg.json,1536),b->new Contest(b.readUtf(1536)));
        @Override public Type<Contest> type() { return TYPE; }
    }

    public record Outline(String json) implements CustomPacketPayload {
        public static final Type<Outline> TYPE = new Type<>(Content.id("outline"));
        static final StreamCodec<RegistryFriendlyByteBuf,Outline> CODEC =
                CustomPacketPayload.codec((msg,b)->b.writeUtf(msg.json,512),b->new Outline(b.readUtf(512)));
        @Override public Type<Outline> type() { return TYPE; }
    }

    public record Atlas(String json,boolean open) implements CustomPacketPayload {
        public static final Type<Atlas> TYPE = new Type<>(Content.id("atlas"));
        static final StreamCodec<RegistryFriendlyByteBuf,Atlas> CODEC =
                CustomPacketPayload.codec((msg,b)->b.writeUtf(msg.json,196608).writeBoolean(msg.open),
                        b->new Atlas(b.readUtf(196608),b.readBoolean()));
        @Override public Type<Atlas> type() { return TYPE; }
    }

    public record Choose(long revision, int action, String text) implements CustomPacketPayload {
        public static final Type<Choose> TYPE = new Type<>(Content.id("choose"));
        static final StreamCodec<RegistryFriendlyByteBuf,Choose> CODEC =
                CustomPacketPayload.codec((msg,b)->b.writeLong(msg.revision).writeInt(msg.action).writeUtf(msg.text,160),
                        b->new Choose(b.readLong(),b.readInt(),b.readUtf(160)));
        @Override public Type<Choose> type() { return TYPE; }
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(Sound.TYPE,Sound.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(View.TYPE,View.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Contest.TYPE,Contest.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Outline.TYPE,Outline.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Atlas.TYPE,Atlas.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Choose.TYPE,Choose.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Tactic.TYPE,Tactic.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Tactic.TYPE,(msg,ctx)->{
            var commands=War.Command.values();
            if (msg.index<0 || msg.index>=commands.length) return;
            var p=ctx.player();
            Game game=Landlord.get(p.level());
            if (game==null) return;
            try {
                game.beforeAction();
                game.order(p,msg.battle,commands[msg.index]);
            } catch (Rule failure) {
                p.sendOverlayMessage(Component.literal("§c"+failure.getMessage()));
                sound(p,Cue.BLOCKED);
            }
        });
        ServerPlayNetworking.registerGlobalReceiver(Choose.TYPE,(msg,ctx)-> {
            ServerPlayer p=ctx.player();
            Game game=Landlord.get(p.level());
            if (game==null) return;
            if (msg.action()==-4 || msg.action()==-5) {
                if (msg.action()==-4) game.menus.remove(p.getUUID());
                atlas(p,game.season,msg.action()==-4);
                return;
            }
            if (msg.action()==-1) {
                game.open(p,Protection.competing(p) ? "war" : "home");
                return;
            }
            Menu menu=game.menus.get(p.getUUID());
            if (menu!=null) menu.handle(msg);
        });
    }

    static void show(ServerPlayer p,Page page) {
        if (ServerPlayNetworking.canSend(p,View.TYPE))
            ServerPlayNetworking.send(p,new View(Archive.JSON.toJson(page)));
    }

    static void sound(ServerPlayer p,Cue cue) {
        if (ServerPlayNetworking.canSend(p,Sound.TYPE)) ServerPlayNetworking.send(p,new Sound(cue));
    }

    static void survey(ServerPlayer p,Survey survey) {
        if (ServerPlayNetworking.canSend(p,Outline.TYPE))
            ServerPlayNetworking.send(p,new Outline(Archive.JSON.toJson(survey)));
    }

    static boolean contest(ServerPlayer p,ContestData data) {
        if (!ServerPlayNetworking.canSend(p,Contest.TYPE)) return false;
        ServerPlayNetworking.send(p,new Contest(Archive.JSON.toJson(data)));
        return true;
    }

    static void atlas(ServerPlayer p,dev.rivervalley.landlord.core.Season season,boolean open) {
        if (ServerPlayNetworking.canSend(p,Atlas.TYPE))
            ServerPlayNetworking.send(p,new Atlas(Archive.JSON.toJson(AtlasData.forPlayer(season,p.getUUID())),open));
    }
}
