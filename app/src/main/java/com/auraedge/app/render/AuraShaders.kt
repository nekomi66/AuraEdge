package com.auraedge.app.render

/**
 * Dual-backend GPU shaders (AGSL RuntimeShader for API 33+, GLSL ES 2.0 for API 26–32)
 * implementing the exact luminous 3-scale edge halo, sharp specular rim, liquid-silk
 * Gaussian color blobs, and translucent radial glass membrane with touch-passthrough
 * luminance compensation.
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
        uniform float uWholeRing;
        uniform float uRadiance;
        uniform float uOriginLineHalfDp;
        uniform float uRimVivid;
        uniform float uFilmVivid;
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

        const float PI = 3.141592653589793;
        const float HALF_PI = 1.5707963267948966;
        const float TAU = 6.283185307179586;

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

        float3 blobAccum(float u, float3 b, float3 pCol, inout float wsum) {
            float d = circDist(u, b.x);
            float sigma = 0.024 + 0.038 * b.z;
            float w = exp(-(d * d) / (2.0 * sigma * sigma));
            w *= 0.82 + 0.25 * b.z;
            wsum += w;
            return pCol * w;
        }

        float3 paletteAt(float u) {
            float pos = u * 8.0;
            float base = floor(pos);
            float f = fract(pos);
            f = f * f * (3.0 - 2.0 * f);
            int i0 = int(mod(base, 8.0));
            int i1 = int(mod(base + 1.0, 8.0));
            float3 col = mix(palLookup(i0), palLookup(i1), f) * 0.14;
            float wsum = 0.14;
            col += blobAccum(u, uB0, uP0, wsum);
            col += blobAccum(u, uB1, uP1, wsum);
            col += blobAccum(u, uB2, uP2, wsum);
            col += blobAccum(u, uB3, uP3, wsum);
            col += blobAccum(u, uB4, uP4, wsum);
            col += blobAccum(u, uB5, uP5, wsum);
            col += blobAccum(u, uB6, uP6, wsum);
            col += blobAccum(u, uB7, uP7, wsum);
            return col / wsum;
        }

        float3 vividCol(float3 c, float vivid) {
            float l = dot(c, float3(0.2126, 0.7152, 0.0722));
            return clamp(mix(float3(l), c, vivid), 0.0, 1.35);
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
                } else if (p.x < -h.x + tl) {
                    s = total - arcTL - clamp(p.y + h.y - tl, 0.0, lLeft);
                }
            } else if (p.x > 0.0 && p.y <= 0.0) {
                if (p.x > h.x - tr && p.y < -h.y + tr) {
                    float2 c = float2(h.x - tr, -h.y + tr);
                    float q = clamp((atan(p.y - c.y, p.x - c.x) + HALF_PI) / HALF_PI, 0.0, 1.0);
                    s = lTop + q * arcTR;
                } else if (p.y < -h.y + tr) {
                    s = clamp(p.x + h.x - tl, 0.0, lTop);
                } else if (p.x > h.x - tr) {
                    s = lTop + arcTR + clamp(p.y + h.y - tr, 0.0, lRight);
                }
            } else if (p.x > 0.0 && p.y > 0.0) {
                if (p.x > h.x - br && p.y > h.y - br) {
                    float2 c = float2(h.x - br, h.y - br);
                    float q = clamp(atan(p.y - c.y, p.x - c.x) / HALF_PI, 0.0, 1.0);
                    s = lTop + arcTR + lRight + q * arcBR;
                } else if (p.y > h.y - br) {
                    s = lTop + arcTR + lRight + arcBR + clamp((h.x - br) - p.x, 0.0, lBottom);
                } else if (p.x > h.x - br) {
                    s = lTop + arcTR + clamp(p.y + h.y - tr, 0.0, lRight);
                }
            } else {
                if (p.x < -h.x + bl && p.y > h.y - bl) {
                    float2 c = float2(-h.x + bl, h.y - bl);
                    float q = clamp((atan(p.y - c.y, p.x - c.x) - HALF_PI) / HALF_PI, 0.0, 1.0);
                    s = lTop + arcTR + lRight + arcBR + lBottom + q * arcBL;
                } else if (p.y > h.y - bl) {
                    s = lTop + arcTR + lRight + arcBR + clamp((h.x - br) - p.x, 0.0, lBottom);
                } else if (p.x < -h.x + bl) {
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
            if (dIn < -0.25 || uAlpha <= 0.002) {
                return half4(0.0);
            }
            float s = max(dIn, 0.0);
            float u = perimeterCoord(p, h, uRadii);

            float axisT = (uFilmAxis < 0.5) ? (p.y / h.y * 0.5 + 0.5)
                                            : (p.x / h.x * 0.5 + 0.5);
            float2 originPx = uFilmOrigin * h;
            float rDp = length(p - originPx) / uPxPerDp;

            float originMask = smoothstep(0.955, 0.992, -dot(p / h, uSweepDir));
            float originStrip = originMask * uOriginStrip;
            float cdOpp = circDist(u, fract(uOriginU + 0.5));
            float otherLit = (1.0 - smoothstep(uOtherReach - 0.004, uOtherReach + 0.028, cdOpp))
                           * uOtherPresence;
            float otherFront = exp(-pow((cdOpp - uOtherReach) / 0.024, 2.0)) * uOtherFront;
            float meet = exp(-pow(cdOpp / 0.030, 2.0)) * uMeet;

            float microScale = max(0.62, uGlowScale);
            float radLen = max(11.0, 24.0 * uWidth * microScale);
            float2 fromOrigin = p - originPx;
            float along = (uFilmAxis < 0.5) ? fromOrigin.y : fromOrigin.x;
            float perp = (uFilmAxis < 0.5) ? fromOrigin.x : fromOrigin.y;
            float halfPx = uOriginLineHalfDp * uPxPerDp;
            float over = max(abs(along) - halfPx, 0.0);
            float lineDp = sqrt(over * over + perp * perp) / uPxPerDp;
            float rad = exp(-pow(lineDp / radLen, 2.0)) * uRadiance;
            float radHot = exp(-pow(lineDp / (radLen * 0.42), 2.0)) * uRadiance;

            float reveal = clamp(originStrip + otherLit + 0.95 * otherFront + 0.80 * meet
                                 + uWholeRing + 0.45 * rad + 0.95 * radHot, 0.0, 1.0);

            float3 paletteCol = paletteAt(u);
            float breathe = 0.93 + 0.07 * sin(TAU * (1.35 * u - 0.08 * uFlow)
                          + 0.55 * sin(TAU * (0.55 * u + 0.031 * uFlow)));

            float voiceBoost = 1.0 + 0.42 * uVoice;
            float crest = 1.0 + 0.20 * otherFront + 0.16 * meet + 0.26 * rad + 0.12 * uBloom;
            float gw = max(0.08, uWidth * uGlowScale * voiceBoost * crest * (1.0 - 0.42 * uExit));
            float h1 = exp(-s / (1.7 * gw));
            float h2 = exp(-s / (5.5 * gw));
            float h3 = exp(-s / (15.0 * gw));
            float halo = 0.44 * h1 + 0.34 * h2 + 0.22 * h3;
            halo *= 1.0 - smoothstep(29.0 * gw, 44.0 * gw, s);
            float coreW = max(0.80, 1.28 * uWidth * uGlowScale * (1.0 + 0.20 * uVoice)
                              * (1.0 + 0.12 * uBloom) * (1.0 - 0.20 * uExit));
            float core = exp(-pow(s / coreW, 2.0));
            float edgeAA = smoothstep(-0.22, 0.52, dIn);

            float energy = (0.94 * halo * breathe + 0.48 * core)
                           * (1.0 + 0.18 * otherFront + 0.14 * meet + 0.24 * rad + 0.14 * uBloom);
            energy += (0.68 * otherFront + 0.30 * meet + 0.60 * rad + 0.85 * radHot)
                      * (0.55 * halo + 0.95 * core);
            energy *= 0.95 + 0.06 * uVoice + 0.04 * uBloom;
            float aMain = uAlpha * reveal * edgeAA
                        * clamp(energy * (0.94 + 0.06 * uRimVivid) * uAlphaBoost, 0.0, 1.0);
            float aMicro = uAlpha * edgeAA * clamp((0.70 * rad + 0.95 * radHot) * uAlphaBoost, 0.0, 0.95);

            float3 col = paletteCol * (1.10 + 0.34 * uVoice + 0.22 * core + 0.16 * otherFront
                                       + 0.10 * meet + 0.10 * uBloom + 0.14 * rad);
            col = vividCol(col, uRimVivid);
            float whiteMix = clamp(0.07 * core + 0.82 * otherFront + 0.50 * meet
                                   + 0.80 * radHot + 0.40 * rad, 0.0, 0.95);
            col = mix(col, float3(1.0, 0.985, 0.98), whiteMix);
            float3 microCol = vividCol(paletteCol * 1.15, uRimVivid);
            microCol = mix(microCol, float3(1.0, 0.985, 0.98),
                           clamp(0.45 * rad + 0.90 * radHot, 0.0, 0.95));

            float edgeSoft = max(8.0, uFilmMaxRadiusDp * 0.046);
            float cover = 1.0 - smoothstep(uFilmRadius - edgeSoft, uFilmRadius + edgeSoft, rDp);
            float filmEdge = exp(-pow((rDp - (uFilmRadius - edgeSoft * 0.35)) / (edgeSoft * 0.80), 2.0))
                           * uFilmEdge;
            float filmU = fract(uOriginU + (axisT - uFilmOriginPos) * uFilmColorSpan
                                + 0.006 * sin(p.x / h.x * 2.7 + p.y / h.y * 1.9 + uFlow * 0.7));
            float3 filmCol = vividCol(paletteAt(filmU), uFilmVivid);
            float haze = 0.90 + 0.10 * sin(p.x / h.x * 5.0 + p.y / h.y * 3.3 + uFlow * 0.8);
            filmCol *= 1.15 * haze;
            filmCol = mix(filmCol, float3(1.0, 0.975, 0.97), clamp(0.06 + 0.22 * filmEdge, 0.0, 0.50));
            float filmPower = 0.90 + 0.10 * uFilmVivid;
            float aFilm = clamp(uAlpha * (0.112 * cover * uFilmAlpha * filmPower + 0.18 * filmEdge) * uAlphaBoost,
                                0.0, 0.42);

            float aPrev = aMain + aMicro * (1.0 - aMain);
            float3 rgb = col * aMain + microCol * aMicro * (1.0 - aMain);
            float a = aPrev + aFilm * (1.0 - aPrev);
            if (a < 0.003) {
                return half4(0.0);
            }
            rgb += filmCol * aFilm * (1.0 - aPrev);
            return half4(clamp(rgb, 0.0, 1.30), clamp(a, 0.0, 1.0));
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
        uniform float uWholeRing;
        uniform float uRadiance;
        uniform float uOriginLineHalfDp;
        uniform float uRimVivid;
        uniform float uFilmVivid;
        uniform float uExit;
        uniform float uGlowScale;
        uniform float uAlphaBoost;
        uniform vec3 uPalette[8];
        uniform vec3 uBlobs[8];

        const float PI = 3.141592653589793;
        const float HALF_PI = 1.5707963267948966;
        const float TAU = 6.283185307179586;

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
                } else if (p.x < -h.x + tl) {
                    s = total - arcTL - clamp(p.y + h.y - tl, 0.0, lLeft);
                }
            } else if (p.x > 0.0 && p.y <= 0.0) {
                if (p.x > h.x - tr && p.y < -h.y + tr) {
                    vec2 c = vec2(h.x - tr, -h.y + tr);
                    float q = clamp((atan(p.y - c.y, p.x - c.x) + HALF_PI) / HALF_PI, 0.0, 1.0);
                    s = lTop + q * arcTR;
                } else if (p.y < -h.y + tr) {
                    s = clamp(p.x + h.x - tl, 0.0, lTop);
                } else if (p.x > h.x - tr) {
                    s = lTop + arcTR + clamp(p.y + h.y - tr, 0.0, lRight);
                }
            } else if (p.x > 0.0 && p.y > 0.0) {
                if (p.x > h.x - br && p.y > h.y - br) {
                    vec2 c = vec2(h.x - br, h.y - br);
                    float q = clamp(atan(p.y - c.y, p.x - c.x) / HALF_PI, 0.0, 1.0);
                    s = lTop + arcTR + lRight + q * arcBR;
                } else if (p.y > h.y - br) {
                    s = lTop + arcTR + lRight + arcBR + clamp((h.x - br) - p.x, 0.0, lBottom);
                } else if (p.x > h.x - br) {
                    s = lTop + arcTR + clamp(p.y + h.y - tr, 0.0, lRight);
                }
            } else {
                if (p.x < -h.x + bl && p.y > h.y - bl) {
                    vec2 c = vec2(-h.x + bl, h.y - bl);
                    float q = clamp((atan(p.y - c.y, p.x - c.x) - HALF_PI) / HALF_PI, 0.0, 1.0);
                    s = lTop + arcTR + lRight + arcBR + lBottom + q * arcBL;
                } else if (p.y > h.y - bl) {
                    s = lTop + arcTR + lRight + arcBR + clamp((h.x - br) - p.x, 0.0, lBottom);
                } else if (p.x < -h.x + bl) {
                    s = lTop + arcTR + lRight + arcBR + lBottom + arcBL + clamp((h.y - bl) - p.y, 0.0, lLeft);
                }
            }
            return fract(s / total);
        }

        vec3 paletteAt(float u) {
            float pos = u * 8.0;
            float base = floor(pos);
            float f = fract(pos);
            f = f * f * (3.0 - 2.0 * f);
            int i0 = int(mod(base, 8.0));
            int i1 = int(mod(base + 1.0, 8.0));
            vec3 col = mix(palLookup(i0), palLookup(i1), f) * 0.14;
            float wsum = 0.14;
            for (int i = 0; i < 8; i++) {
                vec3 b = uBlobs[i];
                float d = circDist(u, b.x);
                float sigma = 0.024 + 0.038 * b.z;
                float w = exp(-(d * d) / (2.0 * sigma * sigma));
                w *= 0.82 + 0.25 * b.z;
                col += uPalette[i] * w;
                wsum += w;
            }
            return col / wsum;
        }

        vec3 vividCol(vec3 c, float vivid) {
            float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
            return clamp(mix(vec3(l), c, vivid), 0.0, 1.35);
        }

        void main() {
            vec2 p = vec2(vUv.x, 1.0 - vUv.y) * uSize - 0.5 * uSize;
            vec2 h = 0.5 * uSize;
            float r = p.x < 0.0 ? (p.y < 0.0 ? uRadii.x : uRadii.w)
                                : (p.y < 0.0 ? uRadii.y : uRadii.z);
            vec2 q = abs(p) - h + vec2(r);
            float sd = min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
            float dIn = -sd / uPxPerDp;
            if (dIn < -0.25 || uAlpha <= 0.002) discard;
            float s = max(dIn, 0.0);
            float u = perimeterCoord(p, h, uRadii);

            float axisT = (uFilmAxis < 0.5) ? (p.y / h.y * 0.5 + 0.5)
                                            : (p.x / h.x * 0.5 + 0.5);
            vec2 originPx = uFilmOrigin * h;
            float rDp = length(p - originPx) / uPxPerDp;

            float originMask = smoothstep(0.955, 0.992, -dot(p / h, uSweepDir));
            float originStrip = originMask * uOriginStrip;
            float cdOpp = circDist(u, fract(uOriginU + 0.5));
            float otherLit = (1.0 - smoothstep(uOtherReach - 0.004, uOtherReach + 0.028, cdOpp))
                           * uOtherPresence;
            float otherFront = exp(-pow((cdOpp - uOtherReach) / 0.024, 2.0)) * uOtherFront;
            float meet = exp(-pow(cdOpp / 0.030, 2.0)) * uMeet;

            float microScale = max(0.62, uGlowScale);
            float radLen = max(11.0, 24.0 * uWidth * microScale);
            vec2 fromOrigin = p - originPx;
            float along = (uFilmAxis < 0.5) ? fromOrigin.y : fromOrigin.x;
            float perp = (uFilmAxis < 0.5) ? fromOrigin.x : fromOrigin.y;
            float halfPx = uOriginLineHalfDp * uPxPerDp;
            float over = max(abs(along) - halfPx, 0.0);
            float lineDp = sqrt(over * over + perp * perp) / uPxPerDp;
            float rad = exp(-pow(lineDp / radLen, 2.0)) * uRadiance;
            float radHot = exp(-pow(lineDp / (radLen * 0.42), 2.0)) * uRadiance;

            float reveal = clamp(originStrip + otherLit + 0.95 * otherFront + 0.80 * meet
                                 + uWholeRing + 0.45 * rad + 0.95 * radHot, 0.0, 1.0);

            vec3 paletteCol = paletteAt(u);
            float breathe = 0.93 + 0.07 * sin(TAU * (1.35 * u - 0.08 * uFlow)
                          + 0.55 * sin(TAU * (0.55 * u + 0.031 * uFlow)));

            float voiceBoost = 1.0 + 0.42 * uVoice;
            float crest = 1.0 + 0.20 * otherFront + 0.16 * meet + 0.26 * rad + 0.12 * uBloom;
            float gw = max(0.08, uWidth * uGlowScale * voiceBoost * crest * (1.0 - 0.42 * uExit));
            float h1 = exp(-s / (1.7 * gw));
            float h2 = exp(-s / (5.5 * gw));
            float h3 = exp(-s / (15.0 * gw));
            float halo = 0.44 * h1 + 0.34 * h2 + 0.22 * h3;
            halo *= 1.0 - smoothstep(29.0 * gw, 44.0 * gw, s);
            float coreW = max(0.80, 1.28 * uWidth * uGlowScale * (1.0 + 0.20 * uVoice)
                              * (1.0 + 0.12 * uBloom) * (1.0 - 0.20 * uExit));
            float core = exp(-pow(s / coreW, 2.0));
            float edgeAA = smoothstep(-0.22, 0.52, dIn);

            float energy = (0.94 * halo * breathe + 0.48 * core)
                           * (1.0 + 0.18 * otherFront + 0.14 * meet + 0.24 * rad + 0.14 * uBloom);
            energy += (0.68 * otherFront + 0.30 * meet + 0.60 * rad + 0.85 * radHot)
                      * (0.55 * halo + 0.95 * core);
            energy *= 0.95 + 0.06 * uVoice + 0.04 * uBloom;
            float aMain = uAlpha * reveal * edgeAA
                        * clamp(energy * (0.94 + 0.06 * uRimVivid) * uAlphaBoost, 0.0, 1.0);
            float aMicro = uAlpha * edgeAA * clamp((0.70 * rad + 0.95 * radHot) * uAlphaBoost, 0.0, 0.95);

            vec3 col = paletteCol * (1.10 + 0.34 * uVoice + 0.22 * core + 0.16 * otherFront
                                     + 0.10 * meet + 0.10 * uBloom + 0.14 * rad);
            col = vividCol(col, uRimVivid);
            float whiteMix = clamp(0.07 * core + 0.82 * otherFront + 0.50 * meet
                                   + 0.80 * radHot + 0.40 * rad, 0.0, 0.95);
            col = mix(col, vec3(1.0, 0.985, 0.98), whiteMix);
            vec3 microCol = vividCol(paletteCol * 1.15, uRimVivid);
            microCol = mix(microCol, vec3(1.0, 0.985, 0.98),
                           clamp(0.45 * rad + 0.90 * radHot, 0.0, 0.95));

            float edgeSoft = max(8.0, uFilmMaxRadiusDp * 0.046);
            float cover = 1.0 - smoothstep(uFilmRadius - edgeSoft, uFilmRadius + edgeSoft, rDp);
            float filmEdge = exp(-pow((rDp - (uFilmRadius - edgeSoft * 0.35)) / (edgeSoft * 0.80), 2.0))
                           * uFilmEdge;
            float filmU = fract(uOriginU + (axisT - uFilmOriginPos) * uFilmColorSpan
                                + 0.006 * sin(p.x / h.x * 2.7 + p.y / h.y * 1.9 + uFlow * 0.7));
            vec3 filmCol = vividCol(paletteAt(filmU), uFilmVivid);
            float haze = 0.90 + 0.10 * sin(p.x / h.x * 5.0 + p.y / h.y * 3.3 + uFlow * 0.8);
            filmCol *= 1.15 * haze;
            filmCol = mix(filmCol, vec3(1.0, 0.975, 0.97), clamp(0.06 + 0.22 * filmEdge, 0.0, 0.50));
            float filmPower = 0.90 + 0.10 * uFilmVivid;
            float aFilm = clamp(uAlpha * (0.112 * cover * uFilmAlpha * filmPower + 0.18 * filmEdge) * uAlphaBoost,
                                0.0, 0.42);

            float aPrev = aMain + aMicro * (1.0 - aMain);
            vec3 rgb = col * aMain + microCol * aMicro * (1.0 - aMain);
            float a = aPrev + aFilm * (1.0 - aPrev);
            if (a < 0.003) discard;
            rgb += filmCol * aFilm * (1.0 - aPrev);
            gl_FragColor = vec4(clamp(rgb, 0.0, 1.30), clamp(a, 0.0, 1.0));
        }
    """.trimIndent()
}
