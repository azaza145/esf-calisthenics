#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec2 aLight;
layout(location = 2) in vec3 aNormal;
layout(location = 3) in float aPart;
layout(location = 4) in vec2 aFibre;
uniform mat4 uClip;
uniform mat3 uTurn;
uniform vec3 uLow;
uniform float uSize;
uniform vec3 uEye;
uniform vec4 uTint[112];
out vec3 vNormal;
out vec3 vEye;
out vec2 vLight;
out vec2 vFibre;
flat out vec4 vTint;

void main() {
    vec3 at = uLow + aPos * uSize;
    vNormal = uTurn * aNormal;
    vEye = uTurn * (uEye - at);
    vLight = aLight;
    vFibre = aFibre;
    vTint = uTint[int(aPart + 0.5)];
    gl_Position = uClip * vec4(at, 1.0);
}
