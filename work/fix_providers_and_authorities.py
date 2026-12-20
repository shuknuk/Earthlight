#!/usr/bin/env python3
"""Register p4/p5 SliceProviders & Receivers and unify all provider authorities."""

import os
import glob
import xml.etree.ElementTree as ET

WORK = "/Users/shuknuk/Developer/pixel-live-wallpapers/work"
UNIFIED = os.path.join(WORK, "unified")
P4 = os.path.join(WORK, "p4")
P5 = os.path.join(WORK, "p5")

AUTHORITY_MAP = [
    ("com.google.pixel.livewallpaper.placepicker", "com.pixel.livewallpapers.unified.placepicker"),
    ("com.google.pixel.livewallpaper.provider", "com.pixel.livewallpapers.unified.provider"),
    ("com.google.pixel.livewallpaper.thumbnail", "com.pixel.livewallpapers.unified.thumbnail"),
    ("com.google.pixel.livewallpaper.twenty.thumbnail_provider", "com.pixel.livewallpapers.unified.twenty.thumbnail_provider"),
    ("com.google.pixel.livewallpaper.action.PICK_LOCATION", "com.pixel.livewallpapers.unified.action.PICK_LOCATION"),
    ("com.google.pixel.livewallpaper.conveyor.slice", "com.pixel.livewallpapers.unified.conveyor.slice"),
    ("com.google.pixel.livewallpaper.pulley.slice", "com.pixel.livewallpapers.unified.pulley.slice"),
    ("com.google.pixel.livewallpaper.soundviz.slice", "com.pixel.livewallpapers.unified.soundviz.slice"),
    ("com.google.pixel.livewallpaper.delight.slice", "com.pixel.livewallpapers.unified.delight.slice"),
    ("com.google.pixel.livewallpaper.tactile_center.slice", "com.pixel.livewallpapers.unified.tactile_center.slice"),
    ("com.google.pixel.livewallpaper.tactile_offset_bloom.slice", "com.pixel.livewallpapers.unified.tactile_offset_bloom.slice"),
    ("com.google.pixel.livewallpaper.tactile_offset_burst.slice", "com.pixel.livewallpapers.unified.tactile_offset_burst.slice"),
    ("com.google.pixel.livewallpaper.miniman.slice", "com.pixel.livewallpapers.unified.miniman.slice"),
    ("com.google.pixel.livewallpaper.surf_and_turf.slice", "com.pixel.livewallpapers.unified.surf_and_turf.slice"),
    ("com.google.pixel.livewallpaper.earth.slice", "com.pixel.livewallpapers.unified.earth.slice"),
    ("com.google.pixel.livewallpaper.imprint.slice", "com.pixel.livewallpapers.unified.imprint.slice"),
    ("com.google.pixel.livewallpaper.canyons.slice", "com.pixel.livewallpapers.unified.canyons.slice"),
    ("com.google.pixel.livewallpaper.windy.slice", "com.pixel.livewallpapers.unified.windy.slice"),
    ("com.breel.wallpapers19.settings.", "com.pixel.livewallpapers.unified.p4.settings."),
    ("com.breel.wallpapers20.sundial.slice", "com.pixel.livewallpapers.unified.p5.sundial.slice"),
    ("com.breel.wallpapers20.stack.slice", "com.pixel.livewallpapers.unified.p5.stack.slice"),
    ("com.breel.wallpapers20.conveyor.slice", "com.pixel.livewallpapers.unified.conveyor.slice"),
]


def register_p4_p5_providers_receivers():
    ns = "{http://schemas.android.com/apk/res/android}"
    ET.register_namespace("android", "http://schemas.android.com/apk/res/android")
    u_manifest = os.path.join(UNIFIED, "AndroidManifest.xml")
    u_tree = ET.parse(u_manifest)
    u_app = u_tree.getroot().find("application")

    existing_providers = {el.get(f"{ns}name") for el in u_app.findall("provider")}
    existing_receivers = {el.get(f"{ns}name") for el in u_app.findall("receiver")}

    p4_app = ET.parse(os.path.join(P4, "AndroidManifest.xml")).getroot().find("application")
    for prov in p4_app.findall("provider"):
        nm = prov.get(f"{ns}name")
        if nm not in existing_providers:
            u_app.append(prov)
            existing_providers.add(nm)
    for rec in p4_app.findall("receiver"):
        nm = rec.get(f"{ns}name")
        if nm == "androidx.remotecallback.ProviderRelayReceiver":
            nm = "p4x.androidx.remotecallback.ProviderRelayReceiver"
            rec.set(f"{ns}name", nm)
            rec.set(f"{ns}exported", "false")
        if nm not in existing_receivers:
            u_app.append(rec)
            existing_receivers.add(nm)

    p5_app = ET.parse(os.path.join(P5, "AndroidManifest.xml")).getroot().find("application")
    for prov in p5_app.findall("provider"):
        nm = prov.get(f"{ns}name")
        if nm in ("com.breel.wallpapers20.sundial.provider.SundialSliceProvider",
                  "com.breel.wallpapers20.stack.provider.StackSliceProvider"):
            if nm not in existing_providers:
                u_app.append(prov)
                existing_providers.add(nm)
    for rec in p5_app.findall("receiver"):
        nm = rec.get(f"{ns}name")
        if nm == "androidx.remotecallback.ProviderRelayReceiver":
            nm = "p5x.androidx.remotecallback.ProviderRelayReceiver"
            rec.set(f"{ns}name", nm)
            rec.set(f"{ns}exported", "false")
        if nm not in existing_receivers:
            u_app.append(rec)
            existing_receivers.add(nm)

    u_tree.write(u_manifest, encoding="utf-8", xml_declaration=True)
    print("Registered p4/p5 SliceProviders and Receivers.")


def rewrite_authorities_in_tree():
    targets = [os.path.join(UNIFIED, "AndroidManifest.xml")]
    targets += glob.glob(os.path.join(UNIFIED, "res/xml/*.xml"))
    targets += glob.glob(os.path.join(UNIFIED, "res/values*/strings.xml"))
    targets += glob.glob(os.path.join(UNIFIED, "res/values*/*_merged.xml"))
    for sdir in glob.glob(os.path.join(UNIFIED, "smali*")):
        for r, _, fs in os.walk(sdir):
            for f in fs:
                if f.endswith(".smali"):
                    targets.append(os.path.join(r, f))

    changed = 0
    for path in targets:
        with open(path, "r", encoding="utf-8", errors="ignore") as f:
            orig = f.read()
        txt = orig
        for old, new in AUTHORITY_MAP:
            if old in txt:
                txt = txt.replace(old, new)
        if txt != orig:
            with open(path, "w", encoding="utf-8") as f:
                f.write(txt)
            changed += 1
    print(f"Updated provider authorities across {changed} files.")


if __name__ == "__main__":
    register_p4_p5_providers_receivers()
    rewrite_authorities_in_tree()
