// 源自 HaoZai000/SoftGlass 0.1.13 的 G2 连续圆角几何（Apache-2.0），
// 第 122 轮按 NexioUI 设计规范移植为项目内自包含实现，无第三方依赖。
package com.lanhang.miuix.ui.miuix.g2

/**
 * [G2CornerField] 与 [G2CapsuleField] 共用的贝塞尔 / 最近点工具（GLSL）。
 *
 * 多个场拼进同一 shader 时重复定义会编译失败，需由调用方在拼接前引入一次。
 */
object G2SdfCommon {

    const val HELPERS_GLSL: String = """
void g2CubicHit(float2 q, float2 p0, float2 p1, float2 p2, float2 p3,
                out float2 hit, out float2 tan) {
    float2 c1 = 3.0 * (p1 - p0);
    float2 c2 = 3.0 * (p0 - 2.0 * p1 + p2);
    float2 c3 = p3 - p0 + 3.0 * (p1 - p2);
    float2 d3 = 3.0 * c3;
    float2 d2 = 2.0 * c2;
    float t = 0.5;
    for (int i = 0; i < 4; i++) {
        float2 b = ((c3 * t + c2) * t + c1) * t + p0;
        float2 d1 = (d3 * t + d2) * t + c1;
        float2 dd = 2.0 * d3 * t + d2;
        float2 diff = b - q;
        float f = dot(diff, d1);
        float fp = dot(d1, d1) + dot(diff, dd);
        if (fp < 1e-6) { break; }
        t = clamp(t - f / fp, 0.0, 1.0);
    }
    hit = ((c3 * t + c2) * t + c1) * t + p0;
    tan = (d3 * t + d2) * t + c1;
}

void g2Offer(float2 q, float2 hit, float2 n, inout float best, inout float2 bq, inout float2 bn) {
    float d = length(q - hit);
    if (d < best) { best = d; bq = hit; bn = n; }
}
"""
}
