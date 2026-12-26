package com.auraedge.app.render

/**
 * Dual-backend GPU shaders:
 * 1) AGSL RuntimeShader (Android 13+ / API 33+): renders directly onto the overlay View's
 *    hardware-accelerated Canvas with ZERO separate SurfaceView — ensuring 100% touch passthrough
 *    and silky 120Hz/144Hz VSync rendering.
 * 2) GLSL ES 2.0 (Android 8–12 / API 26–32): identical visual math rendered via TextureView EGL
 *    (still ZERO SurfaceView!).
 *
 * Visual enhancements over basic marquee glow:
 * - Optical prism chromatic dispersion (RGB micro-refraction along the edge normal)
 * - 4-stage luminous edge stack (specular filament + prism ribbon + mid bloom + ambient wash)
 * - Voice-reactive harmonic edge wave modulation
 * - Dual-Orbit comet collision starburst mode in addition to Rim Connect & Full Bloom
 * - Smooth filmic highlight compression and alpha-passthrough luminance compensation
 */
object AuraShaders {

    val AGSL_SOURCE: String = """
        uniform float2 uSize;
        uniform float uPxPerDp;
        uniform float4 uRadii;
        uniform float uAlpha;
        uniform float uVoice;
        uniform float uWidth;
        uniform float uOriginU;
        uniform float uFlow;
        uniform float uBloom;
        uniform float uMeet;
        uniform float2 uFilmOrigin;
        uniform float uFilmRadius;
        uniform float uFilmMaxRadiusDp;
        uniform float uFilmAlpha;
        uniform float uFilmEdge;
        uniform float uFilmAxis;
        uniform float uFilmOriginPos;
        uniform float uFilmColorSpan;
        uniform float2 uSweepDir;
        uniform float uOriginStrip;
        uniform float uOtherReach;
        uniform float uOtherPresence;
        uniform float uOtherFront;
        uniform float uOrbitReach;
        uniform float uOrbitPresence;
        uniform float uOrbitComet;
        uniform float uWholeRing;
        uniform float uRadiance;
        uniform float uOriginLineHalfDp;
        uniform float uRimVivid;
        uniform float uFilmVivid;
        uniform float uPrism;
        uniform float uExit;
        uniform float uGlowScale;
        uniform float uAlphaBoost;

        uniform float3 uP0;
        uniform float3 uP1;
        uniform float3 uP2;
        uniform float3 uP3;
        uniform float3 uP4;
        uniform float3 uP5;
        uniform float3 uP6;
        uniform float3 uP7;

        uniform float3 uB0;
        uniform float3 uB1;
        uniform float3 uB2;
        uniform float3 uB3;
        uniform float3 uB4;
        uniform float3 uB5;
        uniform float3 uB6;
        uniform float3 uB7;

        const float PI = 3.14159265359;
        const float HALF_PI = 1.57079632679;
        const float TAU = 6.28318530718;

        float circDist(float a, float b) {
            float d = abs(a - b);
            return min(d, 1.0 - d);
        }

        float3 palLookup(int idx) {
            if (idx == 0) return uP0;
            if (idx == 1) return uP1;
            if (idx == 2) return uP2;
            if (idx == 3) return uP3;
            if (idx == 4) return uP4;
            if (idx == 5) return uP5;
            if (idx == 6) return uP6;
            return uP7;
        }

        float3 blobColor(float u, float3 b, float3 pCol, inout float wsum) {
            float d = circDist(u, b.x);
            float sigma = 0.032 + 0.044 * b.z;
            float w = exp(-(d * d) / (2.0 * sigma * sigma)) * (0.85 + 0.28 * b.z);
            wsum += w;
            return pCol * w;
        }

        float3 paletteAt(float u) {
            float uu = fract(u);
            float pos = uu * 8.0;
            float base = floor(pos);
            float f = fract(pos);
            f = f * f * (3.0 - 2.0 * f);
            int i0 = int(mod(base, 8.0));
            int i1 = int(mod(base + 1.0, 8.0));
            float3 col = mix(palLookup(i0), palLookup(i1), f) * 0.18;
            float wsum = 0.18;
            col += blobColor(uu, uB0, uP0, wsum);
            col += blobColor(uu, uB1, uP1, wsum);
            col += blobColor(uu, uB2, uP2, wsum);
            col += blobColor(uu, uB3, uP3, wsum);
            col += blobColor(uu, uB4, uP4, wsum);
            col += blobColor(uu, uB5, uP5, wsum);
            col += blobColor(uu, uB6, uP6, wsum);
            col += blobColor(uu, uB7, uP7, wsum);
            return col / wsum;
        }

        float3 prismPaletteAt(float u, float sDp) {
            float3 baseCol = paletteAt(u);
            if (uPrism <= 0.01) return baseCol;
            float shift = 0.022 * uPrism * (0.55 + 0.45 * exp(-sDp / 14.0));
            float3 cR = paletteAt(u + shift);
            float3 cB = paletteAt(u - shift);
            float3 dispersed = float3(cR.r, baseCol.g, cB.b);
            return mix(baseCol, dispersed, clamp(uPrism * 0.72, 0.0, 0.9));
        }

        float3 vividCol(float3 c, float vivid) {
            float l = dot(c, float3(0.2126, 0.7152, 0.0722));
            return clamp(mix(float3(l), c, vivid), 0.0, 1.45);
        }

        float perimeterCoord(float2 p, float2 h, float4 rr) {
            float tl = rr.x, tr = rr.y, br = rr.z, bl = rr.w;
            float arcTL = tl * HALF_PI, arcTR = tr * HALF_PI;
            float arcBR = br * HALF_PI, arcBL = bl * HALF_PI;
            float lTop = max(0.0, 2.0 * h.x - tl - tr);
            float lRight = max(0.0, 2.0 * h.y - tr - br);
            float lBottom = max(0.0, 2.0 * h.x - br - bl);
            float lLeft = max(0.0, 2.0 * h.y - bl - tl);
            float total = max(1.0, lTop + arcTR + lRight + arcBR + lBottom + arcBL + lLeft + arcTL);
            float s = total * 0.5;
            if (p.x <= 0.0 && p.y <= 0.0) {
                if (p.x < -h.x + tl && p.y < -h.y + tl) {
                    float2 c = float2(-h.x + tl, -h.y + tl);
                    float q = clamp((atan(p.y - c.y, p.x - c.x) + PI) / HALF_PI, 0.0, 1.0);
                    s = total - arcTL + q * arcTL;
                } else if (p.y < -h.y + tl) {
                    s = clamp(p.x + h.x - tl, 0.0, lTop);
                } else {
                    s = total - arcTL - clamp(p.y + h.y - tl, 0.0, lLeft);
                }
            } else if (p.x > 0.0 && p.y <= 0.0) {
                if (p.x > h.x - tr && p.y < -h.y + tr) {
                    float2 c = float2(h.x - tr, -h.y + tr);
                    float q = clamp((atan(p.y - c.y, p.x - c.x) + HALF_PI) / HALF_PI, 0.0, 1.0);
                    s = lTop + q * arcTR;
                } else if (p.y < -h.y + tr) {
                    s = clamp(p.x + h.x - tl, 0.0, lTop);
                } else {
                    s = lTop + arcTR + clamp(p.y + h.y - tr, 0.0, lRight);
                }
            } else if (p.x > 0.0 && p.y > 0.0) {
                if (p.x > h.x - br && p.y > h.y - br) {
                    float2 c = float2(h.x - br, h.y - br);
                    float q = clamp(atan(p.y - c.y, p.x - c.x) / HALF_PI, 0.0, 1.0);
                    s = lTop + arcTR + lRight + q * arcBR;
                } else if (p.y > h.y - br) {
                    s = lTop + arcTR + lRight + arcBR + clamp((h.x - br) - p.x, 0.0, lBottom);
                } else {
                    s = lTop + arcTR + clamp(p.y + h.y - tr, 0.0, lRight);
                }
            } else {
                if (p.x < -h.x + bl && p.y > h.y - bl) {
                    float2 c = float2(-h.x + bl, h.y - bl);
                    float q = clamp((atan(p.y - c.y, p.x - c.x) - HALF_PI) / HALF_PI, 0.0, 1.0);
                    s = lTop + arcTR + lRight + arcBR + lBottom + q * arcBL;
                } else if (p.y > h.y - bl) {
                    s = lTop + arcTR + lRight + arcBR + clamp((h.x - br) - p.x, 0.0, lBottom);
                } else {
                    s = lTop + arcTR + lRight + arcBR + lBottom + arcBL + clamp((h.y - bl) - p.y, 0.0, lLeft);
                }
            }
            return fract(s / total);
        }

        half4 main(float2 fragCoord) {
            float2 h = 0.5 * uSize;
            float2 p = fragCoord - h;

            float r = (p.x < 0.0) ? ((p.y < 0.0) ? uRadii.x : uRadii.w)
                                  : ((p.y < 0.0) ? uRadii.y : uRadii.z);
            float2 q = abs(p) - h + float2(r);
            float sd = min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
            float dIn = -sd / uPxPerDp;
            if (dIn < -0.35 || uAlpha <= 0.002) {
                return half4(0.0);
            }

            float s = max(dIn, 0.0);
            float u = perimeterCoord(p, h, uRadii);
            float cd = circDist(u, uOriginU);
            float cdOpp = circDist(u, fract(uOriginU + 0.5));

            // Origin radial distance & ignition filament
            float axisT = (uFilmAxis < 0.5) ? (p.y / h.y * 0.5 + 0.5)
                                            : (p.x / h.x * 0.5 + 0.5);
            float2 originPx = uFilmOrigin * h;
            float rDp = length(p - originPx) / uPxPerDp;

            float2 fromOrigin = p - originPx;
            float along = (uFilmAxis < 0.5) ? fromOrigin.y : fromOrigin.x;
            float perp = (uFilmAxis < 0.5) ? fromOrigin.x : fromOrigin.y;
            float halfPx = uOriginLineHalfDp * uPxPerDp;
            float over = max(abs(along) - halfPx, 0.0);
            float lineDp = sqrt(over * over + perp * perp) / uPxPerDp;

            float microScale = max(0.55, uGlowScale);
            float radLen = max(10.0, 25.0 * uWidth * microScale);
            float rad = exp(-pow(lineDp / radLen, 2.0)) * uRadiance;
            float radHot = exp(-pow(lineDp / (radLen * 0.38), 2.0)) * uRadiance;

            // Mode 0/1 reveal signals
            float originMask = smoothstep(0.94, 0.992, -dot(p / h, uSweepDir));
            float originStrip = originMask * uOriginStrip;
            float otherLit = (1.0 - smoothstep(uOtherReach - 0.005, uOtherReach + 0.032, cdOpp)) * uOtherPresence;
            float otherFront = exp(-pow((cdOpp - uOtherReach) / 0.024, 2.0)) * uOtherFront;

            // Mode 2 (Dual Orbit) comet trails
            float orbitLit = (1.0 - smoothstep(uOrbitReach - 0.006, uOrbitReach + 0.025, cd)) * uOrbitPresence;
            float orbitHead = exp(-pow((cd - uOrbitReach) / 0.022, 2.0)) * uOrbitComet;
            float meet = exp(-pow(cdOpp / 0.034, 2.0)) * uMeet;

            float reveal = clamp(
                originStrip + otherLit + 0.95 * otherFront +
                orbitLit + 1.05 * orbitHead + 0.85 * meet +
                uWholeRing + 0.45 * rad + 0.95 * radHot,
                0.0, 1.0
            );

            // Organic voice-driven harmonic edge thickness ripple
            float waveMod = 1.0 + (0.08 + 0.16 * uVoice) * sin(TAU * (3.0 * u - 0.42 * uFlow))
                          + (0.05 + 0.10 * uVoice) * sin(TAU * (5.0 * u + 0.65 * uFlow));
            float breathe = 0.92 + 0.08 * sin(TAU * (1.45 * u - 0.12 * uFlow)
                          + 0.55 * sin(TAU * (0.65 * u + 0.05 * uFlow)));

            // 4-stage optical edge halo
            float voiceBoost = 1.0 + 0.48 * uVoice;
            float crest = 1.0 + 0.24 * otherFront + 0.30 * orbitHead + 0.22 * meet + 0.26 * rad + 0.14 * uBloom;
            float gw = max(0.08, uWidth * uGlowScale * voiceBoost * crest * waveMod * (1.0 - 0.40 * uExit));

            float h1 = exp(-s / (1.55 * gw));
            float h2 = exp(-s / (5.2 * gw));
            float h3 = exp(-s / (14.5 * gw));
            float h4 = exp(-s / (28.0 * gw));
            float halo = 0.40 * h1 + 0.32 * h2 + 0.19 * h3 + 0.09 * h4;
            halo *= 1.0 - smoothstep(32.0 * gw, 50.0 * gw, s);

            float coreW = max(0.75, 1.24 * uWidth * uGlowScale * (1.0 + 0.22 * uVoice) * (1.0 + 0.14 * uBloom) * (1.0 - 0.20 * uExit));
            float core = exp(-pow(s / coreW, 2.0));
            float edgeAA = smoothstep(-0.28, 0.50, dIn);

            float energy = (0.96 * halo * breathe + 0.54 * core)
                         * (1.0 + 0.20 * otherFront + 0.26 * orbitHead + 0.18 * meet + 0.24 * rad + 0.16 * uBloom);
            energy += (0.72 * otherFront + 0.88 * orbitHead + 0.42 * meet + 0.62 * rad + 0.90 * radHot)
                      * (0.52 * halo + 0.96 * core);
            energy *= 0.98 + 0.08 * uVoice + 0.05 * uBloom;

            float aMain = uAlpha * reveal * edgeAA * clamp(energy * (0.95 + 0.06 * uRimVivid) * uAlphaBoost, 0.0, 1.0);
            float aMicro = uAlpha * edgeAA * clamp((0.72 * rad + 0.96 * radHot) * uAlphaBoost, 0.0, 0.96);

            float3 paletteCol = prismPaletteAt(u, s);
            float3 col = paletteCol * (1.14 + 0.36 * uVoice + 0.26 * core + 0.18 * otherFront
                                       + 0.22 * orbitHead + 0.14 * meet + 0.12 * uBloom + 0.14 * rad);
            col = vividCol(col, uRimVivid);
            float whiteMix = clamp(0.11 * core + 0.82 * otherFront + 0.88 * orbitHead
                                   + 0.62 * meet + 0.82 * radHot + 0.42 * rad, 0.0, 0.96);
            col = mix(col, float3(1.0, 0.99, 0.99), whiteMix);
            // Filmic soft highlight roll-off to keep bright colors lush instead of clipped
            col = col / (1.0 + 0.12 * col);

            float3 microCol = vividCol(paletteCol * 1.18, uRimVivid);
            microCol = mix(microCol, float3(1.0, 0.99, 0.99), clamp(0.45 * rad + 0.92 * radHot, 0.0, 0.96));
            microCol = clamp(microCol, 0.0, 1.0);

            // Translucent iridescent radial glass veil
            float edgeSoft = max(8.0, uFilmMaxRadiusDp * 0.048);
            float cover = 1.0 - smoothstep(uFilmRadius - edgeSoft, uFilmRadius + edgeSoft, rDp);
            float filmEdgeBand = exp(-pow((rDp - (uFilmRadius - edgeSoft * 0.32)) / (edgeSoft * 0.78), 2.0)) * uFilmEdge;
            float filmU = fract(uOriginU + (axisT - uFilmOriginPos) * uFilmColorSpan
                                + 0.010 * sin(p.x / h.x * 2.9 + p.y / h.y * 2.1 + uFlow * 0.85));
            float3 filmCol = vividCol(paletteAt(filmU), uFilmVivid);
            float shimmer = 0.88 + 0.12 * sin(p.x / h.x * 5.2 + p.y / h.y * 3.6 + uFlow * 1.1);
            filmCol *= 1.16 * shimmer;
            filmCol = mix(filmCol, float3(1.0, 0.985, 0.99), clamp(0.08 + 0.28 * filmEdgeBand, 0.0, 0.56));
            filmCol = clamp(filmCol, 0.0, 1.0);

            float filmPower = 0.90 + 0.10 * uFilmVivid;
            float aFilm = clamp(uAlpha * (0.115 * cover * uFilmAlpha * filmPower + 0.20 * filmEdgeBand) * uAlphaBoost, 0.0, 0.44);

            float aPrev = aMain + aMicro * (1.0 - aMain);
            float3 rgb = col * aMain + microCol * aMicro * (1.0 - aMain);
            float a = aPrev + aFilm * (1.0 - aPrev);
            if (a < 0.003) {
                return half4(0.0);
            }
            rgb += filmCol * aFilm * (1.0 - aPrev);
            // Clamp premultiplied channels safely within [0, a]
            float3 finalRgb = clamp(rgb, float3(0.0), float3(a));
            return half4(finalRgb, clamp(a, 0.0, 1.0));
        }
    """.trimIndent()

    val GLSL_VERTEX: String = """
        attribute vec2 aPosition;
        varying vec2 vUv;
        void main() {
            vUv = aPosition * 0.5 + 0.5;
            gl_Position = vec4(aPosition, 0.0, 1.0);
        }
    """.trimIndent()

    val GLSL_FRAGMENT: String = """
        #version 100
        precision highp float;
        varying vec2 vUv;

        uniform vec2 uSize;
        uniform float uPxPerDp;
        uniform vec4 uRadii;
        uniform float uAlpha;
        uniform float uVoice;
        uniform float uWidth;
        uniform float uOriginU;
        uniform float uFlow;
        uniform float uBloom;
        uniform float uMeet;
        uniform vec2 uFilmOrigin;
        uniform float uFilmRadius;
        uniform float uFilmMaxRadiusDp;
        uniform float uFilmAlpha;
        uniform float uFilmEdge;
        uniform float uFilmAxis;
        uniform float uFilmOriginPos;
        uniform float uFilmColorSpan;
        uniform vec2 uSweepDir;
        uniform float uOriginStrip;
        uniform float uOtherReach;
        uniform float uOtherPresence;
        uniform float uOtherFront;
        uniform float uOrbitReach;
        uniform float uOrbitPresence;
        uniform float uOrbitComet;
        uniform float uWholeRing;
        uniform float uRadiance;
        uniform float uOriginLineHalfDp;
        uniform float uRimVivid;
        uniform float uFilmVivid;
        uniform float uPrism;
        uniform float uExit;
        uniform float uGlowScale;
        uniform float uAlphaBoost;
        uniform vec3 uPalette[8];
        uniform vec3 uBlobs[8];

        const float PI = 3.14159265359;
        const float HALF_PI = 1.57079632679;
        const float TAU = 6.28318530718;

        float circDist(float a, float b) {
            float d = abs(a - b);
            return min(d, 1.0 - d);
        }

        vec3 palLookup(int idx) {
            if (idx == 0) return uPalette[0];
            if (idx == 1) return uPalette[1];
            if (idx == 2) return uPalette[2];
            if (idx == 3) return uPalette[3];
            if (idx == 4) return uPalette[4];
            if (idx == 5) return uPalette[5];
            if (idx == 6) return uPalette[6];
            return uPalette[7];
        }

        vec3 paletteAt(float u) {
            float uu = fract(u);
            float pos = uu * 8.0;
            float base = floor(pos);
            float f = fract(pos);
            f = f * f * (3.0 - 2.0 * f);
            int i0 = int(mod(base, 8.0));
            int i1 = int(mod(base + 1.0, 8.0));
            vec3 col = mix(palLookup(i0), palLookup(i1), f) * 0.18;
            float wsum = 0.18;
            for (int i = 0; i < 8; i++) {
                vec3 b = uBlobs[i];
                float d = circDist(uu, b.x);
                float sigma = 0.032 + 0.044 * b.z;
                float w = exp(-(d * d) / (2.0 * sigma * sigma)) * (0.85 + 0.28 * b.z);
                col += uPalette[i] * w;
                wsum += w;
            }
            return col / wsum;
        }

        vec3 prismPaletteAt(float u, float sDp) {
            vec3 baseCol = paletteAt(u);
            if (uPrism <= 0.01) return baseCol;
            float shift = 0.022 * uPrism * (0.55 + 0.45 * exp(-sDp / 14.0));
            vec3 cR = paletteAt(u + shift);
            vec3 cB = paletteAt(u - shift);
            vec3 dispersed = vec3(cR.r, baseCol.g, cB.b);
            return mix(baseCol, dispersed, clamp(uPrism * 0.72, 0.0, 0.9));
        }

        vec3 vividCol(vec3 c, float vivid) {
            float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
            return clamp(mix(vec3(l), c, vivid), 0.0, 1.45);
        }

        float perimeterCoord(vec2 p, vec2 h, vec4 rr) {
            float tl = rr.x, tr = rr.y, br = rr.z, bl = rr.w;
            float arcTL = tl * HALF_PI, arcTR = tr * HALF_PI;
            float arcBR = br * HALF_PI, arcBL = bl * HALF_PI;
            float lTop = max(0.0, 2.0 * h.x - tl - tr);
            float lRight = max(0.0, 2.0 * h.y - tr - br);
            float lBottom = max(0.0, 2.0 * h.x - br - bl);
            float lLeft = max(0.0, 2.0 * h.y - bl - tl);
            float total = max(1.0, lTop + arcTR + lRight + arcBR + lBottom + arcBL + lLeft + arcTL);
            float s = total * 0.5;
            if (p.x <= 0.0 && p.y <= 0.0) {
                if (p.x < -h.x + tl && p.y < -h.y + tl) {
                    vec2 c = vec2(-h.x + tl, -h.y + tl);
                    float q = clamp((atan(p.y - c.y, p.x - c.x) + PI) / HALF_PI, 0.0, 1.0);
                    s = total - arcTL + q * arcTL;
                } else if (p.y < -h.y + tl) {
                    s = clamp(p.x + h.x - tl, 0.0, lTop);
                } else {
                    s = total - arcTL - clamp(p.y + h.y - tl, 0.0, lLeft);
                }
            } else if (p.x > 0.0 && p.y <= 0.0) {
                if (p.x > h.x - tr && p.y < -h.y + tr) {
                    vec2 c = vec2(h.x - tr, -h.y + tr);
                    float q = clamp((atan(p.y - c.y, p.x - c.x) + HALF_PI) / HALF_PI, 0.0, 1.0);
                    s = lTop + q * arcTR;
                } else if (p.y < -h.y + tr) {
                    s = clamp(p.x + h.x - tl, 0.0, lTop);
                } else {
                    s = lTop + arcTR + clamp(p.y + h.y - tr, 0.0, lRight);
                }
            } else if (p.x > 0.0 && p.y > 0.0) {
                if (p.x > h.x - br && p.y > h.y - br) {
                    vec2 c = vec2(h.x - br, h.y - br);
                    float q = clamp(atan(p.y - c.y, p.x - c.x) / HALF_PI, 0.0, 1.0);
                    s = lTop + arcTR + lRight + q * arcBR;
                } else if (p.y > h.y - br) {
                    s = lTop + arcTR + lRight + arcBR + clamp((h.x - br) - p.x, 0.0, lBottom);
                } else {
                    s = lTop + arcTR + clamp(p.y + h.y - tr, 0.0, lRight);
                }
            } else {
                if (p.x < -h.x + bl && p.y > h.y - bl) {
                    vec2 c = vec2(-h.x + bl, h.y - bl);
                    float q = clamp((atan(p.y - c.y, p.x - c.x) - HALF_PI) / HALF_PI, 0.0, 1.0);
                    s = lTop + arcTR + lRight + arcBR + lBottom + q * arcBL;
                } else if (p.y > h.y - bl) {
                    s = lTop + arcTR + lRight + arcBR + clamp((h.x - br) - p.x, 0.0, lBottom);
                } else {
                    s = lTop + arcTR + lRight + arcBR + lBottom + arcBL + clamp((h.y - bl) - p.y, 0.0, lLeft);
                }
            }
            return fract(s / total);
        }

        void main() {
            vec2 p = vec2(vUv.x, 1.0 - vUv.y) * uSize - 0.5 * uSize;
            vec2 h = 0.5 * uSize;
            float r = p.x < 0.0 ? (p.y < 0.0 ? uRadii.x : uRadii.w)
                                : (p.y < 0.0 ? uRadii.y : uRadii.z);
            vec2 q = abs(p) - h + vec2(r);
            float sd = min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
            float dIn = -sd / uPxPerDp;
            if (dIn < -0.35 || uAlpha <= 0.002) discard;

            float s = max(dIn, 0.0);
            float u = perimeterCoord(p, h, uRadii);
            float cd = circDist(u, uOriginU);
            float cdOpp = circDist(u, fract(uOriginU + 0.5));

            float axisT = (uFilmAxis < 0.5) ? (p.y / h.y * 0.5 + 0.5)
                                            : (p.x / h.x * 0.5 + 0.5);
            vec2 originPx = uFilmOrigin * h;
            float rDp = length(p - originPx) / uPxPerDp;

            vec2 fromOrigin = p - originPx;
            float along = (uFilmAxis < 0.5) ? fromOrigin.y : fromOrigin.x;
            float perp = (uFilmAxis < 0.5) ? fromOrigin.x : fromOrigin.y;
            float halfPx = uOriginLineHalfDp * uPxPerDp;
            float over = max(abs(along) - halfPx, 0.0);
            float lineDp = sqrt(over * over + perp * perp) / uPxPerDp;

            float microScale = max(0.55, uGlowScale);
            float radLen = max(10.0, 25.0 * uWidth * microScale);
            float rad = exp(-pow(lineDp / radLen, 2.0)) * uRadiance;
            float radHot = exp(-pow(lineDp / (radLen * 0.38), 2.0)) * uRadiance;

            float originMask = smoothstep(0.94, 0.992, -dot(p / h, uSweepDir));
            float originStrip = originMask * uOriginStrip;
            float otherLit = (1.0 - smoothstep(uOtherReach - 0.005, uOtherReach + 0.032, cdOpp)) * uOtherPresence;
            float otherFront = exp(-pow((cdOpp - uOtherReach) / 0.024, 2.0)) * uOtherFront;

            float orbitLit = (1.0 - smoothstep(uOrbitReach - 0.006, uOrbitReach + 0.025, cd)) * uOrbitPresence;
            float orbitHead = exp(-pow((cd - uOrbitReach) / 0.022, 2.0)) * uOrbitComet;
            float meet = exp(-pow(cdOpp / 0.034, 2.0)) * uMeet;

            float reveal = clamp(
                originStrip + otherLit + 0.95 * otherFront +
                orbitLit + 1.05 * orbitHead + 0.85 * meet +
                uWholeRing + 0.45 * rad + 0.95 * radHot,
                0.0, 1.0
            );

            float waveMod = 1.0 + (0.08 + 0.16 * uVoice) * sin(TAU * (3.0 * u - 0.42 * uFlow))
                          + (0.05 + 0.10 * uVoice) * sin(TAU * (5.0 * u + 0.65 * uFlow));
            float breathe = 0.92 + 0.08 * sin(TAU * (1.45 * u - 0.12 * uFlow)
                          + 0.55 * sin(TAU * (0.65 * u + 0.05 * uFlow)));

            float voiceBoost = 1.0 + 0.48 * uVoice;
            float crest = 1.0 + 0.24 * otherFront + 0.30 * orbitHead + 0.22 * meet + 0.26 * rad + 0.14 * uBloom;
            float gw = max(0.08, uWidth * uGlowScale * voiceBoost * crest * waveMod * (1.0 - 0.40 * uExit));

            float h1 = exp(-s / (1.55 * gw));
            float h2 = exp(-s / (5.2 * gw));
            float h3 = exp(-s / (14.5 * gw));
            float h4 = exp(-s / (28.0 * gw));
            float halo = 0.40 * h1 + 0.32 * h2 + 0.19 * h3 + 0.09 * h4;
            halo *= 1.0 - smoothstep(32.0 * gw, 50.0 * gw, s);

            float coreW = max(0.75, 1.24 * uWidth * uGlowScale * (1.0 + 0.22 * uVoice) * (1.0 + 0.14 * uBloom) * (1.0 - 0.20 * uExit));
            float core = exp(-pow(s / coreW, 2.0));
            float edgeAA = smoothstep(-0.28, 0.50, dIn);

            float energy = (0.96 * halo * breathe + 0.54 * core)
                         * (1.0 + 0.20 * otherFront + 0.26 * orbitHead + 0.18 * meet + 0.24 * rad + 0.16 * uBloom);
            energy += (0.72 * otherFront + 0.88 * orbitHead + 0.42 * meet + 0.62 * rad + 0.90 * radHot)
                      * (0.52 * halo + 0.96 * core);
            energy *= 0.98 + 0.08 * uVoice + 0.05 * uBloom;

            float aMain = uAlpha * reveal * edgeAA * clamp(energy * (0.95 + 0.06 * uRimVivid) * uAlphaBoost, 0.0, 1.0);
            float aMicro = uAlpha * edgeAA * clamp((0.72 * rad + 0.96 * radHot) * uAlphaBoost, 0.0, 0.96);

            vec3 paletteCol = prismPaletteAt(u, s);
            vec3 col = paletteCol * (1.14 + 0.36 * uVoice + 0.26 * core + 0.18 * otherFront
                                     + 0.22 * orbitHead + 0.14 * meet + 0.12 * uBloom + 0.14 * rad);
            col = vividCol(col, uRimVivid);
            float whiteMix = clamp(0.11 * core + 0.82 * otherFront + 0.88 * orbitHead
                                   + 0.62 * meet + 0.82 * radHot + 0.42 * rad, 0.0, 0.96);
            col = mix(col, vec3(1.0, 0.99, 0.99), whiteMix);
            col = col / (1.0 + 0.12 * col);

            vec3 microCol = vividCol(paletteCol * 1.18, uRimVivid);
            microCol = mix(microCol, vec3(1.0, 0.99, 0.99), clamp(0.45 * rad + 0.92 * radHot, 0.0, 0.96));
            microCol = clamp(microCol, 0.0, 1.0);

            float edgeSoft = max(8.0, uFilmMaxRadiusDp * 0.048);
            float cover = 1.0 - smoothstep(uFilmRadius - edgeSoft, uFilmRadius + edgeSoft, rDp);
            float filmEdgeBand = exp(-pow((rDp - (uFilmRadius - edgeSoft * 0.32)) / (edgeSoft * 0.78), 2.0)) * uFilmEdge;
            float filmU = fract(uOriginU + (axisT - uFilmOriginPos) * uFilmColorSpan
                                + 0.010 * sin(p.x / h.x * 2.9 + p.y / h.y * 2.1 + uFlow * 0.85));
            vec3 filmCol = vividCol(paletteAt(filmU), uFilmVivid);
            float shimmer = 0.88 + 0.12 * sin(p.x / h.x * 5.2 + p.y / h.y * 3.6 + uFlow * 1.1);
            filmCol *= 1.16 * shimmer;
            filmCol = mix(filmCol, vec3(1.0, 0.985, 0.99), clamp(0.08 + 0.28 * filmEdgeBand, 0.0, 0.56));
            filmCol = clamp(filmCol, 0.0, 1.0);

            float filmPower = 0.90 + 0.10 * uFilmVivid;
            float aFilm = clamp(uAlpha * (0.115 * cover * uFilmAlpha * filmPower + 0.20 * filmEdgeBand) * uAlphaBoost, 0.0, 0.44);

            float aPrev = aMain + aMicro * (1.0 - aMain);
            vec3 rgb = col * aMain + microCol * aMicro * (1.0 - aMain);
            float a = aPrev + aFilm * (1.0 - aPrev);
            if (a < 0.003) discard;
            rgb += filmCol * aFilm * (1.0 - aPrev);
            vec3 finalRgb = clamp(rgb, vec3(0.0), vec3(a));
            gl_FragColor = vec4(finalRgb, clamp(a, 0.0, 1.0));
        }
    """.trimIndent()
}
