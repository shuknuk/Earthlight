"""Pack GMT 04m relief into east/north tangent slopes and an ocean mask.

Run with a directory containing both SRTM15+ V2.7 JP2 tiles (Pillow, NumPy).
https://oceania.generic-mapping-tools.org/server/earth/earth_relief/earth_relief_04m_p/
Tozer et al. (2019), doi:10.1029/2019EA000658. Pixel registration, 0.5 m units.
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image


def build(folder):
    tiles = [np.asarray(Image.open(folder / f"S90{tile}.earth_relief_04m_p.jp2"))
             for tile in ("W180", "E000")]
    # Pillow maps signed JPEG2000 samples to unsigned 16 bits.
    z = (np.hstack(tiles).astype(np.float32) - 32768) * .5
    assert z.shape == (2700, 5400) and z[0, 0] < 0 < z[-1, 0]
    z = np.asarray(Image.fromarray(z).resize((4096, 2048), Image.Resampling.BILINEAR))
    height = np.maximum(z, 0)
    latitude = (np.arange(len(z)) + .5) * np.pi / len(z)
    spacing = 40030000 / 4096
    east = (np.roll(height, 1, 1) - np.roll(height, -1, 1)) / (2 * spacing)
    east /= np.maximum(.15, np.sin(latitude[:, None]))
    north = np.gradient(height, axis=0) / spacing
    # Leave gentle relief visible at 8-bit precision. Decode in globe.frag.
    data = np.stack((128 + 640 * east, 128 + 640 * north, -z * 5), axis=-1)
    Image.fromarray(data.clip(0, 255).round().astype(np.uint8)).save(
        Path(__file__).parent / "../app/src/main/assets/marvelous/terrain.png")


if __name__ == "__main__":
    build(Path(sys.argv[1]))
