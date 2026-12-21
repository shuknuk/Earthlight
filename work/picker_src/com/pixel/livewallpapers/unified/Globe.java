package com.pixel.livewallpapers.unified;

import static java.lang.Math.*;

/** Orthographic sphere, east-positive longitude, north at the top. */
final class Globe {
    static final int WIDTH = 2048, HEIGHT = 1024;

    static void draw(int[] pixels, int size, int[] land, int[] clouds,
                     double latitude, double longitude, long now) {
        double days = now / 86400000.0 - 10957.5;
        double anomaly = toRadians(357.529 + .98560028 * days);
        double lambda = toRadians(280.459 + .98564736 * days
                + 1.915 * sin(anomaly) + .020 * sin(2 * anomaly));
        double tilt = toRadians(23.439);
        double sunLat = asin(sin(tilt) * sin(lambda));
        double sunLon = atan2(cos(tilt) * sin(lambda), cos(lambda))
                - toRadians(280.46061837 + 360.98564736629 * days);
        double lat = toRadians(latitude), lon = toRadians(longitude);
        double north = sin(lat), forward = cos(lat);
        double eastSun = cos(sunLat) * sin(sunLon - lon);
        double frontSun = cos(sunLat) * cos(sunLon - lon);
        double upSun = sin(sunLat);
        for (int y = 0; y < size; y++) {
            double up = (size - 1 - 2.0 * y) / (.90 * size);
            for (int x = 0; x < size; x++) {
                double east = (2.0 * x + 1 - size) / (.90 * size);
                double radius2 = east * east + up * up;
                double depth = sqrt(max(0, 1 - radius2));
                double vertical = up * forward + depth * north;
                double horizontal = depth * forward - up * north;
                double light = east * eastSun + horizontal * frontSun + vertical * upSun;
                double rim = radius2 > 1 ? exp(-62 * (radius2 - 1)) : pow(1 - depth, 3);
                double glow = rim * (.16 + .84 * max(0, light));
                double red = 78 * glow, green = 169 * glow, blue = 255 * glow;
                if (radius2 <= 1) {
                    int col = (int)(WIDTH * (.5 + (lon + atan2(east, horizontal)) / (2 * PI))
                            + 2 * WIDTH) % WIDTH;
                    int row = (int)((HEIGHT - 1) * (.5 - asin(max(-1, min(1, vertical))) / PI));
                    int pos = row * WIDTH + col;
                    double cloud = (clouds[pos] & 255) / 420.0;
                    double day = sqrt(min(1, max(0, light + .10)));
                    double brightness = .14 + 1.12 * day;
                    double surface = brightness * (1 - cloud);
                    double haze = cloud * (24 + 225 * day);
                    red += ((land[pos] >> 16) & 255) * surface + haze;
                    green += ((land[pos] >> 8) & 255) * surface + haze;
                    blue += (land[pos] & 255) * surface + haze + 12;
                }
                pixels[y * size + x] = 0xff000000 | (int)min(255, red) << 16
                        | (int)min(255, green) << 8 | (int)min(255, blue);
            }
        }
    }
}
