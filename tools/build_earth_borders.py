"""Rasterize Natural Earth 1:50m admin-0 countries into an offline ID grid.

Usage: python3 tools/build_earth_borders.py ne_50m_admin_0_countries.zip
Requires pyshp and Pillow. Natural Earth public domain, v5.1.1.
https://naturalearth.s3.amazonaws.com/50m_cultural/ne_50m_admin_0_countries.zip
"""
import gzip
import sys
from pathlib import Path
import shapefile
from PIL import Image, ImageDraw


def build(source):
    w, h = 4096, 2048
    grid = Image.new("L", (w, h))
    draw = ImageDraw.Draw(grid)
    names = ["Ocean"]
    with shapefile.Reader(source) as countries:
        assert len(countries) < 256
        for key, item in enumerate(countries.iterShapeRecords(), 1):
            names.append(item.record.ADMIN)
            shape = item.shape.__geo_interface__
            polygons = shape["coordinates"]
            if shape["type"] == "Polygon":
                polygons = [polygons]
            for polygon in polygons:
                for hole, ring in enumerate(polygon):
                    points = [(int((x+180)*w/360), int((90-y)*h/180)) for x, y in ring]
                    draw.polygon(points, fill=0 if hole else key)
    for lat, lon, name in [(40.71, -74, "United States of America"), (37.77, -122.42, "United States of America"),
                           (51.51, -.13, "United Kingdom"), (28.61, 77.21, "India"),
                           (35.68, 139.69, "Japan"), (-33.87, 151.21, "Australia"),
                           (-23.55, -46.63, "Brazil"), (-33.92, 18.42, "South Africa")]:
        x, y = int((lon+180)*w/360), int((90-lat)*h/180)
        key = next((grid.getpixel((x+i, y+j)) for i, j in
                    [(0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)]
                    if grid.getpixel((x+i, y+j))), 0)
        assert names[key] == name, (name, names[key])
    out = Path(__file__).parent / "../app/src/main/assets/marvelous/countries.bin"
    out.write_bytes(gzip.compress(grid.tobytes(), mtime=0))


if __name__ == "__main__":
    build(sys.argv[1])
