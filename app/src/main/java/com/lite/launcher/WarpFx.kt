package com.lite.launcher

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.view.View

/** Bends everything inside a view: a soft bulge around a point plus a ring that spreads outward. Android 13+ only. */
class WarpFx(private val target: View) {
    val supported = Build.VERSION.SDK_INT >= 33
    private var shader: RuntimeShader? = null

    fun set(cx: Float, cy: Float, bulgeR: Float, bulge: Float, ringR: Float, ringW: Float, ringAmp: Float) {
        if (!supported) return
        try {
            val s = shader ?: RuntimeShader(SRC).also { shader = it }
            s.setFloatUniform("center", cx, cy)
            s.setFloatUniform("bulgeR", bulgeR)
            s.setFloatUniform("bulge", bulge)
            s.setFloatUniform("ringR", ringR)
            s.setFloatUniform("ringW", ringW)
            s.setFloatUniform("ringAmp", ringAmp)
            target.setRenderEffect(RenderEffect.createRuntimeShaderEffect(s, "content"))
        } catch (_: Throwable) {}
    }

    fun clear() { if (supported) try { target.setRenderEffect(null) } catch (_: Throwable) {} }

    companion object {
        const val SRC = """
uniform shader content;
uniform float2 center;
uniform float bulgeR;
uniform float bulge;
uniform float ringR;
uniform float ringW;
uniform float ringAmp;

half4 main(float2 p) {
    float2 d = p - center;
    float r = max(length(d), 0.001);
    float2 dir = d / r;
    float2 q = p;
    if (bulgeR > 1.0 && r < bulgeR) {
        float f = 1.0 - r / bulgeR;
        q -= dir * (bulge * f * f);
    }
    if (ringAmp > 0.0) {
        float x = (r - ringR) / ringW;
        q -= dir * (ringAmp * x * exp(-x * x));
    }
    return content.eval(q);
}
"""
    }
}
