package dev.rivervalley.landlord;

import dev.rivervalley.landlord.core.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import java.util.*;

import static dev.rivervalley.landlord.core.Rule.*;

public final class Protection {
    private Protection() {}
    private static final String CARRIER="landlord.cargo.";

    public static void registerCargo(AbstractMinecart cart,Player player) {
        Game g=Landlord.get(cart.level());
        if (g==null || cart.level()!=g.world.level || !(cart instanceof Container)) return;
        Realm r=g.season.owner(Content.pos(cart.blockPosition()));
        String owner=player!=null?player.getUUID().toString():r==null?"wild":r.owner.toString();
        cart.addTag(CARRIER+owner);
    }

    public static boolean foreignCargo(Level level,BlockPos station,Container container) {
        if (!(container instanceof Entity cart)) return false;
        if (crosses(level,station,cart.blockPosition())) return true;
        if (!(cart instanceof AbstractMinecart)) return false;
        Game g=Landlord.get(level);
        if (g==null || level!=g.world.level) return false;
        Realm r=g.season.owner(Content.pos(station));
        if (r==null) return false;
        // A cart already on the rails when the mod was installed may continue local service.
        if (cart.entityTags().stream().noneMatch(t->t.startsWith(CARRIER))) cart.addTag(CARRIER+r.owner);
        return !cart.entityTags().contains(CARRIER+r.owner);
    }
    public static boolean actor(Entity e) { return e.entityTags().contains(Actors.TAG); }
    public static boolean competing(Entity e) {
        Game g=Landlord.get(e.level());
        if (g==null) return false;
        War w=g.season.war(e.getUUID());
        return w!=null && w.active;
    }
    public static boolean canCraft(ServerPlayer p) {
        Game game=Landlord.get(p.level());
        return game!=null && !game.season.closed && game.season.nether.contains(p.getUUID())
                && !game.season.realms.containsKey(p.getUUID()) && !competing(p);
    }
    public static boolean protectedBlock(Level level,BlockPos pos) {
        Game g=Landlord.get(level);
        if (g==null || level!=g.world.level) return false;
        Pos at=Content.pos(pos);
        return g.season.owner(at)!=null || g.season.zone(at,false)!=null || g.season.landmark(at);
    }
    public static boolean registered(Level level,BlockPos pos,BlockState state) {
        Game g=Landlord.get(level);
        if (g==null || level!=g.world.level || g.season.closed) return false;
        Machine m=g.season.fields.get(Content.pos(pos));
        return m!=null && m.timesGrowth(MinecraftWorld.blockName(state));
    }
    public static boolean incomingFlow(Level level,BlockPos from,BlockPos to) {
        Game game=Landlord.get(level);
        if (game==null || game.world.level!=level) return false;
        Season s=game.season;
        Pos dest=Content.pos(to);
        if (s.zone(dest,false)!=null || s.landmark(dest)) return true;
        if (from.getX()>>4==to.getX()>>4 && from.getZ()>>4==to.getZ()>>4) return false;
        Realm owner=s.owner(dest);
        return owner!=null && owner!=s.owner(Content.pos(from));
    }
    public static boolean crosses(Level level,BlockPos a,BlockPos b) {
        Game g=Landlord.get(level);
        if (g==null || level!=g.world.level) return false;
        Pos from=Content.pos(a),to=Content.pos(b);
        return g.season.owner(from)!=g.season.owner(to) || g.season.zone(from,false)!=null || g.season.zone(to,false)!=null
                || g.season.landmark(from) || g.season.landmark(to);
    }
    public static boolean permitted(Level level,Player player,BlockPos pos) {
        Game g=Landlord.get(level);
        if (g==null || level!=g.world.level) return true;
        Pos at=Content.pos(pos);
        Realm owner=g.season.owner(at);
        return (owner==null || player!=null && owner.owner.equals(player.getUUID()))
                && (player==null || !competing(player)) && g.season.zone(at,false)==null
                && !g.season.landmark(at);
    }

    public static boolean ore(BlockState state) {
        String id=BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return id.endsWith("iron_ore") || id.endsWith("copper_ore") || id.endsWith("coal_ore");
    }
    public static void placed(Level level,BlockPos pos,BlockState state) {
        Game g=Landlord.get(level);
        if (g!=null && level==g.world.level && ore(state)) g.season.artificialOres.add(Content.pos(pos));
    }

    static Mine mine(Season s,Pos pos) {
        for (Mine mine : s.mines.values()) if (mine.placed && mine.post.equals(pos)) return mine;
        return null;
    }

    static void register() {
        PlayerBlockBreakEvents.BEFORE.register((level,user,pos,state,tile)->{
            if (!(user instanceof ServerPlayer player)) return true;
            Game g=Landlord.get(level);
            if (g==null || level!=g.world.level) return true;
            Pos at=Content.pos(pos);
            try {
                require(permitted(level,player,pos),"此处禁止破坏");
                require(Content.kind(state)!=Kind.MONUMENT && mine(g.season,at)==null
                        && !(Content.kind(state)==Kind.MARKER && g.season.inPublic(at.chunk())),"国碑和公共矿场界桩受保护");
                Machine m=g.season.devices.get(at);
                if (m!=null) {
                    g.beforeAction();
                    Land.canRemove(g.season,g.season.realm(user.getUUID()),m);
                }
                return true;
            } catch (Rule denied) { player.sendOverlayMessage(Component.literal("§c"+denied.getMessage())); return false; }
        });
        PlayerBlockBreakEvents.AFTER.register((level,user,pos,state,tile)->{
            Game g=Landlord.get(level);
            if (g==null || level!=g.world.level) return;
            Pos at=Content.pos(pos);
            Machine machine=g.season.devices.get(at);
            Realm r=g.season.owner(at);
            if (machine!=null && r!=null) Land.remove(g.season,r,machine);
            Machine field=g.season.fields.get(at);
            if (field!=null) field.growth.remove(at);
            if (r!=null && at.equals(r.warehouse)) r.warehouse=null;
            if (r!=null) {
                if (state.getBlock() instanceof AbstractBedBlock && state.getValue(AbstractBedBlock.PART)==BedPart.FOOT)
                    r.beds.remove(Content.pos(pos.relative(state.getValue(AbstractBedBlock.FACING))));
                else r.beds.remove(at);
            }
            g.world.refresh();
        });

        UseBlockCallback.EVENT.register(Protection::use);
        UseItemCallback.EVENT.register((user,level,hand)->{
            if (!(user instanceof ServerPlayer p)) return InteractionResult.PASS;
            if (competing(p)) return InteractionResult.FAIL;
            Item item=p.getItemInHand(hand).getItem();
            if (item instanceof BucketItem || item instanceof BlockItem) {
                if (p.pick(6,1,true) instanceof BlockHitResult hit && (!permitted(level,p,hit.getBlockPos())
                        || !permitted(level,p,hit.getBlockPos().relative(hit.getDirection())))) return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });

        UseEntityCallback.EVENT.register((user,level,hand,target,hit)->{
            if (!(user instanceof ServerPlayer p)) return InteractionResult.PASS;
            return actor(target) || competing(p) || competing(target) || !permitted(level,p,target.blockPosition())
                    ? InteractionResult.FAIL : InteractionResult.PASS;
        });

        AttackEntityCallback.EVENT.register((user,level,hand,target,hit)->{
            if (!(user instanceof ServerPlayer p)) return InteractionResult.PASS;
            Game g=Landlord.get(level);
            if (g==null) return InteractionResult.PASS;
            War war=g.season.war(p.getUUID());
            if (war!=null && war.active) {
                Combat.attack(war,g.world,p.getUUID(),target.getUUID());
                return InteractionResult.FAIL;
            }
            if (actor(target) || competing(target)) return InteractionResult.FAIL;
            if (level==g.world.level && (g.season.zone(Content.pos(target.blockPosition()),false)!=null
                    || target instanceof Player && (protectedBlock(level,target.blockPosition()) || protectedBlock(level,p.blockPosition()))
                    || (!(target instanceof net.minecraft.world.entity.LivingEntity) || target instanceof Container)
                        && !permitted(level,p,target.blockPosition()))) return InteractionResult.FAIL;
            return InteractionResult.PASS;
        });

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((target,source,amount)->{
            if (actor(target) || competing(target)) return false;
            Entity attacker=source.getEntity();
            if (attacker!=null && competing(attacker)) return false;
            if (target instanceof Player && attacker instanceof Player)
                return !protectedBlock(target.level(),target.blockPosition()) && !protectedBlock(attacker.level(),attacker.blockPosition());
            return true;
        });
    }

    private static InteractionResult use(Player user, Level level, InteractionHand hand, BlockHitResult hit) {
        // Do not predict a block placement or accidentally use the off hand while opening a device.
        if (level.isClientSide() && level.dimension()==Level.OVERWORLD && !user.isSpectator()
                && hand==InteractionHand.MAIN_HAND && Content.kind(level.getBlockState(hit.getBlockPos()))!=null
                && (!user.isSecondaryUseActive() || user.getItemInHand(hand).isEmpty())) return InteractionResult.SUCCESS;
        if (!(user instanceof ServerPlayer p)) return InteractionResult.PASS;
        Game game=Landlord.get(level);
        if (game==null || level!=game.world.level) return InteractionResult.PASS;
        BlockPos pos=hit.getBlockPos();
        Pos at=Content.pos(pos);
        BlockState state=level.getBlockState(pos);
        ItemStack held=p.getItemInHand(hand);
        Season s=game.season;
        try {
            require(!competing(p) && s.zone(at,false)==null,"争夺期间禁止交互");
            if (p.isSpectator()) return InteractionResult.PASS;
            Mine site=mine(s,at);
            if (site!=null) { game.open(p,"site "+site.id); return InteractionResult.SUCCESS; }
            require(permitted(level,p,pos),"这里只允许通行");
            Realm r=s.owner(at);
            if (held.getItem() instanceof BlockItem || held.getItem() instanceof BucketItem)
                require(permitted(level,p,pos.relative(hit.getDirection())),"不能越界放置");
            if (r==null) return InteractionResult.PASS;
            if (r.monument.equals(at) && held.getItem()==Items.COMPASS) {
                held.set(DataComponents.LODESTONE_TRACKER,new LodestoneTracker(Optional.of(GlobalPos.of(Level.OVERWORLD,pos)),false));
                game.world.tell(r.owner,"指南针已绑定国碑");
                return InteractionResult.SUCCESS;
            }
            if (p.isSecondaryUseActive() && held.isEmpty() && hand==InteractionHand.MAIN_HAND
                    && (state.getBlock() instanceof ChestBlock || state.getBlock() instanceof AbstractBedBlock)) {
                game.beforeAction();
                s.open();
                if (state.getBlock() instanceof ChestBlock) {
                    require(game.world.stock(at)!=null,"箱子无效或双箱跨越边境");
                    boolean old=r.warehouse!=null && game.world.stock(r.warehouse)==game.world.stock(at);
                    r.warehouse=old ? null : at;
                    game.world.tell(r.owner,old ? "已解除国仓登记" : "国仓已登记 · "+at.label());
                } else {
                    BlockPos head=state.getValue(BedBlock.PART)==BedPart.HEAD ? pos : pos.relative(state.getValue(BedBlock.FACING));
                    Pos bed=Content.pos(head);
                    require(r.owns(bed.chunk()) && r.owns(Content.pos(head.relative(state.getValue(BedBlock.FACING).getOpposite())).chunk())
                            && !state.getValue(BedBlock.OCCUPIED) && game.world.bed(bed),"请登记境内完整的空床");
                    if (!r.beds.remove(bed)) r.beds.add(bed);
                    game.world.tell(r.owner,(r.beds.contains(bed)?"已登记":"已解除")+" · 床位 "+r.beds.size());
                }
                return InteractionResult.SUCCESS;
            }
            if (p.isSecondaryUseActive() && !held.isEmpty()) return InteractionResult.PASS;
            if (r.monument.equals(at)) { game.open(p,"home"); return InteractionResult.SUCCESS; }
            Machine m=s.devices.get(at);
            if (m!=null) {
                game.open(p,m.kind==Kind.CAMP ? "camp" : m.kind==Kind.MARKET ? "trade" : "machine "+m.id);
                return InteractionResult.SUCCESS;
            }
        } catch (Rule denied) {
            p.sendOverlayMessage(Component.literal("§c"+denied.getMessage()));
            return InteractionResult.FAIL;
        }
        return InteractionResult.PASS;
    }
}
