package dev.rivervalley.landlord.map;

import net.minecraft.nbt.*;
import dev.rivervalley.landlord.core.StarterWorld;
import dev.rivervalley.landlord.core.MineSites;
import dev.rivervalley.landlord.core.Archive;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Looks at saved Anvil chunks, not the live generator. No client or graphics context is needed. */
public final class WorldExport {
    record Place(String name,int x,int y,int z) {}
    static final List<Place> LOCATIONS=List.of(new Place("songfeng",40,72,-440),
            new Place("qingxi",552,66,-440),new Place("yidao",-216,66,8),new Place("shancheng",-216,121,-888));
    private final Path world;
    private final boolean trial;
    private WorldExport(Path world) { this.world=world; trial=world.endsWith("RiverTrial"); }

    private CompoundTag read(String path) throws IOException {
        return NbtIo.readCompressed(world.resolve(path),NbtAccounter.unlimitedHeap());
    }

    private CompoundTag chunk(int cx,int cz) throws IOException {
        Path file=world.resolve("dimensions/minecraft/overworld/region/r."+(cx>>5)+"."+(cz>>5)+".mca");
        try (var raf=new RandomAccessFile(file.toFile(),"r")) {
            raf.seek(4L*((cx&31)+(cz&31)*32));
            int offset=raf.readInt()>>>8;
            if (offset<2) throw new IOException("Missing chunk "+cx+" "+cz);
            raf.seek(offset*4096L);
            int len=raf.readInt()-1;
            int compression=raf.readUnsignedByte();
            if (len<1 || len>1024*1024 || compression!=2) throw new IOException("Unsupported chunk record "+compression);
            byte[] body=new byte[len];
            raf.readFully(body);
            try (var in=new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(body)))) {
                CompoundTag tag=NbtIo.read(in);
                if (tag.getInt("xPos").orElseThrow()!=cx || tag.getInt("zPos").orElseThrow()!=cz)
                    throw new IOException("Unexpected chunk position");
                return tag;
            }
        }
    }

    public static void main(String... args) throws IOException {
        Path base=Path.of("build/map-workshop").toAbsolutePath().normalize();
        if (args.length!=1 || !args[0].matches("[a-f0-9-]{36}")) throw new IllegalArgumentException("Use -Pworkshop=<UUID>");
        Path workshop=base.resolve(args[0]);
        WorldExport pack=new WorldExport(workshop.resolve(Files.isDirectory(workshop.resolve("RiverTrial"))?"RiverTrial":"RiverValley"));
        pack.validate(workshop);
    }

    private void validate(Path output) throws IOException {
        var level=read("level.dat").getCompoundOrEmpty("Data");
        var gen=read("data/minecraft/world_gen_settings.dat").getCompoundOrEmpty("data");
        var rules=read("data/minecraft/game_rules.dat").getCompoundOrEmpty("data");
        check("26.3".equals(level.getCompoundOrEmpty("Version").getStringOr("Name","")),"Wrong version");
        check(level.getStringOr("LevelName","").contains("松风渡"),"Title encoding");
        check(level.getIntOr("GameType",-1)==0 && level.getBooleanOr("allowCommands",!trial)==trial,"Unexpected game mode or permissions");
        check(Arrays.equals(new int[]{40,73,-440},level.getCompoundOrEmpty("spawn").getIntArray("pos").orElseThrow()),"Spawn");
        check(gen.getLongOr("seed",0)==2630915L && gen.getBooleanOr("generate_structures",false),"Natural generation");
        check(gen.getCompoundOrEmpty("dimensions").size()==3 && rules.getIntOr("minecraft:respawn_radius",-1)==2,"Dimensions or spawn radius");
        check(!level.contains("Player") && level.getLongOr("Time",-1)==0,"World has been played");
        check(!read("data/fabric/registry_entries.dat").toString().contains("landlord-test"),"Test registry");
        List<Place> places=new ArrayList<>(LOCATIONS);
        var survey=Archive.read(world.resolve("data/landlord/"+StarterWorld.SURVEY),MineSites.Location[].class);
        check(survey.length==2 && survey[0].id()==4 && survey[1].id()==5,"Additional mine survey");
        for (var mine:survey) {
            var p=mine.post();
            places.add(new Place(mine.id()==4?"songling":"chitong",p.x(),p.y()-1,p.z()));
        }
        if (trial) {
            for (var plot : StarterWorld.ESTATES)
                places.add(new Place(plot.x()>0?"qingsui":"chifeng",plot.x(),plot.y()-1,plot.z()));
        }
        for (Place p : places) {
            Scene scene=new Scene();
            Scene wide=p.name.equals("qingsui")?new Scene(46,-9,42,12.1):null;
            int range=wide==null?2:3;
            for (int cx=(p.x>>4)-range;cx<=(p.x>>4)+range;cx++) for (int cz=(p.z>>4)-range;cz<=(p.z>>4)+range;cz++) {
                var c=chunk(cx,cz);
                check("minecraft:full".equals(c.getStringOr("Status","")),"Incomplete chunk");
                for (var section : c.getListOrEmpty("sections").compoundStream().toList()) {
                    int base=(section.getByteOr("Y",(byte)0)<<4)-p.y;
                    Scene extent=wide==null?scene:wide;
                    if (base+15<extent.BOTTOM || base>extent.TOP) continue;
                    var blocks=section.getCompoundOrEmpty("block_states");
                    var names=blocks.getListOrEmpty("palette");
                    String[] palette=new String[names.size()];
                    for (int i=0;i<palette.length;i++) {
                        String id=names.getString(i).orElseGet(()->"");
                        if (id.isEmpty()) id=names.getCompoundOrEmpty(i).getString("id").orElseThrow();
                        palette[i]=id.replace("minecraft:","");
                    }
                    long[] data=blocks.getLongArray("data").orElse(new long[0]);
                    int bits=Math.max(1,32-Integer.numberOfLeadingZeros(palette.length-1));
                    while (data.length>0 && bits<32 && Math.ceilDiv(4096,64/bits)!=data.length) bits++;
                    check(bits<32,"Invalid palette length");
                    int stride=64/bits;
                    for (int i=0;i<4096;i++) {
                        int code=data.length==0?0:(int)((data[i/stride]>>>((i%stride)*bits))&((1L<<bits)-1));
                        int x=cx*16+(i&15)-p.x,y=base+(i>>8),z=cz*16+(i>>4&15)-p.z;
                        scene.put(x,y,z,palette[code]);
                        if (wide!=null) wide.put(x,y,z,palette[code]);
                    }
                }
            }
            if (p==LOCATIONS.getFirst()) {
                for (int x=-2;x<=2;x++) for (int z=-2;z<=2;z++)
                    check(scene.air(x,1,z) && scene.air(x,2,z) && !scene.air(x,0,z),"Unsafe spawn");
                check(scene.count("dark_oak_wall_sign")>=5 && scene.count("white_wool")>50,"Missing spawn buildings");
            } else if (p.name.equals("qingsui") || p.name.equals("chifeng")) {
                check(scene.id(0,1,0).equals("landlord:monument") && scene.air(0,1,2) && scene.air(0,2,2),"Trial arrival");
                check(scene.count("landlord:waterwheel")==2 && scene.count("landlord:market")==1
                        && scene.count("landlord:camp")==1 && scene.count("wheat")==9,"Trial fixtures");
            } else {
                check(scene.id(0,1,0).equals("landlord:marker") && scene.count("landlord:marker")==1,"Mine post");
                check(scene.count("rail")>=8 && scene.count("stone_brick_stairs")>=12 && scene.count("lantern")>=5,"Excavated gallery at "+p.name);
                for (int x=-18;x<=18;x++) for (int z=-1;z<=1;z++) if (x!=0 || z!=0)
                    check(scene.air(x,1,z) && scene.air(x,2,z) && !scene.air(x,0,z),"Obstructed approach");
            }
            System.out.println("Validated saved blocks "+p.name+" ("+p.x+", "+p.z+")");
            if (p.name.equals("chitong")) scene.adit(output.resolve("gallery.png"));
            if (wide!=null) wide.territory(output.resolve("frontier.png"),p.x,p.z);
            scene.draw(output.resolve(p.name+".png"));
        }
        archive(output.resolve(world.getFileName()+"-26.3.zip"));
    }

    private void archive(Path zip) throws IOException {
        String prefix=world.getFileName()+"/";
        try (var entries=Files.walk(world); var out=new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(zip)))) {
            for (Path file : entries.filter(Files::isRegularFile).sorted().toList()) {
                String path=world.relativize(file).toString().replace('\\','/');
                if (!(path.equals("level.dat") || path.startsWith("dimensions/minecraft/") || path.startsWith("data/minecraft/")
                        || path.equals("data/fabric/registry_entries.dat"))) continue;
                if (!path.endsWith(".mca") && !path.endsWith(".dat")) continue;
                out.putNextEntry(new ZipEntry(prefix+path));
                Files.copy(file,out);
                out.closeEntry();
            }
            if (trial) {
                String data="data/landlord/"+StarterWorld.TRIAL;
                out.putNextEntry(new ZipEntry(prefix+data));
                Files.copy(world.resolve(data),out);
                out.closeEntry();
            }
            String survey="data/landlord/"+StarterWorld.SURVEY;
            out.putNextEntry(new ZipEntry(prefix+survey));
            Files.copy(world.resolve(survey),out);
            out.closeEntry();
            out.putNextEntry(new ZipEntry(prefix+"data/landlord/"+StarterWorld.MARKER));
            out.write("Starter atlas and landmark protection.\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            out.closeEntry();
            out.putNextEntry(new ZipEntry(prefix+"icon.png"));
            // Minecraft expects exactly 64 × 64 for a world icon, even though a mod icon can be larger.
            var crest=javax.imageio.ImageIO.read(Path.of("src/main/resources/assets/landlord/textures/gui/crest.png").toFile());
            var icon=new java.awt.image.BufferedImage(64,64,java.awt.image.BufferedImage.TYPE_INT_RGB);
            for (int y=0;y<64;y++) for (int x=0;x<64;x++) {
                int rgb=crest.getRGB(x/2,y/2);
                if ((rgb>>>24)==0) rgb=(x+y)%14==0?0x27444b:y<38?0x182f35:0x14262d;
                if (trial && (x<3 || y<3 || x>=61 || y>=61)) rgb=x<32?0x57bdd5:0xed6b48;
                else if (x==0 || y==0 || x==63 || y==63) rgb=0xba8553;
                icon.setRGB(x,y,rgb);
            }
            if (!javax.imageio.ImageIO.write(icon,"png",out)) throw new IOException("World icon encoding failed");
            out.closeEntry();
        }
        System.out.println("Packaged "+zip);
    }

    private static void check(boolean ok,String message) throws IOException {
        if (!ok) throw new IOException(message);
    }
}
