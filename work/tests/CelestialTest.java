package com.pixel.livewallpapers.unified;

import java.time.Instant;
import static java.lang.Math.*;

public class CelestialTest {
    // JPL Horizons target 301, center 500@399, quantities 2 and 20, UTC.
    private static void check(String date, double ra, double dec, double au) {
        Celestial sky = new Celestial();
        sky.update(Instant.parse(date+"T00:00:00Z").toEpochMilli());
        double arc = toDegrees(acos(sin(sky.dec)*sin(toRadians(dec))
            + cos(sky.dec)*cos(toRadians(dec))*cos(sky.ra-toRadians(ra))));
        double error = abs(sky.distance * 6378.137 - au * 149597870.7);
        System.out.printf("%s error %.4f deg, %.0f km%n",date,arc,error);
        assert arc < .10 && error < 1500;
    }
    public static void main(String[] args) {
        check("2024-04-08",7.54094,2.48019,.00239912403658);
        check("2025-03-14",171.48526,4.36893,.00267943690462);
        check("2026-12-23",74.27286,27.34072,.00239644253118);
        Celestial s = new Celestial();
        s.update(Instant.parse("2026-01-01T00:00:00Z").toEpochMilli());
        assert s.month==12 && abs(s.blend-17./31)<1e-6;
        s.update(Instant.parse("2024-03-01T00:00:00Z").toEpochMilli());
        assert s.month==2 && abs(s.blend-15./29)<1e-6;
        s.update(Instant.parse("2024-03-15T00:00:00Z").toEpochMilli());
        assert s.month==3 && s.blend==0;
    }
}
