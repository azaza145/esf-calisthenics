#version 300 es
precision highp float;
in vec3 vNormal;
in vec3 vEye;
in vec2 vLight;
in vec2 vFibre;
flat in vec4 vTint;
// 0: flesh, 1: seen through, 2: bone and tendon, 3: the chosen muscle where something lies in front of it.
uniform int uKind;
out vec4 oColor;

float hash(float n) { return fract(sin(n * 127.1) * 43758.5453); }
float noise(float x) { float i = floor(x), f = fract(x); f = f * f * (3.0 - 2.0 * f); return mix(hash(i), hash(i + 1.0), f); }
// Not "noise2": the graphics driver of a PC has its own function of that name, and then the shader does not compile.
float fibreNoise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash(i.x + i.y * 57.0), b = hash(i.x + 1.0 + i.y * 57.0), c = hash(i.x + (i.y + 1.0) * 57.0), d = hash(i.x + 1.0 + (i.y + 1.0) * 57.0);
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

void main() {
    vec3 n = normalize(vNormal), e = normalize(vEye);
    if (dot(n, e) < 0.0) n = -n;
    float facing = dot(n, e);
    if (uKind == 1) {
        float edge = pow(1.0 - facing, 2.2);
        oColor = vec4(mix(vec3(0.55, 0.62, 0.95), vTint.rgb, vTint.a) * 1.1, 0.03 + 0.42 * edge);
        return;
    }
    if (uKind == 3) {
        oColor = vec4(vTint.rgb, 0.22 + 0.4 * pow(1.0 - facing, 1.6));
        return;
    }
    float open = vLight.x, tendon = vLight.y, wet = 0.5;
    vec3 base;
    if (uKind == 2) {
        base = mix(vec3(0.80, 0.74, 0.63), vec3(0.05, 0.03, 0.025), tendon);
        wet = mix(0.25, 1.4, tendon);
    } else {
        // Bundles of fibres, a few millimetres and about one millimetre wide. They fade out before they are finer than a pixel.
        float fine = vFibre.x / 11.0, wide = vFibre.x / 38.0;
        float seeFine = 1.0 - smoothstep(0.25, 0.75, fwidth(fine)), seeWide = 1.0 - smoothstep(0.25, 0.75, fwidth(wide));
        float strand = (noise(fine) - 0.5) * seeFine * 0.55 + (fibreNoise(vec2(wide, vFibre.y / 900.0)) - 0.5) * seeWide * 0.8;
        base = mix(vec3(0.33, 0.035, 0.032), vec3(0.62, 0.135, 0.105), clamp(0.5 + strand, 0.0, 1.0));
        base = mix(base, vec3(0.83, 0.76, 0.66) * (1.0 + 0.12 * strand), tendon * 0.92);
        base = mix(base, vTint.rgb * (0.86 + 0.3 * strand + 0.14), vTint.a);
        n = normalize(n + (strand * 0.28) * normalize(cross(n, vec3(0.13, 0.99, 0.0))));
    }
    vec3 key = normalize(vec3(-0.45, 0.62, 0.64)), rim = normalize(vec3(0.75, 0.25, -0.6)), fill = normalize(vec3(0.7, 0.1, 0.55));
    float shade = mix(0.30, 1.0, open);
    vec3 light = vec3(0.23, 0.22, 0.29) * (0.65 + 0.35 * n.y) * shade
        + vec3(1.18, 1.10, 1.0) * max(dot(n, key), 0.0) * mix(0.35, 1.0, smoothstep(0.12, 0.75, open))
        + vec3(0.30, 0.34, 0.50) * max(dot(n, fill), 0.0) * shade
        + vec3(0.42, 0.50, 0.85) * pow(max(dot(n, rim), 0.0), 1.5) * open;
    // Light that has gone through flesh is redder in the folds.
    vec3 color = base * light * mix(vec3(1.0, 0.72, 0.68), vec3(1.0), open);
    vec3 h = normalize(key + e);
    color += vec3(1.0, 0.96, 0.92) * (pow(max(dot(n, h), 0.0), 38.0) * 0.30 + pow(max(dot(n, h), 0.0), 9.0) * 0.055) * wet * open;
    color += vec3(0.35, 0.42, 0.75) * pow(1.0 - facing, 3.5) * 0.22 * open;
    oColor = vec4(pow(color, vec3(1.0 / 1.9)), 1.0);
}
