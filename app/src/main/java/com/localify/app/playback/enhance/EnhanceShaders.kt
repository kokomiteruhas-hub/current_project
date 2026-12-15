package com.localify.app.playback.enhance

import com.localify.app.domain.video.EnhanceParams

/** Sumber shader Video Enhancement (murni, tanpa kelas Android supaya bisa dites di JVM). */
object EnhanceShaders {
    const val VERTEX = "attribute vec4 aPos;\nattribute vec4 aTex;\nuniform mat4 uMat;\nvarying vec2 vTex;\nvoid main() {\n  gl_Position = aPos;\n  vTex = (uMat * aTex).xy;\n}\n"

    /** Fragment shader untuk kombinasi efek [mask] (bit: lihat EnhanceParams). Hanya kode efek aktif yang disertakan. */
    fun fragment(mask: Int): String {
        val sharp = mask and EnhanceParams.SHARPEN != 0
        val denoise = mask and EnhanceParams.DENOISE != 0
        val contrast = mask and EnhanceParams.CONTRAST != 0
        val color = mask and EnhanceParams.COLOR != 0
        val bg = mask and EnhanceParams.BRIGHT_GAMMA != 0
        val spatial = sharp || denoise
        val sb = StringBuilder()
        sb.append("#extension GL_OES_EGL_image_external : require\n#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n")
        sb.append("varying vec2 vTex;\nuniform samplerExternalOES sTex;\n")
        if (spatial) sb.append("uniform vec2 uDX;\nuniform vec2 uDY;\n")
        if (sharp) sb.append("uniform float uSharp;\n")
        if (denoise) sb.append("uniform float uDenoise;\n")
        if (contrast) sb.append("uniform float uContrast;\n")
        if (color) sb.append("uniform float uColor;\n")
        if (bg) sb.append("uniform float uBright;\nuniform float uGamma;\n")
        sb.append("float lum(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }\n")
        sb.append("void main() {\n  vec3 c = texture2D(sTex, vTex).rgb;\n")
        if (spatial) {
            sb.append(
                "  vec3 n0 = texture2D(sTex, vTex - uDX - uDY).rgb; vec3 n1 = texture2D(sTex, vTex - uDY).rgb; vec3 n2 = texture2D(sTex, vTex + uDX - uDY).rgb;\n" +
                "  vec3 n3 = texture2D(sTex, vTex - uDX).rgb;                                                  vec3 n5 = texture2D(sTex, vTex + uDX).rgb;\n" +
                "  vec3 n6 = texture2D(sTex, vTex - uDX + uDY).rgb; vec3 n7 = texture2D(sTex, vTex + uDY).rgb; vec3 n8 = texture2D(sTex, vTex + uDX + uDY).rgb;\n" +
                "  float l0 = lum(n0); float l1 = lum(n1); float l2 = lum(n2); float l3 = lum(n3); float lc = lum(c); float l5 = lum(n5); float l6 = lum(n6); float l7 = lum(n7); float l8 = lum(n8);\n"
            )
        }
        if (denoise) {
            // Bilateral 3x3: bobot spasial (tengah 4, sisi 2, sudut 1) dikalikan kemiripan luma; tepi tajam punya bobot kecil sehingga tidak ikut dikaburkan.
            sb.append(
                "  float sg = 0.025 + 0.11 * uDenoise; float inv = 1.0 / (2.0 * sg * sg);\n" +
                "  float w0 = exp(-(l0 - lc) * (l0 - lc) * inv); float w1 = 2.0 * exp(-(l1 - lc) * (l1 - lc) * inv); float w2 = exp(-(l2 - lc) * (l2 - lc) * inv);\n" +
                "  float w3 = 2.0 * exp(-(l3 - lc) * (l3 - lc) * inv); float w5 = 2.0 * exp(-(l5 - lc) * (l5 - lc) * inv);\n" +
                "  float w6 = exp(-(l6 - lc) * (l6 - lc) * inv); float w7 = 2.0 * exp(-(l7 - lc) * (l7 - lc) * inv); float w8 = exp(-(l8 - lc) * (l8 - lc) * inv);\n" +
                "  vec3 dn = (c * 4.0 + n0 * w0 + n1 * w1 + n2 * w2 + n3 * w3 + n5 * w5 + n6 * w6 + n7 * w7 + n8 * w8) / (4.0 + w0 + w1 + w2 + w3 + w5 + w6 + w7 + w8);\n" +
                "  c = mix(c, dn, min(1.0, 0.4 + 0.8 * uDenoise));\n"
            )
        }
        if (sharp) {
            // Unsharp mask pada luma: detail = luma tengah - blur 3x3; coring membuang detail sangat kecil (noise); hasil dibatasi min/maks lokal + overshoot kecil (tanpa halo).
            sb.append(
                "  float lcs = lum(c);\n" +
                "  float blur = (4.0 * lcs + 2.0 * (l1 + l3 + l5 + l7) + (l0 + l2 + l6 + l8)) / 16.0;\n" +
                "  float d = lcs - blur; float ad = max(abs(d) - 0.006, 0.0); d = sign(d) * ad;\n" +
                "  float ln = lcs + d * (uSharp * 1.6);\n" +
                "  float mn = min(min(min(l1, l3), min(l5, l7)), lcs); float mx = max(max(max(l1, l3), max(l5, l7)), lcs);\n" +
                "  ln = clamp(ln, mn - 0.04, mx + 0.04);\n" +
                "  c += vec3(ln - lcs);\n"
            )
        }
        if (bg || contrast || color) sb.append("  c = clamp(c, 0.0, 1.0);\n")
        if (bg) {
            // Gamma menaikkan/menurunkan tengah-tonal; brightness mengangkat tengah-tonal dengan bobot c*(1-c) sehingga hitam dan putih murni tetap (tanpa washed-out atau clipping).
            sb.append("  c = pow(c, vec3(1.0 / uGamma));\n  c = c + uBright * 2.0 * c * (1.0 - c);\n")
        }
        if (contrast) {
            // Kurva-S (smoothstep) pada luma, dilindungi di bayangan dan highlight; chroma dipertahankan dengan menambah selisih luma ke semua kanal.
            sb.append(
                "  float lk = clamp(lum(c), 0.0, 1.0);\n" +
                "  float sk = lk * lk * (3.0 - 2.0 * lk);\n" +
                "  float pr = smoothstep(0.02, 0.16, lk) * (1.0 - smoothstep(0.86, 0.99, lk));\n" +
                "  c += vec3(mix(lk, sk, uContrast * 0.6 * pr) - lk);\n"
            )
        }
        if (color) {
            // Vibrance: kanal kurang jenuh dikuatkan lebih banyak; warna kulit (r>g>b dengan selisih r-b sedang) diredam; ditambah saturasi global ringan. Rona tidak digeser.
            sb.append(
                "  float lv = lum(c); vec3 cv = c - vec3(lv);\n" +
                "  float sat = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));\n" +
                "  float skin = step(c.g, c.r) * step(c.b, c.g) * smoothstep(0.06, 0.18, c.r - c.b) * (1.0 - smoothstep(0.40, 0.65, c.r - c.b));\n" +
                "  float gv = uColor * (0.15 + 0.5 * (1.0 - sat) * (1.0 - 0.6 * skin));\n" +
                "  c = vec3(lv) + cv * (1.0 + gv);\n"
            )
        }
        sb.append("  c = clamp(c, 0.0, 1.0);\n")
        if (bg || contrast || color) {
            sb.append("  float nz = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5;\n  c = clamp(c + nz / 255.0, 0.0, 1.0);\n")
        }
        sb.append("  gl_FragColor = vec4(c, 1.0);\n}\n")
        return sb.toString()
    }
}
