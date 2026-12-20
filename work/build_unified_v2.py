#!/usr/bin/env python3
"""Build unified Pixel 1-5 live wallpapers APK from standalone working APKs + Mali/Android 10-16+ fixes."""

import os
import re
import glob
import shutil
import xml.etree.ElementTree as ET

WORK = "/Users/shuknuk/Developer/pixel-live-wallpapers/work"
UNIFIED = os.path.join(WORK, "unified2")
P1 = os.path.join(WORK, "p1_ik")
P2 = os.path.join(WORK, "p2")
P3 = os.path.join(WORK, "p3")
P4 = os.path.join(WORK, "p4_ik")
P4A = os.path.join(WORK, "p4a_ik")
P5 = os.path.join(WORK, "p5_ik")

HEX_RE = re.compile(r"\b0x7f[0-9a-fA-F]{6}\b")
NS_ANDROID = "{http://schemas.android.com/apk/res/android}"

SHADE_PREFIXES = [
    "android/arch/",
    "android/support/",
    "androidx/",
    "com/google/",
]

SHADE_DOT_PREFIXES = [
    "android.arch.",
    "android.support.",
    "androidx.",
    "com.google.",
]

AUTHORITY_MAP = [
    ("com.breel.wallpapers19.settings.", "com.pixel.livewallpapers.unified.p4.settings."),
    ("com.breel.wallpapers19.androidx-startup", "com.pixel.livewallpapers.unified.p4.androidx-startup"),
    ("com.breel.wallpapers20a.androidx-startup", "com.pixel.livewallpapers.unified.p4a.androidx-startup"),
    ("com.breel.wallpapers20.androidx-startup", "com.pixel.livewallpapers.unified.p5.androidx-startup"),
    ("com.breel.wallpapers20.twenty.thumbnailprovider", "com.pixel.livewallpapers.unified.p5.twenty.thumbnailprovider"),
    ("com.breel.wallpapers20.sundial.slice", "com.pixel.livewallpapers.unified.p5.sundial.slice"),
    ("com.breel.wallpapers20.stack.slice", "com.pixel.livewallpapers.unified.p5.stack.slice"),
    ("com.breel.wallpapers20.conveyor.slice", "com.pixel.livewallpapers.unified.p5.conveyor.slice"),
]


def parse_public_xml(path):
    tree = ET.parse(path)
    root = tree.getroot()
    entries = []
    for el in root.findall("public"):
        entries.append((el.attrib["type"], el.attrib["name"], int(el.attrib["id"], 16)))
    return tree, root, entries


def shade_xml_text(txt, shade_pkg):
    for dp in SHADE_DOT_PREFIXES:
        txt = txt.replace(f"<{dp}", f"<{shade_pkg}.{dp}")
        txt = txt.replace(f"</{dp}", f"</{shade_pkg}.{dp}")
        txt = txt.replace(f'"{dp}', f'"{shade_pkg}.{dp}')
    return txt


def merge_resources(src_dir, tag, shade_pkg):
    u_pub_path = os.path.join(UNIFIED, "res/values/public.xml")
    u_tree, u_root, u_entries = parse_public_xml(u_pub_path)

    existing = {(t, n): i for t, n, i in u_entries}
    max_by_type = {}
    for t, n, i in u_entries:
        if i > max_by_type.get(t, 0):
            max_by_type[t] = i

    next_type_byte = max((i >> 16) & 0xFF for _, _, i in u_entries) + 1
    _, _, s_entries = parse_public_xml(os.path.join(src_dir, "res/values/public.xml"))

    id_map = {}
    new_count = 0
    for t, n, old_id in s_entries:
        if (t, n) in existing:
            id_map[old_id] = existing[(t, n)]
        else:
            if t not in max_by_type:
                prefix = (0x7F << 24) | (next_type_byte << 16)
                next_type_byte += 1
                max_by_type[t] = prefix - 1
            new_id = max_by_type[t] + 1
            max_by_type[t] = new_id
            existing[(t, n)] = new_id
            id_map[old_id] = new_id
            new_count += 1
            el = ET.SubElement(u_root, "public")
            el.set("type", t)
            el.set("name", n)
            el.set("id", f"0x{new_id:08x}")

    u_tree.write(u_pub_path, encoding="utf-8", xml_declaration=True)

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
            src_f = os.path.join(s_sub, f)
            if stem not in existing_stems and not os.path.exists(dst):
                if f.endswith(".xml"):
                    with open(src_f, "r", encoding="utf-8", errors="ignore") as fh:
                        xtxt = fh.read()
                    if d.startswith(("layout", "menu", "xml", "drawable")):
                        xtxt = shade_xml_text(xtxt, shade_pkg)
                    for old_a, new_a in AUTHORITY_MAP:
                        xtxt = xtxt.replace(old_a, new_a)
                    with open(dst, "w", encoding="utf-8") as fh:
                        fh.write(xtxt)
                else:
                    shutil.copy2(src_f, dst)
                existing_stems.add(stem)
                copied_files += 1

    merged_vals = 0
    for d in os.listdir(s_res):
        if not d.startswith("values"):
            continue
        s_sub = os.path.join(s_res, d)
        if not os.path.isdir(s_sub):
            continue
        u_sub = os.path.join(u_res, d)
        os.makedirs(u_sub, exist_ok=True)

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
            out_path = os.path.join(u_sub, f"{tag}_merged.xml")
            xml_bytes = ET.tostring(out_root, encoding="utf-8")
            xml_str = xml_bytes.decode("utf-8")
            for old_a, new_a in AUTHORITY_MAP:
                xml_str = xml_str.replace(old_a, new_a)
            with open(out_path, "w", encoding="utf-8") as fh:
                fh.write('<?xml version="1.0" encoding="utf-8"?>\n' + xml_str)

    print(f"[{tag}] mapped {len(id_map)} IDs ({new_count} new), copied {copied_files} res files, merged {merged_vals} value items")
    return id_map


def shade_and_copy_smali(src_dir, shade_pkg, id_map, out_dex_start, skip_prefixes=(), extra_replacements=()):
    existing_unshaded = set()
    for d in glob.glob(os.path.join(UNIFIED, "smali*")):
        for r, _, fs in os.walk(d):
            for f in fs:
                if f.endswith(".smali"):
                    existing_unshaded.add(os.path.relpath(os.path.join(r, f), d))

    shade_re = re.compile(r"L(" + "|".join(re.escape(p) for p in SHADE_PREFIXES) + r")")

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

                if rel.startswith("com/badlogic/gdx/") or rel == "com/breel/jni/CloudsStitching.smali":
                    continue
                if any(rel.startswith(sp) for sp in skip_prefixes):
                    continue

                is_shaded = any(rel.startswith(p) for p in SHADE_PREFIXES)
                if not is_shaded and rel in existing_unshaded:
                    continue

                target_rel = os.path.join(shade_pkg, rel) if is_shaded else rel
                target_path = os.path.join(out_dir, target_rel)
                os.makedirs(os.path.dirname(target_path), exist_ok=True)

                with open(full, "r", encoding="utf-8", errors="ignore") as f:
                    content = f.read()

                content = shade_re.sub(rf"L{shade_pkg}/\1", content)
                for old_s, new_s in extra_replacements:
                    content = content.replace(old_s, new_s)
                for old_a, new_a in AUTHORITY_MAP:
                    content = content.replace(old_a, new_a)
                content = "".join(replace_line_hex(ln) for ln in content.splitlines(True))

                with open(target_path, "w", encoding="utf-8") as f:
                    f.write(content)
                existing_unshaded.add(target_rel)
                total_copied += 1

    print(f"[{shade_pkg}] copied & shaded {total_copied} smali files (dex {out_dex_start}..{dex_idx-1})")
    return dex_idx


def copy_assets_tree(src_assets, dst_assets, skip_dirs=()):
    for r, dirs, fs in os.walk(src_assets):
        rel_dir = os.path.relpath(r, src_assets)
        if rel_dir != "." and any(rel_dir == sd or rel_dir.startswith(sd + "/") for sd in skip_dirs):
            continue
        out_dir = dst_assets if rel_dir == "." else os.path.join(dst_assets, rel_dir)
        os.makedirs(out_dir, exist_ok=True)
        for f in fs:
            dst_f = os.path.join(out_dir, f)
            if not os.path.exists(dst_f):
                shutil.copy2(os.path.join(r, f), dst_f)


def prepare_base_from_p3():
    if os.path.exists(UNIFIED):
        shutil.rmtree(UNIFIED)
    shutil.copytree(P3, UNIFIED)

    # Keep arm64-v8a only, replace libgdx.so with newer p5_ik libgdx.so, add p1_ik libgeswallpapers-jni.so
    lib_root = os.path.join(UNIFIED, "lib")
    for abi in os.listdir(lib_root):
        if abi != "arm64-v8a":
            shutil.rmtree(os.path.join(lib_root, abi))
    shutil.copy2(os.path.join(P5, "lib/arm64-v8a/libgdx.so"), os.path.join(lib_root, "arm64-v8a/libgdx.so"))
    shutil.copy2(os.path.join(P1, "lib/arm64-v8a/libgeswallpapers-jni.so"), os.path.join(lib_root, "arm64-v8a/libgeswallpapers-jni.so"))

    # Replace com/badlogic/gdx in UNIFIED with p5_ik's newer unobfuscated libGDX in its own dex folder
    for sdir in glob.glob(os.path.join(UNIFIED, "smali*")):
        gdx_dir = os.path.join(sdir, "com/badlogic/gdx")
        if os.path.isdir(gdx_dir):
            shutil.rmtree(gdx_dir)
    for sdir in glob.glob(os.path.join(P5, "smali*")):
        src_gdx = os.path.join(sdir, "com/badlogic/gdx")
        if os.path.isdir(src_gdx):
            shutil.copytree(src_gdx, os.path.join(UNIFIED, "smali_classes12/com/badlogic/gdx"), dirs_exist_ok=True)

    # Fix androidprv decode artifact in p3/res/xml/*.xml
    for xf in glob.glob(os.path.join(UNIFIED, "res/xml/*.xml")):
        with open(xf, "r", encoding="utf-8", errors="ignore") as f:
            t = f.read()
        if "androidprv" in t:
            t = t.replace('androidprv:config_cecQuerySadTruehdDisabled_allowed="true"', 'android:supportsAmbientMode="true"')
            t = t.replace(' xmlns:androidprv="http://schemas.android.com/apk/prv/res/android"', "")
            with open(xf, "w", encoding="utf-8") as f:
                f.write(t)

    # Update base manifest
    mpath = os.path.join(UNIFIED, "AndroidManifest.xml")
    with open(mpath, "r", encoding="utf-8") as f:
        mtxt = f.read()
    mtxt = mtxt.replace('package="com.breel.wallpapers18"', 'package="com.pixel.livewallpapers.unified"')
    with open(mpath, "w", encoding="utf-8") as f:
        f.write(mtxt)

    ET.register_namespace("android", "http://schemas.android.com/apk/res/android")
    tree = ET.parse(mpath)
    root = tree.getroot()
    app = root.find("application")
    app.set(f"{NS_ANDROID}icon", "@mipmap/ic_launcher_unified")
    app.set(f"{NS_ANDROID}roundIcon", "@mipmap/ic_launcher_unified")
    app.set(f"{NS_ANDROID}label", "Pixel Live Wallpapers")
    app.set(f"{NS_ANDROID}extractNativeLibs", "true")

    # Ensure permissions
    existing_perms = {el.get(f"{NS_ANDROID}name") for el in root.findall("uses-permission")}
    for perm in [
        "android.permission.ACCESS_FINE_LOCATION",
        "android.permission.ACCESS_COARSE_LOCATION",
        "android.permission.INTERNET",
        "android.permission.ACCESS_NETWORK_STATE",
        "android.permission.ACCESS_WIFI_STATE",
        "android.permission.POST_NOTIFICATIONS",
        "android.permission.RECEIVE_BOOT_COMPLETED",
    ]:
        if perm not in existing_perms:
            el = ET.Element("uses-permission")
            el.set(f"{NS_ANDROID}name", perm)
            root.insert(1, el)

    for tag in ["activity", "service", "receiver"]:
        for el in app.findall(tag):
            if el.find("intent-filter") is not None and f"{NS_ANDROID}exported" not in el.attrib:
                el.set(f"{NS_ANDROID}exported", "true")

    tree.write(mpath, encoding="utf-8", xml_declaration=True)

    # Update apktool.yml
    ypath = os.path.join(UNIFIED, "apktool.yml")
    with open(ypath, "r") as f:
        yml = f.read()
    yml = re.sub(r"minSdkVersion: \d+", "minSdkVersion: 29", yml)
    yml = re.sub(r"targetSdkVersion: \d+", "targetSdkVersion: 35", yml)
    with open(ypath, "w") as f:
        f.write(yml)
    print("Prepared base UNIFIED from p3 + p5_ik libGDX + arm64 libs.")


def register_components(src_dir, proc_name, shade_pkg, skip_services=()):
    ET.register_namespace("android", "http://schemas.android.com/apk/res/android")
    u_mpath = os.path.join(UNIFIED, "AndroidManifest.xml")
    u_tree = ET.parse(u_mpath)
    u_app = u_tree.getroot().find("application")

    s_tree = ET.parse(os.path.join(src_dir, "AndroidManifest.xml"))
    s_root = s_tree.getroot()
    s_pkg = s_root.attrib["package"]
    s_app = s_root.find("application")

    existing_svcs = {el.get(f"{NS_ANDROID}name") for el in u_app.findall("service")}
    existing_acts = {el.get(f"{NS_ANDROID}name") for el in u_app.findall("activity")}
    existing_provs = {el.get(f"{NS_ANDROID}name") for el in u_app.findall("provider")}
    existing_recs = {el.get(f"{NS_ANDROID}name") for el in u_app.findall("receiver")}

    def fix_name(nm):
        if nm.startswith("."):
            nm = s_pkg + nm
        for dp in SHADE_DOT_PREFIXES:
            if nm.startswith(dp):
                nm = f"{shade_pkg}.{nm}"
                break
        return nm

    for svc in s_app.findall("service"):
        nm = fix_name(svc.get(f"{NS_ANDROID}name"))
        if nm in skip_services or nm in existing_svcs:
            continue
        svc.set(f"{NS_ANDROID}name", nm)
        svc.set(f"{NS_ANDROID}enabled", "true")
        svc.set(f"{NS_ANDROID}exported", "true")
        svc.set(f"{NS_ANDROID}process", proc_name)
        u_app.append(svc)
        existing_svcs.add(nm)

    for act in s_app.findall("activity"):
        nm = fix_name(act.get(f"{NS_ANDROID}name"))
        if nm in existing_acts:
            continue
        act.set(f"{NS_ANDROID}name", nm)
        if act.find("intent-filter") is not None:
            act.set(f"{NS_ANDROID}exported", "true")
        elif f"{NS_ANDROID}exported" not in act.attrib:
            act.set(f"{NS_ANDROID}exported", "false")
        act.set(f"{NS_ANDROID}process", proc_name)
        u_app.append(act)
        existing_acts.add(nm)

    for prov in s_app.findall("provider"):
        nm = fix_name(prov.get(f"{NS_ANDROID}name"))
        if nm in existing_provs:
            continue
        prov.set(f"{NS_ANDROID}name", nm)
        auth = prov.get(f"{NS_ANDROID}authorities", "")
        for old_a, new_a in AUTHORITY_MAP:
            auth = auth.replace(old_a, new_a)
        prov.set(f"{NS_ANDROID}authorities", auth)
        prov.set(f"{NS_ANDROID}process", proc_name)
        # Rewrite meta-data names if shaded
        for md in prov.findall("meta-data"):
            mn = md.get(f"{NS_ANDROID}name", "")
            for dp in SHADE_DOT_PREFIXES:
                if mn.startswith(dp):
                    md.set(f"{NS_ANDROID}name", f"{shade_pkg}.{mn}")
                    break
        u_app.append(prov)
        existing_provs.add(nm)

    for rec in s_app.findall("receiver"):
        nm = fix_name(rec.get(f"{NS_ANDROID}name"))
        if nm in existing_recs:
            continue
        rec.set(f"{NS_ANDROID}name", nm)
        if f"{NS_ANDROID}exported" not in rec.attrib:
            rec.set(f"{NS_ANDROID}exported", "true" if rec.find("intent-filter") is not None else "false")
        rec.set(f"{NS_ANDROID}process", proc_name)
        u_app.append(rec)
        existing_recs.add(nm)

    u_tree.write(u_mpath, encoding="utf-8", xml_declaration=True)


def apply_mali_and_libgdx_fixes():
    # 1. Replace all lowp -> highp in shaders
    assets_root = os.path.join(UNIFIED, "assets")
    shader_count = 0
    lowp_re = re.compile(r"\blowp\b")
    for r, _, fs in os.walk(assets_root):
        for f in fs:
            if f.endswith((".frag", ".vert", ".glsl")):
                p = os.path.join(r, f)
                with open(p, "r", encoding="utf-8", errors="ignore") as fh:
                    txt = fh.read()
                new_txt = lowp_re.sub("highp", txt)
                if new_txt != txt:
                    with open(p, "w", encoding="utf-8") as fh:
                        fh.write(new_txt)
                    shader_count += 1

    # 2. surfandturf/composed.frag local 'map' shadowing function 'map(...)'
    surf = os.path.join(assets_root, "surfandturf/composed.frag")
    if os.path.exists(surf):
        with open(surf, "r") as fh:
            t = fh.read()
        t = t.replace("vec3 map = texture(u_map, v_uv).rgb;", "vec3 texMap = texture(u_map, v_uv).rgb;")
        t = t.replace("float altitude = map.r;", "float altitude = texMap.r;")
        t = t.replace("float rivers = map.g;", "float rivers = texMap.g;")
        with open(surf, "w") as fh:
            fh.write(t)

    # 3. sights/planet/planet.vert uniform mat4 u_light -> uniform vec3 u_light
    pvert = os.path.join(assets_root, "sights/planet/planet.vert")
    if os.path.exists(pvert):
        with open(pvert, "r") as fh:
            t = fh.read()
        t = t.replace("uniform mat4 u_light;", "uniform vec3 u_light;")
        with open(pvert, "w") as fh:
            fh.write(t)

    # 4. ShaderProgram.pedantic = false
    sp_path = os.path.join(UNIFIED, "smali/com/badlogic/gdx/graphics/glutils/ShaderProgram.smali")
    with open(sp_path, "r") as fh:
        t = fh.read()
    t = t.replace(
        "const/4 v0, 0x1\n\n    sput-boolean v0, Lcom/badlogic/gdx/graphics/glutils/ShaderProgram;->pedantic:Z",
        "const/4 v0, 0x0\n\n    sput-boolean v0, Lcom/badlogic/gdx/graphics/glutils/ShaderProgram;->pedantic:Z",
    )
    with open(sp_path, "w") as fh:
        fh.write(t)

    # 5. AndroidLiveWallpaperService$AndroidWallpaperEngine.onPause() app null-check
    eng_path = os.path.join(UNIFIED, "smali/com/badlogic/gdx/backends/android/AndroidLiveWallpaperService$AndroidWallpaperEngine.smali")
    with open(eng_path, "r") as fh:
        t = fh.read()
    old_block = (
        "    iget-object v0, p0, Lcom/badlogic/gdx/backends/android/AndroidLiveWallpaperService$AndroidWallpaperEngine;->this$0:Lcom/badlogic/gdx/backends/android/AndroidLiveWallpaperService;\n\n"
        "    iget-object v0, v0, Lcom/badlogic/gdx/backends/android/AndroidLiveWallpaperService;->linkedEngine:Lcom/badlogic/gdx/backends/android/AndroidLiveWallpaperService$AndroidWallpaperEngine;\n\n"
        "    if-eqz v0, :cond_3"
    )
    new_block = (
        "    iget-object v0, p0, Lcom/badlogic/gdx/backends/android/AndroidLiveWallpaperService$AndroidWallpaperEngine;->this$0:Lcom/badlogic/gdx/backends/android/AndroidLiveWallpaperService;\n\n"
        "    iget-object v0, v0, Lcom/badlogic/gdx/backends/android/AndroidLiveWallpaperService;->app:Lcom/badlogic/gdx/backends/android/AndroidLiveWallpaper;\n\n"
        "    if-eqz v0, :cond_3"
    )
    assert old_block in t, "onPause linkedEngine block not found!"
    t = t.replace(old_block, new_block, 1)
    with open(eng_path, "w") as fh:
        fh.write(t)

    print(f"Applied Mali/libGDX fixes ({shader_count} shaders upgraded lowp->highp, composed.frag, planet.vert, pedantic=false, onPause fix).")


def add_icon_and_main_activity():
    # Copy icon_src into UNIFIED/res
    icon_src = os.path.join(WORK, "icon_src")
    for sub in ["values", "values-v31", "drawable", "mipmap-anydpi-v26"]:
        sdir = os.path.join(icon_src, sub)
        ddir = os.path.join(UNIFIED, "res", sub)
        os.makedirs(ddir, exist_ok=True)
        for f in os.listdir(sdir):
            shutil.copy2(os.path.join(sdir, f), os.path.join(ddir, f))

    ET.register_namespace("android", "http://schemas.android.com/apk/res/android")
    mpath = os.path.join(UNIFIED, "AndroidManifest.xml")
    tree = ET.parse(mpath)
    app = tree.getroot().find("application")
    act = ET.SubElement(app, "activity")
    act.set(f"{NS_ANDROID}name", "com.pixel.livewallpapers.unified.MainActivity")
    act.set(f"{NS_ANDROID}exported", "true")
    act.set(f"{NS_ANDROID}label", "Pixel Live Wallpapers")
    act.set(f"{NS_ANDROID}theme", "@android:style/Theme.DeviceDefault.NoActionBar")
    itf = ET.SubElement(act, "intent-filter")
    a1 = ET.SubElement(itf, "action")
    a1.set(f"{NS_ANDROID}name", "android.intent.action.MAIN")
    c1 = ET.SubElement(itf, "category")
    c1.set(f"{NS_ANDROID}name", "android.intent.category.LAUNCHER")
    tree.write(mpath, encoding="utf-8", xml_declaration=True)


def main():
    prepare_base_from_p3()
    next_dex = len(glob.glob(os.path.join(UNIFIED, "smali*"))) + 1

    # Merge Pixel 1 (p1_ik)
    p1_map = merge_resources(P1, "p1", "p1x")
    next_dex = shade_and_copy_smali(P1, "p1x", p1_map, next_dex, extra_replacements=[('"earth/', '"p1_earth/')])
    copy_assets_tree(os.path.join(P1, "assets/earth"), os.path.join(UNIFIED, "assets/p1_earth"))
    copy_assets_tree(os.path.join(P1, "assets"), os.path.join(UNIFIED, "assets"), skip_dirs=("earth", "magick"))
    register_components(P1, ":p1", "p1x")

    # Merge Pixel 2 (p2) - skip Earth & Moon (p3 has newer Marvelous Marble & Moon Shot)
    p2_map = merge_resources(P2, "p2", "p2x")
    next_dex = shade_and_copy_smali(
        P2, "p2x", p2_map, next_dex,
        skip_prefixes=("com/breel/wallpapers/celestialbodies/EarthWallpaperService", "com/breel/wallpapers/celestialbodies/MoonWallpaperService"),
    )
    copy_assets_tree(os.path.join(P2, "assets"), os.path.join(UNIFIED, "assets"), skip_dirs=("earth", "moon", "magick"))
    register_components(P2, ":p2", "p2x", skip_services=("com.breel.wallpapers.celestialbodies.EarthWallpaperService", "com.breel.wallpapers.celestialbodies.MoonWallpaperService"))

    # Merge Pixel 4 (p4_ik) - skip Switzerland (p3 has it)
    p4_map = merge_resources(P4, "p4", "p4x")
    next_dex = shade_and_copy_smali(
        P4, "p4x", p4_map, next_dex,
        skip_prefixes=("com/breel/wallpapers19/dioramas/switzerland/",),
        extra_replacements=[('"dioramas/glsl/', '"p4_dioramas_glsl/')],
    )
    copy_assets_tree(os.path.join(P4, "assets/dioramas/glsl"), os.path.join(UNIFIED, "assets/p4_dioramas_glsl"))
    copy_assets_tree(os.path.join(P4, "assets"), os.path.join(UNIFIED, "assets"), skip_dirs=("glsl", "magick", "dioramas/glsl", "dioramas/switzerland"))
    register_components(P4, ":p4", "p4x", skip_services=("com.breel.wallpapers19.dioramas.switzerland.wallpapers.SwitzerlandWallpaper",))

    # Merge Pixel 4a (p4a_ik - Eclipse)
    p4a_map = merge_resources(P4A, "p4a", "p4ax")
    next_dex = shade_and_copy_smali(P4A, "p4ax", p4a_map, next_dex, extra_replacements=[('"magick/', '"p4a_magick/')])
    copy_assets_tree(os.path.join(P4A, "assets/magick"), os.path.join(UNIFIED, "assets/p4a_magick"))
    copy_assets_tree(os.path.join(P4A, "assets"), os.path.join(UNIFIED, "assets"), skip_dirs=("glsl", "magick"))
    register_components(P4A, ":p4a", "p4ax")

    # Merge Pixel 5 (p5_ik - Moving Shadows, Stepping Stones, Conveyor Belt)
    p5_map = merge_resources(P5, "p5", "p5x")
    next_dex = shade_and_copy_smali(P5, "p5x", p5_map, next_dex)
    copy_assets_tree(os.path.join(P5, "assets"), os.path.join(UNIFIED, "assets"))
    register_components(P5, ":p5", "p5x")

    apply_mali_and_libgdx_fixes()
    add_icon_and_main_activity()
    print(f"DONE! Total dex folders: {next_dex - 1}")


if __name__ == "__main__":
    main()
