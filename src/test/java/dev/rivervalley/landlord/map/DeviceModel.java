package dev.rivervalley.landlord.map;

import com.google.gson.*;
import dev.rivervalley.landlord.core.Kind;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** An independent orthographic renderer for the project's axis-aligned block assets.
 * Cast an eye ray at the three visible faces. UVs use the same sixteenth-units as the JSON. */
public final class DeviceModel {
    private static final Map<String,BufferedImage> tiles=new HashMap<>();
    private static final double A=Math.toRadians(31), B=Math.toRadians(25);
    private static final double CA=Math.cos(A),SA=Math.sin(A),CB=Math.cos(B),SB=Math.sin(B);
    private final double[] view={-SA*CB,SB,-CA*CB};
    private static final String[][] FACES={{"west","east"},{"up","down"},{"north","south"}};
    private static final double[] SHADE={0.75,1.15,0.985};
    private final int size;
    private final BufferedImage result;
    private final int[] face;
    private final double[] depth;
    private final boolean[] conflict;
    private final boolean[] flipped=new boolean[3];

    public DeviceModel(Kind kind,int size) throws IOException {
        this(kind,size,0);
    }

    DeviceModel(Kind kind,int size,int opposite) throws IOException {
        this.size=size;
        for (int axis=0;axis<3;axis++) if ((opposite&(1<<axis))!=0) {
            view[axis]*=-1;
            flipped[axis]=true;
        }
        result=new BufferedImage(size,size,BufferedImage.TYPE_INT_ARGB);
        face=new int[size*size];
        depth=new double[size*size];
        Arrays.fill(depth,Double.NEGATIVE_INFINITY);
        conflict=new boolean[size*size];
        var path=Path.of("src/main/resources/assets/landlord/models/block/"+kind.path()+".json");
        var json=JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        var material=json.getAsJsonObject("textures");
        for (var entry : json.getAsJsonArray("elements")) {
            var block=entry.getAsJsonObject();
            double[] lo=vector(block,"from"),hi=vector(block,"to");
            for (int axis=0;axis<3;axis++) {
                var side=block.getAsJsonObject("faces").getAsJsonObject(FACES[axis][flipped[axis]?1:0]);
                String name=material.get(side.get("texture").getAsString().substring(1)).getAsString().substring(9);
                if (!tiles.containsKey(name)) tiles.put(name,PrintSheet.asset("textures/"+name));
                draw(axis,lo,hi,side.has("uv")?vector(side,"uv"):null,tiles.get(name));
            }
        }
    }

    private static double[] vector(JsonObject entry,String key) {
        return entry.getAsJsonArray(key).asList().stream().mapToDouble(JsonElement::getAsDouble).toArray();
    }

    private int shade(int color,double scale) {
        int out=0xff000000;
        for (int i=0;i<=16;i+=8) out|=Math.min(255,(int)(((color>>i)&255)*scale+0.5))<<i;
        return out;
    }

    private void draw(int axis,double[] lo,double[] hi,double[] uv,BufferedImage tile) {
        double intercept=view[axis]>0?hi[axis]:lo[axis];
        double[] q=new double[3],p=new double[3];
        for (int j=0;j<size;j++) for (int i=0;i<size;i++) {
            int index=j*size+i;
            double a=((i+.5)/size-.5)*25,b=((j+.5)/size-.5)*25;
            q[0]=8-CA*a-SA*SB*b;
            q[1]=8-CB*b;
            q[2]=8+SA*a-CA*SB*b;
            for (int d=0;d<3;d++) if (flipped[d]) q[d]=16-q[d];
            double dist=(intercept-q[axis])/view[axis];
            if (dist<depth[index]-1e-7) continue;
            boolean inside=true;
            for (int d=0;d<3;d++) {
                p[d]=q[d]+dist*view[d];
                if (p[d]<lo[d]-1e-7 || p[d]>hi[d]+1e-7) inside=false;
            }
            if (!inside) continue;
            double u,v;
            if (axis==0) { u=p[2]; v=16-p[1]; }
            else if (axis==1) { u=p[0]; v=p[2]; }
            else { u=16-p[0]; v=16-p[1]; }
            if (flipped[axis]) {
                if (axis==1) v=16-v;
                else u=16-u;
            }
            if (uv!=null) {
                int du=axis==0?2:0, dv=axis==1?2:1;
                double relU=(p[du]-lo[du])/(hi[du]-lo[du]);
                double relV=(p[dv]-lo[dv])/(hi[dv]-lo[dv]);
                if (flipped[axis]) {
                    if (axis==1) relV=1-relV;
                    else relU=1-relU;
                }
                u=uv[0]+(uv[2]-uv[0])*(axis==2?1-relU:relU);
                v=uv[1]+(uv[3]-uv[1])*(axis==1?relV:1-relV);
            }
            int color=tile.getRGB(Math.clamp((int)u,0,15),Math.clamp((int)v,0,15));
            if ((color>>>24)==0) continue;
            int shaded=shade(color,SHADE[axis]);
            conflict[index]=Math.abs(dist-depth[index])<1e-7 && face[index]==axis && result.getRGB(i,j)!=shaded;
            result.setRGB(i,j,shaded);
            face[index]=axis;
            depth[index]=dist;
        }
    }

    public int conflicts() {
        int n=0;
        for (boolean b : conflict) if (b) ++n;
        return n;
    }
    public BufferedImage image() { return result; }
}
