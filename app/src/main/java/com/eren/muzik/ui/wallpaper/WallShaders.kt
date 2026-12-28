package com.eren.muzik.ui.wallpaper

import com.eren.muzik.ui.components.SHADE

/** Değişkenler [com.eren.muzik.ui.player.LIQUID_GROUND] ile aynı adlardadır: hepsini aynı çizer besler. */
private const val WALL = SHADE + """
uniform float2 size;
uniform float time;
uniform float pulse;
uniform float go;
uniform float melts;
uniform float2 from;
uniform float way;
uniform float3 c0;
uniform float3 c1;
uniform float3 c2;
uniform float3 c3;
uniform float3 o0;
uniform float3 o1;
uniform float3 o2;
uniform float3 o3;

// Yeni şarkının rengi bir noktadan dalga dalga yayılır.
float taken(float2 u) {
    if (go >= 1.0) return 1.0;
    float reach = -0.35 + 3.0 * go * go * (3.0 - 2.0 * go);
    float edge = reach - length(u - from) + 0.09 * sin(u.x * 8.0 + time) + 0.07 * sin(u.y * 9.0 - time * 1.3);
    return smoothstep(-0.10, 0.18, edge);
}
"""

internal const val WALL_SILK = WALL + """
half4 main(float2 at) {
    float2 u = at / size.x;
    float tall = size.y / size.x;
    float k = taken(u);
    float3 a = mix(o0, c0, k);
    float3 b = mix(o1, c1, k);
    float3 c = mix(o2, c2, k);
    float3 d = mix(o3, c3, k);
    float y = u.y / tall;
    float3 color = mix(a * 0.62, b * 0.82, smoothstep(0.0, 0.5, y)) + 0.05 * d * exp(-6.0 * length(u - float2(0.75, 0.22 * tall)));
    for (int i = 0; i < 7; i++) {
        float n = float(i);
        float side = mod(n, 2.0) < 0.5 ? 1.0 : -1.0;
        float line = 0.24 + 0.112 * n
            + (0.034 + 0.004 * n) * sin(u.x * (2.3 + 0.45 * n) + side * time * (0.30 + 0.05 * n) + n * 1.9)
            + 0.014 * sin(u.x * 6.3 - side * time * 0.52 + n * 2.7)
            + 0.024 * pulse * sin(u.x * 8.5 - time * 1.7 + n * 1.3);
        float under = (y - line) * tall;
        float f = n / 6.0;
        float3 fold = f < 0.45 ? mix(mix(c, d, 0.25), b, f / 0.45) : mix(b, a * 0.66, (f - 0.45) / 0.55);
        fold *= 1.0 + 0.10 * sin(u.x * 3.0 + side * time * 0.4 + n);
        fold = mix(fold, d, (0.30 + 0.25 * pulse) * exp(-max(under, 0.0) * 15.0));
        color *= 1.0 - 0.26 * exp(min(under, 0.0) * 20.0) * step(under, 0.0);
        color = mix(color, fold, smoothstep(-0.0016, 0.0016, under));
    }
    return half4(fromEye(color) + half(grain(at)), 1.0);
}
"""

internal const val WALL_AURORA = WALL + """
float speck(float2 p) { return fract(sin(dot(p, float2(41.31, 289.17))) * 45758.5453); }

float3 sky(float2 u, float y, float3 a, float3 b, float3 c, float3 d) {
    float glow = 0.0;
    float hue = 0.0;
    for (int i = 0; i < 4; i++) {
        float n = float(i);
        float x = u.x * (1.5 + 0.4 * n) + 0.34 * sin(y * 3.4 + time * (0.16 + 0.05 * n) + n * 2.1) + n * 1.7;
        float edge = 0.46 + 0.07 * n + 0.07 * sin(x * 2.1 + time * 0.23) + 0.025 * sin(x * 6.3 - time * 0.41);
        float high = edge - y;
        float rays = 0.70 + 0.30 * sin(x * (17.0 + 5.0 * n) + time * 0.6 + 2.0 * sin(x * 4.0));
        float veil = smoothstep(-0.02, 0.045, high) * exp(-(5.6 - 1.7 * pulse) * max(high, 0.0)) * rays;
        glow += veil * (0.62 + 0.22 * pulse);
        hue += veil * (0.06 + 0.24 * n);
    }
    float3 night = mix(a * 0.34, b * 0.42, smoothstep(0.1, 0.8, y));
    float3 color = mix(night, mix(b, c, clamp(hue * 1.2, 0.0, 1.0)), clamp(glow, 0.0, 1.0));
    return mix(color, d, 0.55 * smoothstep(0.75, 1.5, glow));
}

half4 main(float2 at) {
    float2 u = at / size.x;
    float tall = size.y / size.x;
    float k = taken(u);
    float3 a = mix(o0, c0, k);
    float3 b = mix(o1, c1, k);
    float3 c = mix(o2, c2, k);
    float3 d = mix(o3, c3, k);
    float y = u.y / tall;
    float shore = 0.74;
    float3 color;
    if (y < shore) {
        color = sky(u, y, a, b, c, d);
        // Yıldızlar.
        float2 cell = floor(u * 26.0);
        float seed = speck(cell);
        float2 spot = fract(u * 26.0) - 0.5 - 0.6 * (float2(speck(cell + 3.1), speck(cell + 9.7)) - 0.5);
        float star = exp(-dot(spot, spot) * 420.0) * step(0.80, seed) * (0.55 + 0.45 * sin(time * (0.7 + seed) + seed * 40.0));
        color += 0.62 * star * (1.0 - smoothstep(0.3, 0.7, y));
    } else {
        // Durgun su: gök ters döner, dalgalanır.
        float deep = (y - shore) / (1.0 - shore);
        float2 bent = u + float2((0.004 + 0.012 * deep) * (sin(y * 95.0 - time * 1.1) + 0.6 * sin(y * 171.0 + u.x * 5.0 + time * 0.8)), 0.0);
        color = sky(bent, shore - (y - shore) * 1.75, a, b, c, d) * (0.66 - 0.34 * deep);
        // İnce ışık çizgileri.
        color *= 1.0 + 0.16 * sin(y * 330.0 - time * 1.9 + 3.0 * sin(u.x * 7.0 + time * 0.3)) * (1.0 - 0.6 * deep);
        color += 0.05 * d * exp(-deep * 26.0);
    }
    return half4(fromEye(color) + half(grain(at)) * 1.3, 1.0);
}
"""

internal const val WALL_PULSE = WALL + """
half4 main(float2 at) {
    float2 u = at / size.x;
    float tall = size.y / size.x;
    float k = taken(u);
    float3 a = mix(o0, c0, k);
    float3 b = mix(o1, c1, k);
    float3 c = mix(o2, c2, k);
    float3 d = mix(o3, c3, k);
    float2 p = u - float2(0.5, 0.42 * tall);
    float g = atan(p.y, p.x);
    float r = length(p);
    r += ((0.012 + 0.010 * pulse) * sin(g * 2.0 + time * 0.35) + (0.008 + 0.008 * pulse) * sin(g * 3.0 - time * 0.5) + 0.004 * sin(g * 7.0 + time * 0.9)) * smoothstep(0.03, 0.35, r);
    float3 color = mix(b * 0.80, a * 0.46, smoothstep(0.0, 1.15, r));
    float v = r * 9.0 - time * 0.55;
    float id = floor(v);
    float f = fract(v);
    // Her halka önü keskin, arkası eriyen bir ses dalgası.
    float ring = smoothstep(0.0, 0.05, f) * exp(-f * 3.2) * exp(-r * 1.25);
    float3 tint = mix(mix(b, c, 0.5 + 0.5 * sin(id * 1.7)), d, 0.35 + 0.35 * sin(id * 2.3 + 1.0));
    color = mix(color, tint, clamp(ring * (0.62 + 0.75 * pulse), 0.0, 1.0));
    float core = exp(-r * r * (52.0 - 26.0 * pulse));
    color = mix(color, mix(c, d, 0.65), clamp(core * (0.80 + 0.35 * pulse), 0.0, 1.0));
    return half4(fromEye(color) + half(grain(at)), 1.0);
}
"""

/** Kapak ortaya ayrıca çizilir ([WallPainter]). */
internal const val WALL_RECORD = WALL + """
half4 main(float2 at) {
    float2 u = at / size.x;
    float tall = size.y / size.x;
    float k = taken(u);
    float3 a = mix(o0, c0, k);
    float3 b = mix(o1, c1, k);
    float3 c = mix(o2, c2, k);
    float3 d = mix(o3, c3, k);
    float2 q = u * 1.4 + 0.4 * float2(sin(u.y * 2.0 + time * 0.14), cos(u.x * 1.8 - time * 0.11));
    float3 color = mix(mix(a, b, smoothstep(0.1, 0.9, 0.5 + 0.5 * sin(q.x * 2.0 + time * 0.1))), c, 0.45 * smoothstep(0.2, 1.0, 0.5 + 0.5 * cos(q.y * 1.7 - time * 0.08)));
    color *= 0.70;
    float2 p = u - float2(0.5, 0.5 * tall);
    float r = length(p);
    float big = 0.425 + 0.006 * pulse;
    // Vuruşta plağın çevresi parlar, altında gölgesi durur.
    color = mix(color, mix(c, d, 0.5), (0.10 + 0.60 * pulse) * exp(-max(r - big, 0.0) * 13.0));
    color *= 1.0 - 0.42 * exp(-max(length(p - float2(0.0, 0.02)) - big, 0.0) * 20.0);
    float g = atan(p.y, p.x);
    float groove = 0.5 + 0.5 * sin(r * 760.0);
    float band = smoothstep(0.0, 0.004, abs(fract(r * 11.0 + 0.2) - 0.5) - 0.012);
    float shine = pow(abs(cos(g + 0.75)), 22.0) + 0.55 * pow(abs(cos(g - 0.55)), 34.0);
    float3 vinyl = float3(0.235) + a * 0.05 + (0.020 * groove) * band;
    vinyl += mix(float3(0.5), mix(b, d, 0.6), 0.6) * shine * (0.20 + 0.05 * groove) * band;
    vinyl *= 1.0 - 0.35 * smoothstep(big - 0.012, big, r);
    float3 label = mix(b, c, 0.5 + 0.5 * p.y / 0.18);
    vinyl = mix(label, vinyl, smoothstep(0.172, 0.176, r));
    color = mix(vinyl, color, smoothstep(big - 0.0015, big + 0.0015, r));
    return half4(fromEye(color) + half(grain(at)), 1.0);
}
"""
