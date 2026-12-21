#version 300 es
precision highp float;
uniform vec2 resolution, center, sun;
uniform sampler2D dayMap, nightMap, clouds, storms;
uniform float clock, stormEnabled;
out vec4 color;
const float PI = 3.14159265;
void main(){
    vec2 p = (gl_FragCoord.xy - .5*resolution)/(.452*min(resolution.x,resolution.y));
    float r = length(p);
    float z = sqrt(max(0.,1.-r*r));
    float sl = sin(center.y), cl = cos(center.y);
    vec3 n = vec3(p.x, p.y*cl+z*sl, z*cl-p.y*sl);
    float d = sun.x-center.x;
    vec3 s = vec3(sin(d)*cos(sun.y),sin(sun.y),cos(d)*cos(sun.y));
    float mu = dot(n,s);
    float daylight = smoothstep(-.115,.18,mu);
    float sunset = exp(-abs(mu+.01)*13.);
    vec3 air = mix(vec3(.035,.11,.29),vec3(.23,.65,1.),smoothstep(-.23,.32,mu))
              + sunset*vec3(.94,.31,.035);
    float rim = exp(-max(r-1.,0.)*104.);
    vec3 sky = air*(.84*rim+.095*pow(rim,.24));
    if(r>1.002){color=vec4(sky,1.);return;}
    vec2 uv = vec2(.5+(center.x+atan(n.x,n.z))/(2.*PI),.5-asin(clamp(n.y,-1.,1.))/PI);
    vec3 base = texture(dayMap,uv).rgb;
    float water = smoothstep(.01,.095,base.b-base.r);
    base = mix(base, vec3(.018,.106,.206)+base*.39,water);
    float cloud = smoothstep(.08,1.,texture(clouds,uv).r);
    float shadow = texture(clouds,uv+vec2(.0014,-.0007)).r;
    vec3 day = base*(.46+.84*sqrt(max(mu,0.)))*(1.-shadow*.28);
    day += water*pow(max(dot(reflect(-s,n),vec3(0.,sl,cl)),0.),32.)*vec3(.58,.49,.39);
    day = mix(day,vec3(.95,.976,1.)*(.50+.48*sqrt(max(mu,0.))),cloud*.70);
    float light = texture(nightMap,uv).r;
    float halo = textureLod(nightMap,uv,3.).r;
    vec3 night = vec3(.005,.015,.037)+base*.084+cloud*vec3(.052,.076,.11);
    night += (1.-.58*cloud)*(vec3(1.,.62,.23)*pow(light,.60)*1.56+vec3(.67,.29,.06)*halo);
    float density = texture(storms,uv).a * stormEnabled;
    float flash = pow(max(0.,sin(clock*3.+dot(floor(uv*64.),vec2(4.,7.)))),12.);
    vec3 surface = mix(night,day,daylight);
    surface += density*(.10+flash)*vec3(.55,.69,1.);
    surface += air*(.78*exp(-z*8.)+.14*pow(1.-z,2.))+sunset*vec3(.17,.044,.008);
    color = vec4(mix(surface,sky,smoothstep(.998,1.002,r)),1.);
}
