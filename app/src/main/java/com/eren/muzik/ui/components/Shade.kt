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
