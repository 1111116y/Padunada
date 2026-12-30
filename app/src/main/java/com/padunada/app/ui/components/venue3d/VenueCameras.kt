package com.padunada.app.ui.components.venue3d

import kotlin.math.max

/**
 * Pose kamera standar tiap langkah denah 3D.
 */
object VenueCameras {
    /** Setengah lebar layar per meter jarak pada FOV 50 (tan 25° = 0,47), dikurangi tepi untuk label baris. */
    private const val SEAT_FRAME = 0.34f

    fun span(layout: VenueLayout): Float = max(layout.footprint.width, layout.footprint.depth)

    fun overviewTarget(layout: VenueLayout): Vec3 =
        Vec3(layout.footprint.cx, 0f, layout.footprint.cz + span(layout) * 0.05f)

    fun overview(layout: VenueLayout, distance: Float = span(layout) * 1.45f): CameraPose =
        CameraPose.around(overviewTarget(layout), yawRad = 0.55f, pitchRad = 0.86f, distance = distance, fovDeg = 42f)

    fun focus(layout: VenueLayout, categoryId: String): CameraPose {
        val s = layout.sections[categoryId] ?: return overview(layout)
        val yaw = CameraPose.yawFrom(s.focusFrom, s.focusTarget)
        val pitch = if (s.kind == SectionKind.BOWL_SECTOR) 0.5f else 0.72f
        // Zona berkursi nomor: bingkai blok kursi yang bisa dipilih, bukan seluruh tribun, supaya mudah diketuk.
        val block = layout.seatBlock(categoryId)
        if (block != null) {
            val (center, reach) = block
            return CameraPose.around(center, yaw, pitch, max(9f, (reach + 0.4f) / SEAT_FRAME), fovDeg = 50f)
        }
        return CameraPose.around(s.focusTarget, yaw, pitch, s.focusDistance, fovDeg = 50f)
    }

    fun pov(layout: VenueLayout, categoryId: String, seatId: String?): CameraPose =
        CameraPose(eye = layout.povEye(categoryId, seatId), target = layout.stageFocus, fovDeg = 62f)
}
