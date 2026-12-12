package dev.rivervalley.landlord.workshop;

import dev.rivervalley.landlord.*;
import dev.rivervalley.landlord.core.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.levelgen.Heightmap;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.zip.DeflaterOutputStream;
import javax.imageio.ImageIO;

public final class Workshop {
    public static final long SEED=Long.getLong("landlord.seed",2630915L);
    private Workshop() {}
    public static boolean enabled() { return System.getProperty("landlord.workshop")!=null; }
    public static boolean verifyMode() { return System.getProperty("landlord.stage","").startsWith("verify"); }
    public static boolean trial() { return System.getProperty("landlord.stage","").toLowerCase(java.util.Locale.ROOT).endsWith("trial"); }

    public static void run(MinecraftServer server) {
        Path output=Path.of(System.getProperty("landlord.workshop")).toAbsolutePath().normalize();
        Path world=server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        if (!output.resolve(trial()?"RiverTrial":"RiverValley").equals(world) || !world.startsWith(output)
                || server.getWorldData().getGameType()!=GameType.SURVIVAL || server.overworld().getSeed()!=SEED
                || !server.getPlayerList().getPlayers().isEmpty()) throw new IllegalStateException("Unexpected workshop "+world);
        try {
            if ("survey".equals(System.getProperty("landlord.stage"))) survey(server.overworld(),output);
            else if ("terrain".equals(System.getProperty("landlord.stage"))) terrain(server);
            else if ("relief".equals(System.getProperty("landlord.stage"))) relief(server.overworld(),output);
            else if ("verifyReloadTrial".equals(System.getProperty("landlord.stage")))
                TrialInspection.reload(Landlord.get(server.overworld()), Archive.read(output.resolve("before.json"),Season.class));
            else if (verifyMode()) verify(server);
            else build(server,output);
            server.saveEverything(true,true,true);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    private static void terrain(MinecraftServer server) {
        Game game=Landlord.get(server.overworld());
        if (game==null || game.season.songfeng || game.season.mines.size()!=MineSites.COUNT)
            throw new IllegalStateException("Expected an unmarked overworld");
        var old=game.season.spawn.add(48,10,48);
        while (!game.world.level.isEmptyBlock(Content.block(old))) old=old.add(0,1,0);
        game.world.level.setBlockAndUpdate(Content.block(old),Content.BLOCKS.get(Kind.MARKER).defaultBlockState());
        game.season.mine(1).retired=old;
        for (Mine m : game.season.mines.values()) System.out.println("Survey "+m.name+" "+m.landscape+" "+m.post);
        var deadline=System.nanoTime()+120_000_000_000L;
        server.managedBlock(()->{
            game.world.developMines();
            return game.season.mines.values().stream().allMatch(m->m.developed || m.unavailable) ||
                    System.nanoTime()>deadline;
        });
        if (!game.world.level.isEmptyBlock(Content.block(old))) throw new IllegalStateException("Old public marker was left behind");
        var failed=new java.util.ArrayList<String>();
        for (Mine site : game.season.mines.values()) {
            if (!site.developed) { failed.add(site.name); continue; }
            inspect(game,site,false);
            Pos confirmed=site.post;
            game.world.placePost(site);
            if (!site.post.equals(confirmed)) throw new IllegalStateException("Unstable site "+site.name);
            System.out.println("Quarry ready: "+site.name+" "+site.landscape+" "+site.post);
        }
        if (!failed.isEmpty()) throw new IllegalStateException("Missed terrain at "+failed);
        if (AtlasData.forPlayer(game.season,java.util.UUID.randomUUID()).mines().size()!=MineSites.COUNT)
            throw new IllegalStateException("Incomplete atlas");
        System.out.println("Terrain ready: "+SEED+" "+game.season.spawn);
    }

    private static void inspect(Game game,Mine site,boolean authored) {
        ServerLevel level=game.world.level;
        var post=Content.block(site.post);
        if (!site.developed || !site.placed || site.unavailable || !site.surveyed ||
                !level.getBlockState(post.below()).is(Blocks.CHISELED_STONE_BRICKS) ||
                Content.kind(level.getBlockState(post))!=Kind.MARKER || Protection.permitted(level,null,post) ||
                !Protection.permitted(level,null,post.below(15))) throw new IllegalStateException("Invalid mine "+site.name+" at "+site.post);
        for (int dx=-18;dx<=18;dx++) for (int dz=-1;dz<=1;dz++) {
            if (dx==0 && dz==0) continue;
            var p=post.offset(dx,0,dz);
            if (!level.isEmptyBlock(p) || !level.isEmptyBlock(p.above()) || !level.getBlockState(p.below()).isSolidRender())
                throw new IllegalStateException("Unsafe approach "+p);
        }
        int x=authored?-11:0;
        int sign=level.getBlockState(post.offset(x,-4,17)).is(Blocks.RAIL)?1:-1;
        for (int i=12;i<=19;i++) {
            var rail=post.offset(x,-4,i*sign);
            if (!level.getBlockState(rail).is(Blocks.RAIL) || !level.isEmptyBlock(rail.above()) ||
                    !level.getBlockState(rail.below()).isSolidRender() || Protection.permitted(level,null,rail))
                throw new IllegalStateException("Unusable rail at "+rail);
        }
        for (int i=0;i<4;i++) {
            var step=post.offset(x,-1-i,(8+i)*sign);
            if (!level.getBlockState(step).is(Blocks.STONE_BRICK_STAIRS) || !level.isEmptyBlock(step.above()) ||
                    !level.isEmptyBlock(step.above(2))) throw new IllegalStateException("Unsafe steps "+step);
        }
        if (!level.getBlockState(post.offset(x+2,-3,16*sign)).is(Blocks.STRIPPED_SPRUCE_LOG) ||
                !level.getBlockState(post.offset(x-1,-2,16*sign)).is(Blocks.LANTERN))
            throw new IllegalStateException("No timber and lights "+site.name);
    }

    private static void verify(MinecraftServer server) {
        var game=Landlord.get(server.overworld());
        if (game==null || !game.season.songfeng || !game.season.spawn.equals(StarterWorld.SPAWN)
                || !game.season.realms.isEmpty() || !game.season.nether.isEmpty() || game.season.day()!=1
                || server.getGameRules().get(GameRules.RESPAWN_RADIUS)!=2
                || server.getLevel(net.minecraft.world.level.Level.NETHER)==null
                || server.getLevel(net.minecraft.world.level.Level.END)==null)
            throw new IllegalStateException("Invalid initial game");
        var spawn=Content.block(StarterWorld.SPAWN);
        var level=server.overworld();
        if (!level.getBlockState(spawn.below()).is(net.minecraft.world.level.block.Blocks.CHISELED_SANDSTONE)
                || !level.isEmptyBlock(spawn) || !level.isEmptyBlock(spawn.above())
                || Protection.permitted(level,null,spawn) || !Protection.permitted(level,null,spawn.below(20)))
            throw new IllegalStateException("Unexpected spawn or permissions");
        if (game.season.mines.size()!=MineSites.COUNT) throw new IllegalStateException("Missing mines");
        for (Mine mine : game.season.mines.values()) {
            boolean historic=mine.id<=StarterWorld.POSTS.size();
            if (historic && !mine.post.equals(StarterWorld.POSTS.get(mine.id-1)))
                throw new IllegalStateException("Drifted landmark "+mine.name);
            inspect(game,mine,historic);
        }
        if (!AtlasData.forPlayer(game.season,java.util.UUID.randomUUID()).songfeng())
            throw new IllegalStateException("Starter atlas disabled");
        if (trial()) TrialInspection.verify(game);
        else if (game.season.practice || !game.season.unclaimed.isEmpty()) throw new IllegalStateException("Unexpected plots");
        System.out.println("Valley ready: verified distributed archive, survival spawn, mines, atlas and protections");
    }

    private static void build(MinecraftServer server,Path output) throws IOException {
        if (SEED!=2630915L) throw new IllegalArgumentException("The landmarks require the surveyed seed.");
        ServerLevel level=server.overworld();
        Settlement[] landmarks={
                new Settlement(level,0,2,-28,72),
                new Settlement(level,1,34,-28,66),
                new Settlement(level,2,-14,0,66),
                new Settlement(level,3,-14,-56,121)
        };
        Season template=new Season(1_800_000_000L,StarterWorld.SPAWN);
        template.songfeng=true;
        StarterWorld.landmarks(template);
        var world=new MinecraftWorld(level,template,()->{});
        world.surveyMines();
        for (var landmark : landmarks) {
            if (landmark.site==0) landmark.plaza();
            else {
                landmark.mine();
                Quarry.gallery(level,template.mine(landmark.site),landmark.origin.offset(-11,0,0));
            }
        }
        var manifest=new java.util.ArrayList<MineSites.Location>();
        for (int id=StarterWorld.POSTS.size()+1;id<=MineSites.COUNT;id++) {
            Mine mine=template.mine(id);
            world.placePost(mine);
            if (!mine.developed || !mine.placed) throw new IllegalStateException("Unbuilt site "+mine.name+" "+mine.post);
            for (int dx=-2;dx<=2;dx++) for (int dz=-2;dz<=2;dz++)
                level.getChunk(mine.post.chunk().x()+dx,mine.post.chunk().z()+dz);
            System.out.println("Mine ready: "+mine.name+" "+mine.post+" · "+mine.landscape);
            manifest.add(new MineSites.Location(id,mine.post,mine.landscape));
        }
        Path data=server.getWorldPath(LevelResource.DATA).resolve("landlord");
        Files.createDirectories(data);
        Archive.write(data.resolve(StarterWorld.SURVEY),Archive.JSON.toJson(manifest));
        Archive.write(output.resolve(StarterWorld.SURVEY),Archive.JSON.toJson(manifest));
        if (trial()) Estates.build(level,server.getWorldPath(LevelResource.DATA).resolve("landlord"));
        var spawn=landmarks[0].origin.above();
        level.setRespawnData(LevelData.RespawnData.of(level.dimension(),spawn,0.0F,0.0F));
        server.getGameRules().set(GameRules.RESPAWN_RADIUS,2,server);
        if (!server.getRespawnData().pos().equals(spawn)) throw new IllegalStateException("Invalid spawn");
        System.out.println("Valley ready: "+output);
    }

    /** The starter atlas is a finite, coarse survey. It exposes no ores or structure locations. */
    private static void relief(ServerLevel level,Path output) throws IOException {
        if (SEED!=2630915L) throw new IllegalArgumentException("Use the starter seed");
        var chunks=level.getChunkSource();
        var terrain=chunks.getGenerator();
        var state=chunks.randomState();
        var biomes=terrain.getBiomeSource().createCachingResolver(state);
        try (var out=new DataOutputStream(new DeflaterOutputStream(new BufferedOutputStream(
                Files.newOutputStream(output.resolve("songfeng.relief")))))) {
            out.writeInt(0x53465701);
            for (int row=-320;row<=320;row++) {
                for (int col=-384;col<=384;col++) {
                    int x=40+col*4,z=-440+row*4;
                    int y=terrain.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,level,state);
                    String biome=biomes.getNoiseBiome(x>>2,Math.max(63,y)>>2,z>>2)
                            .unwrapKey().orElseThrow().identifier().getPath();
                    int cover=biome.contains("snow")||biome.contains("frozen")||biome.contains("ice_spikes")
                            ||biome.contains("jagged_peaks")||biome.contains("grove")?1:
                            biome.contains("taiga")||biome.contains("old_growth")?2:
                            biome.contains("dark_forest")||biome.contains("pale_garden")?3:
                            biome.contains("birch")?4:biome.contains("forest")||biome.contains("jungle")?5:
                            biome.contains("stony")||biome.contains("windswept")?6:
                            biome.contains("beach")||biome.contains("desert")?7:biome.contains("swamp")?8:
                            biome.contains("meadow")?9:biome.contains("savanna")?10:biome.contains("badlands")?11:0;
                    out.writeShort((Math.clamp(y,-64,319)+64)<<4 | cover);
                }
                if (row%64==0) System.out.println("Mapped "+(row+320)+" / 640");
            }
        }
        System.out.println("Map ready: "+output);
    }

    private static void survey(ServerLevel level,Path output) throws IOException {
        var chunks=level.getChunkSource();
        var terrain=chunks.getGenerator();
        var state=chunks.randomState();
        var biomes=terrain.getBiomeSource().createCachingResolver(state);
        int radius=96;
        int size=2*radius+1;
        BufferedImage image=new BufferedImage(size*4,size*4,BufferedImage.TYPE_INT_RGB);
        try (var writer=Files.newBufferedWriter(output.resolve("terrain.tsv"))) {
            for (int cz=-radius;cz<=radius;cz++) {
                for (int cx=-radius;cx<=radius;cx++) {
                    int x=cx*16+8,z=cz*16+8;
                    int y=terrain.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,level,state);
                    var biome=biomes.getNoiseBiome(x>>2,y>>2,z>>2)
                            .unwrapKey().orElseThrow().identifier().getPath();
                    writer.write(cx+"\t"+cz+"\t"+y+"\t"+biome+"\n");
                    int rgb=biome.contains("desert")?0xe8c67a:biome.contains("forest")||biome.contains("taiga")
                            ?0x54774e:biome.contains("jungle")?0x327144:biome.contains("savanna")?0xbca563:
                            biome.contains("snow")?0xd8cebd:0x9daf62;
                    if (y<63) rgb=y<48?0x215069:y<58?0x337694:0x4496b0;
                    else if (y>=120) rgb=0xf4f0df;
                    else if (y>=94) rgb=0xa39783;
                    int k=y>=63 && y<120?Math.clamp((y-70)/2,-10,25):0;
                    int left=4*(cx+radius),top=4*(cz+radius);
                    for (int j=0;j<4;j++) for (int i=0;i<4;i++)
                        image.setRGB(left+i,top+j,i==0&&cx%16==0 || j==0&&cz%16==0?0x152936:rgb+k*0x010101);
                }
            }
        }
        ImageIO.write(image,"png",output.resolve("survey.png").toFile());
        System.out.println("Survey ready: "+output);
    }
}
