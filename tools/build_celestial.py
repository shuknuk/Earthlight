"""Rebuild Celestial maps with numpy and Pillow. Supply a local download cache."""
import calendar
import csv
import gzip
from pathlib import Path
import sys
from urllib.request import urlretrieve
import numpy as np
from PIL import Image

out = Path(__file__).parent / '../app/src/main/assets/marvelous'
cache = Path(sys.argv[1])
cache.mkdir(parents=True, exist_ok=True)


def source(name, url):
    path = cache / name
    if not path.exists():
        urlretrieve(url, path)
    return path


for i in range(1, 13):
    month = calendar.month_name[i].lower()
    url = ('https://assets.science.nasa.gov/content/dam/science/esd/eo/images/bmng/'
           f'bmng-base/{month}/world.2004{i:02}.3x5400x2700.jpg')
    im = Image.open(source(f'{i}.jpg', url))
    assert im.size == (5400, 2700)
    im.resize((3072, 1536), Image.Resampling.LANCZOS).save(
        out / f'month{i}.jpg', quality=92, optimize=True)

moon = source('moon.jpg', 'https://svs.gsfc.nasa.gov/vis/a000000/a004700/a004720/lroc_color_2k.jpg')
Image.open(moon).resize((512, 256), Image.Resampling.LANCZOS).save(out / 'luna.jpg', quality=95)

# HYG v4.0, David Nash, CC BY-SA 4.0. RA increases leftward when looking out.
catalog = source('stars.gz', 'https://raw.githubusercontent.com/astronexus/HYG-Database/main/hyg/CURRENT/hygdata_v40.csv.gz')
w, h = 4096, 2048
sky = np.zeros((h, w, 3), dtype=np.uint8)
count = 0
with gzip.open(catalog, 'rt') as rows:
    for star in csv.DictReader(rows):
        mag = float(star['mag'])
        if star['id'] == '0' or mag > 6.5:
            continue
        x = float(star['ra']) * w / 24 - .5
        dec = float(star['dec'])
        y = (.5 - dec / 180) * h - .5
        # Broaden in RA toward the poles, wrap at 0h. Compress stellar magnitudes
        # for a phone display and tint from the observed B-V color index.
        scale = max(.015, np.cos(np.radians(dec)))
        k = int(np.ceil(4 / scale))
        xx = np.arange(int(x)-k, int(x)+k+1)
        yy = np.arange(max(0, int(y)-4), min(h, int(y)+5))[:, None]
        d2 = ((xx-x)*scale)**2 + (yy-y)**2
        flux = min(1., 10**(-.175*(mag-1)))
        light = flux * (np.exp(-d2/(.57+.68*flux)) + .075*np.exp(-d2/5))
        bv = float(star['ci'] or .45)
        tint = [np.interp(bv, [-.3,.5,1.7], rgb) for rgb in
                ([.59,1,1], [.77,.96,.56], [1,.94,.30])]
        sky[yy, xx % w] = np.maximum(sky[yy, xx % w], np.minimum(255, 255*light[..., None]*tint))
        count += 1
print(count, 'catalog stars')
Image.fromarray(sky).save(out / 'stars.png')
