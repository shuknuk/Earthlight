package com.pixel.livewallpapers.unified;

import java.time.LocalDate;
import static java.lang.Math.*;

/** Geocentric equatorial coordinates of date. All angles in radians. */
final class Celestial {
    double ra, dec, distance, sidereal, days;
    int month;
    float blend;
    private long lastMinute = Long.MIN_VALUE;

    void update(long utc) {
        long minute = Math.floorDiv(utc, 60000L);
        days = utc / 86400000.0 - 10957.5;
        sidereal = toRadians((280.46061837 + 360.98564736629 * days) % 360);

        if (minute == lastMinute) return;
        lastMinute = minute;

        // Blue Marble monthly composites are anchored at the 15th, UTC.
        long today = Math.floorDiv(utc, 86400000L);
        LocalDate date = LocalDate.ofEpochDay(today);
        LocalDate anchor = date.withDayOfMonth(15);
        if (date.isBefore(anchor)) anchor = anchor.minusMonths(1);
        month = anchor.getMonthValue();
        blend = (float)((utc/86400000.0 - anchor.toEpochDay()) / anchor.lengthOfMonth());

        // Schlyter low-precision lunar elements and principal solar perturbations.
        // Epoch 2000 Jan 0 TT, using a contemporary TT-UTC approximation.
        double d = days + 1.5 + 69.184/86400.;
        double node = toRadians(125.1228 - .0529538083*d);
        double i = toRadians(5.1454);
        double w = toRadians(318.0634 + .1643573223*d);
        double m = toRadians(115.3654 + 13.0649929509*d);
        double ms = toRadians(356.0470 + .9856002585*d);
        double f = w + m;
        double D = node + f - ms - toRadians(282.9404 + .0000470935*d);
        double e = .0549, E = m;
        for (int j=0; j<4; j++) E -= (E-e*sin(E)-m)/(1-e*cos(E));
        double u = atan2(sqrt(1-e*e)*sin(E), cos(E)-e) + w;
        double lon = node + atan2(sin(u)*cos(i),cos(u)) + toRadians(
            -1.274*sin(m-2*D)+.658*sin(2*D)-.186*sin(ms)-.059*sin(2*m-2*D)
            -.057*sin(m-2*D+ms)+.053*sin(m+2*D)+.046*sin(2*D-ms)
            +.041*sin(m-ms)-.035*sin(D)-.031*sin(m+ms)
            -.015*sin(2*f-2*D)+.011*sin(m-4*D));
        double lat = asin(sin(u)*sin(i)) + toRadians(
            -.173*sin(f-2*D)-.055*sin(m-f-2*D)-.046*sin(m+f-2*D)
            +.033*sin(f+2*D)+.017*sin(2*m+f));
        distance = 60.2666*(1-e*cos(E)) - .58*cos(m-2*D) - .46*cos(2*D);
        double tilt = toRadians(23.4393 - .0000003563*d);
        ra = atan2(sin(lon)*cos(tilt)-tan(lat)*sin(tilt),cos(lon));
        dec = asin(sin(lat)*cos(tilt)+cos(lat)*sin(tilt)*sin(lon));
    }
}
