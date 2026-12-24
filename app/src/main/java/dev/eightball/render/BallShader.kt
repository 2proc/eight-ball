package dev.eightball.render

import dev.eightball.physics.BallSimulation

/**
 * Ray-traced ball. Everything is analytic: a unit sphere of glossy black plastic with a round
 * opening on its +z side, recessed down to a flat window; behind the window a cylinder of tinted
 * liquid that absorbs light with depth (Beer–Lambert), so the die fades in as it floats up to
 * the glass; and the die itself, intersected as the convex hull of its 20 face planes. Lighting
 * is a small procedural photo studio whose softboxes stay fixed in the world as the phone tilts.
 */
internal object BallShader {

    val vertex = """
        #version 300 es
        void main() {
            // One triangle covering the screen.
            vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
            gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
        }
    """.trimIndent()

    val fragment = """
        #version 300 es
        precision highp float;
        precision highp int;

        uniform vec2 uResolution;
        uniform float uFocal;
        uniform vec3 uBallCenter;
        uniform mat3 uBallRot;
        uniform vec3 uDiePos;
        uniform mat3 uDieRot;
        uniform mat3 uLightRot;
        uniform vec3 uFaceNormal[20];
        uniform vec3 uFaceUp[20];
        uniform float uDieInradius;
        uniform float uTriangleRadius;
        uniform float uAtlasScale;
        uniform float uCentroidV;
        uniform sampler2D uAtlas;
        uniform sampler2D uDecal;
        uniform vec3 uPrism;
        uniform vec3 uText;
        uniform vec3 uLiquid;
        uniform vec3 uBgTop;
        uniform vec3 uBgBottom;
        uniform vec3 uGlow;

        out vec4 fragColor;

        const float CHAMBER_R = ${BallSimulation.CHAMBER_RADIUS};
        const float WINDOW_Z = ${BallSimulation.WINDOW_Z};
        const float BACK_Z = ${BallSimulation.BACK_Z};
        const float DECAL_R = 0.46;
        const float GLASS_IOR = 1.33;
        const float RECESS = sqrt(1.0 - CHAMBER_R * CHAMBER_R) - WINDOW_Z;

        vec3 toLinear(vec3 c) { return pow(c, vec3(2.2)); }

        vec3 aces(vec3 x) {
            return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
        }

        float softbox(vec3 d, vec3 axis, vec3 right, vec2 halfSize, float feather) {
            float c = dot(d, axis);
            if (c <= 0.0) return 0.0;
            vec3 up = cross(axis, right);
            vec2 p = vec2(dot(d, right), dot(d, up)) / c;
            vec2 m = 1.0 - smoothstep(halfSize * feather, halfSize, abs(p));
            return m.x * m.y;
        }

        // Studio lighting, looked up by a direction in the light frame.
        vec3 studio(vec3 d) {
            vec3 col = mix(vec3(0.006), vec3(0.045), smoothstep(-0.5, 0.9, d.y));
            vec3 key = normalize(vec3(-0.55, 0.62, 0.72));
            col += vec3(6.0, 5.8, 5.5) * softbox(d, key, normalize(cross(vec3(0.0, 1.0, 0.0), key)), vec2(0.42, 0.26), 0.55);
            vec3 fill = normalize(vec3(0.9, 0.05, 0.3));
            col += vec3(1.1, 1.2, 1.4) * softbox(d, fill, vec3(0.0, 0.0, 1.0), vec2(0.07, 0.55), 0.4);
            vec3 top = normalize(vec3(0.15, 1.0, -0.25));
            col += vec3(1.4) * softbox(d, top, vec3(1.0, 0.0, 0.0), vec2(0.5, 0.35), 0.2);
            // Strip behind and to the left, for a rim along the shell's left edge.
            vec3 rim = normalize(vec3(-0.85, 0.35, -0.4));
            col += vec3(2.2, 2.2, 2.4) * softbox(d, rim, vec3(0.0, 1.0, 0.0), vec2(0.12, 0.7), 0.35);
            return col;
        }

        // The window sees the studio through a soft blur: a faint sky and a gentle bloom of the key.
        vec3 glassReflection(vec3 d) {
            vec3 key = normalize(vec3(-0.55, 0.62, 0.72));
            float bloom = pow(max(dot(d, key), 0.0), 14.0);
            return mix(vec3(0.01), vec3(0.06), smoothstep(-0.5, 0.9, d.y)) + vec3(2.6) * bloom;
        }

        // Rough irradiance for the matte "8" decal and the bezel.
        vec3 diffuseLight(vec3 n) {
            vec3 key = normalize(vec3(-0.55, 0.62, 0.72));
            return vec3(0.08) + vec3(0.9) * max(dot(n, key), 0.0) + vec3(0.12) * max(n.y, 0.0);
        }

        float fresnel(float cosTheta, float f0) {
            return f0 + (1.0 - f0) * pow(1.0 - clamp(cosTheta, 0.0, 1.0), 5.0);
        }

        // Glossy plastic, lit in camera space. albedo is linear.
        vec3 plastic(vec3 n, vec3 rd, vec3 albedo, float gloss) {
            vec3 r = reflect(rd, n);
            float f = fresnel(dot(n, -rd), 0.045);
            vec3 spec = studio(uLightRot * r) * f * gloss;
            return albedo * diffuseLight(uLightRot * n) + spec;
        }

        // Distance along d from o (inside the chamber) to the chamber wall or back.
        float chamberExit(vec3 o, vec3 d) {
            float tBack = d.z < 0.0 ? (BACK_Z - o.z) / d.z : 1e3;
            float a = dot(d.xy, d.xy);
            float tWall = 1e3;
            if (a > 1e-6) {
                float b = dot(o.xy, d.xy);
                float c = dot(o.xy, o.xy) - CHAMBER_R * CHAMBER_R;
                tWall = (-b + sqrt(max(b * b - a * c, 0.0))) / a;
            }
            return min(tBack, tWall);
        }

        // What you see through the window: liquid, and the die if the ray reaches it. Ball space.
        vec3 lookInside(vec3 o, vec3 d) {
            float tExit = chamberExit(o, d);
            vec3 lo = transpose(uDieRot) * (o - uDiePos);
            vec3 ld = transpose(uDieRot) * d;
            float tNear = -1e3;
            float tFar = 1e3;
            int face = -1;
            for (int i = 0; i < 20; i++) {
                vec3 n = uFaceNormal[i];
                float denom = dot(n, ld);
                float dist = uDieInradius - dot(n, lo);
                if (abs(denom) < 1e-6) {
                    if (dist < 0.0) tNear = 1e3;
                    continue;
                }
                float t = dist / denom;
                if (denom < 0.0) {
                    if (t > tNear) { tNear = t; face = i; }
                } else {
                    tFar = min(tFar, t);
                }
            }

            // Absorption: dark liquids swallow light quickly, and each liquid passes its own hue.
            vec3 hue = uLiquid / max(max(uLiquid.r, max(uLiquid.g, uLiquid.b)), 1e-3);
            vec3 sigma = mix(vec3(36.0), vec3(14.0), hue);
            float radial = length(o.xy) / CHAMBER_R;
            vec3 glow = uLiquid * (0.45 + 0.45 * (1.0 - radial * radial));

            if (face < 0 || tNear > tFar || tFar < 0.0 || tNear > tExit) {
                return glow;
            }

            float t = max(tNear, 0.0);
            vec3 x = lo + ld * t;
            vec3 n = uFaceNormal[face];
            vec3 up = uFaceUp[face];
            vec3 right = cross(up, n);
            vec3 local = x - n * uDieInradius;
            vec2 p = vec2(dot(local, right), dot(local, up));

            int column = face - (face / 5) * 5;
            int row = face / 5;
            vec2 cellUv = vec2(0.5 + p.x * uAtlasScale, uCentroidV - p.y * uAtlasScale);
            float ink = texture(uAtlas, (vec2(float(column), float(row)) + cellUv) / vec2(5.0, 4.0)).a;

            // Distance to the nearest triangle edge, for bevelled, slightly darkened edges.
            vec2 v0 = vec2(0.0, 1.0);
            vec2 v1 = vec2(0.8660254, -0.5);
            vec2 v2 = vec2(-0.8660254, -0.5);
            float edge = min(min(dot(p, v0), dot(p, v1)), dot(p, v2)) + uTriangleRadius * 0.5;
            float bevel = smoothstep(0.0, 0.045, edge);

            vec3 nBall = uDieRot * n;
            float light = 0.3 + 0.7 * max(dot(nBall, normalize(vec3(-0.2, 0.3, 1.0))), 0.0);
            vec3 surface = mix(uPrism, uText, ink) * light * mix(0.25, 1.0, bevel);

            // Light travels in through the window to the face and back out again.
            vec3 xBall = o + d * t;
            float depth = t + max(WINDOW_Z - xBall.z, 0.0);
            vec3 transmittance = exp(-sigma * depth);
            return surface * transmittance + glow * (1.0 - transmittance);
        }

        // Shades a ray (ball space origin and direction) that hits the ball at sphere point P.
        vec3 shadeBall(vec3 ro, vec3 rd, vec3 P, float pixel) {
            vec3 rdCam = uBallRot * rd;
            vec3 plasticColor;
            {
                vec3 albedo = vec3(0.008);
                float gloss = 1.0;
                vec2 q = vec2(-P.x, P.y) / DECAL_R;
                if (P.z < 0.0 && dot(q, q) < 1.0) {
                    vec4 decal = texture(uDecal, q * vec2(0.5, -0.5) + 0.5);
                    albedo = mix(albedo, toLinear(decal.rgb) * 1.15, decal.a);
                }
                plasticColor = plastic(uBallRot * P, rdCam, albedo, gloss);
            }

            float r = length(P.xy);
            float inWindow = P.z > 0.0 ? 1.0 - smoothstep(CHAMBER_R - pixel, CHAMBER_R + pixel, r) : 0.0;
            if (inWindow <= 0.0) return plasticColor;

            vec3 windowColor;
            float tGlass = (WINDOW_Z - ro.z) / rd.z;
            vec3 G = ro + rd * tGlass;
            if (rd.z < 0.0 && length(G.xy) < CHAMBER_R) {
                // The window is flat for refraction, but a slight dome in its reflection catches
                // the key light the way real glossy windows do.
                vec3 nCam = uBallRot * normalize(vec3(G.xy * 0.7, 1.0));
                float f = fresnel(dot(nCam, -rdCam), 0.04);
                vec3 inside = lookInside(G, refract(rd, vec3(0.0, 0.0, 1.0), 1.0 / GLASS_IOR));
                // The recess shades the edge of the window.
                float shade = mix(1.0, 0.55, smoothstep(CHAMBER_R - 0.12, CHAMBER_R, length(G.xy)));
                windowColor = inside * shade * (1.0 - f) + glassReflection(uLightRot * reflect(rdCam, nCam)) * f;
            } else {
                // The ray hits the inside wall of the recess.
                float a = dot(rd.xy, rd.xy);
                float b = dot(ro.xy, rd.xy);
                float c = dot(ro.xy, ro.xy) - CHAMBER_R * CHAMBER_R;
                float t = (-b + sqrt(max(b * b - a * c, 0.0))) / max(a, 1e-6);
                vec3 B = ro + rd * t;
                vec3 n = vec3(-normalize(B.xy), 0.0);
                float depth = clamp((B.z - WINDOW_Z) / RECESS, 0.0, 1.0);
                windowColor = plastic(uBallRot * n, rdCam, vec3(0.01), 0.6) * mix(0.35, 1.0, depth);
            }
            return mix(plasticColor, windowColor, inWindow);
        }

        void main() {
            vec2 frag = gl_FragCoord.xy;
            vec3 rdCam = normalize(vec3((frag - 0.5 * uResolution) / uFocal, -1.0));

            vec3 bg = mix(uBgBottom, uBgTop, frag.y / uResolution.y);
            float pixel = -uBallCenter.z / uFocal;
            vec2 centre = 0.5 * uResolution + uBallCenter.xy / -uBallCenter.z * uFocal;
            float radiusPx = uFocal / -uBallCenter.z;
            float fromCentre = length(frag - centre) / radiusPx;
            bg += uGlow * 0.24 * exp(-fromCentre * fromCentre * 0.45);
            // Soft shadow, a little below the ball.
            float fromShadow = length(frag - centre + vec2(0.0, radiusPx * 0.12)) / radiusPx;
            bg *= 1.0 - 0.22 * (1.0 - smoothstep(0.8, 1.5, fromShadow));

            // Ray into ball space.
            mat3 toBall = transpose(uBallRot);
            vec3 ro = toBall * (-uBallCenter);
            vec3 rd = toBall * rdCam;
            // Coverage of the silhouette in screen space, which stays smooth even where the GPU's
            // vector math is coarse (as in the emulator's software renderer).
            float silhouettePx = uFocal / sqrt(dot(uBallCenter, uBallCenter) - 1.0);
            float coverage = clamp(silhouettePx - length(frag - centre) + 0.5, 0.0, 1.0);
            if (coverage <= 0.0) {
                fragColor = vec4(bg, 1.0);
                return;
            }
            // Rays just past the silhouette still shade its edge.
            float b = dot(ro, rd);
            float miss = length(cross(ro, rd));
            float h = 1.0 - miss * miss;
            vec3 P = h > 0.0 ? ro + rd * (-b - sqrt(h)) : normalize(ro - rd * b);

            vec3 col = shadeBall(ro, rd, P, pixel * 1.5);
            col = pow(aces(col * 1.1), vec3(1.0 / 2.2));
            fragColor = vec4(mix(bg, col, coverage), 1.0);
        }
    """.trimIndent()
}
