package dev.rivervalley.landlord;

import dev.rivervalley.landlord.core.Archive;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Use the actual play packet envelopes, including Fabric registry lookups, in both directions. */
final class PayloadCheck {
    private final RegistryAccess registry;
    int inbound,outbound,largest;

    PayloadCheck(RegistryAccess registry) { this.registry=registry; }

    @SuppressWarnings("unchecked")
    <T extends CustomPacketPayload> T roundTrip(T original) {
        var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),registry);
        try {
            CustomPacketPayload decoded;
            if (original instanceof Network.Choose || original instanceof Network.Tactic) {
                var stream=ServerboundCustomPayloadPacket.STREAM_CODEC;
                stream.encode(buffer,new ServerboundCustomPayloadPacket(original));
                if (buffer.readableBytes()>32767) throw new AssertionError("Serverbound packet too large");
                decoded=stream.decode(buffer).payload();
                inbound++;
            } else {
                var stream=ClientboundCustomPayloadPacket.GAMEPLAY_STREAM_CODEC;
                stream.encode(buffer,new ClientboundCustomPayloadPacket(original));
                largest=Math.max(largest,buffer.readableBytes());
                if (largest>1048576) throw new AssertionError("Clientbound packet too large");
                decoded=stream.decode(buffer).payload();
                outbound++;
            }
            if (!original.equals(decoded) || buffer.isReadable())
                throw new AssertionError("Payload mismatch: "+original.type().id()+" → "+decoded.getClass());
            return (T)decoded;
        } finally {
            buffer.release();
        }
    }

    Page page(Page page) {
        var packet=roundTrip(new Network.View(Archive.JSON.toJson(page)));
        return Archive.JSON.fromJson(packet.json(),Page.class);
    }

    AtlasData map(AtlasData data) {
        var packet=roundTrip(new Network.Atlas(Archive.JSON.toJson(data),true));
        var decoded=Archive.JSON.fromJson(packet.json(),AtlasData.class);
        if (!data.equals(decoded)) throw new AssertionError("Atlas did not round trip");
        return decoded;
    }

    @Override public String toString() {
        return inbound+" serverbound, "+outbound+" clientbound, max "+largest+" bytes";
    }
}
