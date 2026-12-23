package com.pixel.livewallpapers.unified;

import java.util.Random;
import java.util.Arrays;

public class EarthFieldTest {
    public static void main(String[] args) {
        assert EarthField.index(180,90)==0;
        assert EarthField.index(179,-90)==360*181-1;
        assert EarthField.index(0,0)==90*360+180;
        assert EarthField.index(295,61)==29*360+115;
        long now=1700000000000L;
        assert EarthField.valid(now+90*60000L,now);
        assert !EarthField.valid(now+121*60000L,now);
        assert !EarthField.valid(now-45*60000L,now);
        int[] src=new Random(174).ints(512*256,0,256).toArray();
        int[] dst=new int[src.length];
        for(int y=2;y<256;y++) for(int x=0;x<512;x++)
            dst[y*512+x]=src[(y-2)*512+((x-3)&511)];
        int[] field=EarthField.estimate(src,dst);
        for(int i=0;i<field.length;i++) {
            boolean pole=i/64<2 || i/64>=30;
            assert field[i]==(pole?0xff808000:0xffb0a000) : i;
        }
        assert Arrays.stream(EarthField.estimate(src,src)).allMatch(pixel->pixel==0xff808000);
    }
}
