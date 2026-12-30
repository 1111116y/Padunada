package com.padunada.app.ui.components.venue3d.gl

import android.opengl.GLES30
import android.util.Log
import kotlin.math.max

/**
 * Pascaproses mode 3D: scene digambar ke buffer sendiri (MSAA 4x), lalu bagian yang menyala (alpha = seberapa
 * menyala) dikaburkan dalam dua ukuran dan ditambahkan kembali. Hasilnya layar LED dan lampu berpendar seperti
 * di foto konser. Pengaburan memakai seperempat dan seperenam belas ukuran layar, jadi ringan untuk HP.
 */
internal class PostProcess(private val width: Int, private val height: Int) {
    private class Target(val w: Int, val h: Int) {
        val texture: Int
        val fbo: Int

        init {
            val id = IntArray(1)
            GLES30.glGenTextures(1, id, 0); texture = id[0]
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
            GLES30.glTexStorage2D(GLES30.GL_TEXTURE_2D, 1, GLES30.GL_RGBA8, w, h)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glGenFramebuffers(1, id, 0); fbo = id[0]
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, texture, 0)
        }

        fun release() {
            GLES30.glDeleteFramebuffers(1, intArrayOf(fbo), 0)
            GLES30.glDeleteTextures(1, intArrayOf(texture), 0)
        }
    }

    private val sceneFbo: Int
    private val buffers = IntArray(2)
    private val resolved: Target
    private val near: List<Target>
    private val wide: List<Target>
    private val vao: Int

    /** False bila perangkat menolak buffernya; pemanggil lalu menggambar langsung ke layar tanpa pendar. */
    val ok: Boolean

    init {
        while (GLES30.glGetError() != GLES30.GL_NO_ERROR) Unit
        val id = IntArray(1)
        GLES30.glGenVertexArrays(1, id, 0); vao = id[0]
        GLES30.glGenRenderbuffers(2, buffers, 0)
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, buffers[0])
        GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, SAMPLES, GLES30.GL_RGBA8, width, height)
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, buffers[1])
        GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, SAMPLES, GLES30.GL_DEPTH_COMPONENT24, width, height)
        GLES30.glGenFramebuffers(1, id, 0); sceneFbo = id[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, sceneFbo)
        GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_RENDERBUFFER, buffers[0])
        GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, buffers[1])
        val complete = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        resolved = Target(width, height)
        near = List(2) { Target(max(1, width / 4), max(1, height / 4)) }
        wide = List(2) { Target(max(1, width / 16), max(1, height / 16)) }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        ok = complete && GLES30.glGetError() == GLES30.GL_NO_ERROR
        if (!ok) Log.w("PostProcess", "Buffer pascaproses tidak didukung; render tanpa pendar")
    }

    /** Gambar berikutnya masuk ke buffer scene. */
    fun begin() = GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, sceneFbo)

    /** Salin scene ke layar dengan pendar sekuat [strength]. */
    fun finish(blur: Int, composite: Int, uniform: (Int, String) -> Int, strength: Float) {
        GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, sceneFbo)
        GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, resolved.fbo)
        GLES30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_NEAREST)
        // Isi buffer MSAA tidak dipakai lagi: GPU HP tidak perlu menyalinnya ke memori.
        GLES30.glInvalidateFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 2, intArrayOf(GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_DEPTH_ATTACHMENT), 0)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glBindVertexArray(vao)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)

        GLES30.glUseProgram(blur)
        GLES30.glUniform1i(uniform(blur, "uImage"), 0)
        fun pass(from: Target, to: Target, dx: Float, dy: Float, extract: Boolean) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, to.fbo)
            GLES30.glViewport(0, 0, to.w, to.h)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, from.texture)
            GLES30.glUniform2f(uniform(blur, "uStep"), dx, dy)
            GLES30.glUniform1i(uniform(blur, "uExtract"), if (extract) 1 else 0)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        }
        pass(resolved, near[1], 1f / near[0].w, 0f, true)
        pass(near[1], near[0], 0f, 1f / near[0].h, false)
        pass(near[0], wide[1], 1f / wide[0].w, 0f, false)
        pass(wide[1], wide[0], 0f, 1f / wide[0].h, false)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, width, height)
        GLES30.glUseProgram(composite)
        listOf(resolved, near[0], wide[0]).forEachIndexed { i, t ->
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + i)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, t.texture)
        }
        GLES30.glUniform1i(uniform(composite, "uImage"), 0)
        GLES30.glUniform1i(uniform(composite, "uNear"), 1)
        GLES30.glUniform1i(uniform(composite, "uWide"), 2)
        GLES30.glUniform1f(uniform(composite, "uStrength"), strength)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        GLES30.glDeleteFramebuffers(1, intArrayOf(sceneFbo), 0)
        GLES30.glDeleteRenderbuffers(2, buffers, 0)
        GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
        (near + wide + resolved).forEach { it.release() }
    }

    companion object {
        private const val SAMPLES = 4

        /** Pengaburan 9 sampel satu arah; lintasan pertama juga mengambil hanya bagian yang menyala. */
        const val BLUR_FRAGMENT = """#version 300 es
precision mediump float;
uniform sampler2D uImage;
uniform highp vec2 uStep;
uniform int uExtract;
in highp vec2 vUv;
out vec4 fragColor;
vec3 pick(highp vec2 uv) {
    vec4 c = texture(uImage, uv);
    if (uExtract == 0) return c.rgb;
    float peak = max(c.r, max(c.g, c.b));
    return c.rgb * c.rgb * max(c.a * smoothstep(0.25, 0.85, peak), 0.6 * smoothstep(0.86, 1.0, peak));
}
void main() {
    vec3 sum = pick(vUv) * 0.227;
    sum += (pick(vUv + uStep * 1.385) + pick(vUv - uStep * 1.385)) * 0.316;
    sum += (pick(vUv + uStep * 3.231) + pick(vUv - uStep * 3.231)) * 0.0703;
    fragColor = vec4(sum, 1.0);
}
"""

        const val COMPOSITE_FRAGMENT = """#version 300 es
precision mediump float;
uniform sampler2D uImage;
uniform sampler2D uNear;
uniform sampler2D uWide;
uniform float uStrength;
in highp vec2 vUv;
out vec4 fragColor;
void main() {
    vec3 col = texture(uImage, vUv).rgb;
    vec3 glow = (texture(uNear, vUv).rgb * 0.32 + texture(uWide, vUv).rgb * 0.42) * uStrength;
    fragColor = vec4(1.0 - (1.0 - col) * (1.0 - min(glow, 1.0)), 1.0);
}
"""

        const val SCREEN_VERTEX = """#version 300 es
out highp vec2 vUv;
void main() {
    vUv = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
    gl_Position = vec4(vUv * 2.0 - 1.0, 0.0, 1.0);
}
"""
    }
}
