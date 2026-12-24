"""Bake the globe shader's sunlight transmission integral. Requires NumPy and Pillow."""
from pathlib import Path
import numpy as np
from PIL import Image

# X is cosine of solar zenith angle, Y is height above the surface.
r = 1 + .036 * np.linspace(0, 1, 128)[:, None]
b = r * np.linspace(-1, 1, 512)
step = (np.sqrt(b*b + 1.036**2 - r*r) - b) / 64
depth = np.zeros((*step.shape, 3))
for i in range(64):
    t = (i + .5) * step
    h = np.maximum(0, (np.sqrt(r*r + t*(2*b + t)) - 1)/.036)
    rayleigh = np.exp(-4.8*h)[:, :, None] * np.array([5.8, 13.5, 33.1]) * 1.12
    mie = np.exp(-11*h)[:, :, None] * 3.8
    ozone = np.maximum(0, 1-abs(h-.35)/.25)[:, :, None] * np.array([3.2, 3.5, .4]) * 1.05
    depth += (rayleigh + mie + ozone) * step[:, :, None]

shadow = np.clip((np.sqrt(np.maximum(0, r*r - np.minimum(0, b)**2)) - .992)/.010, 0, 1)
transmission = np.exp(-depth) * (shadow*shadow*(3-2*shadow))[:, :, None]
Image.fromarray((transmission * 255).round().astype(np.uint8)).save(
    Path(__file__).parent / "../app/src/main/assets/marvelous/sunlight.png")
