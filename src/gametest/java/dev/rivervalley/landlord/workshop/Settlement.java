package dev.rivervalley.landlord.workshop;

import dev.rivervalley.landlord.Content;
import dev.rivervalley.landlord.core.*;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.*;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.levelgen.Heightmap;
import java.util.*;
import static net.minecraft.world.level.block.Blocks.*;

/** Hand-authored landmarks for the optional starter save. Runs only in the isolated map workshop. */
final class Settlement {
    final ServerLevel level;
    final BlockPos origin;
    final int site;
    final SplittableRandom random;
    final Block accent,roof;
    static final Block LIGHT_BLUE_WOOL=WOOL.pick(DyeColor.LIGHT_BLUE),ORANGE_WOOL=WOOL.pick(DyeColor.ORANGE),
            CYAN_WOOL=WOOL.pick(DyeColor.CYAN),RED_WOOL=WOOL.pick(DyeColor.RED),WHITE_WOOL=WOOL.pick(DyeColor.WHITE),
            RED_TERRACOTTA=DYED_TERRACOTTA.pick(DyeColor.RED),CYAN_TERRACOTTA=DYED_TERRACOTTA.pick(DyeColor.CYAN),
            ORANGE_TERRACOTTA=DYED_TERRACOTTA.pick(DyeColor.ORANGE),
            LIGHT_BLUE_STAINED_GLASS=STAINED_GLASS.pick(DyeColor.LIGHT_BLUE);
    static final int FLAGS=Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    static final Block TIMBER=STRIPPED_SPRUCE_LOG,BEAM=DARK_OAK_LOG,PLANK=SPRUCE_PLANKS,
            TRIM=DARK_OAK_PLANKS,STONE=STONE_BRICKS,WALL=SMOOTH_SANDSTONE,TEAL=DARK_PRISMARINE;
    static final Block[] PAVERS={ANDESITE,STONE_BRICKS,STONE_BRICKS,STONE,CRACKED_STONE_BRICKS,TUFF_BRICKS,POLISHED_ANDESITE};

    Settlement(ServerLevel level,int site,int cx,int cz,int floor) {
        this.level=level;
        this.site=site;
        this.origin=new BlockPos(cx*16+8,floor,cz*16+8);
        random=new SplittableRandom(981336L+site);
        accent=switch (site) { case 1->LIGHT_BLUE_WOOL; case 2->ORANGE_WOOL; case 3->RED_WOOL; default->CYAN_WOOL; };
        roof=switch (site) { case 1->PRISMARINE_BRICKS; case 2->BRICKS; case 3->DEEPSLATE_TILES; default->TEAL; };
    }

    BlockPos at(int x,int y,int z) { return origin.offset(x,y,z); }
    void put(int x,int y,int z,Block b) { set(x,y,z,b.defaultBlockState()); }
    void set(int x,int y,int z,BlockState state) { level.setBlock(at(x,y,z),state,FLAGS); }
    Block block(int x,int y,int z) { return level.getBlockState(at(x,y,z)).getBlock(); }
    Block any(Block... choices) { return choices[random.nextInt(choices.length)]; }
    void fill(int x,int y,int z,int ex,int ey,int ez,Block b) {
        for (int i=x;i<=ex;i++) for (int j=z;j<=ez;j++) for (int k=y;k<=ey;k++) put(i,k,j,b);
    }
    void pillar(int x,int z,int from,int to,Block b) { fill(x,from,z,x,to,z,b); }
    void beam(int x,int y,int z,int end,Block log) {
        for (int i=x;i<=end;i++) set(i,y,z,log.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X));
    }
    void lantern(int x,int y,int z) { set(x,y,z,LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true)); }
    void sign(int x,int y,int z,Direction dir,String... lines) {
        set(x,y,z,DARK_OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING,dir));
        var sign=(SignBlockEntity)Objects.requireNonNull(level.getBlockEntity(at(x,y,z)));
        var text=SignText.EMPTY.asMutable().setColor(DyeColor.YELLOW).setTextGlowing(true);
        for (int i=0;i<lines.length;i++) text.setLine(i,Component.literal(lines[i]));
        sign.setText(text.asImmutable(),SignTextSlot.FRONT);
        sign.setWaxed(true);
        sign.setChanged();
    }
    void stairs(int x,int y,int z,Direction dir,Block block) {
        set(x,y,z,block.defaultBlockState().setValue(StairBlock.FACING,dir));
    }
    void lamp(int x,int z) {
        put(x,1,z,STONE);
        pillar(x,z,2,3,SPRUCE_FENCE);
        put(x,4,z,LANTERN);
    }

    int height(int x,int z) {
        BlockPos p=at(x,0,z);
        int h=level.getHeight(Heightmap.Types.WORLD_SURFACE,p.getX(),p.getZ())-1;
        for (;h>level.getMinY()+1;h--) {
            BlockPos here=new BlockPos(p.getX(),h,p.getZ());
            var state=level.getBlockState(here);
            if (state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES) || state.is(SNOW)) continue;
            if (state.isSolidRender() || state.is(WATER) || state.is(ICE)) break;
        }
        return h-origin.getY();
    }

    /** Smooth the settlement into the hillside. The wharf keeps water below the deck. */
    void prepare() {
        for (int dx=-3;dx<=3;dx++) for (int dz=-3;dz<=3;dz++)
            level.getChunk((origin.getX()>>4)+dx,(origin.getZ()>>4)+dz);
        int count=0;
        for (int x=-32;x<=32;x++) for (int z=-32;z<=32;z++) {
            double d=site==0?Math.max(Math.abs(x),Math.abs(z))+Math.min(Math.abs(x),Math.abs(z))*0.18:
                    Math.max(Math.abs(x),Math.abs(z))+Math.min(Math.abs(x),Math.abs(z))*0.37;
            int pad=site==0?21:20;
            if (d>pad+10) continue;
            int ground=height(x,z);
            int top=level.getHeight(Heightmap.Types.WORLD_SURFACE,origin.getX()+x,origin.getZ()+z)-origin.getY()-1;
            double mix=Math.clamp((d-pad)/10,0,1);
            int y=(int)Math.round(ground*mix*mix*(3-2*mix));
            boolean timber=site==2 && (d<20.5 || Math.abs(x)<3 || Math.abs(z)<3);
            if (site==2 && d>20 && ground<=-3 && !timber) continue;
            if (d>pad+6 && Math.abs(y-ground)<=1 && !timber) continue;
            if (timber) y=0;
            for (int i=top;i>y;i--) if (block(x,i,z)!=AIR) put(x,i,z,AIR);
            if (timber) {
                if (x%5==0 && z%5==0 || d<4) {
                    int under=-1;
                    while (origin.getY()+under>level.getMinY()) {
                        BlockState support=level.getBlockState(at(x,under,z));
                        if (support.isSolidRender() && !support.is(BlockTags.LEAVES) && !support.is(ICE)) break;
                        under--;
                    }
                    pillar(x,z,under,-1,SPRUCE_LOG);
                }
                put(x,0,z,x%5==0 || z%5==0?TIMBER:PLANK);
            } else {
                for (int i=Math.min(y-4,ground-1);i<y;i++) put(x,i,z,i>=y-2?DIRT:Blocks.STONE);
                put(x,y,z,GRASS_BLOCK);
            }
            count++;
        }
        System.out.println("Terrain "+site+" at "+origin+" · "+count+" columns");
    }

    void flag(int x,int y,int z,int dir) {
        pillar(x,z,y,y+5,DARK_OAK_FENCE);
        put(x,y+6,z,CHISELED_STONE_BRICKS);
        for (int i=1;i<=4;i++) for (int j=0;j<(i==4?1:2);j++)
            put(x+dir*i,y+5-j,z,i==2&&j==0?WHITE_WOOL:accent);
    }

    void road(int x,int z,int halfWidth) {
        if (site==2) {
            put(x,0,z,Math.max(Math.abs(x),Math.abs(z))%4==0?TIMBER:PLANK);
        } else put(x,0,z,any(PAVERS));
        if (Math.min(Math.abs(x),Math.abs(z))==halfWidth) put(x,0,z,site==2?TRIM:POLISHED_TUFF);
    }

    void compass() {
        for (int x=-8;x<=8;x++) for (int z=-8;z<=8;z++) {
            double d=Math.hypot(x,z);
            if (d>7.5) continue;
            int ax=Math.abs(x),az=Math.abs(z);
            Block tile=POLISHED_ANDESITE;
            if (d>6.45) tile=TRIM;
            else if (d>5.5) tile=SMOOTH_SANDSTONE;
            else if (ax==az && ax<4) tile=TEAL;
            else if (ax+az<4) tile=CYAN_TERRACOTTA;
            if (ax==0 || az==0) tile=z<0?RED_TERRACOTTA:TEAL;
            if ((ax==1 && az==4) || (az==1 && ax==4)) tile=z==-4?RED_TERRACOTTA:TEAL;
            if (ax+az==0) tile=CHISELED_SANDSTONE;
            else if (ax+az==7 && ax*az==0) tile=OCHRE_FROGLIGHT;
            put(x,0,z,tile);
        }
    }

    void gateway(int x,int z,boolean ornate) {
        for (int d : new int[]{-1,1}) {
            int side=x+4*d;
            fill(side-1,1,z-1,side+1,1,z+1,STONE);
            pillar(side,z,2,6,BEAM);
            for (int k=-1;k<=1;k+=2) {
                pillar(side,z+k,2,4,TIMBER);
                put(side,5,z+k,TRIM);
                lantern(side-d,4,z+k);
            }
            put(side+d,2,z,STONE);
            put(side-d,2,z,STONE);
        }
        fill(x-5,5,z-1,x+5,5,z+1,TRIM);
        beam(x-6,6,z,x+6,TIMBER);
        for (int i=-6;i<=6;i++) for (int k=-2;k<=2;k++) {
            int height=7-Math.min(1,Math.abs(k))+(Math.abs(i)==6?1:0);
            put(x+i,height,z+k,Math.abs(k)==2?POLISHED_DEEPSLATE:roof);
            if (k==0) put(x+i,height+1,z,POLISHED_DEEPSLATE_SLAB);
        }
        if (ornate) {
            for (int i=-2;i<=2;i++) put(x+i,6,z-1,accent);
            put(x,6,z-1,CHISELED_SANDSTONE);
            sign(x,5,z-2,Direction.NORTH,"松 风 渡","河谷争矿","第一赛季","南　↓");
        }
    }

    void stall(int x,int z,Block stripe) {
        fill(x-2,1,z-2,x+2,1,z+2,PLANK);
        for (int a : new int[]{-2,2}) for (int b : new int[]{-2,2})
            pillar(x+a,z+b,2,4,TIMBER);
        fill(x-2,2,z-1,x-2,3,z+1,TRIM);
        fill(x+2,2,z-1,x+2,2,z+1,OAK_PLANKS);
        for (int i=-3;i<=3;i++) for (int j=-3;j<=3;j++) {
            int y=i==0?6:5;
            put(x+i,y,z+j,j%2==0?stripe:WHITE_WOOL);
            if (Math.abs(i)==3 && (j&1)==0) put(x+i,4,z+j,stripe);
        }
        lantern(x+3,4,z-1);
        put(x,2,z+1,COMPOSTER);
        put(x-1,2,z,BOOKSHELF);
        put(x+2,3,z,FLOWER_POT);
        stairs(x+3,1,z+1,Direction.WEST,SPRUCE_STAIRS);
    }

    void hall(int x,int z) {
        fill(x-4,1,z-3,x+4,1,z+3,STONE);
        fill(x-3,1,z-2,x+3,1,z+2,PLANK);
        for (int i=-4;i<=4;i++) for (int j=-3;j<=3;j++) {
            if (Math.abs(i)<4 && Math.abs(j)<3) continue;
            boolean post=Math.abs(i)==4&&(j==0||Math.abs(j)==3) || Math.abs(i)==2&&Math.abs(j)==3;
            if (post) pillar(x+i,z+j,2,5,BEAM);
            else if (Math.abs(i)>1 || j!=3) {
                pillar(x+i,z+j,2,4,WALL);
                put(x+i,3,z+j,j==-3 && i==0?OCHRE_FROGLIGHT:LIGHT_BLUE_STAINED_GLASS);
            }
        }
        for (int i=-4;i<=4;i++) for (int j=-3;j<=3;j++)
            if (Math.abs(i)==4 || Math.abs(j)==3) put(x+i,5,z+j,TIMBER);
        // Close the two gables above the eaves.
        for (int end : new int[]{-4,4}) {
            fill(x+end,6,z-2,x+end,6,z+2,WALL);
            put(x+end,7,z,TIMBER);
        }
        for (int j=-4;j<=4;j++) {
            int y=6+(4-Math.abs(j))/2;
            fill(x-5,y,z+j,x+5,y,z+j,Math.abs(j)==4?POLISHED_DEEPSLATE:roof);
            for (int end : new int[]{-5,5}) put(x+end,y+1,z+j,POLISHED_DEEPSLATE_SLAB);
        }
        beam(x-5,9,z,x+5,BEAM);
        for (int i=-1;i<=1;i++) stairs(x+i,1,z+4,Direction.NORTH,SPRUCE_STAIRS);
        for (int i : new int[]{-2,2}) {
            lantern(x+i,5,z+4);
            put(x+i,2,z-1,BOOKSHELF);
            stairs(x+i,2,z+1,Direction.NORTH,SPRUCE_STAIRS);
        }
        fill(x-1,5,z+3,x+1,5,z+3,accent);
        sign(x,5,z+4,Direction.SOUTH,"河谷驿亭","按 K 看指南","按 M 看地图","欢迎来访");
    }

    void mill(int x,int z) {
        for (int y=1;y<=12;y++) {
            int r=y<4?4:y<10?3:2;
            for (int i=-r;i<=r;i++) for (int j=-r;j<=r;j++) {
                int d=Math.abs(i)+Math.abs(j);
                if (d>r*2-2) continue;
                boolean outside=Math.max(Math.abs(i),Math.abs(j))==r || d==r*2-2;
                if (!outside && y!=1 && y!=5 && y!=10) continue;
                Block b=y<=3?any(STONE,STONE,ANDESITE):!outside?PLANK:
                        (y==5 || y==10 || y==12)?TRIM:d==r*2-2?TIMBER:WALL;
                if (outside && (y==7 || y==8) && (i==0 || j==0)) b=y==7?OCHRE_FROGLIGHT:LIGHT_BLUE_STAINED_GLASS;
                put(x+i,y,z+j,b);
            }
        }
        fill(x,2,z+3,x,3,z+4,AIR);
        stairs(x,1,z+5,Direction.NORTH,STONE_BRICK_STAIRS);
        for (int y=13;y<=17;y++) {
            int r=17-y;
            for (int i=-r;i<=r;i++) for (int j=-r;j<=r;j++) if (Math.hypot(i,j)<r+0.5)
                put(x+i,y,z+j,y==13?POLISHED_DEEPSLATE:roof);
        }
        flag(x,18,z,1);
        fill(x,10,z+2,x,10,z+5,TRIM);
        for (int blade=0;blade<4;blade++) for (int i=1;i<=7;i++) {
            int a=i,b=i/2;
            for (int stripe=0;stripe<3;stripe++) {
                if (i<3 && stripe>0 || i==3 && stripe==2) continue;
                int dx=a,dy=b-stripe;
                for (int k=0;k<blade;k++) { int t=dx;dx=-dy;dy=t; }
                put(x+dx,10+dy,z+5,stripe==0?TRIM:i==7?accent:WHITE_WOOL);
            }
        }
        put(x,10,z+6,CHISELED_SANDSTONE);
    }

    void spruce(int x,int z,int height) {
        pillar(x,z,1,height,SPRUCE_LOG);
        for (int i=3;i<=height+1;i++) {
            int rad=i>=height?1:i%2==1?2:1;
            for (int a=-rad;a<=rad;a++) for (int b=-rad;b<=rad;b++) {
                if (a==0 && b==0 && i<=height || a*a+b*b>rad*rad+1) continue;
                if (block(x+a,i,z+b)==AIR) set(x+a,i,z+b,SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true));
            }
        }
    }

    void plaza() {
        prepare();
        for (int i=-21;i<=21;i++) for (int j=-21;j<=21;j++) {
            if (Math.min(Math.abs(i),Math.abs(j))<=2 || Math.abs(i)<=8 && Math.abs(j)<=8) road(i,j,2);
            else if (Math.max(Math.abs(i),Math.abs(j))<=16 && random.nextInt(9)==0)
                put(i,1,j,any(POPPY,AZURE_BLUET,OXEYE_DAISY,SHORT_GRASS,SHORT_GRASS,CORNFLOWER));
        }
        compass();
        gateway(0,14,true);
        hall(-10,-12);
        mill(10,-13);
        stall(-13,0,ORANGE_WOOL);
        stall(-13,8,CYAN_WOOL);
        for (int d : new int[]{-1,1}) {
            lamp(d*7,-7);lamp(d*7,7);
            spruce(17,d*5,9);
            spruce(d*14,14,7);
            spruce(d*17,12,9);
        }
        for (int z=-3;z<=3;z++) {
            put(11,1,z+2,STONE);
            put(15,1,z+2,STONE);
            put(11,2,z+2,POLISHED_ANDESITE_SLAB);
            put(15,2,z+2,POLISHED_ANDESITE_SLAB);
        }
        fill(12,1,-1,14,1,-1,STONE);
        fill(12,1,5,14,1,5,STONE);
        fill(12,1,0,14,1,4,WATER);
        pillar(13,2,1,3,CHISELED_STONE_BRICKS);
        put(13,4,2,LANTERN);
        for (int j=-2;j<=2;j++) {
            if (Math.abs(j)==2) pillar(8,j,1,4,TIMBER);
            else pillar(8,j,1,3,TRIM);
        }
        fill(8,4,-3,8,4,3,TEAL);
        sign(7,2,-1,Direction.WEST,"正东","青溪矿","X 552","Z -440");
        sign(7,2,0,Direction.WEST,"西南","驿道矿","X -216","Z 8");
        sign(7,2,1,Direction.WEST,"西北","山城矿","X -216","Z -888");
        flag(-4,7,14,-1);
        flag(4,7,14,1);
    }

    private void waterworks() {
        hall(1,-15);
        sign(1,5,-11,Direction.SOUTH,"青 溪 矿","水轮工坊","东部雪谷","矿权 · 72 时");
        // Fieldstone millrace, set below the working floor. The wheel is decorative.
        for (int z=-18;z<=-10;z++) {
            fill(-10,0,z,-6,0,z,STONE);
            fill(-9,0,z,-7,0,z,WATER);
        }
        for (int i=-4;i<=4;i++) for (int j=-4;j<=4;j++) {
            double d=Math.hypot(i,j);
            if (d<4.6 && d>=3.5) put(-8+i,5+j,-13,TRIM);
            else if (d<4 && (i==0 || j==0 || Math.abs(i)==Math.abs(j))) put(-8+i,5+j,-13,TIMBER);
        }
        put(-8,5,-12,CHISELED_STONE_BRICKS);
        for (int side : new int[]{-1,1}) {
            pillar(-8,-13+side*2,1,5,BEAM);
            put(-8,6,-13+side*2,LANTERN);
        }
        fill(-8,5,-15,-8,5,-11,TIMBER);
        spruce(9,13,9);
    }

    private void wharf() {
        for (int x=-5;x<=5;x++) for (int z=-19;z<=-13;z++) {
            put(x,1,z,PLANK);
            if (Math.abs(x)==5 && (z==-19 || z==-13)) pillar(x,z,2,5,BEAM);
            if (Math.abs(x)==5 || z==-19) put(x,2,z,TRIM);
        }
        for (int i=-6;i<=6;i++) {
            int y=6+(6-Math.abs(i))/2;
            fill(i,y,-20,i,y,-12,i%2==0?ORANGE_WOOL:WHITE_WOOL);
            put(i,y,-12,TRIM);
            put(i,y,-20,TRIM);
        }
        for (int i=-5;i<=5;i+=2) stairs(i,1,-12,Direction.NORTH,SPRUCE_STAIRS);
        for (int i : new int[]{-4,4}) lantern(i,6,-13);
        for (int i : new int[]{-1,1}) {
            pillar(11*i,-11,1,9,BEAM);
            beam(Math.min(7*i,12*i),9,-11,Math.max(7*i,12*i),TIMBER);
            pillar(7*i,-11,6,8,DARK_OAK_FENCE);
            lantern(7*i,5,-11);
            if (i>0) {
                fill(8*i-1,1,12,8*i+1,1,14,PLANK);
                fill(8*i-1,2,13,8*i+1,2,14,TIMBER);
                put(8*i,3,13,CHISELED_BOOKSHELF);
            }
        }
        gateway(0,15,false);
        sign(0,5,13,Direction.NORTH,"驿 道 矿","西南栈桥","定期交货","欢迎来访");
    }

    private void citadel() {
        gateway(0,-15,false);
        for (int d : new int[]{-1,1}) {
            int x=d*8,z=-14;
            for (int i=-2;i<=2;i++) for (int j=-2;j<=2;j++) {
                int max=Math.max(Math.abs(i),Math.abs(j));
                if (max==2) {
                    for (int y=1;y<=8;y++) put(x+i,y,z+j,y==5 && (i==0||j==0)?OCHRE_FROGLIGHT:
                            y==6 ? POLISHED_DEEPSLATE:any(STONE,STONE,TUFF_BRICKS,ANDESITE));
                    if ((i+j)%2==0) put(x+i,9,z+j,DEEPSLATE_BRICKS);
                }
                put(x+i,8,z+j,DEEPSLATE_TILES);
            }
            fill(x-1,4,z+3,x+1,6,z+3,accent);
            put(x,4,z+3,WHITE_WOOL);
            flag(x,9,z,d);
            if (d>0) spruce(10*d,12,7);
        }
    }

    void mine() {
        prepare();
        Block rim=switch (site) { case 1->PRISMARINE_BRICKS; case 2->ORANGE_TERRACOTTA; default->RED_TERRACOTTA; };
        for (int x=-20;x<=20;x++) for (int z=-20;z<=20;z++) {
            int a=Math.abs(x),b=Math.abs(z);
            double d=Math.hypot(x,z);
            if (d<10.5 || Math.min(a,b)<=2) road(x,z,2);
            if (d>=7.55 && d<8.52) put(x,0,z,rim);
            if (d>=8.52 && d<9.5) put(x,0,z,site==2?TRIM:POLISHED_DEEPSLATE);
            if (d<3.5) put(x,0,z,d>2.6?SMOOTH_SANDSTONE:rim);
            if ((a==0 && b==8) || (a==8 && b==0)) put(x,0,z,OCHRE_FROGLIGHT);
            if (a>=16 && a<=20 && b<=2) put(x,0,z,a==18 && b==0?CHISELED_SANDSTONE:b==2?rim:POLISHED_ANDESITE);
        }
        for (int side : new int[]{-1,1}) {
            lamp(13*side,4); lamp(13*side,-4);
            lamp(6*side,9);
            pillar(5*side,10,1,2,STONE);
            flag(5*side,3,10,side);
        }
        switch (site) {
            case 1->waterworks();
            case 2->wharf();
            case 3->citadel();
            default->throw new IllegalStateException();
        }
        String name=switch (site) { case 1->"青溪矿";case 2->"驿道矿";default->"山城矿"; };
        String effect=switch (site) { case 1->"改良水轮";case 2->"定期交货";default->"招募告示"; };
        sign(-5,2,9,Direction.NORTH,name,effect,"公共矿场","开采期 72 时");
        sign(5,2,9,Direction.NORTH,"占点半径 8 格","战区半径 32 格","先满 600 秒","按 K 查看战况");
        put(0,0,0,CHISELED_STONE_BRICKS);
        put(0,1,0,Content.BLOCKS.get(Kind.MARKER));
        for (int x=-18;x<=18;x++) for (int z=-1;z<=1;z++) {
            if (x==0 && z==0) continue;
            if (!level.getBlockState(at(x,1,z)).isAir() || !level.getBlockState(at(x,2,z)).isAir()
                    || level.getBlockState(at(x,0,z)).isAir()) throw new IllegalStateException("Blocked route "+at(x,1,z));
        }
    }
}
