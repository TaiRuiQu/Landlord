package dev.rivervalley.landlord;

import dev.rivervalley.landlord.core.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.*;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Container;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import java.util.*;

public final class MinecraftWorld implements CombatPort {
    public final ServerLevel level;
    public final Season season;
    final Actors actors;
    int atlasRevision;
    private final QuarryQueue quarries;
    private final Map<Pos,Stock> inventories = new HashMap<>();
    private final Map<Pos,Integer> flows = new HashMap<>();
    private final Map<Pos,Boolean> wind = new HashMap<>();

    public MinecraftWorld(ServerLevel level, Season season, Runnable checkpoint) {
        this.level=level;
        this.season=season;
        this.actors=new Actors(this,checkpoint);
        this.quarries=new QuarryQueue(this);
    }

    public ServerPlayer player(UUID who) { return level.getServer().getPlayerList().getPlayer(who); }

    /** Read the same terrain noise as overworld generation, without loading distant chunks. */
    public void surveyMines() {
        var chunks=level.getChunkSource();
        var generator=chunks.getGenerator();
        var random=chunks.randomState();
        var biomes=generator.getBiomeSource().createCachingResolver(random);
        MineSites.survey(season,level.getSeed(),new MineSites.Terrain() {
            @Override public int sea() { return generator.getSeaLevel(); }
            @Override public MineSites.Column read(int x,int z) {
                int y=generator.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,level,random);
                boolean dry=y>=level.getMinY()+4 && y<level.getMaxY()-16 &&
                        y==generator.getBaseHeight(x,z,Heightmap.Types.WORLD_SURFACE_WG,level,random);
                String biome=dry?biomes.getNoiseBiome(x>>2,y>>2,z>>2).unwrapKey()
                        .map(k->k.identifier().getPath()).orElse(""):"";
                return new MineSites.Column(y,dry,biome);
            }
        },this::withinBorder);
    }

    @Override public void refresh() {
        inventories.clear();
        flows.clear();
        wind.clear();
    }

    @Override public Stock stock(Pos pos) {
        if (pos==null) return null;
        if (inventories.containsKey(pos)) return inventories.get(pos);
        BlockPos p=Content.block(pos);
        BlockState state=level.getBlockState(p);
        Container container=null;
        Pos second=null;
        if (state.getBlock() instanceof ChestBlock chest) {
            if (state.getValue(ChestBlock.TYPE)!=ChestType.SINGLE) {
                second=Content.pos(ChestBlock.getConnectedBlockPos(p,state));
                if (season.owner(pos)!=season.owner(second)) return null;
            }
            container=ChestBlock.getContainer(chest,state,level,p,true);
        } else if (state.is(Blocks.BARREL) && level.getBlockEntity(p) instanceof Container barrel) container=barrel;
        Stock result=container==null ? null : new InventoryStock(container);
        inventories.put(pos,result);
        if (second!=null) inventories.put(second,result);
        return result;
    }

    @Override public boolean withinBorder(Pos.Chunk c) {
        return level.getWorldBorder().isWithinBounds(c.x()*16,c.z()*16)
                && level.getWorldBorder().isWithinBounds(c.x()*16+15,c.z()*16+15);
    }

    @Override public boolean bed(Pos p) {
        BlockPos pos=Content.block(p);
        BlockState state=level.getBlockState(pos);
        if (!(state.getBlock() instanceof AbstractBedBlock) || state.getValue(AbstractBedBlock.PART)!=BedPart.HEAD) return false;
        BlockPos foot=pos.relative(AbstractBedBlock.getConnectedDirection(state));
        BlockState part=level.getBlockState(foot);
        return part.is(state.getBlock()) && part.getValue(AbstractBedBlock.PART)==BedPart.FOOT
                && part.getValue(AbstractBedBlock.FACING)==state.getValue(AbstractBedBlock.FACING)
                && season.owner(p)==season.owner(Content.pos(foot));
    }

    @Override public boolean nearby(UUID owner,Pos p) {
        ServerPlayer player=player(owner);
        return player!=null && player.level()==level && player.isAlive() && !player.isSpectator()
                && player.distanceToSqr(p.x()+0.5,p.y()+0.5,p.z()+0.5)<=16;
    }

    @Override public int waterDrop(Pos hub) { return flows.computeIfAbsent(hub,this::measureFlow); }

    private int measureFlow(Pos hub) {
        Set<Pos> checked=new HashSet<>();
        int best=-1;
        for (Pos start : hub.faces()) {
            if (!flowing(start) || !checked.add(start)) continue;
            Queue<Pos> queue=new ArrayDeque<>();
            queue.add(start);
            int n=0,low=start.y(),high=low;
            while (!queue.isEmpty()) {
                Pos p=queue.remove();
                ++n;
                low=Math.min(low,p.y());
                high=Math.max(high,p.y());
                for (Pos q : p.faces()) {
                    if (q.distance2(hub)<=10 && checked.add(q) && flowing(q)) queue.add(q);
                }
            }
            if (n>=3) best=Math.max(best,high-low);
        }
        return best;
    }

    private boolean flowing(Pos p) {
        var fluid=level.getFluidState(Content.block(p));
        return fluid.is(FluidTags.WATER) && !fluid.isSource();
    }

    @Override public boolean wind(Pos hub) {
        return wind.computeIfAbsent(hub,p -> {
            if (!level.canSeeSky(Content.block(p).above())) return false;
            for (int x=-3;x<=3;x++) for (int z=-3;z<=3;z++) {
                if (x==0 && z==0) continue;
                BlockState state=level.getBlockState(Content.block(p.add(x,0,z)));
                if (!state.isAir() && Content.kind(state)!=Kind.SHAFT) return false;
            }
            return true;
        });
    }

    @Override public boolean steamWater(Pos hub) {
        for (Pos p : hub.faces()) if (level.getFluidState(Content.block(p)).isSourceOfType(Fluids.WATER)) return true;
        return false;
    }

    @Override public String block(Pos p) {
        return blockName(level.getBlockState(Content.block(p)));
    }

    static String blockName(BlockState state) {
        if (state.isAir()) return "air";
        if (state.is(Blocks.MANGROVE_PROPAGULE) && state.getValue(MangrovePropaguleBlock.HANGING)) return "other";
        Identifier name=BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return name.getNamespace().equals("minecraft") ? name.getPath() : "other";
    }

    @Override public int age(Pos p) {
        BlockState state=level.getBlockState(Content.block(p));
        return state.getBlock() instanceof CropBlock crop ? crop.getAge(state) : 0;
    }

    @Override public void setBlock(Pos p, String id, int age) {
        Identifier key=Identifier.withDefaultNamespace(id);
        if (!BuiltInRegistries.BLOCK.containsKey(key)) throw new IllegalArgumentException(id);
        BlockState state=BuiltInRegistries.BLOCK.getValue(key).defaultBlockState();
        if (state.getBlock() instanceof CropBlock) state=state.setValue(CropBlock.AGE,age);
        level.setBlock(Content.block(p),state,Block.UPDATE_ALL);
    }

    @Override public List<Pos> ores(Pos.Chunk c, String type) {
        List<Pos> sites=new ArrayList<>();
        Block regular=BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(type+"_ore"));
        Block deep=BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace("deepslate_"+type+"_ore"));
        level.getChunk(c.x(),c.z()).findBlocks(state->state.is(regular)||state.is(deep),(p,state)->{
            Pos pos=Content.pos(p);
            if (!season.artificialOres.contains(pos)) sites.add(pos);
        });
        return sites;
    }

    @Override public Pos surface(Pos p) {
        level.getChunk(p.x()>>4,p.z()>>4);
        int y=level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,p.x(),p.z());
        return new Pos(p.x(),Math.clamp(y,level.getMinY()+1,level.getMaxY()-2),p.z());
    }

    public void placePost(Mine mine) { quarries.finishNow(mine); }

    /** Queue at most one footprint at a time, always applying edits on the server thread. */
    public void developMines() { quarries.tick(); }

    @Override public void tell(UUID owner,String text) {
        ServerPlayer player=player(owner);
        if (player!=null) player.sendSystemMessage(Component.literal("§6[河谷] §f"+text));
    }

    @Override public void cue(UUID owner,Cue cue) {
        ServerPlayer p=player(owner);
        if (p!=null && !p.hasDisconnected()) Network.sound(p,cue);
    }

    @Override public boolean ready(UUID who) {
        ServerPlayer p=player(who);
        return p!=null && !p.hasDisconnected() && p.isAlive() && !p.isRemoved() && !p.isSpectator()
                && !season.battleSaves.containsKey(who);
    }
    @Override public void enter(War war) { actors.enter(war); }
    @Override public void leave(War war) { actors.leave(war); }
    @Override public void refreshBattle(War war) { actors.update(war); }
    @Override public Point lord(UUID id) {
        ServerPlayer p=player(id);
        return p==null || p.level()!=level ? null : new Point(p.getX(),p.getY(),p.getZ());
    }
    @Override public void moveLord(UUID id, Point pos) {
        ServerPlayer p=player(id);
        if (p!=null) p.teleportTo(level,pos.x(),pos.y(),pos.z(),Set.of(),p.getYRot(),p.getXRot(),true);
    }
    @Override public Point step(Point from, Point to, int climb) {
        int steps=Math.max(1,(int)Math.ceil(Math.sqrt(from.flat2(to))*2));
        Point last=from;
        for (int i=1;i<=steps;i++) {
            double x=from.x()+(to.x()-from.x())*i/steps;
            double z=from.z()+(to.z()-from.z())*i/steps;
            BlockPos feet=BlockPos.containing(x,last.y(),z);
            boolean found=false;
            // Prefer continuing on the current floor. A spider passing under a low roof
            // must not jump through the ceiling just because it can climb three blocks.
            for (int attempt=0;attempt<=climb+3;attempt++) {
                int dy=attempt<=climb?attempt:climb-attempt;
                BlockPos candidate=feet.offset(0,dy,0);
                if (open(candidate) && open(candidate.above()) && (!open(candidate.below()) || level.isWaterAt(candidate.below()))) {
                    last=new Point(x,candidate.getY(),z);
                    found=true;
                    break;
                }
            }
            if (!found) break;
        }
        return last;
    }
    private boolean open(BlockPos p) { return level.getBlockState(p).getCollisionShape(level,p).isEmpty(); }
    @Override public boolean visible(Point from,Point to) {
        return level.clip(new ClipContext(new Vec3(from.x(),from.y()+1.1,from.z()),new Vec3(to.x(),to.y()+1.1,to.z()),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,CollisionContext.empty())).getType()== HitResult.Type.MISS;
    }
    @Override public void signal(Point p, String event) { actors.signal(p,event); }
    @Override public Point fighter(UUID id,Point expected) { return actors.position(id,expected); }
    @Override public void strike(UUID attacker,UUID target,Point from,Point to,boolean ranged) {
        actors.strike(attacker,target,from,to,ranged);
    }
}
