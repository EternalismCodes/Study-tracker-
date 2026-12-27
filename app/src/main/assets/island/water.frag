#version 300 es
precision highp float;
precision highp sampler2DShadow;
in vec3 vWorld;
in vec3 vNormal;
in vec4 vLight;
in float vSide;
uniform vec3 uSun;
uniform vec3 uSunColor;
uniform vec3 uEye;
uniform vec3 uShallow;
uniform vec3 uDeep;
uniform float uTime;
uniform float uRadius;
uniform int uCount;
uniform vec4 uHex[40];
uniform sampler2DShadow uShadow;
out vec4 color;

float hexDistance(vec2 p) {
    p = abs(p);
    return max(p.x, p.x * 0.5 + p.y * 0.8660254) - 1.0;
}

void main() {
    if (vSide > 0.5) {
        float depth = clamp(-vWorld.y / 1.1, 0.0, 1.0);
        vec3 side = mix(uShallow * 0.85, uDeep * 0.55, depth);
        side *= 0.8 + 0.2 * max(dot(normalize(vNormal), uSun), 0.0);
        float lip = smoothstep(0.10, 0.02, -vWorld.y);
        side = mix(side, vec3(1.0), lip * 0.35);
        float a = 0.96 - depth * 0.25;
        color = vec4(side * a, a);
        return;
    }
    float shore = 10.0;
    for (int i = 0; i < uCount; i++) {
        if (uHex[i].z < -0.02) continue;
        shore = min(shore, hexDistance(vWorld.xz - uHex[i].xy));
    }
    float near = exp(-max(shore, 0.0) * 2.2);
    vec3 base = mix(uDeep, uShallow, near);
    vec3 n = normalize(vNormal);
    vec3 view = normalize(uEye - vWorld);
    float fresnel = pow(1.0 - max(dot(n, view), 0.0), 3.0);
    base = mix(base, vec3(0.86, 0.93, 1.0) * (0.4 + uSunColor), fresnel * 0.35);
    // two rings of foam that breathe out from every shore
    float wobble = sin(vWorld.x * 5.0 + uTime) * sin(vWorld.z * 4.0 - uTime * 0.8) * 0.035;
    float s = shore + wobble;
    float foam = smoothstep(0.13, 0.05, s);
    float phase = fract(uTime * 0.22);
    float ring = smoothstep(0.045, 0.0, abs(s - 0.14 - phase * 0.45)) * (1.0 - phase);
    float glint = pow(max(dot(reflect(-uSun, n), view), 0.0), 90.0);
    vec3 p = vLight.xyz / vLight.w * 0.5 + 0.5;
    float lit = 1.0;
    if (p.x > 0.0 && p.x < 1.0 && p.y > 0.0 && p.y < 1.0 && p.z < 1.0) lit = texture(uShadow, vec3(p.xy, p.z - 0.002));
    base *= 0.78 + 0.22 * lit;
    vec3 white = vec3(0.95, 0.98, 1.0) * (0.45 + uSunColor * 0.6);
    base = mix(base, white, clamp(foam * 0.9 + ring * 0.6, 0.0, 1.0));
    base += uSunColor * glint * 0.9 * lit;
    float rim = smoothstep(uRadius - 0.14, uRadius, length(vWorld.xz));
    base = mix(base, white, rim * 0.45);
    float alpha = mix(0.80, 0.62, near) + foam * 0.3 + ring * 0.3;
    alpha = clamp(alpha, 0.0, 1.0);
    color = vec4(base * alpha, alpha);
}
