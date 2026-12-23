package com.pixel.livewallpapers.unified;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.zip.GZIPInputStream;

/** Natural Earth admin-0 lookup, independent of the current orbit angle. */
final class CountryMask {
    static final int WIDTH=4096, HEIGHT=2048;
    private final byte[] ids=new byte[WIDTH*HEIGHT];

    CountryMask(InputStream compressed) throws IOException {
        try (DataInputStream in=new DataInputStream(new GZIPInputStream(compressed))) {
            in.readFully(ids);
        }
    }

    private int at(int x,int y) {
        return ids[Math.max(0,Math.min(HEIGHT-1,y))*WIDTH+Math.floorMod(x,WIDTH)]&255;
    }

    int country(double lat,double lon) {
        int x=(int)((lon+180)*WIDTH/360), y=(int)((90-lat)*HEIGHT/180);
        int code=at(x,y);
        // A rounded coastal city can fall one raster cell into the water.
        if (code==0) code=at(x+1,y);
        if (code==0) code=at(x-1,y);
        if (code==0) code=at(x,y+1);
        if (code==0) code=at(x,y-1);
        return code;
    }

    ByteBuffer coverage(int code,int stride) {
        byte[] values=new byte[ids.length/(stride*stride)];
        int i=0;
        if (code!=0) {
            for (int row=0;row<ids.length;row+=WIDTH*stride)
                for (int x=0;x<WIDTH;x+=stride)
                    values[i++]=ids[row+x]==(byte)code ? (byte)255 : 0;
        }
        return ByteBuffer.wrap(values);
    }
}
