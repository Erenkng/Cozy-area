package com.eren.muzik.ui.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** İçeriğin iki kenarı aşama aşama bulanıklaşır: [topPx] ve [bottomPx] kenarların boyu, [endPx] içeriğin görünen sonu. */
fun edgeHaze(radiusPx: Float, topPx: Float, bottomPx: Float, endPx: Float): RenderEffect {
    fun pass(x: Float, y: Float) = RuntimeShader(HAZE).apply {
        setFloatUniform("way", x, y)
        setFloatUniform("reach", radiusPx)
        setFloatUniform("top", topPx, 0f)
        setFloatUniform("bottom", endPx - bottomPx, endPx)
        setFloatUniform("both", 1f)
    }
    return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(pass(0f, 1f), "under"), RenderEffect.createRuntimeShaderEffect(pass(1f, 0f), "under"))
}

/** Yalnız alt: [fromPx]'ten [endPx]'e doğru gittikçe artan bulanıklık. */
fun bottomHaze(radiusPx: Float, fromPx: Float, endPx: Float): RenderEffect {
    fun pass(x: Float, y: Float) = RuntimeShader(HAZE).apply {
        setFloatUniform("way", x, y)
        setFloatUniform("reach", radiusPx)
        setFloatUniform("top", 0f, fromPx)
        setFloatUniform("bottom", 0f, endPx)
        setFloatUniform("both", 0f)
    }
    return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(pass(0f, 1f), "under"), RenderEffect.createRuntimeShaderEffect(pass(1f, 0f), "under"))
}

internal const val HAZE = """
uniform shader under;
uniform float2 way;
uniform float reach;
uniform float2 top;
uniform float2 bottom;
uniform float both;

half4 main(float2 at) {
    // both: iki kenar birden; değilse top.y'den bottom.y'ye doğru artan tek yön.
    float k = both > 0.5
        ? max(smoothstep(top.x, top.y, at.y), smoothstep(bottom.x, bottom.y, at.y))
        : smoothstep(0.0, 1.0, (at.y - top.y) / (bottom.y - top.y));
    float r = reach * k;
    if (r < 0.5) return under.eval(at);
    half4 sum = half4(0.0);
    float weight = 0.0;
    for (int i = -14; i <= 14; i++) {
        float x = float(i) / 14.0;
        float w = exp(-3.2 * x * x);
        sum += under.eval(at + way * (x * r * 1.7)) * half(w);
        weight += w;
    }
    return sum / half(weight);
}
"""
