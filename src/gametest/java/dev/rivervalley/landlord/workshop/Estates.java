package dev.rivervalley.landlord.workshop;

import dev.rivervalley.landlord.*;
import dev.rivervalley.landlord.core.*;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.Fluids;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import static dev.rivervalley.landlord.core.Kind.*;
import static net.minecraft.world.level.block.Blocks.*;
import static net.minecraft.core.Direction.*;

/** All construction and stocking happens only at export time, inside the workshop.
 * The game can register a dormant estate, never spawn a replacement for it. */
final class Estates {
    private final Settlement s;
    private final Season season;
    private final MinecraftWorld w;
    private final Realm r;
    private final boolean east;
    private final String product;

    static void build(ServerLevel level,Path folder) throws IOException {
        List<Realm> plots=new ArrayList<>();
        Season temp=new Season(1_800_000_000L,StarterWorld.SPAWN);
        temp.songfeng=true;
        for (Pos center : StarterWorld.ESTATES) {
            var estate=new Estates(level,temp,center);
            estate.prepare();
            plots.add(estate.r);
        }
        Files.createDirectories(folder);
        Archive.write(folder.resolve(StarterWorld.TRIAL),Archive.JSON.toJson(plots));
    }

    private Estates(ServerLevel level,Season season,Pos center) {
        east=center.x()>StarterWorld.SPAWN.x();
        product=east?Goods.SUPPLY:Goods.PARTS;
        s=new Settlement(level,east?1:3,center.chunk().x(),center.chunk().z(),center.y()-1);
        this.season=season;
        w=new MinecraftWorld(level,season,()->{});
        var id=new UUID(0,east?1:2);
        season.nether.add(id);
        r=Land.found(season,w,id,"待接手",center);
        r.name=east?"青穗庄":"赤枫庄";
        r.gifts.addAll(List.of(Tech.T01,Tech.T02,Tech.T03,Tech.T04,Tech.T05,Tech.T06,Tech.T07,
                Tech.F01,Tech.F02,Tech.F03,Tech.A01,Tech.B01,Tech.C01,Tech.E01));
        r.enqueue(Tech.T08,false);
        r.enqueue(Tech.T09,false);
        r.troops.addAll(List.of(Unit.ZOMBIE,Unit.ZOMBIE,Unit.SKELETON,Unit.SPIDER,Unit.CREEPER,Unit.WITCH));
        r.squad.addAll(List.of(Unit.ZOMBIE,Unit.ZOMBIE,Unit.SKELETON));
        r.breadFloor=16;
    }

    private void prepare() {
        s.prepare();
        for (int dx=-16;dx<=16;dx++) for (int dz=-15;dz<=15;dz++) {
            if (Math.abs(dx)<=2 || Math.abs(dz)<=2) s.road(dx,dz,2);
            if (dx>=4 && dx<=12 && dz>=-7 && dz<=10 || dx>=-13 && dx<=-6 && dz>=-5 && dz<=10)
                s.put(dx,0,dz,Math.abs(dx)%4==0?SPRUCE_PLANKS:POLISHED_ANDESITE);
        }
        s.gateway(0,15,true);
        s.sign(0,5,13,NORTH,r.name,"双人试营","按 K 管理","按 M 看图");
        s.flag(-5,1,-5,1);
        s.flag(11,1,8,-1);
        for (int dx : new int[]{-3,3}) for (int dz : new int[]{-7,7}) s.lamp(dx,dz);
        s.spruce(-14,-9,9);
        s.spruce(13,-12,8);
        s.spruce(11,13,8);
        s.spruce(-10,12,7);
        s.fill(-1,0,-1,1,0,1,CHISELED_SANDSTONE);
        s.set(0,1,0,Content.BLOCKS.get(MONUMENT).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,SOUTH));
        s.pillar(0,-2,1,3,SPRUCE_LOG);
        s.put(0,4,-2,LANTERN);
        s.sign(0,3,-1,SOUTH,r.name,"← 贸易站","工坊 →","国仓在炉前");
        housing();
        workshop();
        market();
        camp();
        for (Machine m : r.machines.values()) if (m.kind.wire()) {
            var pos=Content.block(m.pos);
            var state=Block.updateFromNeighbourShapes(s.level.getBlockState(pos),s.level,pos);
            s.level.setBlock(pos,state,Settlement.FLAGS);
        }
        w.refresh();
        check(r.beds.stream().allMatch(w::bed),"Beds");
        check(w.wind(r.find(WINDMILL).pos),"Overcrowded windmill");
        check(r.vault(w).count(Goods.BREAD)==96,"Cannot open vault");
        System.out.println("Terrain "+r.name+"  "+r.machines.size()+" stations at "+r.monument);
    }

    private Machine place(Kind kind,int x,int z,Direction d) {
        var state=Content.BLOCKS.get(kind).defaultBlockState();
        if (!kind.wire()) state=state.setValue(BlockStateProperties.HORIZONTAL_FACING,d);
        s.set(x,1,z,state);
        return Land.place(season,w,r,kind,r.monument.add(x,0,z),Content.facing(d));
    }

    private void housing() {
        s.hall(0,-11);
        s.sign(0,5,-7,SOUTH,"麦香舍","居民宿舍","已登记六张床","可再招两人");
        int n=0;
        for (int x=-3;x<=3;x++) {
            if (x==0) continue;
            var state=BED.pick(east?DyeColor.LIGHT_BLUE:DyeColor.RED).defaultBlockState().setValue(AbstractBedBlock.FACING,NORTH);
            s.set(x,2,-13,state.setValue(AbstractBedBlock.PART,BedPart.HEAD));
            s.set(x,2,-12,state.setValue(AbstractBedBlock.PART,BedPart.FOOT));
            r.beds.add(r.monument.add(x,1,-13));
            if (n<4) {
                var person=new Resident(List.of("阿禾","小满","青石","白露").get(n),"试营",List.of(Role.FARM,Role.CRAFT,Role.CRAFT,Role.GATHER).get(n),season.now);
                r.people.add(person);
            }
            n++;
        }
        s.put(0,2,-13,CRAFTING_TABLE);
        s.put(0,3,-13,LANTERN);
        r.arrivals=r.people.size();
    }

    private void water(int z) {
        Machine wheel=place(WATERWHEEL,6,z,EAST);
        s.fill(4,0,z-1,6,3,z+1,GLASS);
        // The transmission and adjacent farmland stay open to the east.
        s.set(6,1,z,Content.BLOCKS.get(WATERWHEEL).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,EAST));
        s.fill(6,1,z-1,6,3,z-1,AIR);
        s.fill(6,1,z+1,6,3,z+1,AIR);
        s.put(5,-1,z,STONE_BRICKS);
        for (int y=0;y<=2;y++) s.set(5,y,z,Fluids.WATER.getFlowing(8,true).createLegacyBlock());
        s.put(5,3,z,WATER);
        s.fill(4,4,z-1,6,4,z+1,s.roof);
        s.put(5,5,z,LANTERN);
        check(w.waterDrop(wheel.pos)>=2,"Dry aqueduct");
    }

    private void workshop() {
        water(-2);
        water(8);
        for (int z=-1;z<8;z++) place(SHAFT,6,z,NORTH);
        var farm=place(FARM,7,-1,NORTH);
        place(HARVESTER,7,-2,NORTH);
        place(SEEDER,8,-1,NORTH);
        farm.seed=12;
        for (Pos p : farm.area()) {
            int x=p.x()-r.monument.x(),z=p.z()-r.monument.z();
            s.set(x,0,z,FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE,7));
            s.set(x,1,z,WHEAT.defaultBlockState().setValue(CropBlock.AGE,7));
        }
        s.put(9,0,-4,WATER);
        s.put(9,1,-4,LILY_PAD);
        s.put(7,1,0,BARREL);
        var oven=place(OVEN,7,1,SOUTH);
        var chest=CHEST.defaultBlockState().setValue(ChestBlock.FACING,NORTH);
        s.set(7,1,2,chest.setValue(ChestBlock.TYPE,ChestType.LEFT));
        s.set(8,1,2,chest.setValue(ChestBlock.TYPE,ChestType.RIGHT));
        r.warehouse=r.monument.add(8,0,2);
        var packer=place(PACKER,7,3,SOUTH);
        packer.pack=product;
        s.put(7,1,4,CHEST);
        var lab=place(LAB,5,3,WEST);
        r.assign(r.people.get(0).id,farm.id);
        r.assign(r.people.get(1).id,oven.id);
        r.assign(r.people.get(2).id,packer.id);
        r.assign(r.people.get(3).id,lab.id);
        w.refresh();
        check(w.stock(farm.back()).add(Goods.WHEAT,3),"Wheat bin");
        var vault=r.vault(w);
        // Leave free slots for the player and each sample recipe.
        for (var e : Goods.cost(Goods.BREAD,96,Goods.CARROT,32,"oak_planks",192,Goods.IRON,96,Goods.COPPER,64,
                Goods.REDSTONE,32,Goods.SUPPLY,24,Goods.PARTS,20,Goods.CHEST,12,Goods.FURNACE,4,Goods.GOLD,8,
                "book",4,"diamond",2,"hopper",2,"coal",32,"white_wool",16,"wheat_seeds",32).entrySet())
            check(vault.add(e.getKey(),e.getValue()),e.getKey());
        s.pillar(10,2,1,3,SPRUCE_LOG);
        s.put(10,4,2,LANTERN);
        s.sign(9,2,2,WEST,"已登记国仓","北侧面包炉","南侧装箱台","保留 16 面包");
        s.pillar(10,-3,1,2,SPRUCE_LOG);
        s.put(10,3,-3,LANTERN);
        s.sign(10,2,-2,SOUTH,"三排轮收","每批五分钟","收种用 3 点","小麦入木桶");
        s.pillar(8,5,1,2,SPRUCE_LOG);
        s.put(8,3,5,LANTERN);
        s.sign(8,2,4,NORTH,"成品箱",east?"补给箱":"构件箱","搬回国仓后","方可参战");
        for (int z : new int[]{-6,6}) s.lamp(12,z);
    }

    private void market() {
        int x=-9;
        for (int dx : new int[]{-3,3}) for (int dz : new int[]{-3,3}) s.pillar(x+dx,dz,1,4,SPRUCE_LOG);
        for (int dx=-4;dx<=4;dx++) for (int dz=-4;dz<=4;dz++) {
            int y=6-Math.abs(dx)/2;
            s.put(x+dx,y,dz,Math.abs(dz)%2==0?s.accent:Settlement.WHITE_WOOL);
        }
        for (int dz : new int[]{-2,2}) {
            s.fill(x-2,1,dz,x+2,1,dz,SPRUCE_PLANKS);
            s.put(x,2,dz,LANTERN);
        }
        var station=place(MARKET,x,0,EAST);
        s.put(x-1,1,0,BARREL);
        s.set(x+1,1,0,CHEST.defaultBlockState().setValue(ChestBlock.FACING,EAST));
        s.sign(x+2,1,2,NORTH,"贸易站","木桶 入货","箱子 收货","点设备挂单");
        s.sign(x-2,1,-2,SOUTH,"本地特产",east?"补给换构件":"构件换补给","已备 8 箱","可试双边订单");
        check(w.stock(station.back()).add(product,8),"Market input");
    }

    private void camp() {
        place(WINDMILL,-14,8,EAST);
        for (int x=-13;x<=-9;x++) place(SHAFT,x,8,EAST);
        place(CAMP,-8,8,EAST);
        for (int z : new int[]{6,10}) {
            s.pillar(-9,z,1,3,DARK_OAK_LOG);
            s.pillar(-6,z,1,3,DARK_OAK_LOG);
            s.lantern(-8,3,z);
        }
        for (int z=5;z<=11;z++)
            s.fill(-10,5-Math.abs(z-8)/2,z,-5,5-Math.abs(z-8)/2,z,
                    Math.abs(z-8)==3?s.accent:s.roof);
        s.sign(-5,2,6,EAST,"集结营","已备 4 点小队","报名后确认出场","G 键指挥");
    }

    private static void check(boolean test,String problem) {
        if (!test) throw new IllegalStateException("Trial world: "+problem);
    }

}
