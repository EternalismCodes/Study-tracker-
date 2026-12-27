#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec4 aColor;
uniform mat4 uVP;
uniform mat4 uModel;
uniform mat4 uLightVP;
out vec3 vColor;
out vec3 vNormal;
out vec3 vWorld;
out vec4 vLight;
void main() {
    vec4 world = uModel * vec4(aPos, 1.0);
    vWorld = world.xyz;
    vNormal = normalize(mat3(uModel) * aNormal);
    vColor = aColor.rgb;
    vLight = uLightVP * world;
    gl_Position = uVP * world;
}
