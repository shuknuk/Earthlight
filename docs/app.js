/* Earthlight · Interactive Orbital Preview & Site Logic
   Zero external dependencies. Mirrors the Android app's UTC lighting,
   8 preset cities, Schlyter lunar phase model, and unlock durations. */

(function () {
  "use strict";

  const CITIES = [
    { name: "New York",      lat:  40.71, lon:  -74.00, tz: "America/New_York" },
    { name: "San Francisco", lat:  37.77, lon: -122.42, tz: "America/Los_Angeles" },
    { name: "London",        lat:  51.51, lon:   -0.13, tz: "Europe/London" },
    { name: "New Delhi",     lat:  28.61, lon:   77.21, tz: "Asia/Kolkata" },
    { name: "Tokyo",         lat:  35.68, lon:  139.69, tz: "Asia/Tokyo" },
    { name: "Sydney",        lat: -33.87, lon:  151.21, tz: "Australia/Sydney" },
    { name: "São Paulo",     lat: -23.55, lon:  -46.63, tz: "America/Sao_Paulo" },
    { name: "Cape Town",     lat: -33.92, lon:   18.42, tz: "Africa/Johannesburg" }
  ];

  const FILL_MS = 1800;
  const FIRST_LIGHT_ZOOM_MS = 2800;
  const DEG = Math.PI / 180;
  const RAD = 180 / Math.PI;
  const prefersReducedMotion = window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;

  // Schlyter low-precision lunar phase & solar subpoint (ported from Celestial.java)
  function sunAndMoon(utcMs) {
    const days = utcMs / 86400000 - 10957.5;
    const d = days + 1.5 + 69.184 / 86400;

    // Sun position
    const ms = (356.0470 + 0.9856002585 * d) * DEG;
    const ws = (282.9404 + 0.0000470935 * d) * DEG;
    const es = 0.016709 - 1.151e-9 * d;
    const E = ms + es * Math.sin(ms) * (1 + es * Math.cos(ms));
    const xv = Math.cos(E) - es;
    const yv = Math.sqrt(1 - es * es) * Math.sin(E);
    const sunLon = Math.atan2(yv, xv) + ws;
    const tilt = (23.4393 - 3.563e-7 * d) * DEG;
    const sunRA = Math.atan2(Math.sin(sunLon) * Math.cos(tilt), Math.cos(sunLon));
    const sunDec = Math.asin(Math.sin(sunLon) * Math.sin(tilt));

    // GMST in radians
    const gmst = ((280.46061837 + 360.98564736629 * days) % 360) * DEG;
    let subLon = (sunRA - gmst) * RAD;
    subLon = ((subLon + 540) % 360) - 180;
    const subLat = sunDec * RAD;

    // Moon position & illumination (Celestial.java)
    const node = (125.1228 - 0.0529538083 * d) * DEG;
    const inc = 5.1454 * DEG;
    const w = (318.0634 + 0.1643573223 * d) * DEG;
    const m = (115.3654 + 13.0649929509 * d) * DEG;
    const f = w + m;
    const D = node + f - ms - ws;
    const e = 0.0549;
    let Em = m;
    for (let j = 0; j < 4; j++) Em -= (Em - e * Math.sin(Em) - m) / (1 - e * Math.cos(Em));
    const u = Math.atan2(Math.sqrt(1 - e * e) * Math.sin(Em), Math.cos(Em) - e) + w;
    const mLon = node + Math.atan2(Math.sin(u) * Math.cos(inc), Math.cos(u)) + (
      -1.274 * Math.sin(m - 2 * D) + 0.658 * Math.sin(2 * D) - 0.186 * Math.sin(ms) -
      0.059 * Math.sin(2 * m - 2 * D) - 0.057 * Math.sin(m - 2 * D + ms) + 0.053 * Math.sin(m + 2 * D) +
      0.046 * Math.sin(2 * D - ms) + 0.041 * Math.sin(m - ms) - 0.035 * Math.sin(D) - 0.031 * Math.sin(m + ms) -
      0.015 * Math.sin(2 * f - 2 * D) + 0.011 * Math.sin(m - 4 * D)
    ) * DEG;
    const mLat = Math.asin(Math.sin(u) * Math.sin(inc));
    const cosElong = Math.cos(mLat) * Math.cos(mLon - sunLon);
    const illum = (1 - cosElong) * 0.5;
    const waxing = Math.sin(mLon - sunLon) >= 0;
    const phaseName =
      illum < 0.03 ? "New Moon" :
      illum > 0.97 ? "Full Moon" :
      illum < 0.45 ? (waxing ? "Waxing Crescent" : "Waning Crescent") :
      illum <= 0.55 ? (waxing ? "First Quarter" : "Last Quarter") :
      (waxing ? "Waxing Gibbous" : "Waning Gibbous");

    return { subLat, subLon, moonIllum: illum, moonPhase: phaseName };
  }

  function formatCoord(val, pos, neg) {
    return Math.abs(val).toFixed(1) + "°" + (val >= 0 ? pos : neg);
  }

  function formatTimeInZone(utcMs, tz) {
    try {
      return new Intl.DateTimeFormat("en-GB", {
        timeZone: tz,
        hour: "2-digit",
        minute: "2-digit",
        hour12: false
      }).format(new Date(utcMs));
    } catch {
      return new Date(utcMs).toISOString().slice(11, 16) + " UTC";
    }
  }

  // Mobile nav drawer
  const header = document.querySelector(".site-header");
  const navToggle = document.getElementById("nav-toggle");
  if (navToggle && header) {
    navToggle.addEventListener("click", () => {
      const open = header.classList.toggle("is-open");
      navToggle.setAttribute("aria-expanded", String(open));
    });
    header.querySelectorAll(".nav-links a").forEach((a) => {
      a.addEventListener("click", () => {
        header.classList.remove("is-open");
        navToggle.setAttribute("aria-expanded", "false");
      });
    });
  }

  // Copy buttons for SHA-256 and build commands
  document.querySelectorAll("[data-copy-target]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const el = document.getElementById(btn.dataset.copyTarget);
      if (!el) return;
      const text = el.textContent.trim();
      const orig = btn.textContent;
      try {
        await navigator.clipboard.writeText(text);
        btn.textContent = "Copied";
        btn.classList.add("is-copied");
        setTimeout(() => {
          btn.textContent = orig;
          btn.classList.remove("is-copied");
        }, 1600);
      } catch {
        btn.textContent = "Select manually";
        setTimeout(() => { btn.textContent = orig; }, 1600);
      }
    });
  });

  // Gallery filter chips
  const filterBtns = document.querySelectorAll("[data-filter]");
  const shotCards = document.querySelectorAll(".shot-card");
  filterBtns.forEach((btn) => {
    btn.addEventListener("click", () => {
      const key = btn.dataset.filter;
      filterBtns.forEach((b) => b.setAttribute("aria-pressed", String(b === btn)));
      shotCards.forEach((card) => {
        const show = key === "all" || card.dataset.category === key;
        card.hidden = !show;
      });
    });
  });

  // Lightbox modal
  const lightbox = document.getElementById("lightbox");
  const lbImg = document.getElementById("lightbox-img");
  const lbCap = document.getElementById("lightbox-cap");
  const lbTriggers = Array.from(document.querySelectorAll(".shot-trigger"));
  let lbIndex = 0;

  function visibleTriggers() {
    return lbTriggers.filter((t) => !t.closest(".shot-card").hidden);
  }

  function showLightbox(index) {
    const list = visibleTriggers();
    if (!list.length) return;
    lbIndex = ((index % list.length) + list.length) % list.length;
    const t = list[lbIndex];
    const img = t.querySelector("img");
    lbImg.src = img.currentSrc || img.src;
    lbImg.alt = img.alt;
    lbCap.textContent = t.dataset.caption || img.alt;
    lightbox.hidden = false;
    document.body.style.overflow = "hidden";
    document.getElementById("lightbox-close").focus();
  }

  function closeLightbox() {
    lightbox.hidden = true;
    document.body.style.overflow = "";
  }

  lbTriggers.forEach((t) => {
    t.addEventListener("click", () => {
      const idx = visibleTriggers().indexOf(t);
      showLightbox(idx);
    });
  });

  if (lightbox) {
    document.getElementById("lightbox-close").addEventListener("click", closeLightbox);
    document.getElementById("lightbox-prev").addEventListener("click", () => showLightbox(lbIndex - 1));
    document.getElementById("lightbox-next").addEventListener("click", () => showLightbox(lbIndex + 1));
    lightbox.addEventListener("click", (e) => {
      if (e.target === lightbox) closeLightbox();
    });
    document.addEventListener("keydown", (e) => {
      if (lightbox.hidden) return;
      if (e.key === "Escape") closeLightbox();
      else if (e.key === "ArrowLeft") showLightbox(lbIndex - 1);
      else if (e.key === "ArrowRight") showLightbox(lbIndex + 1);
    });
  }

  // Interactive Orbital Globe
  const canvas = document.getElementById("earth-canvas");
  if (!canvas) return;

  const state = {
    cityIdx: 0, // New York
    lat: CITIES[0].lat,
    lon: CITIES[0].lon,
    targetLat: CITIES[0].lat,
    targetLon: CITIES[0].lon,
    mode: "home", // home | lock | aod
    orbit: false,
    aurora: true,
    simMinute: -1, // -1 = real live UTC time
    unlockStart: 0,
    unlockActive: false,
    dragging: false,
    dragX: 0,
    dragY: 0,
    inView: true,
    tabVisible: !document.hidden
  };

  // UI refs
  const citySelect = document.getElementById("city-select");
  const modeBtns = document.querySelectorAll("[data-mode]");
  const orbitBtn = document.getElementById("toggle-orbit");
  const auroraBtn = document.getElementById("toggle-aurora");
  const unlockBtn = document.getElementById("btn-unlock");
  const scrub = document.getElementById("time-scrubber");
  const scrubLabel = document.getElementById("scrubber-label");
  const liveBtn = document.getElementById("btn-live");
  const hudDot = document.getElementById("hud-dot");
  const hudStatus = document.getElementById("hud-status");
  const hudCity = document.getElementById("hud-city");
  const hudCoords = document.getElementById("hud-coords");
  const telSun = document.getElementById("tel-sun");
  const telMoon = document.getElementById("tel-moon");
  const telMoonPhase = document.getElementById("tel-moon-phase");
  const telClock = document.getElementById("tel-clock");
  const telZone = document.getElementById("tel-zone");

  function effectiveUtcMs() {
    const now = new Date();
    if (state.simMinute < 0) return now.getTime();
    // Map slider (0..1439) to local minutes of today inside selected city's timezone
    const baseUtc = Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate(), 0, 0, 0);
    const city = CITIES[state.cityIdx];
    const cityMidnightGuess = baseUtc;
    const cityHhMm = formatTimeInZone(cityMidnightGuess, city.tz);
    const [h, m] = cityHhMm.split(":").map(Number);
    const offsetMin = ((h * 60 + m) + 1440) % 1440;
    const targetMinUtc = state.simMinute - offsetMin;
    return baseUtc + targetMinUtc * 60000;
  }

  function updateReadouts() {
    const city = CITIES[state.cityIdx];
    const utc = effectiveUtcMs();
    const astro = sunAndMoon(utc);
    const localTime = formatTimeInZone(utc, city.tz);

    if (state.simMinute < 0) {
      const [hh, mm] = localTime.split(":").map(Number);
      if (!Number.isNaN(hh) && !Number.isNaN(mm)) {
        scrub.value = String(hh * 60 + mm);
      }
      scrubLabel.textContent = localTime + " live";
      hudStatus.textContent = "Live · " + localTime;
      hudDot.classList.remove("is-sim");
      liveBtn.textContent = "Live";
      liveBtn.setAttribute("aria-pressed", "true");
    } else {
      const hh = String(Math.floor(state.simMinute / 60)).padStart(2, "0");
      const mm = String(state.simMinute % 60).padStart(2, "0");
      scrubLabel.textContent = hh + ":" + mm + " sim";
      hudStatus.textContent = "Preview · " + hh + ":" + mm;
      hudDot.classList.add("is-sim");
      liveBtn.textContent = "Reset";
      liveBtn.setAttribute("aria-pressed", "false");
    }

    hudCity.textContent = city.name;
    hudCoords.textContent = formatCoord(city.lat, "N", "S") + " · " + formatCoord(city.lon, "E", "W");

    if (telSun) telSun.textContent = formatCoord(astro.subLat, "N", "S") + ", " + formatCoord(astro.subLon, "E", "W");
    if (telMoon) telMoon.textContent = Math.round(astro.moonIllum * 100) + "% lit";
    if (telMoonPhase) telMoonPhase.textContent = astro.moonPhase;
    if (telClock) telClock.textContent = localTime;
    if (telZone) telZone.textContent = city.name + " · " + (state.simMinute < 0 ? "real time" : "preview clock");

    return astro;
  }

  function setMode(m) {
    state.mode = m;
    modeBtns.forEach((b) => b.setAttribute("aria-pressed", String(b.dataset.mode === m)));
    if (m !== "lock") state.unlockActive = false;
    scheduleFrame();
  }

  citySelect.addEventListener("change", () => {
    state.cityIdx = Number(citySelect.value);
    const city = CITIES[state.cityIdx];
    state.targetLat = city.lat;
    state.targetLon = city.lon;
    updateReadouts();
    scheduleFrame();
  });

  modeBtns.forEach((btn) => {
    btn.addEventListener("click", () => {
      state.unlockActive = false;
      setMode(btn.dataset.mode);
    });
  });

  orbitBtn.addEventListener("click", () => {
    state.orbit = !state.orbit;
    orbitBtn.setAttribute("aria-pressed", String(state.orbit));
    scheduleFrame();
  });

  auroraBtn.addEventListener("click", () => {
    state.aurora = !state.aurora;
    auroraBtn.setAttribute("aria-pressed", String(state.aurora));
    scheduleFrame();
  });

  scrub.addEventListener("input", () => {
    state.simMinute = Number(scrub.value);
    if (state.mode !== "home") setMode("home");
    updateReadouts();
    scheduleFrame();
  });

  liveBtn.addEventListener("click", () => {
    state.simMinute = -1;
    updateReadouts();
    scheduleFrame();
  });

  unlockBtn.addEventListener("click", () => {
    setMode("lock");
    state.unlockActive = true;
    state.unlockStart = performance.now();
    scheduleFrame();
  });

  // Pointer drag-to-rotate
  canvas.addEventListener("pointerdown", (e) => {
    state.dragging = true;
    state.dragX = e.clientX;
    state.dragY = e.clientY;
    canvas.setPointerCapture(e.pointerId);
  });
  canvas.addEventListener("pointermove", (e) => {
    if (!state.dragging) return;
    const dx = e.clientX - state.dragX;
    const dy = e.clientY - state.dragY;
    state.dragX = e.clientX;
    state.dragY = e.clientY;
    state.targetLon = ((state.targetLon - dx * 0.42 + 540) % 360) - 180;
    state.targetLat = Math.max(-75, Math.min(75, state.targetLat + dy * 0.35));
    state.lon = state.targetLon;
    state.lat = state.targetLat;
    scheduleFrame();
  });
  const endDrag = () => { state.dragging = false; };
  canvas.addEventListener("pointerup", endDrag);
  canvas.addEventListener("pointercancel", endDrag);

  // WebGL Renderer
  const gl = canvas.getContext("webgl", { alpha: true, antialias: true, powerPreference: "default" }) ||
             canvas.getContext("experimental-webgl", { alpha: true, antialias: true });

  let program = null;
  let uniforms = {};
  let texturesReady = 0;

  const VERT_SRC = `
    attribute vec2 aPos;
    varying vec2 vUv;
    void main() {
      vUv = aPos * 0.5 + 0.5;
      gl_Position = vec4(aPos, 0.0, 1.0);
    }
  `;

  const FRAG_SRC = `
    precision highp float;
    varying vec2 vUv;

    uniform vec2 uRes;
    uniform vec3 uCamLatLonZoom;
    uniform vec3 uSunDir;
    uniform float uTime;
    uniform float uMode;      // 0 = home, 1 = lock (First light), 2 = aod
    uniform float uFill;      // 0..1 unlock color fill
    uniform float uAurora;    // 0..1
    uniform float uTexReady;  // 0..1 blend from procedural fallback to NASA textures

    uniform sampler2D uDayMap;
    uniform sampler2D uNightMap;
    uniform sampler2D uCloudMap;

    const float PI = 3.14159265359;

    float hash(vec2 p) {
      return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
    }

    float noise(vec2 p) {
      vec2 i = floor(p);
      vec2 f = fract(p);
      vec2 u = f * f * (3.0 - 2.0 * f);
      return mix(
        mix(hash(i + vec2(0.0, 0.0)), hash(i + vec2(1.0, 0.0)), u.x),
        mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), u.x),
        u.y
      );
    }

    vec3 rotateY(vec3 p, float a) {
      float c = cos(a), s = sin(a);
      return vec3(c * p.x + s * p.z, p.y, -s * p.x + c * p.z);
    }

    vec3 rotateX(vec3 p, float a) {
      float c = cos(a), s = sin(a);
      return vec3(p.x, c * p.y - s * p.z, s * p.y + c * p.z);
    }

    vec3 starField(vec2 p) {
      vec3 col = vec3(0.0);
      for (int layer = 0; layer < 2; layer++) {
        float scale = layer == 0 ? 38.0 : 72.0;
        vec2 g = p * scale;
        vec2 id = floor(g);
        vec2 f = fract(g) - 0.5;
        float h = hash(id + float(layer) * 19.3);
        if (h > 0.965) {
          vec2 off = (vec2(hash(id + 3.1), hash(id + 7.7)) - 0.5) * 0.65;
          float d = length(f - off);
          float bright = smoothstep(0.085, 0.0, d) * smoothstep(0.965, 1.0, h);
          vec3 tint = mix(vec3(0.76, 0.86, 1.0), vec3(1.0, 0.92, 0.8), hash(id + 12.1));
          col += tint * bright * (layer == 0 ? 0.85 : 0.55);
        }
      }
      return col;
    }

    void main() {
      vec2 p = (gl_FragCoord.xy - 0.5 * uRes) / min(uRes.x, uRes.y);
      float baseRadius = 0.365 * uCamLatLonZoom.z;
      vec2 q = p / baseRadius;
      float r2 = dot(q, q);

      // Background space + catalog-inspired stars
      float aodFactor = clamp(uMode - 1.0, 0.0, 1.0);
      vec3 bg = starField(p + vec2(uCamLatLonZoom.y * 0.0005, uCamLatLonZoom.x * 0.0005)) * (1.0 - aodFactor * 0.92);
      // Soft atmospheric corona halo outside disk
      float r = sqrt(max(r2, 0.0));
      float outerHalo = exp(-max(r - 0.99, 0.0) * 11.0) * smoothstep(0.94, 1.0, r);
      vec3 haloColor = mix(vec3(0.24, 0.54, 0.96), vec3(0.55, 0.78, 1.0), aodFactor * 0.5);
      float haloStrength = mix(0.42, 0.16, aodFactor);
      if (uMode > 0.5 && uMode < 1.5) {
        haloStrength = mix(0.28, 0.42, uFill);
      }

      if (r2 > 1.0) {
        vec3 spaceCol = bg + haloColor * outerHalo * haloStrength;
        gl_FragColor = vec4(spaceCol, 1.0);
        return;
      }

      float z = sqrt(1.0 - r2);
      vec3 viewN = normalize(vec3(q.x, q.y, z));
      float fresnel = pow(1.0 - max(viewN.z, 0.0), 3.6);

      // Transform view normal into Earth-fixed coordinates centered on target lat/lon
      float latRad = uCamLatLonZoom.x * PI / 180.0;
      float lonRad = uCamLatLonZoom.y * PI / 180.0;
      vec3 n = rotateX(viewN, -latRad);
      n = rotateY(n, lonRad);

      // Equirectangular UV matching month*.jpg, night.jpg, clouds.jpg
      float lon = atan(n.x, n.z);
      float lat = asin(clamp(n.y, -1.0, 1.0));
      vec2 eq = vec2(lon / (2.0 * PI) + 0.5, 0.5 - lat / PI);

      // Sample textures with procedural ocean/land hint before images load
      vec3 texDay = texture2D(uDayMap, eq).rgb;
      float texNight = texture2D(uNightMap, eq).r;
      float texCloud = texture2D(uCloudMap, vec2(fract(eq.x + uTime * 0.0018), eq.y)).r;

      float procLand = smoothstep(0.49, 0.56, noise(vec2(lon * 2.2, lat * 2.2)) * 0.65 + noise(vec2(lon * 6.0, lat * 6.0)) * 0.35);
      vec3 procDay = mix(vec3(0.05, 0.16, 0.36), vec3(0.16, 0.32, 0.22), procLand);
      vec3 albedo = mix(procDay, texDay, uTexReady);
      float cloud = mix(0.0, texCloud, uTexReady);
      float nightLights = mix(0.0, pow(texNight, 1.15), uTexReady);

      // Solar lighting in Earth-fixed space
      float ndl = dot(n, normalize(uSunDir));
      float sunMask = smoothstep(-0.14, 0.20, ndl);
      float twilight = exp(-pow((ndl + 0.02) / 0.13, 2.0));

      // Subtle ocean glint specular
      bool isWater = (albedo.b > albedo.r * 1.12) && (albedo.b > albedo.g * 0.96);
      vec3 camDirEarth = rotateY(rotateX(vec3(0.0, 0.0, 1.0), -latRad), lonRad);
      vec3 halfVec = normalize(normalize(uSunDir) + camDirEarth);
      float spec = pow(max(dot(n, halfVec), 0.0), 42.0) * (isWater ? 0.42 : 0.05) * (1.0 - cloud * 0.85) * sunMask;

      // Cloud shading & soft shadow tint
      vec3 dayCol = albedo * (0.04 + 1.24 * max(ndl, 0.0));
      dayCol = mix(dayCol, vec3(0.95, 0.97, 1.0) * (0.08 + 1.05 * max(ndl, 0.0)), cloud * 0.78);
      dayCol += vec3(0.96, 0.98, 1.0) * spec;

      // Warm terminator tint
      dayCol += vec3(0.95, 0.48, 0.22) * twilight * 0.09 * (1.0 - cloud * 0.3);

      // Night lights filtered softly through clouds (amber Black Marble)
      vec3 cityCol = vec3(1.0, 0.72, 0.36) * nightLights * (1.0 - sunMask) * (1.0 - cloud * 0.62) * 1.45;
      vec3 earthCol = dayCol + cityCol;

      // Optional aurora oval (emerald-cyan silky curtains near +/- 66° geomagnetic latitude)
      float absLat = abs(lat * 180.0 / PI);
      float oval = exp(-pow((absLat - 67.0) / 6.4, 2.0));
      float waveA = noise(vec2(lon * 11.0 + uTime * 0.06, lat * 6.0 - uTime * 0.04));
      float waveB = noise(vec2(lon * 26.0 - uTime * 0.09, lat * 12.0 + uTime * 0.03));
      float ribbon = mix(waveA, waveB, 0.45);
      float curtain = smoothstep(0.26, 0.86, ribbon) * oval;
      vec3 auroraCol = mix(vec3(0.14, 0.86, 0.56), vec3(0.36, 0.78, 0.96), clamp((absLat - 63.0) / 10.0, 0.0, 1.0));
      earthCol += auroraCol * curtain * uAurora * (1.0 - sunMask * 0.68) * 0.66;

      // Fresnel blue atmospheric rim
      vec3 atmoRim = vec3(0.42, 0.72, 1.0) * fresnel * (0.28 + 0.72 * sunMask);
      earthCol += atmoRim;

      // Compose Home / Lock (First light) / AOD (Living Earth)
      float rimLine = smoothstep(0.945, 0.985, r) * (1.0 - smoothstep(0.988, 1.003, r));
      float landEdge = 0.0;
      if (uTexReady > 0.5) {
        float eps = 0.0028;
        float bC = texture2D(uDayMap, eq).b - texture2D(uDayMap, eq).r;
        float bX = texture2D(uDayMap, eq + vec2(eps, 0.0)).b - texture2D(uDayMap, eq + vec2(eps, 0.0)).r;
        float bY = texture2D(uDayMap, eq + vec2(0.0, eps)).b - texture2D(uDayMap, eq + vec2(0.0, eps)).r;
        landEdge = clamp((abs(bC - bX) + abs(bC - bY)) * 3.8, 0.0, 1.0);
      }

      // First light silhouette (silver rim + delicate coastal contour)
      vec3 lockCol = vec3(0.015, 0.024, 0.045)
        + vec3(0.68, 0.84, 1.0) * fresnel * 0.42
        + vec3(0.84, 0.92, 1.0) * rimLine * 0.75
        + vec3(0.62, 0.82, 0.98) * landEdge * 0.34;

      // Living Earth AOD (pure black, razor luminous rim, faint city embers)
      vec3 aodCol = vec3(0.0)
        + vec3(1.0, 0.68, 0.32) * nightLights * (1.0 - sunMask) * 0.24
        + vec3(0.62, 0.84, 1.0) * rimLine * 0.78
        + vec3(0.45, 0.72, 1.0) * fresnel * 0.14;

      vec3 outCol;
      if (uMode < 0.5) {
        outCol = earthCol;
      } else if (uMode < 1.5) {
        // First light fill sweep from sunlit limb
        float waveFill = smoothstep(uFill * 1.45 - 0.35, uFill * 1.45 - 0.02, -ndl * 0.5 + 0.5);
        float reveal = uFill <= 0.001 ? 0.0 : clamp(1.0 - waveFill, 0.0, 1.0);
        outCol = mix(lockCol, earthCol, reveal);
      } else {
        outCol = aodCol;
      }

      // Crisp antialiased edge blend
      float alpha = smoothstep(1.003, 0.986, r);
      vec3 finalCol = mix(bg + haloColor * outerHalo * haloStrength, outCol, alpha);
      gl_FragColor = vec4(finalCol, 1.0);
    }
  `;

  function compileShader(type, src) {
    const s = gl.createShader(type);
    gl.shaderSource(s, src);
    gl.compileShader(s);
    if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) {
      console.warn("Shader compile failed:", gl.getShaderInfoLog(s));
      return null;
    }
    return s;
  }

  function loadTexture(unit, url) {
    const tex = gl.createTexture();
    gl.activeTexture(gl.TEXTURE0 + unit);
    gl.bindTexture(gl.TEXTURE_2D, tex);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, 1, 1, 0, gl.RGBA, gl.UNSIGNED_BYTE, new Uint8Array([10, 28, 60, 255]));
    const img = new Image();
    img.crossOrigin = "anonymous";
    img.onload = () => {
      try {
        gl.activeTexture(gl.TEXTURE0 + unit);
        gl.bindTexture(gl.TEXTURE_2D, tex);
        gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, img);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.REPEAT);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
        texturesReady += 1;
        scheduleFrame();
      } catch (err) {
        console.warn("Texture upload skipped:", err);
      }
    };
    img.src = url;
    return tex;
  }

  if (gl) {
    const vs = compileShader(gl.VERTEX_SHADER, VERT_SRC);
    const fs = compileShader(gl.FRAGMENT_SHADER, FRAG_SRC);
    if (vs && fs) {
      program = gl.createProgram();
      gl.attachShader(program, vs);
      gl.attachShader(program, fs);
      gl.linkProgram(program);
      if (gl.getProgramParameter(program, gl.LINK_STATUS)) {
        gl.useProgram(program);
        const buf = gl.createBuffer();
        gl.bindBuffer(gl.ARRAY_BUFFER, buf);
        gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 1, -1, -1, 1, 1, 1]), gl.STATIC_DRAW);
        const pos = gl.getAttribLocation(program, "aPos");
        gl.enableVertexAttribArray(pos);
        gl.vertexAttribPointer(pos, 2, gl.FLOAT, false, 0, 0);

        uniforms = {
          res: gl.getUniformLocation(program, "uRes"),
          cam: gl.getUniformLocation(program, "uCamLatLonZoom"),
          sun: gl.getUniformLocation(program, "uSunDir"),
          time: gl.getUniformLocation(program, "uTime"),
          mode: gl.getUniformLocation(program, "uMode"),
          fill: gl.getUniformLocation(program, "uFill"),
          aurora: gl.getUniformLocation(program, "uAurora"),
          texReady: gl.getUniformLocation(program, "uTexReady"),
          day: gl.getUniformLocation(program, "uDayMap"),
          night: gl.getUniformLocation(program, "uNightMap"),
          cloud: gl.getUniformLocation(program, "uCloudMap")
        };

        gl.uniform1i(uniforms.day, 0);
        gl.uniform1i(uniforms.night, 1);
        gl.uniform1i(uniforms.cloud, 2);

        loadTexture(0, "assets/earth-day.jpg");
        loadTexture(1, "assets/earth-night.jpg");
        loadTexture(2, "assets/earth-clouds.jpg");
      } else {
        program = null;
      }
    }
  }

  function resize() {
    const rect = canvas.getBoundingClientRect();
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    const w = Math.max(1, Math.round(rect.width * dpr));
    const h = Math.max(1, Math.round(rect.height * dpr));
    if (canvas.width !== w || canvas.height !== h) {
      canvas.width = w;
      canvas.height = h;
    }
  }

  let rafId = 0;
  let lastTs = performance.now();

  function renderFrame(ts) {
    rafId = 0;
    const dt = Math.min(0.05, (ts - lastTs) / 1000);
    lastTs = ts;

    resize();
    const astro = updateReadouts();

    // Smooth camera lerp to selected city
    let dLon = ((state.targetLon - state.lon + 540) % 360) - 180;
    state.lon = ((state.lon + dLon * Math.min(1, dt * 6.0) + 540) % 360) - 180;
    state.lat += (state.targetLat - state.lat) * Math.min(1, dt * 6.0);

    // Optional slow Orbit
    if (state.orbit && !state.dragging && !prefersReducedMotion) {
      state.targetLon = ((state.targetLon + dt * 9.0 + 540) % 360) - 180;
      state.lon = state.targetLon;
    }

    // Unlock transition (1,800 ms color fill, 2,800 ms zoom)
    let fill = 0;
    let zoom = 1.0;
    if (state.mode === "lock") {
      zoom = 0.88;
      if (state.unlockActive) {
        const elapsed = ts - state.unlockStart;
        const fillT = Math.min(1, elapsed / FILL_MS);
        const zoomT = Math.min(1, elapsed / FIRST_LIGHT_ZOOM_MS);
        fill = 1 - Math.pow(1 - fillT, 3);
        zoom = 0.88 + 0.12 * (1 - Math.pow(1 - zoomT, 3));
        if (elapsed >= FIRST_LIGHT_ZOOM_MS) {
          state.unlockActive = false;
          setMode("home");
          return;
        }
      }
    } else if (state.mode === "aod") {
      zoom = 0.94;
    }

    if (program && gl) {
      gl.viewport(0, 0, canvas.width, canvas.height);
      const sLat = astro.subLat * DEG;
      const sLon = astro.subLon * DEG;
      const sunX = Math.cos(sLat) * Math.sin(sLon);
      const sunY = Math.sin(sLat);
      const sunZ = Math.cos(sLat) * Math.cos(sLon);

      gl.uniform2f(uniforms.res, canvas.width, canvas.height);
      gl.uniform3f(uniforms.cam, state.lat, state.lon, zoom);
      gl.uniform3f(uniforms.sun, sunX, sunY, sunZ);
      gl.uniform1f(uniforms.time, ts * 0.001);
      gl.uniform1f(uniforms.mode, state.mode === "home" ? 0 : state.mode === "lock" ? 1 : 2);
      gl.uniform1f(uniforms.fill, fill);
      gl.uniform1f(uniforms.aurora, state.aurora ? 1 : 0);
      gl.uniform1f(uniforms.texReady, texturesReady >= 3 ? 1 : 0);
      gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);
    } else {
      // Minimal 2D canvas fallback if WebGL is unavailable
      const ctx = canvas.getContext("2d");
      if (ctx) {
        const w = canvas.width, h = canvas.height, r = Math.min(w, h) * 0.36 * zoom;
        ctx.clearRect(0, 0, w, h);
        const grad = ctx.createRadialGradient(w * 0.42, h * 0.38, r * 0.1, w * 0.5, h * 0.5, r);
        grad.addColorStop(0, state.mode === "aod" ? "#050911" : "#25589c");
        grad.addColorStop(0.85, "#061124");
        grad.addColorStop(1, "#6fb6ff");
        ctx.beginPath();
        ctx.arc(w / 2, h / 2, r, 0, Math.PI * 2);
        ctx.fillStyle = grad;
        ctx.fill();
      }
    }

    const settling = Math.abs(dLon) > 0.05 || Math.abs(state.targetLat - state.lat) > 0.05;
    if (state.inView && state.tabVisible && (state.orbit || state.unlockActive || settling || state.aurora)) {
      if (!prefersReducedMotion || state.unlockActive || settling) {
        rafId = requestAnimationFrame(renderFrame);
      }
    }
  }

  function scheduleFrame() {
    if (!rafId && state.tabVisible) {
      rafId = requestAnimationFrame(renderFrame);
    }
  }

  window.addEventListener("resize", scheduleFrame);
  document.addEventListener("visibilitychange", () => {
    state.tabVisible = !document.hidden;
    if (state.tabVisible) scheduleFrame();
  });

  if ("IntersectionObserver" in window) {
    const io = new IntersectionObserver((entries) => {
      state.inView = entries[0].isIntersecting;
      if (state.inView) scheduleFrame();
    }, { threshold: 0.05 });
    io.observe(canvas);
  }

  // Initial draw + gentle 1-minute live clock sync
  updateReadouts();
  scheduleFrame();
  setInterval(() => {
    if (state.simMinute < 0 && state.tabVisible) {
      updateReadouts();
      scheduleFrame();
    }
  }, 60000);
})();
