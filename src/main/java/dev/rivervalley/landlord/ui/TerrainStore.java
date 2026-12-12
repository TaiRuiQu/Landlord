package dev.rivervalley.landlord.ui;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import java.util.function.Consumer;
import static java.nio.file.StandardCopyOption.*;

/** Sparse world-specific atlas, one byte per explored column. Files are independent of game saves. */
public final class TerrainStore implements AutoCloseable {
    public static final int EDGE=512;
    private static final int MAGIC=0x4c4c4102;
    private static final int MAX_REGIONS=128;
    private final Path dir;
    private final Consumer<String> warning;
    private final LinkedHashMap<Long,Tile> tiles=new LinkedHashMap<>(32,0.75f,true);
    private final Set<Long> empty=new HashSet<>();
    private final Map<Long,byte[]> overview=new HashMap<>();
    private boolean indexed;
    public long revision;

    private static final class Tile {
        final byte[] value=new byte[EDGE*EDGE];
        final byte[] miniature=new byte[32*32];
        boolean dirty;
    }

    public TerrainStore(Path folder,Consumer<String> warning) {
        dir=folder;
        this.warning=warning;
    }

    private static long key(int rx,int rz) { return ((long)rx<<32)|(rz&0xffffffffL); }
    private Path path(long key) { return dir.resolve((int)(key>>32)+"_"+(int)key+".atlas"); }

    private Tile tile(int rx,int rz,boolean create) {
        long key=key(rx,rz);
        Tile tile=tiles.get(key);
        if (tile!=null) return tile;
        if (empty.contains(key) && !create) return null;
        Path path=path(key);
        boolean exists=Files.isRegularFile(path);
        if (!exists && !create) {
            if (empty.size()>8192) empty.clear();
            empty.add(key);
            return null;
        }
        tile=new Tile();
        if (exists) {
            try (DataInputStream input=new DataInputStream(new InflaterInputStream(Files.newInputStream(path)))) {
                if (input.readInt()!=MAGIC) throw new IOException("Atlas format mismatch");
                input.readFully(tile.miniature);
                input.readFully(tile.value);
                if (input.read()!=-1) throw new IOException("Unexpected atlas payload");
            } catch (IOException e) {
                warning.accept("地图缓存无法读取 "+path+": "+e.getMessage());
                Arrays.fill(tile.value,(byte)0);
                Arrays.fill(tile.miniature,(byte)0);
            }
        }
        empty.remove(key);
        overview.put(key,tile.miniature);
        tiles.put(key,tile);
        if (tiles.size()>MAX_REGIONS) {
            var eldest=tiles.pollFirstEntry();
            write(eldest.getKey(),eldest.getValue());
        }
        return tile;
    }

    public void record(int cx,int cz,byte[] colors) {
        if (colors.length!=256) throw new IllegalArgumentException("16 × 16");
        Tile tile=tile(cx>>5,cz>>5,true);
        int base=(cz&31)*16*EDGE+(cx&31)*16;
        boolean changed=false;
        for (int z=0;z<16;z++) for (int x=0;x<16;x++) {
            byte color=colors[z*16+x];
            int idx=base+z*EDGE+x;
            if (tile.value[idx]!=color) {
                tile.value[idx]=color;
                changed=true;
            }
        }
        if (changed) {
            // The regional thumbnail resides first on disk. It costs one material per chunk.
            int[] counts=new int[256];
            int chosen=0;
            for (byte color : colors) {
                int value=Byte.toUnsignedInt(color);
                if (value!=0 && ++counts[value]>counts[chosen]) chosen=value;
            }
            tile.miniature[(cz&31)*32+(cx&31)]=(byte)chosen;
            tile.dirty=true;
            revision++;
        }
    }

    public int colorAt(int x,int z) {
        Tile tile=tile(x>>9,z>>9,false);
        return tile==null ? 0 : Byte.toUnsignedInt(tile.value[(z&511)*EDGE+(x&511)]);
    }

    /** Sample each visible region once. Negative coordinates use floor division throughout. */
    public int[] render(AtlasCamera camera,int[] palette) {
        return render(camera,palette,null);
    }

    public int[] render(AtlasCamera camera,int[] palette,Relief relief) {
        var view=camera.view;
        int width=view.w(),height=view.h();
        if (Math.max(width,height)/camera.scale>4608) return overview(camera,palette,relief);
        int[] pixels=new int[width*height],xs=new int[width],zs=new int[height];
        for (int i=0;i<width;i++) xs[i]=(int)Math.floor(camera.wx(view.x()+i+0.5));
        for (int i=0;i<height;i++) zs[i]=(int)Math.floor(camera.wz(view.y()+i+0.5));
        for (int top=0;top<height;) {
            int rz=zs[top]>>9,bottom=top+1;
            while (bottom<height && zs[bottom]>>9==rz) bottom++;
            for (int left=0;left<width;) {
                int rx=xs[left]>>9,right=left+1;
                while (right<width && xs[right]>>9==rx) right++;
                Tile tile=tile(rx,rz,false);
                for (int y=top;y<bottom;y++) {
                    int base=(zs[y]&511)*EDGE;
                    for (int x=left;x<right;x++) {
                        int code=tile==null ? 0 : Byte.toUnsignedInt(tile.value[base+(xs[x]&511)]);
                        int rgb=code==0 && relief!=null ? relief.at(xs[x],zs[y],camera.scale) : 0;
                        pixels[y*width+x]=code!=0 ? palette[code] : rgb!=0 ? rgb : fog(x,y);
                    }
                }
                left=right;
            }
            top=bottom;
        }
        return pixels;
    }

    private void index() {
        indexed=true;
        if (!Files.isDirectory(dir)) return;
        try (DirectoryStream<Path> files=Files.newDirectoryStream(dir,"*.atlas")) {
            for (Path file : files) {
                String name=file.getFileName().toString();
                if (!name.matches("-?[0-9]{1,5}_-?[0-9]{1,5}\\.atlas")) continue;
                String[] parts=name.substring(0,name.length()-6).split("_");
                long key=key(Integer.parseInt(parts[0]),Integer.parseInt(parts[1]));
                if (overview.containsKey(key)) continue;
                try (var in=new DataInputStream(new InflaterInputStream(Files.newInputStream(file)))) {
                    if (in.readInt()!=MAGIC) continue;
                    byte[] small=new byte[1024];
                    in.readFully(small);
                    overview.put(key,small);
                } catch (IOException e) { warning.accept("地图索引已跳过 "+name); }
            }
        } catch (IOException | DirectoryIteratorException e) { warning.accept("地图索引不可用 "+e.getMessage()); }
    }

    /** At continental scales iterate explored regions only, even for a 60-million-block view. */
    private int[] overview(AtlasCamera camera,int[] palette,Relief relief) {
        if (!indexed) index();
        var v=camera.view;
        int[] pixels=new int[v.w()*v.h()];
        for (int y=0;y<v.h();y++) for (int x=0;x<v.w();x++) {
            int rgb=relief==null?0:relief.at((int)Math.floor(camera.wx(v.x()+x+0.5)),
                    (int)Math.floor(camera.wz(v.y()+y+0.5)),camera.scale);
            pixels[y*v.w()+x]=rgb!=0 ? rgb : fog(x,y);
        }
        for (var entry : overview.entrySet()) {
            long key=entry.getKey();
            int left=(int)(key>>32)*EDGE,top=(int)key*EDGE;
            int x0=camera.sx(left)-v.x(),y0=camera.sy(top)-v.y();
            int x1=camera.sx(left+EDGE)-v.x(),y1=camera.sy(top+EDGE)-v.y();
            if (x1<0 || y1<0 || x0>=v.w() || y0>=v.h()) continue;
            byte[] tile=entry.getValue();
            for (int z=0;z<32;z++) for (int x=0;x<32;x++) {
                int code=Byte.toUnsignedInt(tile[z*32+x]);
                if (code==0) continue;
                int px=camera.sx(left+x*16)-v.x(),py=camera.sy(top+z*16)-v.y();
                int right=Math.min(v.w(),Math.max(px+1,camera.sx(left+x*16+16)-v.x()));
                int bottom=Math.min(v.h(),Math.max(py+1,camera.sy(top+z*16+16)-v.y()));
                if (px>=right || right<=0) continue;
                for (int row=Math.max(0,py);row<bottom;row++)
                    Arrays.fill(pixels,row*v.w()+Math.max(0,px),row*v.w()+right,palette[code]);
            }
        }
        return pixels;
    }

    private int fog(int x,int y) {
        int hash=(x*36721^y*73531)*1664525;
        if ((x+y)%14==0) return 0xff1c3339;
        return ((hash>>>20)&15)<3 ? 0xff193036 : 0xff172c32;
    }

    private void write(long key,Tile tile) {
        if (!tile.dirty) return;
        try {
            Files.createDirectories(dir);
            Path file=path(key),tmp=file.resolveSibling(file.getFileName()+".tmp");
            try (DataOutputStream out=new DataOutputStream(new DeflaterOutputStream(Files.newOutputStream(tmp)))) {
                out.writeInt(MAGIC);
                out.write(tile.miniature);
                out.write(tile.value);
            }
            try { Files.move(tmp,file,REPLACE_EXISTING,ATOMIC_MOVE); }
            catch (AtomicMoveNotSupportedException e) { Files.move(tmp,file,REPLACE_EXISTING); }
            tile.dirty=false;
        } catch (IOException e) { warning.accept("地图缓存写入失败 "+e.getMessage()); }
    }

    public void flushOne() {
        for (var e : tiles.entrySet()) if (e.getValue().dirty) { write(e.getKey(),e.getValue()); return; }
    }

    @Override public void close() {
        tiles.forEach(this::write);
        tiles.clear();
        overview.clear();
        indexed=false;
        empty.clear();
    }
}
