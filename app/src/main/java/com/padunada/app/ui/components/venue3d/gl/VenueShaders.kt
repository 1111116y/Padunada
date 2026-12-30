package com.padunada.app.ui.components.venue3d.gl

/**
 * Shader denah 3D bersuasana konser malam: lampu rumah redup, cahaya panggung berwarna, layar LED bergambar,
 * pita LED tribun, kolam cahaya di tribun, dan kabut yang disinari panggung (airlight analitik).
 */
internal object VenueShaders {

    /** Fungsi bersama geometri dan langit. */
    private const val COMMON = """
uniform vec3 uStagePos[2];
uniform float uStageSize[2];
uniform int uStageCount;
uniform vec3 uTintMid;
uniform vec3 uTintHot;
uniform vec3 uHazeColor;
uniform float uHazeDensity;
uniform float uGlow;
uniform vec3 uVenue; // pusat x, pusat z, radius

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}
float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash(i);
    float b = hash(i + vec2(1.0, 0.0));
    float c = hash(i + vec2(0.0, 1.0));
    float d = hash(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}
vec3 toLinear(vec3 c) { return pow(c, vec3(2.2)); }
vec3 aces(vec3 x) { return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0); }

// Bagian garis pandang yang berada di dalam venue (kubah): hanya di sana ada kabut panggung.
vec2 hazeSpan(vec3 ro, vec3 rd, float dist) {
    vec3 q = ro - vec3(uVenue.x, 0.0, uVenue.y);
    float r = uVenue.z * 0.64;
    float b = dot(q, rd);
    float disc = b * b - dot(q, q) + r * r;
    if (disc <= 0.0) return vec2(0.0);
    float s = sqrt(disc);
    float t0 = clamp(-b - s, 0.0, dist);
    float t1 = clamp(-b + s, t0, dist);
    // Tepi kubah dilembutkan supaya batas kabut tidak terlihat dari luar.
    return vec2(t0, mix(t0, t1, smoothstep(0.0, 1.1, s / r)));
}
// Cahaya panggung yang dihamburkan kabut di sepanjang garis pandang (integral 1/r^2 tertutup).
vec3 airlight(vec3 ro, vec3 rd, vec2 span) {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < uStageCount; i++) {
        vec3 q = ro - uStagePos[i];
        float b = dot(rd, q);
        float h = sqrt(max(dot(q, q) - b * b, 0.0) + pow(0.32 * uStageSize[i], 2.0));
        float a = (atan((span.y + b) / h) - atan((span.x + b) / h)) / h * uStageSize[i];
        sum += a * (uTintMid * 0.34 + uTintHot * 0.20 + vec3(0.21, 0.185, 0.19));
    }
    // Asap panggung bergumpal, bukan kabut rata.
    vec2 s = rd.xy / max(abs(rd.z), 0.35) + ro.xz * 0.01;
    return sum * uGlow * (0.55 + 0.80 * (vnoise(s * 2.6) * 0.65 + vnoise(s * 6.3 + 7.0) * 0.35));
}
vec3 finish(vec3 col, vec2 uv) {
    col = pow(aces(col), vec3(1.0 / 2.2));
    vec2 q = uv - 0.5;
    col *= 1.0 - 0.26 * smoothstep(0.38, 0.9, length(q * vec2(1.0, 0.85)));
    // Butiran halus: mencegah pita warna pada gradasi gelap.
    return col + (hash(gl_FragCoord.xy * 0.713) - 0.5) / 160.0;
}
"""

    const val VERTEX = """#version 300 es
layout(location=0) in vec3 aPos;
layout(location=1) in vec3 aNormal;
layout(location=2) in vec3 aColor;
layout(location=3) in float aEmissive;
layout(location=4) in vec4 iPosYaw;
layout(location=5) in vec4 iColorScale;
layout(location=6) in float aMaterial;
uniform mat4 uViewProj;
uniform mat4 uLightVP;
uniform highp int uInstanced;
out vec3 vColor;
out vec3 vNormal;
out float vEmissive;
out float vMaterial;
out vec3 vTint;
out vec3 vWorld;
out vec4 vLightPos;
void main() {
    vec3 p = aPos;
    vec3 n = aNormal;
    vec3 col = aColor;
    vTint = vec3(0.0);
    if (uInstanced == 1) {
        float c = cos(iPosYaw.w);
        float s = sin(iPosYaw.w);
        p = vec3(c * p.x + s * p.z, p.y, -s * p.x + c * p.z) * iColorScale.w + iPosYaw.xyz;
        n = vec3(c * n.x + s * n.z, n.y, -s * n.x + c * n.z);
        vTint = iColorScale.rgb;
        if (abs(aColor.r - aColor.g) < 0.003 && abs(aColor.g - aColor.b) < 0.003 && aColor.r > 0.5) col = iColorScale.rgb * aColor.r;
    }
    vColor = col;
    vNormal = n;
    vEmissive = aEmissive;
    vMaterial = aMaterial;
    vWorld = p;
    vLightPos = uLightVP * vec4(p, 1.0);
    gl_Position = uViewProj * vec4(p, 1.0);
}
"""

    const val DEPTH_FRAGMENT = """#version 300 es
precision mediump float;
void main() { }
"""

    const val FRAGMENT = """#version 300 es
precision highp float;
precision highp sampler2DShadow;
precision highp sampler3D;
in vec3 vColor;
in vec3 vNormal;
in float vEmissive;
in float vMaterial;
in vec3 vTint;
in vec3 vWorld;
in vec4 vLightPos;
uniform vec3 uEye;
uniform vec3 uKeyDir;
uniform vec3 uFogColor;
uniform float uFogDensity;
uniform vec2 uViewport;
uniform int uShadows;
uniform float uShadowTexel;
uniform sampler2DShadow uShadowMap;
uniform sampler2D uScreenTex;
uniform sampler2D uSideTex;
uniform sampler2D uRibbonTex;
uniform vec3 uRibbonY;
uniform float uRibbonRepeat;
uniform vec4 uBowl;
uniform vec4 uRoom;
uniform float uInterior;
uniform float uHouse; // 0..1: lampu rumah menyala saat memilih zona/kursi
uniform highp int uInstanced;
uniform int uBlended; // 1: alpha = kepekatan (bayangan sentuh); 0: alpha = seberapa menyala, untuk pendar
uniform int uBaked;
uniform sampler3D uLightTex;
uniform vec3 uLightMin;
uniform vec3 uLightSize;
uniform vec3 uLightDim;
uniform vec4 uLed; // pusat layar LED utama, setengah lebar (0 = tidak ada)
uniform float uLedHalfHeight;
uniform vec4 uLedCrop;
uniform float uLedTexels;
out vec4 fragColor;
$COMMON
float keyShadow() {
    vec3 p = vLightPos.xyz / vLightPos.w * 0.5 + 0.5;
    if (p.x <= 0.0 || p.x >= 1.0 || p.y <= 0.0 || p.y >= 1.0 || p.z >= 1.0) return 1.0;
    // Empat sampel berfilter linear: selembut 3x3, tetapi kurang dari separuh biayanya di HP.
    vec2 o = vec2(0.8, -0.8) * uShadowTexel;
    float z = p.z - 0.0008;
    return (texture(uShadowMap, vec3(p.xy + o.xx, z)) + texture(uShadowMap, vec3(p.xy + o.xy, z))
        + texture(uShadowMap, vec3(p.xy + o.yx, z)) + texture(uShadowMap, vec3(p.xy + o.yy, z))) * 0.25;
}

// Kisi cahaya dari Blender: cahaya enam arah dicampur menurut arah permukaan (ambient cube).
// Hasil: x = terang cahaya panggung, y = terang langit dan lampu rumah.
vec2 probe(vec3 t, float side) {
    return texture(uLightTex, vec3(t.x, (side * uLightDim.y + t.y) / (6.0 * uLightDim.y), t.z)).rg;
}
vec2 baked(vec3 p, vec3 n) {
    vec3 t = clamp((p - uLightMin) / uLightSize, 0.0, 1.0) * (uLightDim - 1.0) + 0.5;
    t.xz /= uLightDim.xz;
    vec3 w = n * n;
    return w.x * probe(t, n.x > 0.0 ? 0.0 : 1.0) + w.y * probe(t, n.y > 0.0 ? 2.0 : 3.0) + w.z * probe(t, n.z > 0.0 ? 4.0 : 5.0);
}
// Pantulan layar LED: sinar pantul dipotongkan dengan bidang layar, makin kasar permukaannya makin kabur.
vec3 ledMirror(vec3 p, vec3 r, float rough) {
    float t = (uLed.z - p.z) / min(r.z, -1e-3);
    if (uLed.w <= 0.0 || r.z > -0.02 || t <= 0.0) return vec3(0.0);
    vec2 size = vec2(uLed.w, uLedHalfHeight);
    vec2 h = (p.xy + r.xy * t - uLed.xy) / size;
    vec2 spread = rough * t / size;
    vec2 e = 1.0 - smoothstep(1.0 - spread * 0.5 - 0.01, 1.0 + spread + 0.01, abs(h));
    vec2 uv = mix(uLedCrop.xy, uLedCrop.zw, clamp(h * 0.5 + 0.5, 0.0, 1.0));
    float lod = log2(max(1.0, spread.x * 0.5 * uLedTexels));
    return toLinear(textureLod(uScreenTex, vec2(uv.x, 1.0 - uv.y), lod).rgb) * e.x * e.y;
}
// Negatif di dalam tapak venue: jalan dan taman di luar tidak ikut memantulkan panggung.
float past0() { return length(vWorld.xz - uVenue.xy) / uVenue.z - 0.6; }
// Tekstur timbul dari ketinggian h (Mikkelsen): normal dibelokkan tanpa peta normal.
vec3 bumped(vec3 n, float h) {
    vec3 px = dFdx(vWorld);
    vec3 py = dFdy(vWorld);
    vec3 a = cross(py, n);
    vec3 b = cross(n, px);
    float det = dot(px, a);
    vec3 g = sign(det) * (dFdx(h) * a + dFdy(h) * b);
    return normalize(abs(det) * n - g + n * 1e-9);
}

void main() {
    int mat = int(vMaterial + 0.5);
    if (mat == 9) {
        // Bayangan sentuh di bawah kaki penonton.
        fragColor = vec4(0.012, 0.010, 0.014, smoothstep(0.0, 1.0, vEmissive));
        return;
    }
    vec3 n = normalize(vNormal);
    vec3 toEye = uEye - vWorld;
    float dist = length(toEye);
    vec3 v = toEye / dist;
    if (dot(n, v) < 0.0) n = -n;
    vec3 flatN = n; // arah permukaan tanpa tekstur timbul
    bool person = mat == 11; // penonton low-poly: bidang polos tanpa butiran tekstur
    vec2 uvw = abs(n.y) > 0.6 ? vWorld.xz : (abs(n.x) > abs(n.z) ? vWorld.zy : vWorld.xy);
    vec3 col;
    float glowing = 0.0;

    if (mat == 7 || mat == 8) {
        // Layar LED: gambar konser, sedikit meredup saat dilihat dari samping seperti panel sungguhan.
        vec2 uv = vec2(vColor.r, 1.0 - vColor.g);
        vec3 art = mat == 7 ? texture(uScreenTex, uv).rgb : texture(uSideTex, uv).rgb;
        col = toLinear(art) * (0.75 + 0.55 * abs(dot(n, v))) * 1.55;
        glowing = 1.0;
    } else if (uRibbonRepeat > 0.0 && vEmissive > 0.78 && vEmissive < 0.92) {
        // Pita LED di bibir tribun: teks berulang mengelilingi mangkuk.
        float y = vWorld.y > uRibbonY.y - 1.5 ? uRibbonY.y : uRibbonY.x;
        float u = atan(vWorld.z / uBowl.y, vWorld.x / uBowl.x) / 6.2831853 * uRibbonRepeat;
        vec2 uv = vec2(u, 1.0 - clamp((vWorld.y - (y - 1.0)) / 0.9, 0.02, 0.98));
        // Turunan manual: atan melompat di belakang mangkuk dan akan merusak pilihan mipmap.
        float px = dist * 0.0016 * uRibbonRepeat / (6.2831853 * uBowl.x);
        col = toLinear(textureGrad(uRibbonTex, uv, vec2(px, 0.0), vec2(0.0, dist * 0.0012)).rgb) * 1.35;
        glowing = 1.0;
    } else {
        // Detail permukaan prosedural.
        vec3 base = toLinear(vColor);
        // Butiran halus tidak terlihat dari jauh, jadi hanya dihitung di dekat kamera.
        float fine = 1.0 - smoothstep(30.0, 55.0, dist);
        if (mat == 1) {
            float t = fine > 0.0 ? mix(0.5, vnoise(uvw * 5.0) * 0.55 + vnoise(uvw * 21.0) * 0.45, fine) : 0.5;
            base *= 0.80 + 0.32 * t;
            // Beton dan kain pucat tampak abu-abu, bukan putih, di bawah lampu konser.
            base *= mix(1.0, 0.58, smoothstep(0.28, 0.62, dot(base, vec3(0.33))));
        } else if (mat == 2) {
            float t = vnoise(uvw * 0.3) * 0.5 + (fine > 0.0 ? mix(0.25, vnoise(uvw * 3.5) * 0.3 + vnoise(uvw * 15.0) * 0.2, fine) : 0.25);
            base *= (0.70 + 0.46 * t) * vec3(0.38, 0.40, 0.36);
        } else if (mat == 6) {
            base *= (0.70 + 0.55 * vnoise(uvw * 2.6 + vWorld.y)) * 0.65;
        } else if (mat == 3) {
            base *= fine > 0.0 ? 0.94 + 0.10 * mix(0.5, vnoise(vec2(uvw.x * 0.6, uvw.y * 9.0)), fine) : 0.99;
        } else {
            if (!person) base *= fine > 0.0 ? 0.95 + 0.08 * mix(0.5, vnoise(uvw * 2.5), fine) : 0.99;
        }

        // Permukaan dekat kamera diberi tekstur timbul supaya beton, kain, dan kayu tidak terlihat seperti plastik rata.
        float rough = mat == 3 ? 0.07 : (mat == 1 ? 0.18 : 1.0);
        float close = 1.0 - smoothstep(2.5, 9.0, dist);
        if (close > 0.0 && (mat <= 3) && uInstanced == 0) {
            float h = mat == 3 ? vnoise(vec2(uvw.x * 0.9, uvw.y * 26.0)) * 0.0008 : (vnoise(uvw * 30.0) * 0.0014 + vnoise(uvw * 9.0) * 0.0024);
            n = normalize(mix(n, bumped(n, h), close * 0.7));
        }

        // Lampu rumah redup dari atas + pantulan ruang yang hangat keabu-abuan.
        vec3 L = normalize(uKeyDir);
        float sh = uShadows == 1 ? keyShadow() : 1.0;
        vec3 ambient = mix(vec3(0.150, 0.130, 0.136), vec3(0.185, 0.178, 0.215), 0.5 + 0.5 * n.y) * (1.0 + 1.5 * uHouse);
        float ao = abs(n.y) < 0.5 ? mix(0.55, 1.0, clamp(vWorld.y / 1.4, 0.0, 1.0)) : 1.0;
        vec3 key = vec3(1.0, 0.94, 0.95) * 0.62 * (1.0 + 1.1 * uHouse);
        // Di luar venue: cahaya bulan kebiruan yang jauh lebih redup.
        float night = smoothstep(0.54, 0.68, length(vWorld.xz - uVenue.xy) / uVenue.z);
        if (uBowl.w > 0.0) night = max(night, max(step(uBowl.w + 3.2, vWorld.y) * 0.8, smoothstep(1.86, 1.90, length(vWorld.xz / uBowl.xy)) * 0.7));
        ambient = mix(ambient, vec3(0.050, 0.064, 0.115), night);
        key = mix(key, vec3(0.16, 0.21, 0.36), night);
        vec2 lit = vec2(0.0, 1.0);
        if (uBaked == 1) {
            // Dibaca sedikit di depan permukaan supaya titik kisi di balik dinding atau di dalam tribun tidak ikut terbawa.
            lit = baked(vWorld + flatN * 1.3 + vec3(0.0, uInstanced == 1 ? 0.7 : 0.0, 0.0), n);
            // Suasana konser: lampu rumah hampir padam, terangnya datang dari panggung; kolong tribun ikut gelap.
            ambient *= mix(0.85, 1.0, uHouse) * mix(0.45 + 0.35 * uHouse, 1.1, lit.y);
            key *= mix(0.55, 1.0, uHouse);
        }
        vec3 light = ambient * ao + key * max(dot(n, L), 0.0) * sh;

        // Kolam cahaya lampu sorot di tribun atas (hanya venue berbentuk mangkuk).
        if (uBowl.w > 0.0) {
            vec2 e = vWorld.xz / uBowl.xy;
            float r = length(e);
            float ang = atan(e.y, e.x);
            float pool = pow(0.5 + 0.5 * cos(ang * 26.0), 2.2);
            float hh = smoothstep(uBowl.z, uBowl.w, vWorld.y) * (1.0 - smoothstep(uBowl.w + 1.5, uBowl.w + 4.0, vWorld.y));
            light += vec3(1.0, 0.87, 0.74) * pool * hh * step(0.95, r) * step(r, 1.9) * max(n.y * 0.6 + 0.4, 0.0) * 0.85 * (1.0 - 0.6 * uHouse);
        }

        // Cahaya panggung berwarna: kuat di dekat panggung, melembut ke tribun.
        vec3 spec = vec3(0.0);
        float gloss = mat == 3 ? 0.45 : (mat == 4 ? 0.9 : (mat == 5 ? 1.2 : (person ? 0.05 : 0.10)));
        float shin = mat == 3 ? 36.0 : (mat >= 4 && mat < 6 ? 110.0 : 14.0);
        for (int i = 0; i < uStageCount; i++) {
            vec3 d = uStagePos[i] - vWorld;
            float ds = length(d);
            vec3 ls = d / ds;
            float fall = 1.0 / (1.0 + pow(ds / (uStageSize[i] * 0.95), 2.0));
            vec3 tint = mix(uTintHot, uTintMid, clamp(ds / (uStageSize[i] * 2.2), 0.0, 1.0));
            tint = uBaked == 1 ? mix(vec3(dot(tint, vec3(0.33))), tint, 0.85) * 1.05 + vec3(0.19, 0.17, 0.18)
                : mix(vec3(dot(tint, vec3(0.33))), tint, 0.55) * 0.85 + vec3(0.27, 0.25, 0.26);
            float seen = 1.0;
            if (uBaked == 1) {
                // Seberapa banyak cahaya panggung yang benar-benar sampai di sini (terhalang layar, tribun, atau kolong).
                seen = clamp(lit.x / (fall * 0.9 + 0.02), 0.0, 1.0);
                if (i == 0) light += tint * lit.x * (1.0 - 0.55 * uHouse);
            } else {
                light += tint * max(dot(n, ls) * 0.75 + 0.25, 0.0) * fall * 2.1 * (1.0 - 0.55 * uHouse);
            }
            vec3 hs = normalize(ls + v);
            spec += tint * pow(max(dot(n, hs), 0.0), shin) * gloss * fall * 2.0 * seen;
            // Cahaya tepi: orang dan kursi yang membelakangi panggung mendapat garis terang di pinggirnya.
            if (uInstanced == 1) {
                float rim = pow(1.0 - max(dot(n, v), 0.0), 2.5) * max(dot(-v, ls), 0.0) * (dot(n, ls) * 0.5 + 0.5);
                spec += tint * rim * fall * seen * (person ? 0.42 : 0.12) * (1.0 - uHouse);
            }
        }
        if (uInstanced == 0 && rough < 0.5 && n.y > 0.7 && past0() < 0.0) {
            // Lantai panggung dan lantai penonton memantulkan layar LED; makin menyerong dilihat makin kuat.
            float fres = 0.04 + 0.96 * pow(1.0 - max(dot(n, v), 0.0), 5.0);
            spec += ledMirror(vWorld, reflect(-v, n), rough) * 2.0 * fres * (mat == 3 ? 1.0 : 0.8) * (1.0 - 0.8 * uHouse);
        }
        vec3 hk = normalize(L + v);
        spec += key * pow(max(dot(n, hk), 0.0), shin) * gloss * 0.6 * sh;
        col = base * light + spec;

        if (mat == 4 && abs(n.y) < 0.5) {
            // Jendela kota: sebagian menyala hangat.
            vec2 cell = floor(uvw / vec2(2.4, 1.6));
            float on = step(0.62, hash(cell + floor(vWorld.xz * 0.05)));
            col = mix(vec3(0.020, 0.026, 0.040), vec3(1.0, 0.66, 0.34) * (0.35 + 0.5 * hash(cell * 1.7)), on * 0.8);
        } else if (mat == 5) {
            float fres = pow(1.0 - max(dot(n, v), 0.0), 3.0);
            col = mix(col * 0.5, uFogColor * 1.3, 0.25 + 0.6 * fres);
        }
        col = mix(col, base * 2.4, vEmissive);
        // Dari dalam ruang tertutup, apa pun di luar dindingnya tertutup gelap langit-langit.
        vec2 past = max(uRoom.xy - vWorld.xz, vWorld.xz - uRoom.zw);
        col = mix(col, vec3(0.020, 0.018, 0.021), uInterior * smoothstep(0.8, 1.6, max(past.x, past.y)));
        glowing = vEmissive;
    }

    // Kabut: tipis dari luar venue, tebal saat kamera di dalam; tanah jauh menghilang ke cakrawala malam.
    float far = dist * uFogDensity;
    float f = 1.0 - exp(-far * far);
    col = mix(col, uFogColor, f);
    vec2 span = hazeSpan(uEye, -v, dist);
    float t = exp(-(span.y - span.x) * uHazeDensity);
    col = mix(uHazeColor, col, mix(t, 1.0, glowing * 0.35));
    col += airlight(uEye, -v, span);
    fragColor = vec4(finish(col, gl_FragCoord.xy / uViewport), uBlended == 1 ? 1.0 : glowing);
}
"""

    /** Berkas lampu aditif: tepi lembut dari sudut normal kerucut, memudar di sepanjang berkas, bertekstur asap. */
    const val BEAM_FRAGMENT = """#version 300 es
precision highp float;
in vec3 vColor;
in vec3 vNormal;
in float vEmissive;
in vec3 vWorld;
uniform vec3 uEye;
uniform float uBeam;
out vec4 fragColor;
float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}
float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}
void main() {
    vec3 v = uEye - vWorld;
    float dist = length(v);
    float edge = pow(abs(dot(normalize(vNormal), v / dist)), 2.6);
    float along = 1.0 - vEmissive;
    float a = edge / (1.0 + 7.0 * along) * pow(max(vEmissive, 0.0), 1.6);
    a *= 0.55 + 0.75 * vnoise(vec2(vWorld.x + vWorld.y * 0.7, vWorld.z - vWorld.y * 0.4) * 0.22);
    a *= smoothstep(0.5, 4.0, dist);
    fragColor = vec4(vColor * a * uBeam, 1.0);
}
"""

    const val SKY_VERTEX = """#version 300 es
void main() {
    vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
    gl_Position = vec4(p * 2.0 - 1.0, 1.0, 1.0);
}
"""

    const val SKY_FRAGMENT = """#version 300 es
precision highp float;
uniform vec2 uViewport;
uniform mat4 uInvViewProj;
uniform vec3 uEye;
uniform vec3 uFogColor;
uniform float uInterior;
out vec4 fragColor;
$COMMON
void main() {
    vec2 uv = gl_FragCoord.xy / uViewport;
    vec4 w = uInvViewProj * vec4(uv * 2.0 - 1.0, 1.0, 1.0);
    vec3 dir = normalize(w.xyz / w.w - uEye);
    float e = dir.y;
    // Malam dengan sisa senja di cakrawala, awan tipis, dan bintang.
    vec3 col = mix(uFogColor, vec3(0.030, 0.040, 0.095), smoothstep(0.0, 0.25, e));
    col = mix(col, vec3(0.006, 0.012, 0.036), smoothstep(0.2, 0.85, e));
    vec2 cp = dir.xz / max(e + 0.25, 0.12);
    col *= 0.85 + 0.6 * smoothstep(0.35, 0.85, vnoise(cp * 1.3) * 0.65 + vnoise(cp * 3.7) * 0.35);
    vec2 sp = cp * 150.0;
    float star = step(0.994, hash(floor(sp))) * smoothstep(0.38, 0.0, length(fract(sp) - 0.5)) * (0.3 + 0.7 * hash(floor(sp) + 7.0));
    col += vec3(0.75, 0.82, 1.0) * star * smoothstep(0.15, 0.5, e) * 0.32;
    // Di dalam gedung: langit-langit gelap dengan rangka baja samar yang tertelan kabut.
    vec3 ceilingCol = vec3(0.020, 0.018, 0.021);
    vec2 cell = dir.xz / max(abs(dir.y), 0.05) * 1.1;
    vec2 grid = abs(fract(cell) - 0.5);
    vec2 aa = fwidth(cell) + 0.006;
    vec2 bar = smoothstep(0.482 - aa, vec2(0.482) + aa * 0.5, grid);
    ceilingCol += vec3(0.050, 0.045, 0.048) * max(bar.x, bar.y) * smoothstep(0.12, 0.45, e);
    col = mix(col, ceilingCol, uInterior);
    vec2 span = hazeSpan(uEye, dir, 1000.0);
    col = mix(uHazeColor, col, exp(-(span.y - span.x) * uHazeDensity));
    col += airlight(uEye, dir, span);
    fragColor = vec4(finish(col, uv), 0.0);
}
"""
}
