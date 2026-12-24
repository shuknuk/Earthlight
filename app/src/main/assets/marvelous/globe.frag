#version 300 es
precision highp float;

uniform vec2 resolution, origin, center, sun, aodShift;
uniform sampler2D dayMap, nightMap, clouds, storms, terrain, sunlight, ovation, previousClouds, motionField;
uniform highp sampler2D countryMask, nextMonth, starMap, luna;
uniform vec3 moon; // sublunar longitude, declination, distance in Earth radii
uniform vec2 skyAngles; // Greenwich sidereal angle and Julian centuries
uniform float season;
uniform float traceOn, reveal;
uniform float infrared, auroraOn, flowOn, cloudMix, cloudClock;
uniform float clock, stormEnabled, zoom, ambient, localHour, aodStyle;
out vec4 color;

const float PI = 3.14159265;
const float R_EARTH = 1.0;
const float R_ATMOS = 1.036;
const vec3 BETA_R = vec3(5.8, 13.5, 33.1) * 1.12;
const vec3 BETA_OZONE = vec3(3.2, 3.5, 0.4) * 1.05;
const float BETA_M = 3.8;

vec3 toLinear(vec3 c) { return pow(max(c, vec3(0.0)), vec3(2.2)); }
vec3 toSrgb(vec3 c)   { return pow(max(c, vec3(0.0)), vec3(1.0 / 2.2)); }

vec3 acesFilm(vec3 x) {
    const float a = 2.51, b = 0.03, c = 2.43, d = 0.59, e = 0.14;
    return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
}

float hash13(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

float vnoise3(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float n000 = hash13(i + vec3(0,0,0)), n100 = hash13(i + vec3(1,0,0));
    float n010 = hash13(i + vec3(0,1,0)), n110 = hash13(i + vec3(1,1,0));
    float n001 = hash13(i + vec3(0,0,1)), n101 = hash13(i + vec3(1,0,1));
    float n011 = hash13(i + vec3(0,1,1)), n111 = hash13(i + vec3(1,1,1));
    return mix(mix(mix(n000, n100, f.x), mix(n010, n110, f.x), f.y),
               mix(mix(n001, n101, f.x), mix(n011, n111, f.x), f.y), f.z);
}

float fbm3(vec3 p) {
    float v = 0.0, a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * vnoise3(p);
        p = p * 2.07 + vec3(13.1, 7.7, 5.3);
        a *= 0.5;
    }
    return v;
}

// Rotate local east/north/meridian rays into the HYG J2000 frame.
// Inverse precession to first order, using the same sidereal clock as the Sun.
vec3 catalogRay(vec3 ray) {
    float t=skyAngles.y;
    float a=center.x+skyAngles.x-.022361*t;
    vec3 q=vec3(ray.z*cos(a)-ray.x*sin(a),ray.z*sin(a)+ray.x*cos(a),ray.y);
    float b=.009717*t;
    return vec3(q.x*cos(b)+q.z*sin(b),q.y,q.z*cos(b)-q.x*sin(b));
}

vec3 lunarDisk(vec3 sky, vec3 ro, vec3 rd, vec3 lm, vec3 s, float pixel) {
    vec3 offset=lm-ro;
    if (dot(offset,rd)<0.) return sky;
    // Cross product remains accurate for a tiny disk at ~60 Earth radii.
    vec3 impact=cross(rd,cross(rd,offset))/.2724;
    float r=length(impact);
    float edge=clamp(pixel*length(offset)/.2724,.012,.45);
    if (r>1.+edge) return sky;
    vec3 n=normalize(impact-rd*sqrt(max(0.,1.-r*r)));
    vec3 face=-normalize(lm);
    // Approximate fixed lunar pole, near side faces Earth (no libration).
    float pole=4.71239-skyAngles.x-center.x;
    vec3 north=vec3(.398*sin(pole),.917,.398*cos(pole));
    vec3 east=normalize(cross(north,face));
    north=cross(face,east);
    vec2 coord=vec2(.5+atan(dot(n,east),dot(n,face))/(2.*PI),
                    .5-asin(clamp(dot(n,north),-1.,1.))/PI);
    vec3 rock=textureLod(luna,coord,max(0.,log2(edge*70.))).rgb;
    float lit=max(0.,dot(n,s));
    float earthshine=.014*max(0.,dot(face,n))*(.5-.5*dot(face,s));
    vec3 light=vec3(1.,.965,.89)*1.65*lit/(lit+max(.02,-dot(n,rd)))+
               vec3(.52,.71,1.)*earthshine;
    return mix(sky,rock*light,1.-smoothstep(1.-edge,1.+edge,r));
}

vec3 milkyWay(vec3 dir, float nightExposure) {
    vec3 galNormal = vec3(-.867666,-.198076,.455984);
    float planeDist = dot(dir, galNormal);
    float band = exp(-planeDist * planeDist * 42.0);
    float core = smoothstep(-0.1, 0.9, dot(dir, vec3(-.054876,-.873437,-.483835)));
    float fineCloud = fbm3(dir * 16.0);
    float broadCloud = fbm3(dir * 5.5);
    float rift = smoothstep(0.46, 0.72, fbm3(dir * 19.0 + 4.2));
    vec3 glow = mix(vec3(0.014, 0.022, 0.045), vec3(0.042, 0.038, 0.044), core);
    float structure = band * (0.35 + 0.65 * broadCloud) * (0.55 + 0.45 * fineCloud)
                    * (1.0 - 0.75 * rift * exp(-planeDist * planeDist * 140.0));
    return glow * structure * nightExposure * 0.50;
}

vec2 raySphere(vec3 ro, vec3 rd, float r) {
    float b = dot(ro, rd);
    float c = dot(ro, ro) - r * r;
    float d = b * b - c;
    if (d < 0.0) return vec2(1e6, -1e6);
    float s = sqrt(d);
    return vec2(-b - s, -b + s);
}

vec3 sunTransmittance(vec3 p, vec3 s) {
    // Preintegrated by build_earth_sunlight.py. Sample texel centers at the endpoints.
    float radius = length(p);
    vec2 uv = vec2(.5 + .5 * dot(p, s) / radius, (radius - R_EARTH) / (R_ATMOS - R_EARTH));
    vec2 size = vec2(textureSize(sunlight, 0));
    return textureLod(sunlight, (uv * (size - 1.) + .5) / size, 0.).rgb;
}

vec3 computeAtmosphere(vec3 ro, vec3 rd, vec3 s, float maxDist, out vec3 transmittance) {
    vec2 hit = raySphere(ro, rd, R_ATMOS);
    float t0 = max(0.0, hit.x);
    float t1 = min(maxDist, hit.y);
    if (t1 <= t0) { transmittance = vec3(1.0); return vec3(0.0); }

    const int STEPS = 7;
    float dt = (t1 - t0) / float(STEPS);
    float cosTheta = dot(rd, s);
    float phaseR = 0.059683 * (1.0 + cosTheta * cosTheta);
    float g = 0.76;
    float phaseM = 0.119366 * (1.0 - g * g) / (2.0 + g * g) * (1.0 + cosTheta * cosTheta)
                 / pow(max(0.001, 1.0 + g * g - 2.0 * g * cosTheta), 1.5);

    vec3 scatter = vec3(0.0);
    float camOdR = 0.0, camOdM = 0.0, camOdO = 0.0;
    for (int i = 0; i < STEPS; i++) {
        vec3 sp = ro + rd * (t0 + (float(i) + 0.5) * dt);
        float h = clamp((length(sp) - R_EARTH) / (R_ATMOS - R_EARTH), 0.0, 2.0);
        float dR = exp(-h * 4.8) * dt;
        float dM = exp(-h * 11.0) * dt;
        float dO = max(0.0, 1.0 - abs(h - 0.35) / 0.25) * dt;
        camOdR += dR; camOdM += dM; camOdO += dO;

        vec3 trSun = sunTransmittance(sp, s);
        vec3 trCam = exp(-(BETA_R * camOdR + BETA_M * camOdM + BETA_OZONE * camOdO));
        vec3 inScatter = (BETA_R * phaseR * dR + vec3(BETA_M) * phaseM * dM);
        scatter += trSun * trCam * inScatter;
    }
    transmittance = exp(-(BETA_R * camOdR + BETA_M * camOdM + BETA_OZONE * camOdO));
    return scatter * 3.2;
}

vec2 sphereUV(vec3 n) {
    return vec2(0.5 + (center.x + atan(n.x, n.z)) / (2.0 * PI),
                0.5 - asin(clamp(n.y, -1.0, 1.0)) / PI);
}

// The grid is geographic, sampled at whole degrees including both poles.
// Only the fine folds and color are artistic. A zero or expired forecast emits nothing.
vec3 aurora(vec3 ro, vec3 rd, vec3 sunDir, float stop) {
    if (auroraOn < .5) return vec3(0.);
    vec3 glow=vec3(0.);
    for (int i=0;i<3;i++) {
        float height=float(i)*.5;
        float t=raySphere(ro,rd,1.016+.021*height).x;
        if (t<=0. || t>=stop) continue;
        vec3 n=normalize(ro+t*rd);
        float dark=1.-smoothstep(-.25,.02,dot(n,sunDir));
        if (dark<.001) continue;
        vec2 uv=sphereUV(n);
        float level=textureLod(ovation,vec2(uv.x+.5/360.,(uv.y*180.+.5)/181.),0.).r;
        if(level<.001) continue;
        float angle=uv.x*2.*PI;
        float pulse=sin(2.*PI*clock/60.);
        float fold=vnoise3(vec3(cos(angle)*47.,sin(angle)*47.,uv.y*80.+.45*pulse));
        vec3 tint=mix(vec3(.035,.95,.42),vec3(.49,.14,.88),height*height);
        glow+=tint*dark*level*(.15+.85*fold*fold)*(1.-.72*height)*.86;
    }
    return glow;
}

// A refreshed pair is warped toward a common intermediate position. Between updates
// use small, bounded displacements so the satellite image never drifts off its region.
vec2 velocity(vec2 uv) {
    float lat=(.5-uv.y)*PI;
    float lon=uv.x*2.*PI;
    vec2 drift=vec2(-cos(4.*lat)+.24*sin(5.*lon+lat*12.),.31*sin(6.*lon+9.*lat));
    vec2 measured=(textureLod(motionField,uv,0.).rg*255.-128.)/16.;
    return mix(drift,measured,flowOn)*(1.-smoothstep(1.12,1.48,abs(lat)))/vec2(512.,256.);
}

float densityAt(vec2 uv,vec2 flow) {
    float a=fract(cloudClock), b=fract(a+.5);
    vec2 stepUV=clamp(flow,vec2(-.0035),vec2(.0035));
    float phase=cloudClock*2.*PI+uv.y*13.+.35*sin(uv.x*6.*PI);
    vec2 here=uv+flow*(1.-cloudMix)-stepUV*.68*sin(phase)*cloudMix;
    float fresh=mix(texture(clouds,here-stepUV*(a-.5)).r,
                    texture(clouds,here-stepUV*(b-.5)).r,abs(2.*a-1.));
    if (infrared < .5) return fresh;
    if (cloudMix<1.) fresh=mix(texture(previousClouds,uv-flow*cloudMix).r,fresh,cloudMix);
    // IR brightness is a thermal proxy. Compensate for colder high latitudes
    // and suppress missing data at the geostationary satellites’ polar limits.
    float pole=abs(2.*uv.y-1.);
    float floorIR=.245+.30*smoothstep(.10,.80,pole);
    return smoothstep(floorIR,floorIR+.30,fresh)*(1.-smoothstep(.73,.86,pole));
}

vec3 computeAodRing(vec2 p, float r, vec3 right, vec3 up, vec3 view, vec3 s) {
    vec3 planeAod = p.x * right + p.y * up;
    float phase = dot(planeAod, s);
    vec3 ring;
    float band = abs(r - 1.0);
    if (traceOn < .5) {
        if (aodStyle < 0.5) {
            float halo = mix(0.48, 1.0, smoothstep(-0.7, 0.85, phase));
            return vec3(0.43, 0.74, 1.0) * halo * (0.88 * exp(-band * 210.0) + 0.21 * exp(-band * 53.0));
        }
        float sunFacing = smoothstep(-0.35, 0.85, phase);
        float arc = mix(aodStyle < 1.5 ? 0.16 : 0.52, 1.0, sunFacing);
        float warmTerminator = exp(-pow(abs(phase + 0.05) * 3.5, 2.0));
        vec3 aodTint = mix(vec3(0.38, 0.72, 1.0), vec3(1.0, 0.62, 0.28), warmTerminator * 0.45);
        ring = aodTint * arc * (0.95 * exp(-band * 202.0) + 0.24 * exp(-band * 56.0));
    } else {
        // A narrow optical edge over two smooth falloffs. Keep a complete silhouette
        // even with the sun directly behind the observer or behind the planet.
        float facing = smoothstep(-.65,.85,phase);
        float light = mix(aodStyle < .5 ? .62 : (aodStyle < 1.5 ? .29 : .49),1.,facing);
        vec3 tint = mix(vec3(.32,.52,.79),vec3(.72,.86,1.),facing);
        float core = exp(-band*470.);
        float haze = .26*exp(-band*117.)+.08*exp(-band*39.);
        ring = light*(tint*.96*core + vec3(.22,.49,.88)*haze);
    }
    if (aodStyle > 1.5 && r < 1.0) {
        vec3 nAod = normalize(planeAod + view * sqrt(max(0.0, 1.0 - r * r)));
        float nightOnly = (1.0 - smoothstep(-0.22, 0.05, dot(nAod, s)));
        float cLight = texture(nightMap, sphereUV(nAod)).r;
        ring += vec3(1.0, 0.60, 0.24) * pow(cLight, 1.1) * nightOnly * 0.19 * (1.0 - smoothstep(0.90, 1.0, r));
    }
    return ring;
}

void main() {
    float width = min(resolution.x, resolution.y);
    float portrait = clamp((resolution.y / max(1.0, resolution.x)) - 1.0, 0.0, 1.0);

    // 4-phase orbital framing synced with MarvelousEarth.changingView().
    float dawn = smoothstep(4.5, 5.5, localHour) - smoothstep(9.5, 10.5, localHour);
    float noon = smoothstep(9.5, 10.5, localHour) - smoothstep(16.0, 17.0, localHour);
    float dusk = smoothstep(16.0, 17.0, localHour) - smoothstep(19.5, 20.5, localHour);
    float nightWeight = 1.0 - dawn - noon - dusk;

    float home = clamp((zoom - 0.28) / 0.67, 0.0, 1.0);
    float awake = 1.0 - ambient;
    // Let the globe acquire color before the camera moves out of the silhouette.
    float still = traceOn * (1.-smoothstep(.0,.65,home));
    float travel = awake * (0.40 + 0.60 * home) * (1.-still);

    vec2 screen = (gl_FragCoord.xy - origin - 0.5 * resolution - aodShift * ambient) / width;

    vec2 dawnShift  = vec2(-0.20, -0.11 * portrait);
    vec2 noonShift  = vec2( 0.008, -0.07 * portrait);
    vec2 duskShift  = vec2(-0.07, -0.08 * portrait);
    vec2 nightShift = vec2( 0.00, -0.06 * portrait);
    vec2 baseShift = nightShift * nightWeight + dawnShift * dawn + noonShift * noon + duskShift * dusk;
    vec2 drift = baseShift * travel;

    float closeUp = 0.20 * dawn + 0.056 * noon + 0.045 * dusk;
    float awakeRadius = (mix(0.380, 0.425, home) + closeUp * (0.30 + 0.70 * home)) * mix(0.86, 1.0, portrait);
    float radius = mix(0.492, mix(awakeRadius,.451,still), awake);
    vec2 p = (screen - drift) / radius;
    float r = length(p);

    float sl = sin(center.y), cl = cos(center.y);
    float d = sun.x - center.x;
    vec3 s = normalize(vec3(sin(d) * cos(sun.y), sin(sun.y), cos(d) * cos(sun.y)));
    vec3 view = vec3(0.0, sl, cl);
    vec3 up = vec3(0.0, cl, -sl);
    vec3 right = vec3(1.0, 0.0, 0.0);

    if (ambient > 0.999) {
        color = vec4(computeAodRing(p, r, right, up, view, s), 1.0);
        return;
    }

    float tiltAngle = (0.14 * dawn + 0.08 * dusk) * travel;
    vec3 camForward = normalize(view - up * sin(tiltAngle) + right * (0.06 * dawn * travel));
    vec3 camRight = normalize(cross(up, camForward));
    vec3 camUp = cross(camForward, camRight);

    float dist = mix(4.6, 2.85, zoom) - closeUp * home * 0.75;
    vec3 ro = dist * camForward;
    float sinAlpha = 1.0 / dist;
    float tanAlpha = sinAlpha / sqrt(max(0.001, 1.0 - sinAlpha * sinAlpha));
    vec3 rd = normalize(-camForward + (p.x * camRight + p.y * camUp) * tanAlpha);

    float b = dot(ro, rd);
    float c = dot(ro, ro) - R_EARTH * R_EARTH;
    float disc = b * b - c;
    float pxEdge = 1.3 / (radius * width);
    float planetCov = 1.0 - smoothstep(1.0 - pxEdge, 1.0 + pxEdge, r);
    bool evalPlanet = r < 1.0 + pxEdge;

    float tPlanet = evalPlanet ? (-b - sqrt(max(0.0, disc))) : 20.0;

    vec3 transmittance;
    vec3 atmos = computeAtmosphere(ro, rd, s, evalPlanet ? tPlanet : 20.0, transmittance);

    float daySideScreen = smoothstep(-0.3, 0.5, dot(camForward, s));
    float nightExposure = mix(1.0, 0.22, daySideScreen) * awake;

    float md=moon.x-center.x;
    vec3 lm=moon.z*vec3(sin(md)*cos(moon.y),sin(moon.y),cos(md)*cos(moon.y));
    vec3 spaceBg = vec3(0.0);
    vec3 lockSky = vec3(0.0);
    if (planetCov < 1.) {
        // Anchor the catalog to the final Home projection. Let stars spread just
        // a little on unlock, independently of the much closer globe silhouette.
        vec3 skyRay=rd;
        if (traceOn>.5 && home<1.) {
            vec3 axis=normalize(view-up*sin(.14*dawn+.08*dusk)+right*(.06*dawn));
            vec3 horizontal=normalize(cross(up,axis));
            float range=2.9375-.75*closeUp;
            float scale=(.425+closeUp)*mix(.86,1.,portrait)*sqrt(range*range-1.);
            vec2 xy=(screen*(1.+.055*(1.-home))-baseShift)/scale;
            skyRay=normalize(-axis+xy.x*horizontal+xy.y*cross(axis,horizontal));
        }
        vec3 q=catalogRay(skyRay);
        vec2 uv=vec2(atan(q.y,q.x)/(2.*PI),.5-asin(clamp(q.z,-1.,1.))/PI);
        float pixel=tanAlpha/(radius*width);
        vec3 st=textureLod(starMap,uv,0.).rgb;
        vec3 stars=st*sqrt(st)*(.22+.66*nightExposure);
        vec3 galaxy=milkyWay(q,nightExposure);
        lockSky=stars*.78+galaxy*.25;
        spaceBg=lunarDisk(stars+galaxy,ro,skyRay,lm,s,pixel)*transmittance;
    }

    // Whisper-subtle 557.7nm oxygen limb airglow on the dark horizon.
    float bCross = length(cross(ro, rd));
    float altBand = exp(-pow(abs(bCross - 1.016) / 0.007, 2.0));
    vec3 mpAir = normalize(ro + rd * max(0.0, -b));
    float limbAirglow = altBand * (1.0 - smoothstep(-0.35, 0.05, dot(mpAir, s))) * 0.022 * (1.0 - planetCov);
    vec3 spaceHdr = spaceBg + atmos + vec3(0.16, 0.52, 0.32) * limbAirglow;

    float trace = traceOn * (1.-smoothstep(.72,1.,reveal));
    float border = 0.;
    vec3 planetHdr = spaceHdr;
    if (evalPlanet) {
        vec3 n = normalize(ro + rd * tPlanet);
        vec2 uv = sphereUV(n);
        if (trace>0.) {
            // Continuous, softly antialiased country contour. Suppress far-limb
            // fragments where a few map texels span an entire island.
            vec2 dx=dFdx(uv), dy=dFdy(uv);
            dx.x-=round(dx.x);
            dy.x-=round(dy.x);
            vec2 size=vec2(textureSize(countryMask,0));
            float footprint=max(length(dx*size),length(dy*size));
            float level=clamp(log2(max(footprint,1.))+.92, .92, 3.4);
            float coverage=textureLod(countryMask,uv,level).r;
            float soft=textureLod(countryMask,uv,level+1.5).r;
            border=(3.5*coverage*(1.-coverage)+.50*soft*(1.-soft))*smoothstep(.06,.30,1.-r);
        }
        float mu = dot(n, s);
        float facing = max(0.0, dot(n, -rd));

        vec3 srgbBase = mix(texture(dayMap, uv).rgb, texture(nextMonth, uv).rgb, season);
        vec3 base = toLinear(srgbBase);
        // GMT SRTM15+ terrain slopes, packed by build_earth_terrain.py.
        vec3 relief = texture(terrain, uv).rgb;
        float water = relief.b * (1.0 - smoothstep(0.52, 0.78, srgbBase.r));
        vec2 slope = (relief.rg * 255.0 - 128.0) / 640.0;
        vec3 east = normalize(vec3(n.z, 0.0, -n.x) + vec3(1e-7, 0., 0.));
        vec3 north = cross(n, east);
        vec3 nRelief = normalize(n + (east * slope.x + north * slope.y) * (1.0 - water) * 4.0);

        vec3 oceanAlbedo = mix(vec3(0.002, 0.012, 0.038), vec3(0.005, 0.045, 0.085), smoothstep(0.15, 0.55, srgbBase.b));
        vec3 landAlbedo = base * vec3(0.96, 1.02, 0.94);
        vec3 albedo = mix(landAlbedo, oceanAlbedo, water);

        vec3 sunTr = sunTransmittance(n * 1.002, s);
        float ndl = max(0.0, dot(mix(n, nRelief, 0.65), s));
        float softTerminator = smoothstep(-0.08, 0.06, mu);

        vec2 flow=velocity(uv);
        float cRaw = densityAt(uv,flow);
        float cloud = pow(cRaw, 2.15) * (1.0 - 0.35 * smoothstep(0.72, 0.96, abs(n.y)));
        float cDx = densityAt(uv + vec2(0.0012, 0.0),flow);
        float cDy = densityAt(uv + vec2(0.0, 0.0012),flow);
        vec3 nCloud = normalize(n + (east * (cRaw - cDx) + north * (cDy - cRaw)) * 2.0);
        float cloudNdl = max(0.0, dot(nCloud, s));

        vec3 sTan = s - n * mu;
        vec2 shadowUV = sphereUV(normalize(n + sTan * (0.005 + 0.0035 * (1.0 - max(0.0, mu)))));
        float cloudShadow = pow(densityAt(shadowUV,flow), 2.15);

        vec3 skyAmbient = vec3(0.032, 0.072, 0.160) * smoothstep(-0.22, 0.35, mu);
        vec3 daySurface = albedo * (sunTr * ndl * 3.15 * (1.0 - cloudShadow * 0.62) + skyAmbient);

        vec3 hVec = normalize(s - rd);
        float ndh = max(0.0, dot(n, hVec));
        float fresnel = 0.02 + 0.98 * pow(max(0.0, 1.0 - facing), 5.0);
        float glint = pow(ndh, 46.0) * 0.11 + pow(ndh, 205.0) * 0.35;
        vec3 skyReflect = mix(vec3(0.04, 0.12, 0.28), vec3(0.95, 0.55, 0.28), exp(-max(0.0, mu) * 6.0));
        daySurface += water * (sunTr * glint * 0.92 * (1.0 - cloudShadow * 0.85) + fresnel * skyReflect * 0.35 * smoothstep(-0.1, 0.3, mu));

        float cosViewSun = dot(rd, s);
        float forwardMie = pow(max(0.0, cosViewSun), 6.0) * 0.28;
        vec3 cloudLit = mix(vec3(0.015, 0.032, 0.065), vec3(0.98, 0.97, 0.95), smoothstep(-0.08, 0.15, mu))
                      * (sunTr * (0.20 + 1.05 * cloudNdl + forwardMie) + skyAmbient * 1.2);
        // Blend in perceptual space to keep terrain visible through diffuse cloud veils.
        vec3 dayCombined = mix(sqrt(max(daySurface, vec3(0.0))), sqrt(max(cloudLit, vec3(0.0))), cloud * 0.70);
        dayCombined *= dayCombined;

        float nightMask = (1.0 - smoothstep(-0.18, 0.06, mu));
        float cLight = toLinear(texture(nightMap, uv).rgb).r;
        float cHalo = toLinear(textureLod(nightMap, uv, 2.2).rgb).r;
        vec3 cityColor = mix(vec3(1.0, 0.52, 0.16), vec3(1.0, 0.84, 0.56), smoothstep(0.15, 0.75, cLight));
        vec3 cities = (1.0 - 0.68 * cloud) * (cityColor * pow(cLight, 0.80) * 1.50 + vec3(0.75, 0.32, 0.08) * cHalo * 0.48);
        cities += cloud * (1.0 - cloud * 0.35) * vec3(0.90, 0.45, 0.14) * cHalo * 0.55;

        float activity = textureLod(storms, uv, 2.2).a;
        // Density is regional. Pulse stationary cloud cells independently
        // instead of sweeping a sine wave across the entire storm front.
        vec3 stormLight=vec3(0.);
        if (stormEnabled>.5 && activity>.001 && nightMask>0.) {
            vec2 grid=uv*vec2(128.,64.);
            vec2 cell=floor(grid);
            float seed=hash13(vec3(cell,7.));
            float cycles=4.+floor(seed*6.);
            float t=fract(clock*cycles/60.+hash13(vec3(cell,31.)));
            float pulse=1.-smoothstep(0.,.075,abs(t-.5));
            vec2 offset=fract(grid)-.5;
            float falloff=1.-smoothstep(.08,.50,length(offset));
            stormLight=min(1.,activity*3.)*cloud*falloff*pulse*vec3(.058,.081,.145);
        }

        vec3 nightBase = albedo * 0.015 + vec3(0.006, 0.010, 0.022) * cloud + cities + stormLight;
        // Night-adapted exposure. The disk and the water reflection use the
        // same Moon vector, including surface parallax and horizon clipping.
        vec3 l=normalize(lm-n);
        float altitude=dot(n,l);
        float phase=clamp(.5-.5*dot(l,s),0.,1.);
        float strength=phase*phase*smoothstep(0.,.16,altitude)*pow(60.27/moon.z,2.);
        vec3 halfMoon=normalize(l-rd);
        float glimmer=max(0.,dot(n,halfMoon));
        float spec=(.20*pow(glimmer,110.)+.80*pow(glimmer,590.))*water*(1.-cloud);
        float diffuse=max(0.,dot(nCloud,l))*cloud*.044+max(0.,altitude)*.033;
        nightBase+=vec3(.49,.69,1.)*strength*(diffuse*(albedo+.20)+.089*spec);
        vec3 surface = mix(dayCombined, nightBase, nightMask * (1.0 - softTerminator * 0.35));
        planetHdr = surface * transmittance + atmos;
    }

    vec3 hdr = mix(spaceHdr, planetHdr, planetCov) + aurora(ro,rd,s,tPlanet);
    vec3 finalRgb = toSrgb(acesFilm(hdr * 1.15));

    if (trace>0.) {
        vec2 sunPlane=vec2(dot(s,camRight),dot(s,camUp));
        vec2 direction=(sunPlane+vec2(-.09,.14))/max(.32,length(sunPlane+vec2(-.09,.14)));
        float incidence=dot(p,direction);
        float key=smoothstep(-.76,.96,incidence);
        float edge=abs(r-1.)*radius*width;
        float scale=max(1.,radius*width*.0022);
        float core=exp(-edge/scale);
        float mist=.34*exp(-edge/(4.6*scale))+.11*exp(-edge/(16.*scale));
        vec3 silver=mix(vec3(.42,.61,.83),vec3(.92,.97,1.),key);
        vec3 rim=(.5+.5*key)*(silver*core+vec3(.20,.52,.99)*mist);
        float luma=dot(finalRgb,vec3(.2126,.7152,.0722));
        vec3 ink=vec3(.55,.73,.92)*(.51*border+.055*sqrt(luma)*planetCov);
        ink+=vec3(.06,.12,.21)*pow(min(r,1.),12.)*planetCov*key;

        // The lit horizon brightens first. Keep the contour registered to
        // the surface, letting terrain and city light replace it locally.
        float depth=clamp(.53*(1.-min(r,1.))+.47*(.5-.5*incidence),0.,1.);
        float fill=smoothstep(.025+.42*depth,.56+.39*depth,reveal);
        float edgeLight=4.*fill*(1.-fill)*key;
        vec3 lit=mix(ink,finalRgb,fill);
        lit+=vec3(.028,.053,.082)*edgeLight*(.24+sqrt(luma));
        vec3 sky=mix(toSrgb(acesFilm(lockSky*1.15)),finalRgb,smoothstep(.05,.90,reveal));
        // finalRgb already includes planet coverage. Avoid a dark edge as the
        // last pixels of the outline dissolve into the real atmosphere.
        vec3 painted=mix(sky,lit,planetCov);
        float dissolve=smoothstep(.18,.90,reveal);
        painted+=rim*(1.+.23*edgeLight)*(1.-dissolve);
        finalRgb=mix(finalRgb,painted,trace);
    }

    // Interleaved gradient noise dithering to prevent 8-bit OLED shadow banding.
    float ign = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    finalRgb = clamp(finalRgb + (ign - 0.5) / 255.0 * step(0.002, dot(finalRgb, vec3(1.0))), 0.0, 1.0);

    if (ambient > 0.001) {
        finalRgb = mix(finalRgb, computeAodRing(p, r, right, up, view, s), ambient);
    }

    color = vec4(finalRgb, 1.0);
}
