#version 300 es
precision highp float;
precision highp sampler2DShadow;
in vec3 vColor;
in vec3 vNormal;
in vec3 vWorld;
in vec4 vLight;
uniform vec3 uSun;
uniform vec3 uSunColor;
uniform vec3 uSky;
uniform vec3 uGround;
uniform vec3 uDeep;
uniform float uTired;
uniform sampler2DShadow uShadow;
out vec4 color;

float shade() {
    vec3 p = vLight.xyz / vLight.w * 0.5 + 0.5;
    if (p.x < 0.0 || p.x > 1.0 || p.y < 0.0 || p.y > 1.0 || p.z > 1.0) return 1.0;
    vec2 px = 1.0 / vec2(textureSize(uShadow, 0));
    float sum = 0.0;
    for (int x = -1; x <= 1; x++)
        for (int y = -1; y <= 1; y++)
            sum += texture(uShadow, vec3(p.xy + vec2(x, y) * px * 1.3, p.z - 0.0025));
    return sum / 9.0;
}

void main() {
    vec3 n = normalize(vNormal);
    vec3 base = vColor;
    // land that is being forgotten loses its colour before it goes under
    base = mix(base, vec3(dot(base, vec3(0.3, 0.55, 0.15))) * vec3(0.93, 0.96, 1.05), uTired * 0.75);
    float sun = max(dot(n, uSun), 0.0) * shade();
    vec3 hemi = mix(uGround, uSky, n.y * 0.5 + 0.5);
    // soft contact darkening where things meet the ground
    float ao = 0.82 + 0.18 * smoothstep(0.0, 0.55, vWorld.y - 0.35 + n.y * 0.3);
    vec3 lit = base * (hemi * ao + uSunColor * sun);
    float under = clamp(-vWorld.y * 1.5, 0.0, 1.0);
    lit = mix(lit, uDeep, under * 0.85);
    color = vec4(lit, 1.0);
}
