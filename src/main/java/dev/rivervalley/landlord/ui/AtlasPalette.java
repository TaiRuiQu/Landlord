package dev.rivervalley.landlord.ui;

import java.util.function.IntUnaryOperator;

/** Indexed, four intensities per material, shared by the world atlas and its offline preview. */
public final class AtlasPalette {
    private AtlasPalette() {}

    public static int[] make(IntUnaryOperator fallback) {
        int[] colors=new int[256];
        for (int code=0;code<256;code++) {
            int id=code>>2;
            int rgb=switch (id) {
                case 1 -> 0x9faf62;
                case 2 -> 0xedcf86;
                case 7 -> 0x4a7950;
                case 10 -> 0xb08355;
                case 11 -> 0x9b9b91;
                case 12 -> 0x408aa2;
                case 13 -> 0xb68c5d;
                default -> fallback.applyAsInt(id);
            };
            double factor=switch (code&3) { case 0->0.80;case 2->1.10;case 3->0.64;default->0.94; };
            int red=(int)Math.min(255,(rgb>>16&255)*factor*0.91+7);
            int green=(int)Math.min(255,(rgb>>8&255)*factor*0.94+9);
            int blue=(int)Math.min(255,(rgb&255)*factor*0.88+13);
            colors[code]=0xff000000|red<<16|green<<8|blue;
        }
        return colors;
    }
}
