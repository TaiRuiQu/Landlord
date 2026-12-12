package dev.rivervalley.landlord.ui;

import dev.rivervalley.landlord.core.StarterWorld;
import java.io.*;
import java.util.zip.InflaterInputStream;

/** Artist-coloured surface survey of the starter valley, one sample per four blocks.
 * This is a static public base map. Player observations always take precedence. */
public final class Relief {
    public static final int W=769,H=641,STRIDE=4;
    public static final int WEST=StarterWorld.SPAWN.x()-W/2*STRIDE,NORTH=StarterWorld.SPAWN.z()-H/2*STRIDE;
    private final int[] pigments=new int[W*H];

    public static Relief load() throws IOException {
        var stream=Relief.class.getResourceAsStream("/assets/landlord/atlas/songfeng.relief");
        if (stream==null) throw new FileNotFoundException("松风渡舆图");
        try (var in=new DataInputStream(new BufferedInputStream(new InflaterInputStream(stream)))) {
            if (in.readInt()!=0x53465701) throw new IOException("舆图版本不符");
            short[] data=new short[W*H];
            for (int i=0;i<data.length;i++) {
                data[i]=in.readShort();
                if (data[i]<0 || data[i]>=384*16) throw new IOException("舆图高度异常");
            }
            if (in.read()!=-1) throw new IOException("舆图范围异常");
            return new Relief(data);
        }
    }

    private Relief(short[] data) {
        for (int j=0;j<H;j++) for (int i=0;i<W;i++) {
            int at=j*W+i;
            int cover=data[at]&15;
            int height=(data[at]>>4)-64;
            int nw=(data[Math.max(0,j-1)*W+Math.max(0,i-1)]>>4)-64;
            int se=(data[Math.min(H-1,j+1)*W+Math.min(W-1,i+1)]>>4)-64;
            int light=Math.clamp((se-nw)*2,-28,29);
            int noise=hash(i,j);
            int ground=switch (cover) {
                case 1 -> 0xc4d7cc;
                case 2 -> 0x44795e;
                case 3 -> 0x3e684e;
                case 4 -> 0x779953;
                case 5 -> 0x588859;
                case 6 -> 0x929478;
                case 7 -> 0xdbc680;
                case 8 -> 0x577f63;
                case 9 -> 0x9db775;
                case 10 -> 0xbeae62;
                case 11 -> 0xba8055;
                default -> 0xa4b46c;
            };
            if (height<63) {
                if (cover==1) ground=0x88b2ba;
                else ground=height>=61 ? 0x61aaae:height>=57 ? 0x398ba2:height>=52 ? 0x307598:
                        height>=45 ? 0x2e638a:0x245274;
                light=(noise&7)-3;
            } else {
                boolean woods=cover>=2 && cover<=5;
                if (height<65 && (nw<63 || se<63)) ground=cover==1?0xd9dfc7:0xd8c183;
                if (height>=140 || (cover==1 && height>100)) ground=0xe1e3d4;
                else if (height>=112 && cover!=1 && !woods) ground=height>=128?0xb1afa0:0x9b9b80;
                if (woods && height<130) light+=((noise>>>13)&31)-17;
                else light+=(noise&7)-3;
                if (height>=74 && Math.floorDiv(height,10)!=Math.floorDiv(nw,10)) light-=10;
            }
            pigments[at]=tint(ground,light);
        }
    }

    private static int hash(int x,int z) {
        int n=(x*124393 ^ z*62971)*1664525;
        n^=n>>>16;
        return n*179424673;
    }

    private static int tint(int color,int light) {
        int r=Math.clamp((color>>16&255)+light,0,255);
        int g=Math.clamp((color>>8&255)+light,0,255);
        int b=Math.clamp((color&255)+light,0,255);
        return 0xff000000 | r<<16 | g<<8 | b;
    }

    /** Returns transparent outside the chart. Large scales show hatching on unsurveyed land. */
    public int at(int x,int z,double scale) {
        int u=x-WEST+2,v=z-NORTH+2;
        if (u<0 || v<0 || u>=W*4 || v>=H*4) return 0;
        int c=pigments[(v>>2)*W+(u>>2)];
        if (scale<0.45) return c;
        int grain=(hash(x,z)&7)-4;
        if (scale>=1 && ((x+z)&7)==0) grain-=13;
        return tint(c,grain);
    }
}
