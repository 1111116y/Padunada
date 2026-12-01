package com.padunada.app.ui.components.venue3d.gl

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import com.padunada.app.ui.components.venue3d.CameraMatrices
import com.padunada.app.ui.components.venue3d.CameraPose
import com.padunada.app.ui.components.venue3d.InstanceBatch
import com.padunada.app.ui.components.venue3d.MeshBuilder
import com.padunada.app.ui.components.venue3d.Vec3
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10

/** Data yang dikirim dari UI ke thread GL. Semua array sudah final (tidak diubah setelah dikirim). */
class StaticScene(
    val mesh: FloatArray,
    val beams: FloatArray,
    val batches: List<InstanceBatch>,
    val fogDensity: Float,
    /** Pusat dan radius area yang menerima bayangan matahari. */
    val shadowCenter: Vec3,
    val shadowRadius: Float
)

class DynamicScene(
    val floors: FloatArray,
    val seats: InstanceBatch,
    val crowd: List<InstanceBatch>
)

/**
 * Renderer OpenGL ES 3 untuk denah venue.
 * - Shadow map matahari (2048², PCF 3x3), dirender ulang hanya saat isi scene berubah.
 * - Pencahayaan linear: ambient hemisfer langit/tanah + matahari, specular Blinn-Phong, pantulan Fresnel
 *   pada kaca/air, tekstur noise prosedural per material, kabut atmosfer, tone mapping ACES, gamma, vignette.
 * - Instancing untuk kursi, penonton, pohon, mobil; sorot lampu aditif; langit bergradasi.
 */
class VenueRenderer : GLSurfaceView.Renderer {
    @Volatile var pose: CameraPose? = null

    /** 0..1: seberapa jauh kamera berada di dalam ruang tertutup (langit diganti langit-langit gelap). */
    @Volatile var interior: Float = 0f
    @Volatile private var pendingStatic: StaticScene? = null
    @Volatile private var pendingDynamic: DynamicScene? = null
    private var lastStatic: StaticScene? = null
    private var lastDynamic: DynamicScene? = null

    private var program = 0
    private var depthProgram = 0
    private var skyProgram = 0
    private var width = 1f
    private var height = 1f
    private val viewProj = FloatArray(16)
    private val lightVP = FloatArray(16)
    private var fogDensity = 0.004f

    private var staticMesh: GpuMesh? = null
    private var beamMesh: GpuMesh? = null
    private var floorMesh: GpuMesh? = null
    private val staticBatches = ArrayList<GpuInstances>()
    private val dynamicBatches = ArrayList<GpuInstances>()
    private var skyVao = 0

    private var shadowFbo = 0
    private var shadowTex = 0
    private var shadowsOk = false
    private var shadowDirty = true

    fun submitStatic(scene: StaticScene) { pendingStatic = scene }
    fun submitDynamic(scene: DynamicScene) { pendingDynamic = scene }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        uniformCache.clear()
        program = buildProgram(VERTEX, FRAGMENT)
        depthProgram = buildProgram(VERTEX, DEPTH_FRAGMENT)
        skyProgram = buildProgram(SKY_VERTEX, SKY_FRAGMENT)
        val vao = IntArray(1)
        GLES30.glGenVertexArrays(1, vao, 0)
        skyVao = vao[0]
        shadowsOk = createShadowTarget()
        // Konteks baru: unggah ulang semua yang terakhir dikirim.
        staticMesh = null; beamMesh = null; floorMesh = null
        staticBatches.clear(); dynamicBatches.clear()
        lastStatic?.let { pendingStatic = pendingStatic ?: it }
        lastDynamic?.let { pendingDynamic = pendingDynamic ?: it }
        shadowDirty = true
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w.toFloat()
        height = h.toFloat()
    }

    override fun onDrawFrame(gl: GL10?) {
        pendingStatic?.let { s ->
            pendingStatic = null
            lastStatic = s
            staticMesh?.release(); beamMesh?.release()
            staticBatches.forEach { it.release() }; staticBatches.clear()
            staticMesh = GpuMesh(s.mesh)
            beamMesh = GpuMesh(s.beams)
            s.batches.filter { it.count > 0 }.forEach { staticBatches += GpuInstances(it) }
            fogDensity = s.fogDensity
            computeLightMatrix(s.shadowCenter, s.shadowRadius)
            shadowDirty = true
        }
        pendingDynamic?.let { d ->
            pendingDynamic = null
            lastDynamic = d
            floorMesh?.release()
            dynamicBatches.forEach { it.release() }; dynamicBatches.clear()
            floorMesh = GpuMesh(d.floors)
            (listOf(d.seats) + d.crowd).filter { it.count > 0 }.forEach { dynamicBatches += GpuInstances(it) }
            shadowDirty = true
        }

        if (shadowsOk && shadowDirty && staticMesh != null) {
            renderShadowMap()
            shadowDirty = false
        }

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, width.toInt(), height.toInt())
        GLES30.glClearColor(0.92f, 0.94f, 0.91f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val p = pose ?: return
        CameraMatrices.viewProjection(p, width, height, viewProj)
        drawSky(p.eye)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDepthMask(true)
        GLES30.glUseProgram(program)
        GLES30.glUniformMatrix4fv(u(program, "uViewProj"), 1, false, viewProj, 0)
        GLES30.glUniformMatrix4fv(u(program, "uLightVP"), 1, false, lightVP, 0)
        GLES30.glUniform3f(u(program, "uEye"), p.eye.x, p.eye.y, p.eye.z)
        GLES30.glUniform3f(u(program, "uSunDir"), SUN.x, SUN.y, SUN.z)
        GLES30.glUniform3f(u(program, "uFogColor"), FOG.x, FOG.y, FOG.z)
        GLES30.glUniform1f(u(program, "uFogDensity"), fogDensity)
        GLES30.glUniform1f(u(program, "uAlpha"), 1f)
        GLES30.glUniform2f(u(program, "uViewport"), width, height)
        GLES30.glUniform1i(u(program, "uShadows"), if (shadowsOk) 1 else 0)
        GLES30.glUniform1f(u(program, "uShadowTexel"), 1f / SHADOW_SIZE)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex)
        GLES30.glUniform1i(u(program, "uShadowMap"), 1)

        drawGeometry(program)

        // Sorot lampu: aditif, tanpa menulis depth.
        GLES30.glUniform1i(u(program, "uInstanced"), 0)
        GLES30.glUniform1i(u(program, "uShadows"), 0)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glDepthMask(false)
        GLES30.glUniform1f(u(program, "uAlpha"), 0.10f)
        beamMesh?.draw()
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawGeometry(prog: Int) {
        GLES30.glUniform1i(u(prog, "uInstanced"), 0)
        staticMesh?.draw()
        floorMesh?.draw()
        GLES30.glUniform1i(u(prog, "uInstanced"), 1)
        staticBatches.forEach { it.draw() }
        dynamicBatches.forEach { it.draw() }
    }

    private fun renderShadowMap() {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
        GLES30.glViewport(0, 0, SHADOW_SIZE, SHADOW_SIZE)
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glPolygonOffset(2.5f, 6f)
        GLES30.glUseProgram(depthProgram)
        GLES30.glUniformMatrix4fv(u(depthProgram, "uViewProj"), 1, false, lightVP, 0)
        GLES30.glUniformMatrix4fv(u(depthProgram, "uLightVP"), 1, false, lightVP, 0)
        drawGeometry(depthProgram)
        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    private fun computeLightMatrix(center: Vec3, radius: Float) {
        val view = FloatArray(16)
        val proj = FloatArray(16)
        val dist = radius * 3f
        Matrix.setLookAtM(
            view, 0,
            center.x + SUN.x * dist, center.y + SUN.y * dist, center.z + SUN.z * dist,
            center.x, center.y, center.z,
            0f, 1f, 0f
        )
        Matrix.orthoM(proj, 0, -radius, radius, -radius, radius, 1f, dist * 2f)
        Matrix.multiplyMM(lightVP, 0, proj, 0, view, 0)
    }

    private fun createShadowTarget(): Boolean {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        shadowTex = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, SHADOW_SIZE, SHADOW_SIZE, 0,
            GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_MODE, GLES30.GL_COMPARE_REF_TO_TEXTURE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_FUNC, GLES30.GL_LEQUAL)
        GLES30.glGenFramebuffers(1, ids, 0)
        shadowFbo = ids[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, shadowTex, 0)
        GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0)
        GLES30.glReadBuffer(GLES30.GL_NONE)
        val ok = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        if (!ok) Log.w(TAG, "Shadow map tidak didukung; render tanpa bayangan")
        return ok
    }

    private val invViewProj = FloatArray(16)

    /** Langit berbasis arah pandang: cakrawala memakai warna kabut yang sama dengan tanah jauh. */
    private fun drawSky(eye: Vec3) {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glUseProgram(skyProgram)
        Matrix.invertM(invViewProj, 0, viewProj, 0)
        GLES30.glUniformMatrix4fv(u(skyProgram, "uInvViewProj"), 1, false, invViewProj, 0)
        GLES30.glUniform3f(u(skyProgram, "uEye"), eye.x, eye.y, eye.z)
        GLES30.glUniform3f(u(skyProgram, "uSunDir"), SUN.x, SUN.y, SUN.z)
        GLES30.glUniform3f(u(skyProgram, "uFogColor"), FOG.x, FOG.y, FOG.z)
        GLES30.glUniform1f(u(skyProgram, "uInterior"), interior)
        GLES30.glUniform2f(u(skyProgram, "uViewport"), width, height)
        GLES30.glBindVertexArray(skyVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        GLES30.glBindVertexArray(0)
    }

    private val uniformCache = HashMap<String, Int>()
    private fun u(prog: Int, name: String): Int = uniformCache.getOrPut("$prog:$name") {
        GLES30.glGetUniformLocation(prog, name)
    }

    // ---------------- Sumber daya GPU ----------------

    private class GpuMesh(data: FloatArray) {
        private val vao: Int
        private val vbo: Int
        private val count = data.size / MeshBuilder.STRIDE

        init {
            val ids = IntArray(1)
            GLES30.glGenVertexArrays(1, ids, 0); vao = ids[0]
            GLES30.glGenBuffers(1, ids, 0); vbo = ids[0]
            GLES30.glBindVertexArray(vao)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.size * 4, floatBuffer(data), GLES30.GL_STATIC_DRAW)
            vertexLayout()
            GLES30.glDisableVertexAttribArray(4)
            GLES30.glDisableVertexAttribArray(5)
            GLES30.glBindVertexArray(0)
        }

        fun draw() {
            if (count == 0) return
            GLES30.glBindVertexArray(vao)
            GLES30.glVertexAttrib4f(4, 0f, 0f, 0f, 0f)
            GLES30.glVertexAttrib4f(5, 1f, 1f, 1f, 1f)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, count)
            GLES30.glBindVertexArray(0)
        }

        fun release() {
            GLES30.glDeleteBuffers(1, intArrayOf(vbo), 0)
            GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
        }
    }

    private class GpuInstances(batch: InstanceBatch) {
        private val vao: Int
        private val vbos = IntArray(2)
        private val vertices = batch.template.size / MeshBuilder.STRIDE
        private val instances = batch.count

        init {
            val ids = IntArray(1)
            GLES30.glGenVertexArrays(1, ids, 0); vao = ids[0]
            GLES30.glGenBuffers(2, vbos, 0)
            GLES30.glBindVertexArray(vao)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbos[0])
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, batch.template.size * 4, floatBuffer(batch.template), GLES30.GL_STATIC_DRAW)
            vertexLayout()
            val inst = batch.toArray()
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbos[1])
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, inst.size * 4, floatBuffer(inst), GLES30.GL_STATIC_DRAW)
            val stride = InstanceBatch.STRIDE * 4
            GLES30.glEnableVertexAttribArray(4)
            GLES30.glVertexAttribPointer(4, 4, GLES30.GL_FLOAT, false, stride, 0)
            GLES30.glVertexAttribDivisor(4, 1)
            GLES30.glEnableVertexAttribArray(5)
            GLES30.glVertexAttribPointer(5, 4, GLES30.GL_FLOAT, false, stride, 16)
            GLES30.glVertexAttribDivisor(5, 1)
            GLES30.glBindVertexArray(0)
        }

        fun draw() {
            if (instances == 0 || vertices == 0) return
            GLES30.glBindVertexArray(vao)
            GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLES, 0, vertices, instances)
            GLES30.glBindVertexArray(0)
        }

        fun release() {
            GLES30.glDeleteBuffers(2, vbos, 0)
            GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
        }
    }

    companion object {
        private const val TAG = "VenueRenderer"
        private const val SHADOW_SIZE = 2048
        private val SUN = Vec3(-0.42f, 0.78f, 0.46f).normalized()
        /** Warna kabut/udara jauh (sRGB); langit di cakrawala memakai warna yang sama. */
        private val FOG = Vec3(0.86f, 0.90f, 0.90f)

        private fun vertexLayout() {
            val stride = MeshBuilder.STRIDE * 4
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 12)
            GLES30.glEnableVertexAttribArray(2)
            GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, stride, 24)
            GLES30.glEnableVertexAttribArray(3)
            GLES30.glVertexAttribPointer(3, 1, GLES30.GL_FLOAT, false, stride, 36)
            GLES30.glEnableVertexAttribArray(6)
            GLES30.glVertexAttribPointer(6, 1, GLES30.GL_FLOAT, false, stride, 40)
        }

        private fun floatBuffer(data: FloatArray): FloatBuffer =
            ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(data); position(0)
            }

        private fun compile(type: Int, src: String): Int {
            val s = GLES30.glCreateShader(type)
            GLES30.glShaderSource(s, src)
            GLES30.glCompileShader(s)
            val ok = IntArray(1)
            GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) Log.e(TAG, "Shader error: " + GLES30.glGetShaderInfoLog(s))
            return s
        }

        private fun buildProgram(vs: String, fs: String): Int {
            val p = GLES30.glCreateProgram()
            GLES30.glAttachShader(p, compile(GLES30.GL_VERTEX_SHADER, vs))
            GLES30.glAttachShader(p, compile(GLES30.GL_FRAGMENT_SHADER, fs))
            GLES30.glLinkProgram(p)
            val ok = IntArray(1)
            GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
            if (ok[0] == 0) Log.e(TAG, "Link error: " + GLES30.glGetProgramInfoLog(p))
            return p
        }

        private const val VERTEX = """#version 300 es
layout(location=0) in vec3 aPos;
layout(location=1) in vec3 aNormal;
layout(location=2) in vec3 aColor;
layout(location=3) in float aEmissive;
layout(location=4) in vec4 iPosYaw;
layout(location=5) in vec4 iColorScale;
layout(location=6) in float aMaterial;
uniform mat4 uViewProj;
uniform mat4 uLightVP;
uniform int uInstanced;
out vec3 vColor;
out vec3 vNormal;
out float vEmissive;
out float vMaterial;
out vec3 vWorld;
out vec4 vLightPos;
void main() {
    vec3 p = aPos;
    vec3 n = aNormal;
    vec3 col = aColor;
    if (uInstanced == 1) {
        float c = cos(iPosYaw.w);
        float s = sin(iPosYaw.w);
        p = vec3(c * p.x + s * p.z, p.y, -s * p.x + c * p.z) * iColorScale.w + iPosYaw.xyz;
        n = vec3(c * n.x + s * n.z, n.y, -s * n.x + c * n.z);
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

        private const val DEPTH_FRAGMENT = """#version 300 es
precision mediump float;
void main() { }
"""

        private const val FRAGMENT = """#version 300 es
precision highp float;
precision highp sampler2DShadow;
in vec3 vColor;
in vec3 vNormal;
in float vEmissive;
in float vMaterial;
in vec3 vWorld;
in vec4 vLightPos;
uniform vec3 uEye;
uniform vec3 uSunDir;
uniform vec3 uFogColor;
uniform float uFogDensity;
uniform float uAlpha;
uniform vec2 uViewport;
uniform int uShadows;
uniform float uShadowTexel;
uniform sampler2DShadow uShadowMap;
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
    float a = hash(i);
    float b = hash(i + vec2(1.0, 0.0));
    float c = hash(i + vec2(0.0, 1.0));
    float d = hash(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}
vec3 toLinear(vec3 c) { return pow(c, vec3(2.2)); }
vec3 aces(vec3 x) { return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0); }

float sunShadow() {
    vec3 p = vLightPos.xyz / vLightPos.w * 0.5 + 0.5;
    if (p.x <= 0.0 || p.x >= 1.0 || p.y <= 0.0 || p.y >= 1.0 || p.z >= 1.0) return 1.0;
    float s = 0.0;
    for (int x = -1; x <= 1; x++) {
        for (int y = -1; y <= 1; y++) {
            s += texture(uShadowMap, vec3(p.xy + vec2(float(x), float(y)) * uShadowTexel, p.z - 0.0008));
        }
    }
    return s / 9.0;
}

void main() {
    int mat = int(vMaterial + 0.5);
    vec3 n = normalize(vNormal);
    vec3 v = normalize(uEye - vWorld);
    if (dot(n, v) < 0.0) n = -n;
    vec2 uvw = abs(n.y) > 0.6 ? vWorld.xz : (abs(n.x) > abs(n.z) ? vWorld.zy : vWorld.xy);

    // Detail permukaan prosedural.
    vec3 base = toLinear(vColor);
    if (mat == 1) {
        float t = vnoise(uvw * 5.0) * 0.55 + vnoise(uvw * 21.0) * 0.45;
        base *= 0.84 + 0.30 * t;
    } else if (mat == 2) {
        float t = vnoise(uvw * 0.3) * 0.5 + vnoise(uvw * 3.5) * 0.3 + vnoise(uvw * 15.0) * 0.2;
        base *= 0.74 + 0.46 * t;
        base.g *= 1.0 + 0.08 * (vnoise(uvw * 0.1) - 0.5);
    } else if (mat == 6) {
        base *= 0.70 + 0.55 * vnoise(uvw * 2.6 + vWorld.y);
    } else if (mat == 3) {
        base *= 0.94 + 0.10 * vnoise(vec2(uvw.x * 0.6, uvw.y * 9.0));
    } else {
        base *= 0.95 + 0.08 * vnoise(uvw * 2.5);
    }

    vec3 L = normalize(uSunDir);
    float sh = uShadows == 1 ? sunShadow() : 1.0;
    float diff = max(dot(n, L), 0.0) * sh;
    vec3 skyAmb = vec3(0.52, 0.64, 0.78);
    vec3 groundAmb = vec3(0.40, 0.35, 0.28);
    vec3 ambient = mix(groundAmb, skyAmb, 0.5 + 0.5 * n.y);
    float ao = abs(n.y) < 0.5 ? mix(0.62, 1.0, clamp(vWorld.y / 1.4, 0.0, 1.0)) : 1.0;
    vec3 sun = vec3(1.0, 0.93, 0.80) * 2.3;
    vec3 col = base * (ambient * 0.62 * ao + sun * diff * 0.8);

    float specS = 0.0;
    float shin = 32.0;
    if (mat == 3) { specS = 0.30; shin = 40.0; }
    else if (mat == 4) { specS = 0.9; shin = 96.0; }
    else if (mat == 5) { specS = 1.2; shin = 140.0; }
    if (specS > 0.0) {
        vec3 h = normalize(L + v);
        col += sun * pow(max(dot(n, h), 0.0), shin) * specS * sh;
        if (mat >= 4) {
            float fres = pow(1.0 - max(dot(n, v), 0.0), 3.0);
            vec3 refl = mix(vec3(0.70, 0.82, 0.88), skyAmb * 1.6, 0.5);
            if (mat == 5) refl *= 0.8 + 0.2 * vnoise(vWorld.xz * 0.8);
            col = mix(col, refl, 0.30 + 0.55 * fres);
        }
    }

    col = mix(col, base * 2.2, vEmissive);

    float d = length(uEye - vWorld) * uFogDensity;
    float f = clamp(1.0 - exp(-d * d), 0.0, 1.0) * (1.0 - 0.6 * vEmissive);
    col = mix(col, toLinear(uFogColor) * 1.2, f);

    col = aces(col * 0.78);
    col = pow(col, vec3(1.0 / 2.2));
    vec2 q = gl_FragCoord.xy / uViewport - 0.5;
    col *= 1.0 - 0.22 * smoothstep(0.38, 0.9, length(q * vec2(1.0, 0.85)));
    fragColor = vec4(col, uAlpha);
}
"""

        private const val SKY_VERTEX = """#version 300 es
void main() {
    vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
    gl_Position = vec4(p * 2.0 - 1.0, 0.9999, 1.0);
}
"""

        private const val SKY_FRAGMENT = """#version 300 es
precision highp float;
uniform vec2 uViewport;
uniform mat4 uInvViewProj;
uniform vec3 uEye;
uniform vec3 uSunDir;
uniform vec3 uFogColor;
uniform float uInterior;
out vec4 fragColor;
vec3 toLinear(vec3 c) { return pow(c, vec3(2.2)); }
vec3 aces(vec3 x) { return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0); }
void main() {
    vec2 uv = gl_FragCoord.xy / uViewport;
    vec4 w = uInvViewProj * vec4(uv * 2.0 - 1.0, 1.0, 1.0);
    vec3 dir = normalize(w.xyz / w.w - uEye);
    float e = dir.y;
    // Linear (sebelum tone mapping), sama seperti geometri: cakrawala = warna kabut.
    vec3 horizon = toLinear(uFogColor) * 1.2;
    vec3 zenith = vec3(0.19, 0.43, 0.64);
    vec3 col = mix(horizon, zenith, smoothstep(0.0, 0.5, e));
    float s = max(dot(dir, normalize(uSunDir)), 0.0);
    col += vec3(1.0, 0.88, 0.68) * (pow(s, 12.0) * 0.35 + pow(s, 400.0) * 2.0);
    // Di dalam gedung: langit-langit gelap dengan rangka lampu samar.
    vec3 ceilingCol = mix(vec3(0.035, 0.03, 0.03), vec3(0.012, 0.011, 0.016), smoothstep(-0.1, 0.4, e));
    vec2 grid = abs(fract(dir.xz / max(abs(dir.y), 0.05) * 0.35) - 0.5);
    ceilingCol += vec3(0.05, 0.045, 0.04) * step(0.46, max(grid.x, grid.y)) * smoothstep(0.05, 0.3, e);
    col = mix(col, ceilingCol, uInterior);
    col = aces(col * 0.78);
    col = pow(col, vec3(1.0 / 2.2));
    vec2 q = uv - 0.5;
    col *= 1.0 - 0.22 * smoothstep(0.38, 0.9, length(q * vec2(1.0, 0.85)));
    fragColor = vec4(col, 1.0);
}
"""
    }
}

/** Pilih konfigurasi EGL dengan MSAA 4x bila tersedia, selain itu tanpa MSAA. */
class MsaaConfigChooser : GLSurfaceView.EGLConfigChooser {
    override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
        val es3 = 0x40 // EGL_OPENGL_ES3_BIT_KHR
        val attempts = listOf(
            intArrayOf(
                EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_DEPTH_SIZE, 24,
                EGL10.EGL_RENDERABLE_TYPE, es3, EGL10.EGL_SAMPLE_BUFFERS, 1, EGL10.EGL_SAMPLES, 4, EGL10.EGL_NONE
            ),
            intArrayOf(
                EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_DEPTH_SIZE, 24,
                EGL10.EGL_RENDERABLE_TYPE, es3, EGL10.EGL_NONE
            ),
            intArrayOf(
                EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_DEPTH_SIZE, 16,
                EGL10.EGL_RENDERABLE_TYPE, es3, EGL10.EGL_NONE
            )
        )
        for (attrs in attempts) {
            val configs = arrayOfNulls<EGLConfig>(1)
            val num = IntArray(1)
            if (egl.eglChooseConfig(display, attrs, configs, 1, num) && num[0] > 0 && configs[0] != null) {
                return configs[0]!!
            }
        }
        throw IllegalStateException("Tidak ada konfigurasi EGL OpenGL ES 3 yang cocok")
    }
}

/** GLSurfaceView untuk denah 3D; dirender saat ada perubahan (hemat baterai). */
class VenueGlView(context: Context) : GLSurfaceView(context) {
    val renderer = VenueRenderer()

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(MsaaConfigChooser())
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }
}
