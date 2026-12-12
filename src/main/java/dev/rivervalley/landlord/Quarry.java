package dev.rivervalley.landlord;

import dev.rivervalley.landlord.core.Kind;
import dev.rivervalley.landlord.core.Mine;
import dev.rivervalley.landlord.core.Pos;
import dev.rivervalley.landlord.core.Season;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.levelgen.Heightmap;
import java.util.*;
import static net.minecraft.world.level.block.Blocks.*;

/** A walkable surface mine. Plan the entire footprint and validate its original
 * contents before changing any blocks. Local +Z points into the higher hillside. */
public final class Quarry {
    private static final int FLAGS=Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private final Map<BlockPos,BlockState> edit=new LinkedHashMap<>();
    private final ServerLevel level;
    private final Mine mine;
    private final BlockPos origin;
    private final int slope;
    private final SplittableRandom rng;
    private final Block accent,trim,ore;
    private static final Block OAK=DARK_OAK_LOG,BEAM=STRIPPED_SPRUCE_LOG,BOARD=SPRUCE_PLANKS;

    private Quarry(ServerLevel level,Mine mine,BlockPos origin,int slope) {
        this.level=level;
        this.mine=mine;
        this.origin=origin;
        this.slope=slope;
        rng=new SplittableRandom(level.getSeed()^origin.asLong());
        accent=WOOL.pick(switch(mine.id) {
            case 1->DyeColor.CYAN;
            case 2->DyeColor.ORANGE;
            case 3->DyeColor.RED;
            case 4->DyeColor.LIME;
            default->DyeColor.YELLOW;
        });
        trim=switch(mine.id) {
            case 1->PRISMARINE_BRICKS;
            case 2->BRICKS;
            case 3->POLISHED_BLACKSTONE_BRICKS;
            case 4->MOSSY_STONE_BRICKS;
            default->CUT_COPPER.waxed().pick(WeatheringCopper.WeatherState.UNAFFECTED);
        };
        ore=switch (mine.id) {
            case 1,5->COPPER_ORE;
            case 2,3->IRON_ORE;
            default->COAL_ORE;
        };
    }

    private BlockPos at(int x,int y,int z) { return origin.offset(x,y,z*slope); }
    private void put(int x,int y,int z,Block block) { set(x,y,z,block.defaultBlockState()); }
    private void set(int x,int y,int z,BlockState state) { edit.put(at(x,y,z),state); }
    private void column(int x,int z,int from,int to,Block block) {
        for (int y=from;y<=to;y++) put(x,y,z,block);
    }
    private void beam(int x,int end,int y,int z,Block block) {
        var horizontal=block.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X);
        for (int i=x;i<=end;i++) set(i,y,z,horizontal);
    }
    private void pendant(int x,int y,int z) {
        set(x,y,z,LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
    }
    private Block stone() {
        return switch(rng.nextInt(8)) {
            case 0 -> TUFF;
            case 1 -> ANDESITE;
            case 2 -> COBBLESTONE;
            default -> STONE;
        };
    }
    private Block paver() {
        return switch(rng.nextInt(8)) {
            case 0 -> CRACKED_STONE_BRICKS;
            case 1 -> ANDESITE;
            case 2 -> TUFF_BRICKS;
            case 3 -> GRAVEL;
            default -> POLISHED_ANDESITE;
        };
    }

    private static boolean tree(BlockState s) {
        return s.is(BlockTags.LEAVES) || s.is(BlockTags.OVERWORLD_NATURAL_LOGS) || s.is(BAMBOO)
                || s.is(VINE) || s.is(BROWN_MUSHROOM_BLOCK) || s.is(RED_MUSHROOM_BLOCK) || s.is(MUSHROOM_STEM);
    }
    private static boolean natural(BlockState s) {
        return s.isAir() || tree(s) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.SAND)
                || s.is(BlockTags.DIRT) || s.is(GRASS_BLOCK) || s.is(PODZOL) || s.is(MYCELIUM) || s.is(MUD)
                || s.is(BlockTags.REPLACEABLE_BY_TREES) || s.is(BlockTags.ORES) || s.is(BlockTags.FLOWERS)
                || s.is(BlockTags.BADLANDS_TERRACOTTA) || s.is(BlockTags.SNOW) || s.is(SANDSTONE)
                || s.is(RED_SANDSTONE) || s.is(GRAVEL) || s.is(CLAY) || s.is(MOSS_BLOCK) || s.is(CALCITE)
                || s.is(SHORT_GRASS) || s.is(TALL_GRASS) || s.is(FERN) || s.is(LARGE_FERN)
                || s.is(LEAF_LITTER) || s.is(DEAD_BUSH) || s.is(SWEET_BERRY_BUSH) || s.is(SUGAR_CANE) || s.is(RED_SHRUB)
                || s.is(BROWN_MUSHROOM) || s.is(RED_MUSHROOM) || s.is(POWDER_SNOW) || s.is(CACTUS);
    }
    private static int ground(ServerLevel level,int x,int z) {
        int y=level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
        var p=new BlockPos.MutableBlockPos(x,y,z);
        for (int n=0;n<36 && y>level.getMinY();n++) {
            var state=level.getBlockState(p);
            if (!tree(state) && !state.isAir() && !state.is(SNOW) && Content.kind(state)!=Kind.MARKER) break;
            p.setY(--y);
        }
        return y;
    }

    /** Existing landmarks in the bundled, empty world use the same excavated gallery.
     * This entry point is used only by the isolated authoring workshop. */
    public static void gallery(ServerLevel level,Mine site,BlockPos floor) {
        Quarry plan=new Quarry(level,site,floor,1);
        plan.adit(4);
        plan.commit();
    }

    static boolean build(ServerLevel level,Season season,Mine site,Pos location) {
        // Heightmap access does not itself load a chunk. The footprint is strictly bounded.
        for (int cx=(location.x()-21)>>4;cx<=(location.x()+21)>>4;cx++)
            for (int cz=(location.z()-21)>>4;cz<=(location.z()+21)>>4;cz++) level.getChunk(cx,cz);
        int x=location.x(),z=location.z();
        int base=ground(level,x,z);
        if (base<level.getMinY()+3 || base>level.getMaxY()-16) return false;
        // An interrupted save can have committed the chunks before the season file.
        var post=new BlockPos(x,base+1,z);
        if (level.getBlockState(post).is(Content.BLOCKS.get(Kind.MARKER)) &&
                level.getBlockState(post.below()).is(CHISELED_STONE_BRICKS) &&
                level.getBlockState(post.offset(18,-1,0)).is(CHISELED_SANDSTONE) &&
                level.getBlockState(post.offset(-18,-1,0)).is(CHISELED_SANDSTONE) &&
                !season.devices.containsKey(Content.pos(post))) {
            site.post=Content.pos(post);
            site.placed=site.surveyed=site.developed=true;
            return true;
        }
        if (site.anchored && site.placed) {
            if (Math.abs(location.y()-1-base)>1) return false;
            base=location.y()-1;
        }
        int slope=ground(level,x,z+15)>=ground(level,x,z-15)?1:-1;
        var plan=new Quarry(level,site,new BlockPos(x,base,z),slope);
        if (!plan.grade()) return false;
        plan.adit(Math.min(4,base-level.getMinY()-1));
        plan.hoist();
        plan.office();
        plan.apron();
        for (var pos:plan.edit.keySet()) {
            BlockState old=level.getBlockState(pos);
            Pos here=Content.pos(pos);
            if (season.claims.containsKey(here.chunk()) || season.reserved.containsKey(here.chunk()) ||
                    !level.getWorldBorder().isWithinBounds(pos)) return plan.reject(pos,"claim");
            if (old.hasBlockEntity() || !old.getFluidState().isEmpty() || season.artificialOres.contains(here)) return plan.reject(pos,"occupied");
            if (old.is(Content.BLOCKS.get(Kind.MARKER)) && pos.equals(plan.origin.above()) &&
                    !season.devices.containsKey(Content.pos(pos))) continue;
            if (!natural(old)) return plan.reject(pos,"artificial");
        }
        if (!plan.commit()) return false;
        plan.label();
        site.post=Content.pos(plan.origin.above());
        site.placed=site.surveyed=site.developed=true;
        return true;
    }

    private boolean reject(BlockPos pos,String reason) {
        Landlord.LOG.debug("Quarry {} skipped {}, {} at {} ({})",mine.id,origin,level.getBlockState(pos),pos,reason);
        return false;
    }

    private boolean commit() {
        for (var edit:this.edit.entrySet()) {
            BlockPos pos=edit.getKey();
            BlockState state=edit.getValue();
            if (level.getBlockState(pos)!=state) level.setBlock(pos,state,FLAGS);
        }
        return level.getBlockState(origin.above()).is(Content.BLOCKS.get(Kind.MARKER));
    }

    // The contest ring and east-west approaches stay clear. At the perimeter use the
    // original contour, tapering the road, shed and open cut back into the landscape.
    private boolean grade() {
        for (int x=-21;x<=21;x++) for (int z=-18;z<=21;z++) {
            int ax=Math.abs(x),az=Math.abs(z);
            double d=Math.min(Math.hypot(x,z)-9.25,Math.max(ax-19,az-2));
            d=Math.min(d,Math.max(ax-8,Math.abs(z-14)-6));
            d=Math.min(d,Math.max(Math.abs(x+11)-4,Math.abs(z+10)-4));
            d=Math.min(d,Math.max(Math.abs(x-10)-3,Math.abs(z+8)-2));
            if (d>2.8) continue;
            BlockPos p=at(x,0,z);
            int y=ground(level,p.getX(),p.getZ())-origin.getY();
            if (Math.abs(y)>8) return reject(p.above(y),"height");
            int desired=d<=0?0:(int)Math.round(y*Math.min(1,d/3));
            int top=level.getHeight(Heightmap.Types.WORLD_SURFACE,p.getX(),p.getZ())-origin.getY()-1;
            if (top>36 || origin.getY()+desired<=level.getMinY()) return reject(p.above(top),"canopy");
            if (d>0 && desired==y && top==y) continue;
            for (int i=desired+1;i<=top;i++) put(x,i,z,AIR);
            for (int i=y+1;i<desired;i++) put(x,i,z,stone());
            if (d>0) {
                put(x,desired,z,stone());
                continue;
            }
            double r=Math.hypot(x,z);
            Block surface=r>=7.55 && r<8.5 || r>=2.35 && r<3.15?trim:
                    r<2.35?STONE_BRICKS:r<=9.25 || az<=2?paver():rng.nextInt(4)==0?GRAVEL:COARSE_DIRT;
            put(x,0,z,surface);
            if (surface==GRAVEL && origin.getY()-1>level.getMinY()) put(x,-1,z,stone());
        }
        return true;
    }

    /** Terraces descend to the rails. A solid shell separates the walkable mine
     * from any caves and underground water outside the excavation. */
    private void adit(int depth) {
        int floor=-depth;
        for (int z=8;z<=21;z++) for (int x=-7;x<=7;x++) {
            int ax=Math.abs(x);
            double radius=Math.hypot(x*.87,z-15);
            if (radius>6.9) continue;
            int ledge=Math.clamp((int)Math.ceil(radius-3.1),0,depth);
            int surface=floor+ledge;
            if (z>=14) {
                // Build up around the headframe and over the tunnel, leaving a rough shoulder.
                int cap=(int)Math.round(6.2-.75*ax-.88*Math.abs(z-17)+rng.nextDouble(-.65,.65));
                surface=Math.max(0,cap);
            } else if (z>=12 && ax<3) surface=floor;
            if (ax<=1 && z<=12) surface=Math.max(floor,8-z);
            column(x,z,surface+1,9,AIR);
            for (int y=floor;y<=surface;y++) {
                boolean vein=(ax==3 || ax==4 || z>=16) && rng.nextInt(8)==0;
                put(x,y,z,vein?ore:stone());
            }
            if (z>=14 && surface>=2 && rng.nextInt(4)!=0)
                put(x,surface,z,mine.id==5?RED_SANDSTONE:mine.id==3?SNOW_BLOCK:GRASS_BLOCK);
        }
        for (int z=8;z<8+depth;z++) for (int x=-1;x<=1;x++) {
            int y=8-z;
            put(x,y-1,z,STONE_BRICKS);
            set(x,y,z,STONE_BRICK_STAIRS.defaultBlockState()
                    .setValue(StairBlock.FACING,slope==1?Direction.NORTH:Direction.SOUTH));
        }
        for (int z=8+depth;z<=20;z++) {
            for (int x=-2;x<=2;x++) {
                put(x,floor,z,Math.abs(x)<=1 && (z&1)==0?BOARD:stone());
                column(x,z,floor+1,floor+4,AIR);
                if (z>=14) put(x,floor+5,z,stone());
            }
            if (z>=13) for (int k:new int[]{-3,3})
                for (int y=1;y<=4;y++) put(k,y+floor,z,(z+y+k)%3==0?ore:stone());
            if (z<=19) put(0,floor+1,z,RAIL);
            if (z==13 || z==16 || z==19) {
                for (int k:new int[]{-2,2}) {
                    column(k,z,floor+1,floor+3,BEAM);
                    put(k,floor+1,z,POLISHED_DEEPSLATE);
                }
                beam(-2,2,floor+4,z,OAK);
                pendant(z==16?-1:1,floor+3,z);
            }
        }
        for (int x=-2;x<=2;x++) for (int y=0;y<=5;y++)
            put(x,floor+y,21,(x+y)%3==0?ore:stone());
        for (int a:new int[]{-1,1}) {
            column(4*a,13,0,4,OAK);
            column(3*a,13,floor+1,3,BEAM);
            column(5*a,13,0,1,STONE_BRICKS);
            put(5*a,2,13,LANTERN);
            for (int z=10;z<=11;z++) put(4*a,-1,z,ore);
        }
        beam(-4,4,4,13,BEAM);
        for (int x=-4;x<=4;x++) put(x,5,13,Math.abs(x)<=1?trim:DARK_OAK_SLAB);
        put(0,4,13,CHISELED_STONE_BRICKS);
        pendant(0,3,13);
    }

    private void hoist() {
        for (int z=9;z<=11;z+=2) {
            column(7,z,1,8,OAK);
            put(7,1,z,STONE_BRICKS);
            beam(2,9,8,z,BEAM);
            for (int i=0;i<5;i++) put(7-i,4+i,z,BOARD);
        }
        for (int x=2;x<=9;x++) put(x,8,10,DARK_OAK_PLANKS);
        for (int z=9;z<=11;z++) {
            put(9,7,z,POLISHED_DEEPSLATE);
            put(9,6,z,trim);
            put(7,9,z,accent);
        }
        column(2,10,4,7,IRON_CHAIN);
        put(2,3,10,ore);
        put(2,2,10,DARK_OAK_SLAB);
        put(2,9,10,LANTERN);
        column(7,10,10,13,DARK_OAK_FENCE);
        for (int i=1;i<=4;i++) {
            put(7+i,13,10,accent);
            put(7+i,12,10,i==2?WOOL.pick(DyeColor.WHITE):accent);
            if (i<4) put(7+i,11,10,accent);
        }
        for (int z=8;z<=11;z++) put(-6,1,z,z==8 || z==11?OAK:DARK_OAK_PLANKS);
        put(-6,2,8,LANTERN);
    }

    private void office() {
        for (int x=-15;x<=-7;x++) for (int z=-14;z<=-6;z++) {
            int dx=Math.abs(x+11);
            if (dx<=3 && z>=-13 && z<=-7) put(x,0,z,BOARD);
            if (dx==3 && (z==-13 || z==-7)) column(x,z,1,4,OAK);
            if (dx==3 && z<-7 && z>-13) put(x,1,z,BOARD);
            if (dx<3 && z==-13) {
                column(x,z,1,3,BOARD);
                put(x,2,z,dx==1?OCHRE_FROGLIGHT:BEAM);
            }
            int y=5+(4-dx)/2;
            put(x,y,z,dx==0?DARK_OAK_PLANKS:(z&3)==0?WOOL.pick(DyeColor.WHITE):accent);
            if (z==-6 || z==-14) put(x,y,z,DARK_OAK_PLANKS);
            if (dx==4) put(x,y-1,z,SPRUCE_SLAB);
        }
        beam(-14,-8,4,-7,BEAM);
        pendant(-13,3,-7);
        pendant(-9,3,-7);
        for (int x=-13;x<=-11;x++) {
            put(x,1,-9,BOARD);
            put(x,1,-11,ore);
        }
        put(-13,2,-9,LANTERN);
        for (int z=-10;z<=-7;z++) {
            beam(8,12,1,z,BEAM);
            if (z!=-10) beam(8,12,2,z,BEAM);
        }
        for (int x:new int[]{8,12}) for (int z:new int[]{-6,-10}) column(x,z,1,3,OAK);
        for (int x=9;x<=11;x++) put(x,1,-6,ore);
        put(8,4,-6,LANTERN);
    }

    private void apron() {
        for (int sign:new int[]{-1,1}) {
            for (int side:new int[]{-1,1}) {
                int x=sign*13,z=side*3;
                put(x,0,z,STONE_BRICKS);
                column(x,z,1,3,OAK);
                put(x,4,z,LANTERN);
                put(x,1,z,trim);
            }
            put(8*sign,0,0,OCHRE_FROGLIGHT);
            put(3*sign,0,-7,OCHRE_FROGLIGHT);
            put(18*sign,0,0,CHISELED_SANDSTONE);
        }
        for (int x:new int[]{-2,2}) column(x,-9,1,3,BEAM);
        beam(-2,2,3,-9,OAK);
        for (int x=-3;x<=3;x++) put(x,4,-9,x==0?trim:DARK_OAK_SLAB);
        put(0,2,-9,BOARD);
        set(0,2,-8,DARK_OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING,slope==1?Direction.SOUTH:Direction.NORTH));
        pendant(-1,2,-9);
        pendant(1,2,-9);
        put(0,0,0,CHISELED_STONE_BRICKS);
        put(0,1,0,Content.BLOCKS.get(Kind.MARKER));
    }

    private void label() {
        if (level.getBlockEntity(at(0,2,-8)) instanceof SignBlockEntity sign) {
            var text=SignText.EMPTY.asMutable().setColor(DyeColor.YELLOW).setTextGlowing(true);
            String[] rows={mine.name,mine.loan.title,"开采期 72 小时","中心界桩领货"};
            for (int i=0;i<rows.length;i++) text.setLine(i,Component.literal(rows[i]));
            sign.setText(text.asImmutable(),SignTextSlot.FRONT);
            sign.setWaxed(true);
            sign.setChanged();
        }
    }
}
