package dev.rivervalley.landlord;

import dev.rivervalley.landlord.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

final class DeviceItem extends BlockItem {
    private final Kind kind;
    DeviceItem(Block block, Properties props, Kind kind) {
        super(block,props);
        this.kind=kind;
    }

    @Override protected boolean placeBlock(BlockPlaceContext ctx, BlockState state) {
        if (ctx.getLevel().isClientSide()) return super.placeBlock(ctx,state);
        if (!(ctx.getPlayer() instanceof ServerPlayer p)) return false;
        try {
            Rule.require(ctx.getLevel().dimension()==Level.OVERWORLD,"领地设施只能放在主世界");
            Game game=Landlord.game(p);
            game.beforeAction();
            Pos at=Content.pos(ctx.getClickedPos());
            int facing=kind.wire() ? 0 : Content.facing(state.getValue(Content.Facility.FACING));
            Season s=game.season;
            if (kind==Kind.MONUMENT) Land.founding(s,game.world,p.getUUID(),at);
            else {
                Realm r=s.realm(p.getUUID());
                Land.validate(s,game.world,r,new Machine(r.nextMachine,kind,at,facing));
            }
            if (!super.placeBlock(ctx,state)) return false;
            if (kind==Kind.MONUMENT) {
                Realm r=Land.found(s,game.world,p.getUUID(),p.getGameProfile().name(),at);
                r.online=true;
                game.world.tell(r.owner,"立国成功 · 右键国碑管理领地，潜行空手右键箱子和床登记");
                game.world.cue(r.owner,Cue.BANNER);
            } else {
                Realm r=s.realm(p.getUUID());
                Machine m=Land.place(s,game.world,r,kind,at,facing);
                if (!kind.wire()) game.world.tell(r.owner,m.title()+" · 右键查看设置");
            }
            return true;
        } catch (Rule denied) {
            p.sendSystemMessage(Component.literal("§c"+denied.getMessage()));
            return false;
        }
    }
}
