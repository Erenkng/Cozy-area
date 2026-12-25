package com.eren.muzik.ui.components

import androidx.compose.runtime.getValue

/**
 * Bütün geçişlerin ortak parçası. Renkler ekranın RGB'sinde değil, gözün algıladığı uzayda (OKLab'ın LMS'i) karışır:
 * mavi ile turuncunun ortası gri çamur olmaz, ışık da eşit iner. [grain] bir tonun altında gürültüdür; geniş koyu
 * geçişte görünen basamakları kırar.
 */
internal const val SHADE = """
float3 toEye(half3 c) {
    float3 l = float3(c) * float3(c);
    return pow(max(float3(dot(l, float3(0.4122, 0.5363, 0.0515)), dot(l, float3(0.2119, 0.6807, 0.1074)), dot(l, float3(0.0883, 0.2817, 0.6300))), float3(0.0)), float3(0.33333));
}
half3 fromEye(float3 e) {
    float3 m = e * e * e;
    float3 l = float3(dot(m, float3(4.0767, -3.3077, 0.2310)), dot(m, float3(-1.2685, 2.6098, -0.3413)), dot(m, float3(-0.0042, -0.7034, 1.7076)));
    return half3(sqrt(clamp(l, 0.0, 1.0)));
}
float grain(float2 p) { return (fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453) - 0.5) / 170.0; }
"""

/** Yıldız gibi yanıp sönen taneler: ortası nokta, kolları ince. [cell] tanelerin aralığı, [grow] boyu. */
internal const val SPARK = """
float chance(float2 p) { return fract(sin(dot(p, float2(41.31, 289.17))) * 45758.5453); }
float spark(float2 p, float cell, float grow, float time) {
    float2 id = floor(p / cell);
    float seed = chance(id);
    float2 spot = (float2(chance(id + 7.1), chance(id + 19.7)) - 0.5) * 0.6;
    float2 d = abs((fract(p / cell) - 0.5 - spot) * cell) / grow;
    float blink = pow(max(0.0, sin(time * (1.6 + 3.0 * seed) + seed * 40.0)), 6.0);
    float star = exp(-dot(d, d) * 2.2) + 0.55 * exp(-d.x * 0.55 - d.y * 5.0) + 0.55 * exp(-d.y * 0.55 - d.x * 5.0);
    return star * blink * step(0.42, seed);
}
"""
