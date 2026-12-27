#version 300 es
layout(location = 0) in vec3 aPos;
uniform mat4 uVP;
uniform mat4 uLightVP;
uniform float uTime;
uniform float uRadius;
out vec3 vWorld;
out vec3 vNormal;
out vec4 vLight;
out float vSide;
void main() {
    // x, z are on the unit disc; y is 0 on the surface and negative on the side wall
    vec3 w = vec3(aPos.x * uRadius, aPos.y, aPos.z * uRadius);
    vSide = aPos.y < -0.001 ? 1.0 : 0.0;
    float a = w.x * 1.7 + uTime * 1.3;
    float b = w.z * 2.1 - uTime * 1.1;
    float c = (w.x + w.z) * 3.1 + uTime * 2.0;
    if (aPos.y > -0.3) w.y += (sin(a) + sin(b) + sin(c) * 0.5) * 0.018;
    float dx = cos(a) * 1.7 * 0.018 + cos(c) * 1.55 * 0.018;
    float dz = cos(b) * 2.1 * 0.018 + cos(c) * 1.55 * 0.018;
    vNormal = normalize(vec3(-dx, 1.0, -dz));
    if (vSide > 0.5) vNormal = normalize(vec3(aPos.x, 0.0, aPos.z));
    vWorld = w;
    vLight = uLightVP * vec4(w, 1.0);
    gl_Position = uVP * vec4(w, 1.0);
}
