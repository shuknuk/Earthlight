"""Check the compiled metadata with aapt2 from Android SDK Build Tools on PATH."""
import re
import subprocess
import sys
import zipfile


def xmltree(apk, name):
    return subprocess.check_output(
        ["aapt2", "dump", "xmltree", "--file", name, apk], text=True
    )


def verify(apk):
    manifest = xmltree(apk, "AndroidManifest.xml")
    services = re.findall(r'Raw: "@xml/([^"]+)"', manifest)
    if "marvelous_earth" not in services or len(set(services)) != 73 or manifest.count("E: service (") != 73:
        raise ValueError("Expected 73 wallpaper services and descriptors")
    for name in services:
        xml = xmltree(apk, f"res/xml/{name}.xml")
        if "E: wallpaper (" not in xml or ":thumbnail(" not in xml:
            raise ValueError(f"{name} missing wallpaper metadata or thumbnail")
        if "supportsAmbientMode" in xml or "config_cecQuerySadTruehdDisabled_allowed" in xml:
            raise ValueError(f"{name} advertises privileged ambient mode")

    providers = set(re.findall(r':authorities\(.*?\)="([^"]+)"', manifest))
    thumbnails = re.findall(r':value\(.*?\)="content://([^/]+\.thumbnailprovider)/', manifest)
    if len(thumbnails) != 3 or not set(thumbnails) <= providers:
        raise ValueError("Pixel 5 thumbnail URIs do not match registered providers")

    with zipfile.ZipFile(apk) as archive:
        assets = ("globe.vert", "globe.frag", "luna.jpg", "stars.png", "CREDITS.txt",
                  "night.jpg", "clouds.jpg", "terrain.png", "sunlight.png", "countries.gz",
                  *(f"month{i}.jpg" for i in range(1, 13)))
        for name in assets:
            archive.getinfo(f"assets/marvelous/{name}")
        for ext in ("vert", "frag"):
            archive.getinfo(f"assets/glsl/postprocessing/base.{ext}")
        for i in range(1, 14):
            name = "classes.dex" if i == 1 else f"classes{i}.dex"
            with archive.open(name) as dex:
                if dex.read(4) != b"dex\n":
                    raise ValueError(f"Invalid header in {name}")
    print(f"{apk} passed metadata, shader and DEX header checks")


if __name__ == "__main__":
    verify(sys.argv[1])
