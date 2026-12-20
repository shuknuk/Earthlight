#!/usr/bin/env python3
"""Merge Pixel 4 (p4) and Pixel 5 (p5) live wallpapers into unified (p6 base)."""

import os
import re
import glob
import shutil
import xml.etree.ElementTree as ET

WORK = "/Users/shuknuk/Developer/pixel-live-wallpapers/work"
UNIFIED = os.path.join(WORK, "unified")
P4 = os.path.join(WORK, "p4")
P5 = os.path.join(WORK, "p5")

HEX_RE = re.compile(r"\b0x7f[0-9a-fA-F]{6}\b")


def parse_public_xml(path):
    tree = ET.parse(path)
    root = tree.getroot()
    entries = []
    for el in root.findall("public"):
        entries.append((el.attrib["type"], el.attrib["name"], int(el.attrib["id"], 16)))
    return tree, root, entries


def merge_resources(src_dir, prefix_tag):
    """Merge res/ and public.xml from src_dir into UNIFIED, returning old_id -> new_id map."""
    u_pub_path = os.path.join(UNIFIED, "res/values/public.xml")
    u_tree, u_root, u_entries = parse_public_xml(u_pub_path)

    existing = {(t, n): i for t, n, i in u_entries}
    max_by_type = {}
    type_prefix = {}
    for t, n, i in u_entries:
        if i > max_by_type.get(t, 0):
            max_by_type[t] = i
            type_prefix[t] = i >> 16

    # Fallback type prefixes if src has a resource type not in unified
    next_type_byte = max((i >> 16) & 0xFF for _, _, i in u_entries) + 1

    _, _, s_entries = parse_public_xml(os.path.join(src_dir, "res/values/public.xml"))
    id_map = {}
    new_names = set()

    for t, n, old_id in s_entries:
        if (t, n) in existing:
            id_map[old_id] = existing[(t, n)]
        else:
            if t not in max_by_type:
                prefix = (0x7F << 16) | (next_type_byte << 16)
                # Ensure 0x7fXX0000
                prefix = (0x7F << 24) | (next_type_byte << 16)
                next_type_byte += 1
                max_by_type[t] = prefix - 1
            new_id = max_by_type[t] + 1
            max_by_type[t] = new_id
            existing[(t, n)] = new_id
            id_map[old_id] = new_id
            new_names.add((t, n))
            el = ET.SubElement(u_root, "public")
            el.set("type", t)
            el.set("name", n)
            el.set("id", f"0x{new_id:08x}")

    u_tree.write(u_pub_path, encoding="utf-8", xml_declaration=True)

    # Copy non-values resource files if they don't already exist in UNIFIED
    s_res = os.path.join(src_dir, "res")
    u_res = os.path.join(UNIFIED, "res")
    copied_files = 0
    for d in os.listdir(s_res):
        s_sub = os.path.join(s_res, d)
        if not os.path.isdir(s_sub) or d.startswith("values"):
            continue
        u_sub = os.path.join(u_res, d)
        os.makedirs(u_sub, exist_ok=True)
        existing_stems = {os.path.splitext(x)[0] for x in os.listdir(u_sub)}
        for f in os.listdir(s_sub):
            stem = os.path.splitext(f)[0]
            dst = os.path.join(u_sub, f)
            if stem not in existing_stems and not os.path.exists(dst):
                shutil.copy2(os.path.join(s_sub, f), dst)
                existing_stems.add(stem)
                copied_files += 1

    # Merge values* XMLs for items that are in new_names (or don't collide)
    merged_vals = 0
    for d in os.listdir(s_res):
        if not d.startswith("values"):
            continue
        s_sub = os.path.join(s_res, d)
        if not os.path.isdir(s_sub):
            continue
        u_sub = os.path.join(u_res, d)
        os.makedirs(u_sub, exist_ok=True)
        # Collect existing (tag, name) in u_sub
        u_items = set()
        for uf in glob.glob(os.path.join(u_sub, "*.xml")):
            if os.path.basename(uf) == "public.xml":
                continue
            try:
                ut = ET.parse(uf).getroot()
                for child in ut:
                    nm = child.attrib.get("name")
                    if nm:
                        u_items.add((child.tag, child.attrib.get("type", ""), nm))
            except ET.ParseError:
                pass

        # Create a single merged file in u_sub for this source
        out_root = ET.Element("resources")
        for sf in sorted(glob.glob(os.path.join(s_sub, "*.xml"))):
            if os.path.basename(sf) == "public.xml":
                continue
            try:
                st = ET.parse(sf).getroot()
            except ET.ParseError:
                continue
            for child in st:
                nm = child.attrib.get("name")
                if not nm:
                    continue
                key = (child.tag, child.attrib.get("type", ""), nm)
                if key not in u_items:
                    u_items.add(key)
                    out_root.append(child)
                    merged_vals += 1

        if len(out_root) > 0:
            out_path = os.path.join(u_sub, f"{prefix_tag}_merged.xml")
            ET.ElementTree(out_root).write(out_path, encoding="utf-8", xml_declaration=True)

    print(f"[{prefix_tag}] mapped {len(id_map)} IDs ({len(new_names)} new), copied {copied_files} res files, merged {merged_vals} value items")
    return id_map


SHADE_PREFIXES = [
    "android/arch/",
    "android/support/",
    "androidx/",
    "com/google/",
    "com/badlogic/gdx/backends/android/surfaceview/",
    "com/badlogic/gdx/backends/android/AndroidGraphicsLiveWallpaper",
    "com/badlogic/gdx/backends/android/AndroidInputThreePlus",
    "com/badlogic/gdx/backends/android/AndroidVisibilityListener",
]


def shade_and_copy_smali(src_dir, shade_pkg, id_map, out_dex_start, skip_prefixes=()):
    """Shade colliding packages and remap 0x7f IDs into UNIFIED/smali_classesN."""
    # Collect existing unshaded classes in UNIFIED so we don't duplicate libgdx JNI classes
    existing_unshaded = set()
    for d in glob.glob(os.path.join(UNIFIED, "smali*")):
        for r, _, fs in os.walk(d):
            for f in fs:
                if f.endswith(".smali"):
                    existing_unshaded.add(os.path.relpath(os.path.join(r, f), d))

    # Build regex for descriptor shading: L<prefix> -> L<shade_pkg>/<prefix>
    shade_re = re.compile(
        r"L(" + "|".join(re.escape(p) for p in SHADE_PREFIXES) + r")"
    )
    # Also string class names like "androidx.core..." or "com.google..." used in reflection/Parcelable/etc.
    dot_prefixes = [p.rstrip("/").replace("/", ".") for p in SHADE_PREFIXES]

    def replace_line_hex(line):
        def _repl(m):
            val = int(m.group(0), 16)
            return f"0x{id_map.get(val, val):08x}"
        new_line = HEX_RE.sub(_repl, line)
        if "const/high16" in new_line:
            m = HEX_RE.search(new_line)
            if m and (int(m.group(0), 16) & 0xFFFF) != 0:
                new_line = new_line.replace("const/high16", "const", 1)
        return new_line

    smali_dirs = sorted(glob.glob(os.path.join(src_dir, "smali*")))
    dex_idx = out_dex_start
    total_copied = 0

    for sdir in smali_dirs:
        out_dir = os.path.join(UNIFIED, f"smali_classes{dex_idx}")
        dex_idx += 1
        for root, _, files in os.walk(sdir):
            for fname in files:
                if not fname.endswith(".smali"):
                    continue
                full = os.path.join(root, fname)
                rel = os.path.relpath(full, sdir)

                if any(rel.startswith(sp) for sp in skip_prefixes):
                    continue

                is_shaded = any(rel.startswith(p) for p in SHADE_PREFIXES)
                if not is_shaded and rel in existing_unshaded:
                    # e.g. libgdx JNI classes already in p6
                    continue

                target_rel = os.path.join(shade_pkg, rel) if is_shaded else rel
                target_path = os.path.join(out_dir, target_rel)
                os.makedirs(os.path.dirname(target_path), exist_ok=True)

                with open(full, "r", encoding="utf-8", errors="ignore") as f:
                    content = f.read()

                content = shade_re.sub(rf"L{shade_pkg}/\1", content)
                content = "".join(replace_line_hex(ln) for ln in content.splitlines(True))

                with open(target_path, "w", encoding="utf-8") as f:
                    f.write(content)
                existing_unshaded.add(target_rel)
                total_copied += 1

    print(f"[{shade_pkg}] copied & shaded {total_copied} smali files (dex {out_dex_start}..{dex_idx-1})")
    return dex_idx


def copy_assets(src_dir, subpaths):
    for sp in subpaths:
        s = os.path.join(src_dir, "assets", sp)
        d = os.path.join(UNIFIED, "assets", sp)
        if os.path.exists(s) and not os.path.exists(d):
            shutil.copytree(s, d)
            print(f"Copied asset: {sp}")


def register_manifest_components():
    ns = "{http://schemas.android.com/apk/res/android}"
    ET.register_namespace("android", "http://schemas.android.com/apk/res/android")

    u_manifest = os.path.join(UNIFIED, "AndroidManifest.xml")
    u_tree = ET.parse(u_manifest)
    u_app = u_tree.getroot().find("application")

    # Pixel 4 services & activities (skip SwitzerlandWallpaper since p6 already has it)
    p4_tree = ET.parse(os.path.join(P4, "AndroidManifest.xml"))
    p4_app = p4_tree.getroot().find("application")
    p4_keep_services = {
        "com.breel.wallpapers19.compass.wallpaper.variations.CompassWallpaperV1",
        "com.breel.wallpapers19.sights.wallpapers.variations.SightsWallpaperV1",
        "com.breel.wallpapers19.doodle.wallpaper.variations.DoodleWallpaperV1",
        "com.breel.wallpapers19.dioramas.uluru.wallpapers.UluruWallpaper",
        "com.breel.wallpapers19.dioramas.arabia.wallpapers.ArabiaWallpaper",
        "com.breel.wallpapers19.garden.wallpaper.variations.GardenWallpaperV1",
        "com.breel.wallpapers19.garden.wallpaper.variations.GardenWallpaperV2",
        "com.breel.wallpapers19.garden.wallpaper.variations.GardenWallpaperV3",
    }
    p4_keep_activities = {
        "com.breel.wallpapers19.location.PlacePickerNoAnimActivity",
        "com.breel.wallpapers19.location.PlacePickerActivity",
        "com.breel.wallpapers19.permissions.PermissionsActivity",
    }

    for svc in p4_app.findall("service"):
        nm = svc.get(f"{ns}name")
        if nm in p4_keep_services:
            svc.set(f"{ns}exported", "true")
            u_app.append(svc)

    for act in p4_app.findall("activity"):
        nm = act.get(f"{ns}name")
        if nm in p4_keep_activities:
            if act.find("intent-filter") is not None:
                act.set(f"{ns}exported", "true")
            else:
                act.set(f"{ns}exported", "false")
            u_app.append(act)

    # Pixel 5 services & activities
    p5_tree = ET.parse(os.path.join(P5, "AndroidManifest.xml"))
    p5_app = p5_tree.getroot().find("application")
    p5_keep_services = {
        "com.breel.wallpapers20.sundial.wallpaper.SundialWallpaper",
        "com.breel.wallpapers20.stack.wallpaper.StackWallpaper",
    }
    p5_keep_activities = {
        "com.breel.wallpapers20.permissions.PermissionsActivity",
    }

    for svc in p5_app.findall("service"):
        nm = svc.get(f"{ns}name")
        if nm in p5_keep_services:
            svc.set(f"{ns}exported", "true")
            u_app.append(svc)

    for act in p5_app.findall("activity"):
        nm = act.get(f"{ns}name")
        if nm in p5_keep_activities:
            act.set(f"{ns}exported", "false")
            u_app.append(act)

    u_tree.write(u_manifest, encoding="utf-8", xml_declaration=True)
    print("Registered Pixel 4 and Pixel 5 services/activities in AndroidManifest.xml")


def main():
    p4_map = merge_resources(P4, "p4")
    p5_map = merge_resources(P5, "p5")

    next_dex = len(glob.glob(os.path.join(UNIFIED, "smali*"))) + 1
    next_dex = shade_and_copy_smali(P4, "p4x", p4_map, next_dex)
    next_dex = shade_and_copy_smali(
        P5, "p5x", p5_map, next_dex,
        skip_prefixes=(
            "com/breel/jni/CloudsStitching.smali",
            "com/breel/wallpapers20/conveyor/",
            "com/breel/wallpapers20/twenty/",
        ),
    )

    copy_assets(P4, ["compass", "doodle", "garden", "sights", "dioramas/arabia", "dioramas/uluru"])
    copy_assets(P5, ["stack", "sundial"])
    register_manifest_components()


if __name__ == "__main__":
    main()
