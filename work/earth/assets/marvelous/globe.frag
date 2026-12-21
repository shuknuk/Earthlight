#version 300 es
precision highp float;
uniform vec2 resolution, center, sun;
uniform sampler2D dayMap, nightMap, clouds, storms;
uniform float clock, stormEnabled, zoom, ambient;
out vec4 color;
const float PI = 3.14159265;

float hash(vec2 cell) {
    vec3 a=fract(cell.xyx*vec3(.1031,.1030,.0973));
    a+=dot(a,a.yzx+33.33);
    return fract((a.x+a.y)*a.z);
}
// Stable positions in screen space, independent of camera and launcher motion.
vec3 stars(vec2 pos, float cells, float size, float cutoff) {
    vec2 grid=pos*cells;
    vec2 id=floor(grid);
    float seed=hash(id);
    if(seed<cutoff) return vec3(0.);
    vec2 jitter=vec2(hash(id+23.),hash(id-17.))-.5;
    vec2 delta=(fract(grid)-.5-.68*jitter)/(cells*size);
    float d2=dot(delta,delta);
    float magnitude=(seed-cutoff)/(1.-cutoff);
    vec3 tint=mix(vec3(.55,.74,1.),vec3(1.,.87,.72),hash(id+49.));
    return tint*(.29+.71*magnitude*magnitude)*(exp(-d2)+.085*exp(-.095*d2));
}
void main(){
    float width=min(resolution.x,resolution.y);
    float radius=width*mix(mix(.385,.535,zoom),.47,ambient);
    vec2 p=(gl_FragCoord.xy-.5*resolution)/radius;
    float r=length(p);
    float edge=1.2/radius;
    float sl=sin(center.y), cl=cos(center.y);
    float d=sun.x-center.x;
    vec3 s=vec3(sin(d)*cos(sun.y),sin(sun.y),cos(d)*cos(sun.y));
    vec3 view=vec3(0.,sl,cl);
    vec3 up=vec3(0.,cl,-sl);
    vec3 plane=p.x*vec3(1.,0.,0.)+p.y*up;
    float phase=dot(plane,s);
    float arc=.28+.72*smoothstep(-.7,.85,phase);
    float band=abs(r-1.);
    vec3 ring=vec3(.26,.52,.85)*arc*(.67*exp(-band*310.)+.12*exp(-band*65.));
    if(ambient>.999){ color=vec4(ring,1.);return; }
    float outside=max(0.,r-1.);
    vec3 air=mix(vec3(.02,.059,.16),vec3(.22,.61,1.),smoothstep(-.24,.48,phase));
    air+=vec3(.73,.21,.035)*exp(-abs(phase+.04)*10.);
    vec3 sky=air*(.64*exp(-outside*145.)+.15*exp(-outside*44.));
    if(r>1.) {
        vec2 pos=(gl_FragCoord.xy-.5*resolution)/width;
        sky+=stars(pos,36.,.00145,.85)+stars(pos,13.,.00245,.82);
    }
    if(r>1.+edge){color=vec4(mix(sky,ring,ambient),1.);return;}

    // Intersect the camera ray with the unit sphere at a finite distance.
    float dist=mix(4.6,3.0,zoom);
    vec3 ray=normalize(plane-view*sqrt(dist*dist-1.));
    float b=-dist*dot(ray,view);
    vec3 n=normalize(dist*view+ray*(b-sqrt(max(0.,b*b-dist*dist+1.))));
    float mu=dot(n,s);
    float facing=max(0.,dot(n,-ray));
    float daylight=smoothstep(-.12,.145,mu);
    float twilight=exp(-abs(mu+.028)*18.);
    vec2 uv=vec2(.5+(center.x+atan(n.x,n.z))/(2.*PI),.5-asin(clamp(n.y,-1.,1.))/PI);
    vec3 base=texture(dayMap,uv).rgb;
    float water=smoothstep(.012,.09,base.b-base.r);
    base=mix(base*vec3(.92,1.03,.95),vec3(.008,.049,.109)+base*.31,water);
    float density=texture(clouds,uv).r;
    float cloud=pow(density,2.3)*(1.-.55*smoothstep(.66,.94,abs(n.y)));
    vec3 displaced=normalize(n+s*.006);
    vec2 shadowUV=vec2(.5+(center.x+atan(displaced.x,displaced.z))/(2.*PI),.5-asin(clamp(displaced.y,-1.,1.))/PI);
    float shadow=texture(clouds,shadowUV).r;
    float irradiance=sqrt(max(0.,mu));
    vec3 day=base*(.34+1.15*irradiance)*(1.-shadow*shadow*.31);
    float glint=max(dot(reflect(-s,n),-ray),0.);
    day+=water*(.28*pow(glint,22.)+.7*pow(glint,128.))*vec3(1.,.84,.59);
    vec3 vapor=mix(vec3(.6,.45,.41),vec3(.98,.99,1.),smoothstep(0.,.25,mu));
    day=mix(day,vapor*(.29+.72*irradiance),cloud*.84);
    float light=texture(nightMap,uv).r;
    float halo=textureLod(nightMap,uv,2.6).r;
    vec3 night=vec3(.002,.005,.014)+base*.056+cloud*vec3(.024,.038,.067);
    night+=(1.-.68*cloud)*(vec3(1.,.70,.36)*pow(light,.72)*1.65+vec3(.64,.26,.06)*halo);
    // Integrate the density field across nearby cells to avoid hard square flashes.
    float activity=textureLod(storms,uv,2.2).a;
    float pulse=pow(max(0.,sin(clock*1.884956+4.*sin(uv.x*35.+uv.y*17.))),16.);
    night+=stormEnabled*min(1.,activity*3.)*pulse*cloud*vec3(.19,.24,.36);
    vec3 surface=mix(night,day,daylight);
    surface+=vec3(.15,.043,.012)*twilight*(.22+cloud);
    surface+=air*(.67*exp(-facing*10.)+.16*pow(1.-facing,2.));
    color=vec4(mix(mix(surface,sky,smoothstep(1.-edge,1.+edge,r)),ring,ambient),1.);
}
