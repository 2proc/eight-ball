package dev.eightball.render

import dev.eightball.physics.BallSimulation

/**
 * Ray-traced ball. Everything is analytic: a unit sphere of glossy plastic with a flat slice
 * cut off its +z side and a round opening in that face, recessed down to inset glass; behind it a
 * cylinder of tinted liquid that absorbs light with depth (Beer–Lambert), so the die fades in as
 * it floats up to the glass; and the die itself, intersected as the convex hull of its 20 face
 * planes. Lighting is a small procedural photo studio whose softboxes stay fixed in the world as
 * the phone tilts. The shell is painted as a billiard ball: one color, or ivory with a stripe, and
 * a number disc on the far side.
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
        uniform vec3 uShell;
        uniform vec3 uStripe;
        uniform float uStriped;
        uniform vec3 uBgTop;
        uniform vec3 uBgBottom;
        uniform vec3 uGlow;

        out vec4 fragColor;

        const float CHAMBER_R = ${BallSimulation.CHAMBER_RADIUS};
        const float WINDOW_Z = ${BallSimulation.WINDOW_Z};
        const float BACK_Z = ${BallSimulation.BACK_Z};
        const float DECAL_R = 0.46;
        // Half-height of a stripe ball's band, a little wider than the number disc it carries.
        const float STRIPE_HALF = 0.52;
        const float GLASS_IOR = 1.33;

        // The shell is a unit sphere with a flat slice cut off its +z side. The window opening in
        // that flat face is half the ball's diameter, and the glass sits a little below it, inset
        // like a real 8 ball's, inside a thin black frame.
        const float CUT_R = ${BallSimulation.CUT_RADIUS};
        const float RECESS_R = ${BallSimulation.RECESS_RADIUS};
        const float GLASS_R = ${BallSimulation.GLASS_RADIUS};
        const float INSET = ${BallSimulation.GLASS_INSET};
        const float CUT_Z = ${BallSimulation.CUT_Z};
        const float GLASS_Z = ${BallSimulation.GLASS_Z};
        // The die's chamber lives in its own units; this scales it so the chamber's opening
        // matches the glass, with its window plane on the glass.
        const float CHAMBER_SCALE = ${BallSimulation.CHAMBER_SCALE};

        // Key light, upper left, far enough round that its highlight lands on the shell.
        const vec3 KEY = vec3(-0.731, 0.609, 0.305);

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
            col += vec3(6.0, 5.8, 5.5) * softbox(d, KEY, normalize(cross(vec3(0.0, 1.0, 0.0), KEY)), vec2(0.42, 0.26), 0.55);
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
            float bloom = pow(max(dot(d, KEY), 0.0), 14.0);
            return mix(vec3(0.01), vec3(0.06), smoothstep(-0.5, 0.9, d.y)) + vec3(2.6) * bloom;
        }

        // Rough irradiance for the matte number decal and dull surfaces.
        vec3 diffuseLight(vec3 n) {
            return vec3(0.08) + vec3(0.9) * max(dot(n, KEY), 0.0) + vec3(0.12) * max(n.y, 0.0);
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

        // What you see through the window: liquid, and the die if the ray reaches it. Chamber space.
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

        // Paint at shell point p: the ball's color, or a stripe's band round the middle. fwY is
        // fwidth(p.y), taken by the caller before any branching.
        vec3 paint(vec3 p, float fwY) {
            float band = clamp(0.5 - (abs(p.y) - STRIPE_HALF) / max(fwY, 1e-4), 0.0, 1.0);
            return mix(uShell, uStripe, band * uStriped);
        }

        // The glossy shell at sphere point P, with the number on the far side.
        vec3 shell(vec3 P, vec3 rdCam, float fwY) {
            vec3 albedo = paint(P, fwY);
            // Upright once the ball is flipped over top to bottom, the turn a tall screen has room for.
            vec2 q = vec2(P.x, -P.y) / DECAL_R;
            if (P.z < 0.0 && dot(q, q) < 1.0) {
                vec4 decal = textureLod(uDecal, q * vec2(0.5, -0.5) + 0.5, 0.0);
                albedo = mix(albedo, toLinear(decal.rgb) * 1.15, decal.a);
            }
            return plastic(uBallRot * P, rdCam, albedo, 1.0);
        }

        // Inside wall of the recess, for a ray that came in through the opening.
        vec3 recessWall(vec3 ro, vec3 rd, vec3 rdCam) {
            float a = max(dot(rd.xy, rd.xy), 1e-6);
            float b = dot(ro.xy, rd.xy);
            float c = dot(ro.xy, ro.xy) - RECESS_R * RECESS_R;
            vec3 B = ro + rd * ((-b + sqrt(max(b * b - a * c, 0.0))) / a);
            float depth = clamp((B.z - GLASS_Z) / INSET, 0.0, 1.0);
            return plastic(uBallRot * vec3(-normalize(B.xy), 0.0), rdCam, vec3(0.01), 0.2) * mix(0.4, 1.0, depth);
        }

        // The bottom of the recess at G: a thin black frame around the glass and the view inside.
        vec3 glassPlane(vec3 G, vec3 rd, vec3 rdCam, float wLiquid) {
            vec3 nCam = uBallRot * vec3(0.0, 0.0, 1.0);
            vec3 frame = plastic(nCam, rdCam, vec3(0.006), 0.5) * 0.7;
            if (wLiquid <= 0.0) return frame;
            float f = fresnel(dot(nCam, -rdCam), 0.04);
            vec3 inside = lookInside(vec3(G.xy / CHAMBER_SCALE, WINDOW_Z), refract(rd, vec3(0.0, 0.0, 1.0), 1.0 / GLASS_IOR));
            // The recess shades the edge of the glass.
            float shade = mix(1.0, 0.6, smoothstep(GLASS_R - 0.06, GLASS_R, length(G.xy)));
            vec3 glass = inside * shade * (1.0 - f) + glassReflection(uLightRot * reflect(rdCam, nCam)) * f;
            return mix(frame, glass, wLiquid);
        }

        void main() {
            vec2 frag = gl_FragCoord.xy;
            vec3 rdCam = normalize(vec3((frag - 0.5 * uResolution) / uFocal, -1.0));

            vec3 bg = mix(uBgBottom, uBgTop, frag.y / uResolution.y);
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

            // Where the ray enters the sphere; rays that just miss use the nearest silhouette point.
            float b = dot(ro, rd);
            float miss = length(cross(ro, rd));
            float h = 1.0 - miss * miss;
            float halfChord = sqrt(max(h, 0.0));
            vec3 P = h > 0.0 ? ro + rd * (-b - halfChord) : normalize(ro - rd * b);
            vec3 exitP = ro + rd * (-b + halfChord);

            // Where it crosses the plane of the flat cut and the inset glass.
            float rdz = min(rd.z, -1e-4);
            vec3 C = ro + rd * ((CUT_Z - ro.z) / rdz);
            vec3 G = ro + rd * ((GLASS_Z - ro.z) / rdz);
            float rC = length(C.xy);
            float rG = length(G.xy);
            float fwPy = fwidth(P.y);
            float fwCy = fwidth(C.y);

            // Antialiasing weights for every edge, from screen-space derivatives taken before any
            // branching. The outer silhouette uses screen space directly, which stays smooth even
            // where the GPU's vector math is coarse (as in the emulator's software renderer).
            float silhouettePx = uFocal / sqrt(dot(uBallCenter, uBallCenter) - 1.0);
            float sphereCov = clamp(silhouettePx - length(frag - centre) + 0.5, 0.0, 1.0);
            float g = P.z - CUT_Z;
            float wFace = clamp(0.5 + g / max(fwidth(g), 1e-5), 0.0, 1.0); // enters through the cut
            float gExit = exitP.z - CUT_Z;
            float wCapOnly = wFace * clamp(0.5 + gExit / max(fwidth(gExit), 1e-5), 0.0, 1.0); // never reaches the solid
            float fwC = max(fwidth(rC), 1e-5);
            float cutCov = clamp(0.5 - (rC - CUT_R) / fwC, 0.0, 1.0); // within the flat face
            float wHole = clamp(0.5 - (rC - RECESS_R) / fwC, 0.0, 1.0); // into the opening
            float fwG = max(fwidth(rG), 1e-5);
            float wGlass = clamp(0.5 - (rG - RECESS_R) / fwG, 0.0, 1.0); // down to the glass
            float wLiquid = clamp(0.5 - (rG - GLASS_R) / fwG, 0.0, 1.0); // clear of the frame
            // Rays that pass only through the sliced-off cap miss the ball, unless they cross the
            // flat face on the way: that boundary is the straight edge in the outline.
            if (rd.z >= 0.0) cutCov = 0.0;
            float coverage = sphereCov * mix(1.0, cutCov, wCapOnly);
            if (coverage <= 0.0) {
                fragColor = vec4(bg, 1.0);
                return;
            }

            vec3 col = vec3(0.0);
            if (wFace < 1.0) col += shell(P, rdCam, fwPy) * (1.0 - wFace);
            if (wFace > 0.0) {
                vec3 face = vec3(0.0);
                if (wHole < 1.0) face += plastic(uBallRot * vec3(0.0, 0.0, 1.0), rdCam, paint(C, fwCy), 1.0) * (1.0 - wHole);
                if (wHole > 0.0) {
                    vec3 hole = vec3(0.0);
                    if (wGlass < 1.0) hole += recessWall(ro, rd, rdCam) * (1.0 - wGlass);
                    if (wGlass > 0.0) hole += glassPlane(G, rd, rdCam, wLiquid) * wGlass;
                    face += hole * wHole;
                }
                col += face * wFace;
            }
            col = pow(aces(col * 1.1), vec3(1.0 / 2.2));
            fragColor = vec4(mix(bg, col, coverage), 1.0);
        }
    """.trimIndent()
}
