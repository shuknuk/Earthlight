package com.pixel.livewallpapers.unified;

import java.util.Arrays;

/** Pure data conversion shared by the Android cache and host-side tests. */
final class EarthField {
    static int index(int lon,int lat) {
        if (lon<0 || lon>=360 || lat< -90 || lat>90) throw new IllegalArgumentException("OVATION coordinates");
        return (90-lat)*360+(lon+180)%360;
    }

    static boolean valid(long forecast,long now) {
        return forecast>now-45*60000L && forecast<=now+120*60000L;
    }

    // Backward block matching. Wrap longitude, reject weak matches and mirrored polar data.
    static int[] estimate(int[] before,int[] after) {
        int[] field=new int[64*32];
        Arrays.fill(field,0xff808000);
        for(int y=2;y<30;y++) for(int x=0;x<64;x++) {
            int best=Integer.MAX_VALUE,zero=0,u=0,v=0;
            for(int dy=-4;dy<=4;dy++) for(int dx=-6;dx<=6;dx++) {
                int cost=8*(dx*dx+dy*dy);
                for(int j=-6;j<=6;j+=2) for(int i=-6;i<=6;i+=2) {
                    int row=y*8+4+j,col=x*8+4+i;
                    cost+=Math.abs(after[row*512+(col&511)]-before[(row-dy)*512+((col-dx)&511)]);
                }
                if(dx==0 && dy==0) zero=cost;
                if(cost<best) { best=cost; u=dx; v=dy; }
            }
            if(best<zero*.92f) field[y*64+x]=0xff000000 | ((128+u*16)<<16) | ((128+v*16)<<8);
        }
        return field;
    }
}
