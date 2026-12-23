package com.pixel.livewallpapers.unified;

import java.io.FileInputStream;
import java.nio.ByteBuffer;
import java.util.HashSet;

public final class CountryMaskTest {
    public static void main(String[] args) throws Exception {
        CountryMask atlas=new CountryMask(new FileInputStream("work/earth/assets/marvelous/countries.gz"));
        int us=atlas.country(40.71,-74);
        assert us!=0 && us==atlas.country(37.77,-122.42);
        HashSet<Integer> codes=new HashSet<>();
        codes.add(us);
        for(double[] city:new double[][]{{51.51,-.13},{28.61,77.21},{35.68,139.69},
                                          {-33.87,151.21},{-23.55,-46.63},{-33.92,18.42}}) {
            int code=atlas.country(city[0],city[1]);
            assert code!=0 && codes.add(code);
        }
        assert atlas.country(0,-140)==0;
        assert atlas.country(20,180)==atlas.country(20,-180);
        for (int stride:new int[]{1,2}) {
            ByteBuffer pixels=atlas.coverage(us,stride);
            int width=CountryMask.WIDTH/stride;
            assert pixels.remaining()==width*CountryMask.HEIGHT/stride;
            assert pixels.get((int)(50./180*width/2)*width+(int)(80./360*width))==(byte)255;
            assert pixels.get((int)(50./180*width/2)*width+(int)(320./360*width))==0;
        }
    }
}
