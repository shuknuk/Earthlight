"""Check the actual keys and bytes read by AssetManager in the assembled APK."""
import gzip
import sys
import zipfile
from pathlib import Path

root = Path(__file__).resolve().parents[1] / "app/src/main/assets/marvelous"
required = {"countries.bin", "clouds.jpg", "night.jpg", "terrain.png", "sunlight.png",
            "stars.png", "luna.jpg", "globe.frag", "globe.vert", "CREDITS.txt"}
required.update(f"month{i}.jpg" for i in range(1, 13))
with zipfile.ZipFile(sys.argv[1]) as apk:
    for name in sorted(required):
        data = apk.read("assets/marvelous/" + name)
        if not data or data != (root / name).read_bytes():
            sys.exit(f"Unexpected asset content in {name}")
        if name == "countries.bin" and len(gzip.decompress(data)) != 4096 * 2048:
            sys.exit("Unexpected country grid size")
    if any(n.startswith("lib/") for n in apk.namelist()):
        sys.exit("Standalone Earthlight should not need native libraries")
print(f"Verified all {len(required)} Earthlight assets in {sys.argv[1]}")
