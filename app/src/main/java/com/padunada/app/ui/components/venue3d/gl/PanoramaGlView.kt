package com.padunada.app.ui.components.venue3d.gl

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.tan

/**
 * Penampil panorama 360° (equirectangular) hasil render Blender. Satu segitiga layar penuh; shader menghitung
 * arah pandang per piksel dari yaw/pitch/FOV lalu mengambil sampel tekstur panorama. Pusat gambar (u = 0.5)
 * adalah arah ke panggung, sehingga yaw 0 = menghadap panggung.
 */
class PanoramaGlView(context: Context) : GLSurfaceView(context) {
    val renderer = PanoramaRenderer()

    init {
        setEGLContextClientVersion(3)
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    fun setPanorama(bitmap: Bitmap) {
        queueEvent { renderer.upload(bitmap) }
        requestRender()
    }

    fun setView(yawRad: Float, pitchRad: Float, fovDeg: Float) {
        renderer.yaw = yawRad
        renderer.pitch = pitchRad
        renderer.fovDeg = fovDeg
        requestRender()
    }
}

class PanoramaRenderer : GLSurfaceView.Renderer {
    @Volatile var yaw = 0f
    @Volatile var pitch = 0f
    @Volatile var fovDeg = 70f

    private var program = 0
    private var texture = 0
    private var hasTexture = false
    private var pending: Bitmap? = null
    /** Bitmap terakhir; diunggah ulang bila konteks EGL dibuat ulang (tekstur lama ikut hilang). */
    private var last: Bitmap? = null
    private var width = 1
    private var height = 1
    private var maxTexture = 4096
    private var uYaw = 0
    private var uPitch = 0
    private var uTan = 0
    private var vao = 0

    fun upload(bitmap: Bitmap) {
        last = bitmap
        pending = bitmap
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.04f, 0.1f, 0.1f, 1f)
        program = link(VERT, FRAG)
        uYaw = GLES30.glGetUniformLocation(program, "uYaw")
        uPitch = GLES30.glGetUniformLocation(program, "uPitch")
        uTan = GLES30.glGetUniformLocation(program, "uTan")
        val ids = IntArray(1)
        GLES30.glGenVertexArrays(1, ids, 0)
        vao = ids[0]
        GLES30.glGenTextures(1, ids, 0)
        texture = ids[0]
        val max = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, max, 0)
        maxTexture = max[0].coerceAtLeast(2048)
        hasTexture = false
        // Konteks baru = tekstur lama tidak ada lagi; unggah ulang panorama yang sedang ditampilkan.
        if (pending == null) pending = last
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w.coerceAtLeast(1)
        height = h.coerceAtLeast(1)
        GLES30.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        pending?.let { bmp ->
            pending = null
            val src = if (bmp.width > maxTexture) {
                Bitmap.createScaledBitmap(bmp, maxTexture, maxTexture / 2, true)
            } else bmp
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, src, 0)
            hasTexture = true
        }
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        if (!hasTexture) return
        GLES30.glUseProgram(program)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
        // FOV berlaku pada sisi layar terpendek (lebar di ponsel tegak), agar pandangan tidak terasa sempit.
        val tanMin = tan(Math.toRadians(fovDeg / 2.0)).toFloat()
        val short = minOf(width, height).toFloat()
        val tanX = tanMin * width / short
        val tanY = tanMin * height / short
        GLES30.glUniform1f(uYaw, yaw)
        GLES30.glUniform1f(uPitch, pitch)
        GLES30.glUniform2f(uTan, tanX, tanY)
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
    }

    private fun link(vs: String, fs: String): Int {
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, compile(GLES30.GL_VERTEX_SHADER, vs))
        GLES30.glAttachShader(p, compile(GLES30.GL_FRAGMENT_SHADER, fs))
        GLES30.glLinkProgram(p)
        return p
    }

    private fun compile(type: Int, src: String): Int {
        val s = GLES30.glCreateShader(type)
        GLES30.glShaderSource(s, src)
        GLES30.glCompileShader(s)
        val ok = IntArray(1)
        GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) android.util.Log.e("PanoramaRenderer", GLES30.glGetShaderInfoLog(s))
        return s
    }

    private companion object {
        // Segitiga layar penuh tanpa buffer verteks.
        const val VERT = """#version 300 es
out vec2 vNdc;
void main() {
    vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2)) * 2.0 - 1.0;
    vNdc = p;
    gl_Position = vec4(p, 0.0, 1.0);
}"""

        const val FRAG = """#version 300 es
precision highp float;
in vec2 vNdc;
uniform float uYaw;
uniform float uPitch;
uniform vec2 uTan;
uniform sampler2D uTex;
out vec4 fragColor;
const float PI = 3.14159265;
void main() {
    vec3 f = vec3(sin(uYaw) * cos(uPitch), sin(uPitch), -cos(uYaw) * cos(uPitch));
    vec3 r = normalize(cross(f, vec3(0.0, 1.0, 0.0)));
    vec3 u = cross(r, f);
    vec3 d = normalize(f + r * vNdc.x * uTan.x + u * vNdc.y * uTan.y);
    float lon = atan(d.x, -d.z);
    float lat = asin(clamp(d.y, -1.0, 1.0));
    fragColor = texture(uTex, vec2(0.5 + lon / (2.0 * PI), 0.5 - lat / PI));
}"""
    }
}
