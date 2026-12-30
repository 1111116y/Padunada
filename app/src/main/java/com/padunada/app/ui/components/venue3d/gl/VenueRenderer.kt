package com.padunada.app.ui.components.venue3d.gl

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import android.util.Log
import com.padunada.app.ui.components.venue3d.BowlTier
import com.padunada.app.ui.components.venue3d.CameraMatrices
import com.padunada.app.ui.components.venue3d.CameraPose
import com.padunada.app.ui.components.venue3d.FloorRect
import com.padunada.app.ui.components.venue3d.InstanceBatch
import com.padunada.app.ui.components.venue3d.MeshBuilder
import com.padunada.app.ui.components.venue3d.Rgb
import com.padunada.app.ui.components.venue3d.ShowTheme
import com.padunada.app.ui.components.venue3d.StageGlow
import com.padunada.app.ui.components.venue3d.StageScreen
import com.padunada.app.ui.components.venue3d.Vec3
import com.padunada.app.ui.components.venue3d.VenueLight
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Data yang dikirim dari UI ke thread GL. Semua array sudah final (tidak diubah setelah dikirim). */
class StaticScene(
    val mesh: FloatArray,
    val beams: FloatArray,
    val batches: List<InstanceBatch>,
    val fogDensity: Float,
    /** Pusat dan radius area yang menerima bayangan matahari. */
    val shadowCenter: Vec3,
    val shadowRadius: Float,
    val show: ShowScene
)

/** Suasana konser untuk shader: warna panggung, layar LED, dan bentuk mangkuk tribun. */
class ShowScene(
    val theme: ShowTheme,
    val glows: List<StageGlow>,
    val screen: Bitmap,
    val side: Bitmap,
    val ribbon: Bitmap,
    /** Tingkat tribun mangkuk; kosong untuk venue tanpa mangkuk (tanpa pita LED dan kolam cahaya). */
    val tiers: List<BowlTier>,
    /** Batas dinding ruang tertutup; null untuk venue terbuka. */
    val room: FloorRect? = null,
    /** Layar LED datar yang dipantulkan lantai. */
    val screens: List<StageScreen> = emptyList(),
    /** Cahaya panggung hasil hitungan Blender; null = memakai rumus cahaya di shader. */
    val light: VenueLight? = null
)

class DynamicScene(
    val floors: FloatArray,
    /** Kursi, penonton, dan meja (ringan untuk yang jauh, rinci untuk yang dekat kamera POV). */
    val batches: List<InstanceBatch>
)

/**
 * Renderer OpenGL ES 3 untuk denah venue bersuasana konser malam (shader di [VenueShaders]).
 * - Lampu rumah redup dengan shadow map (2048², PCF 4 sampel), dirender ulang hanya saat isi scene berubah.
 * - Cahaya panggung berwarna, layar LED dan pita tribun bergambar ([LedArt]), kolam cahaya di tribun atas.
 * - Kabut yang disinari panggung (airlight analitik) dan berkas lampu aditif bertepi lembut.
 * - Cahaya panggung dan pantulannya dari kisi cahaya Blender ([VenueLight]) bila tersedia untuk konsernya.
 * - Lantai memantulkan layar LED; layar dan lampu berpendar lewat [PostProcess].
 * - Instancing untuk kursi, penonton, pohon, mobil; langit malam; tone mapping ACES, gamma, vignette.
 */
class VenueRenderer : GLSurfaceView.Renderer {
    @Volatile var pose: CameraPose? = null

    /** 0..1: seberapa jauh kamera berada di dalam ruang tertutup (langit diganti langit-langit gelap). */
    @Volatile var interior: Float = 0f

    /**
     * 0..1: lampu rumah. Menyala saat memilih zona/kursi supaya warna status kursi mudah dibedakan
     * (kabut dan berkas ikut menipis), padam saat melihat dari kursi.
     */
    @Volatile var houseLights: Float = 0f
    @Volatile private var pendingStatic: StaticScene? = null
    @Volatile private var pendingDynamic: DynamicScene? = null
    private var lastStatic: StaticScene? = null
    private var lastDynamic: DynamicScene? = null

    private var program = 0
    private var beamProgram = 0
    private var show: ShowScene? = null
    private var center = Vec3(0f, 0f, 0f)
    private var radius = 100f
    private val textures = IntArray(3)
    private var lightTex = 0
    private var blurProgram = 0
    private var compositeProgram = 0
    private var post: PostProcess? = null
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
        program = buildProgram(VenueShaders.VERTEX, VenueShaders.FRAGMENT)
        beamProgram = buildProgram(VenueShaders.VERTEX, VenueShaders.BEAM_FRAGMENT)
        depthProgram = buildProgram(VenueShaders.VERTEX, VenueShaders.DEPTH_FRAGMENT)
        skyProgram = buildProgram(VenueShaders.SKY_VERTEX, VenueShaders.SKY_FRAGMENT)
        blurProgram = buildProgram(PostProcess.SCREEN_VERTEX, PostProcess.BLUR_FRAGMENT)
        compositeProgram = buildProgram(PostProcess.SCREEN_VERTEX, PostProcess.COMPOSITE_FRAGMENT)
        textures.fill(0)
        lightTex = 0
        post = null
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
        post?.release()
        post = PostProcess(w, h).let { if (it.ok) it else { it.release(); null } }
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
            show = s.show
            center = s.shadowCenter
            radius = s.shadowRadius
            if (textures[0] != 0) GLES30.glDeleteTextures(textures.size, textures, 0)
            GLES30.glGenTextures(textures.size, textures, 0)
            uploadTexture(textures[0], s.show.screen, GLES30.GL_REPEAT)
            uploadTexture(textures[1], s.show.side, GLES30.GL_CLAMP_TO_EDGE)
            uploadTexture(textures[2], s.show.ribbon, GLES30.GL_REPEAT)
            if (lightTex != 0) GLES30.glDeleteTextures(1, intArrayOf(lightTex), 0)
            lightTex = s.show.light?.let(::uploadLight) ?: 0
            computeLightMatrix(s.shadowCenter, s.shadowRadius)
            shadowDirty = true
        }
        pendingDynamic?.let { d ->
            pendingDynamic = null
            lastDynamic = d
            floorMesh?.release()
            dynamicBatches.forEach { it.release() }; dynamicBatches.clear()
            floorMesh = GpuMesh(d.floors)
            d.batches.filter { it.count > 0 }.forEach { dynamicBatches += GpuInstances(it) }
            shadowDirty = true
        }

        if (shadowsOk && shadowDirty && staticMesh != null) {
            renderShadowMap()
            shadowDirty = false
        }

        val fx = if (pose != null && show != null) post else null
        if (fx != null) fx.begin() else GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, width.toInt(), height.toInt())
        // Alpha buffer scene = seberapa menyala pikselnya, dibaca PostProcess.
        GLES30.glClearColor(0.03f, 0.03f, 0.05f, 0f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val p = pose ?: return
        val look = show ?: return
        CameraMatrices.viewProjection(p, width, height, viewProj)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDepthMask(true)
        GLES30.glUseProgram(program)
        GLES30.glUniformMatrix4fv(u(program, "uViewProj"), 1, false, viewProj, 0)
        GLES30.glUniformMatrix4fv(u(program, "uLightVP"), 1, false, lightVP, 0)
        GLES30.glUniform3f(u(program, "uEye"), p.eye.x, p.eye.y, p.eye.z)
        GLES30.glUniform3f(u(program, "uKeyDir"), KEY.x, KEY.y, KEY.z)
        GLES30.glUniform3f(u(program, "uFogColor"), FOG.x, FOG.y, FOG.z)
        GLES30.glUniform1f(u(program, "uFogDensity"), fogDensity)
        showUniforms(program, look)
        bowlUniforms(look)
        GLES30.glUniform1f(u(program, "uHouse"), houseLights)
        val room = look.room
        GLES30.glUniform1f(u(program, "uInterior"), if (room == null) 0f else interior)
        if (room != null) GLES30.glUniform4f(u(program, "uRoom"), room.x0, room.z0, room.x1, room.z1)
        GLES30.glUniform2f(u(program, "uViewport"), width, height)
        GLES30.glUniform1i(u(program, "uShadows"), if (shadowsOk) 1 else 0)
        GLES30.glUniform1f(u(program, "uShadowTexel"), 1f / SHADOW_SIZE)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex)
        GLES30.glUniform1i(u(program, "uShadowMap"), 1)
        listOf("uScreenTex", "uSideTex", "uRibbonTex").forEachIndexed { i, name ->
            GLES30.glActiveTexture(GLES30.GL_TEXTURE2 + i)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textures[i])
            GLES30.glUniform1i(u(program, name), 2 + i)
        }
        lightUniforms(look)

        drawGeometry(program)
        // Langit digambar setelah geometri: hanya piksel yang masih kosong yang dihitung.
        drawSky(p.eye, look)

        // Berkas lampu: aditif, tanpa menulis depth.
        GLES30.glUseProgram(beamProgram)
        GLES30.glUniformMatrix4fv(u(beamProgram, "uViewProj"), 1, false, viewProj, 0)
        GLES30.glUniformMatrix4fv(u(beamProgram, "uLightVP"), 1, false, lightVP, 0)
        GLES30.glUniform1i(u(beamProgram, "uInstanced"), 0)
        GLES30.glUniform3f(u(beamProgram, "uEye"), p.eye.x, p.eye.y, p.eye.z)
        GLES30.glUniform1f(u(beamProgram, "uBeam"), 0.62f * (1f - 0.6f * houseLights))
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFuncSeparate(GLES30.GL_ONE, GLES30.GL_ONE, GLES30.GL_ZERO, GLES30.GL_ONE)
        GLES30.glDepthMask(false)
        beamMesh?.draw()
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
        // Saat memilih kursi pendarnya ditipiskan supaya warna status kursi tetap jelas.
        fx?.finish(blurProgram, compositeProgram, ::u, 1f - 0.7f * houseLights)
    }

    /** Kisi cahaya Blender dan layar LED yang dipantulkan lantai. */
    private fun lightUniforms(look: ShowScene) {
        val light = look.light.takeIf { lightTex != 0 }
        GLES30.glActiveTexture(GLES30.GL_TEXTURE5)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, lightTex)
        GLES30.glUniform1i(u(program, "uLightTex"), 5)
        GLES30.glUniform1i(u(program, "uBaked"), if (light != null) 1 else 0)
        if (light != null) {
            GLES30.glUniform3f(u(program, "uLightMin"), light.min.x, light.min.y, light.min.z)
            GLES30.glUniform3f(u(program, "uLightSize"), light.size.x, light.size.y, light.size.z)
            GLES30.glUniform3f(u(program, "uLightDim"), light.nx.toFloat(), light.ny.toFloat(), light.nz.toFloat())
        }
        val s = look.screens.firstOrNull()
        GLES30.glUniform4f(u(program, "uLed"), s?.center?.x ?: 0f, s?.center?.y ?: 0f, s?.center?.z ?: 0f, s?.halfWidth ?: 0f)
        GLES30.glUniform1f(u(program, "uLedHalfHeight"), s?.halfHeight ?: 1f)
        val c = s?.crop ?: floatArrayOf(0f, 0f, 1f, 1f)
        GLES30.glUniform4f(u(program, "uLedCrop"), c[0], c[1], c[2], c[3])
        GLES30.glUniform1f(u(program, "uLedTexels"), look.screen.width.toFloat())
    }

    /** Uniform bersama geometri dan langit: panggung, warna, dan kabut. */
    private fun showUniforms(prog: Int, look: ShowScene) {
        val glows = look.glows.take(2)
        val pos = FloatArray(6)
        val size = FloatArray(2)
        glows.forEachIndexed { i, g ->
            pos[i * 3] = g.center.x; pos[i * 3 + 1] = g.center.y; pos[i * 3 + 2] = g.center.z
            size[i] = g.size
        }
        GLES30.glUniform1i(u(prog, "uStageCount"), glows.size)
        GLES30.glUniform3fv(u(prog, "uStagePos"), 2, pos, 0)
        GLES30.glUniform1fv(u(prog, "uStageSize"), 2, size, 0)
        linear(prog, "uTintMid", look.theme.mid)
        linear(prog, "uTintHot", look.theme.hot)
        GLES30.glUniform3f(u(prog, "uVenue"), center.x, center.z, radius)
        GLES30.glUniform3f(u(prog, "uHazeColor"), HAZE.x, HAZE.y, HAZE.z)
        GLES30.glUniform1f(u(prog, "uHazeDensity"), 0.62f / radius * (1f - 0.75f * houseLights))
        GLES30.glUniform1f(u(prog, "uGlow"), 0.040f * (1f - 0.6f * houseLights))
    }

    private fun linear(prog: Int, name: String, c: Rgb) =
        GLES30.glUniform3f(u(prog, name), c.r.pow(2.2f), c.g.pow(2.2f), c.b.pow(2.2f))

    /** Pita LED dan kolam cahaya tribun mangkuk; semua nol untuk venue lain. */
    private fun bowlUniforms(look: ShowScene) {
        val first = look.tiers.firstOrNull()
        val last = look.tiers.lastOrNull()
        if (first == null || last == null) {
            GLES30.glUniform1f(u(program, "uRibbonRepeat"), 0f)
            GLES30.glUniform4f(u(program, "uBowl"), 1f, 1f, 0f, 0f)
            return
        }
        // Keliling elips (Ramanujan) dibagi panjang satu ubin (tinggi pita 0,9 m x 32).
        val a = first.rx
        val b = first.rz
        val around = PI.toFloat() * (3f * (a + b) - sqrt((3f * a + b) * (a + 3f * b)))
        GLES30.glUniform1f(u(program, "uRibbonRepeat"), max(1, (around / 28.8f).roundToInt()).toFloat())
        GLES30.glUniform3f(u(program, "uRibbonY"), first.y, last.y, 0f)
        GLES30.glUniform4f(u(program, "uBowl"), a, b, last.y, last.yTop)
    }

    private fun uploadTexture(id: Int, bmp: Bitmap, wrapS: Int) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrapS)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
    }

    private fun uploadLight(light: VenueLight): Int {
        val id = IntArray(1)
        GLES30.glGenTextures(1, id, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, id[0])
        light.texels.position(0)
        GLES30.glTexImage3D(
            GLES30.GL_TEXTURE_3D, 0, GLES30.GL_RG16F, light.nx, light.ny * VenueLight.SIDES, light.nz, 0,
            GLES30.GL_RG, GLES30.GL_HALF_FLOAT, light.texels
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        for (axis in listOf(GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_TEXTURE_WRAP_R)) {
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, axis, GLES30.GL_CLAMP_TO_EDGE)
        }
        return id[0]
    }

    private fun drawGeometry(prog: Int) {
        GLES30.glUniform1i(u(prog, "uInstanced"), 0)
        GLES30.glUniform1i(u(prog, "uBlended"), 0)
        staticMesh?.draw()
        floorMesh?.draw()
        GLES30.glUniform1i(u(prog, "uInstanced"), 1)
        staticBatches.forEach { it.draw() }
        // Bayangan sentuh penonton tembus pandang; bagian lain dari batch tetap pekat (alpha 1). Karena itu alpha di
        // sini berarti kepekatan, dan pencampurannya menghapus tanda menyala dari benda di belakang orang.
        GLES30.glUniform1i(u(prog, "uBlended"), 1)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFuncSeparate(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA, GLES30.GL_ZERO, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        dynamicBatches.forEach { it.draw() }
        GLES30.glDisable(GLES30.GL_BLEND)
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
            center.x + KEY.x * dist, center.y + KEY.y * dist, center.z + KEY.z * dist,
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

    /** Langit malam berbasis arah pandang: cakrawala memakai warna kabut yang sama dengan tanah jauh. */
    private fun drawSky(eye: Vec3, look: ShowScene) {
        GLES30.glDepthMask(false)
        GLES30.glUseProgram(skyProgram)
        Matrix.invertM(invViewProj, 0, viewProj, 0)
        GLES30.glUniformMatrix4fv(u(skyProgram, "uInvViewProj"), 1, false, invViewProj, 0)
        GLES30.glUniform3f(u(skyProgram, "uEye"), eye.x, eye.y, eye.z)
        showUniforms(skyProgram, look)
        GLES30.glUniform3f(u(skyProgram, "uFogColor"), FOG.x, FOG.y, FOG.z)
        GLES30.glUniform1f(u(skyProgram, "uInterior"), interior)
        GLES30.glUniform2f(u(skyProgram, "uViewport"), width, height)
        GLES30.glBindVertexArray(skyVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        GLES30.glBindVertexArray(0)
        GLES30.glDepthMask(true)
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
        /** Arah lampu rumah (atas, sedikit miring) yang menghasilkan bayangan. */
        private val KEY = Vec3(-0.30f, 0.90f, 0.32f).normalized()
        /** Udara jauh/cakrawala malam (linear); langit di cakrawala memakai warna yang sama. */
        private val FOG = Vec3(0.045f, 0.042f, 0.075f)
        /** Kabut panggung di dalam venue (linear): abu-abu hangat. */
        private val HAZE = Vec3(0.105f, 0.086f, 0.090f)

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
    }
}

/** Konfigurasi EGL OpenGL ES 3 tanpa MSAA: penghalusan tepi dilakukan di buffer milik [PostProcess]. */
class Es3ConfigChooser : GLSurfaceView.EGLConfigChooser {
    override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
        val es3 = 0x40 // EGL_OPENGL_ES3_BIT_KHR
        val attempts = listOf(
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
        setEGLConfigChooser(Es3ConfigChooser())
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    /** Layar HP sangat rapat; gambar 1,5 megapiksel dengan MSAA tetap tajam dan jauh lebih ringan. */
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val scale = sqrt(MAX_PIXELS / (w.toFloat() * h)).coerceAtMost(1f)
        holder.setFixedSize((w * scale).roundToInt(), (h * scale).roundToInt())
    }

    private companion object {
        const val MAX_PIXELS = 1_500_000f
    }
}
