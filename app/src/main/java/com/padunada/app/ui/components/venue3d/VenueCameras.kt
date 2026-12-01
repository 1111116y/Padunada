package com.padunada.app.ui.components.venue3d

import kotlin.math.max

/**
 * Pose kamera standar tiap langkah denah. Dipakai layar 3D dan pengekspor scene untuk render foto
 * Blender, sehingga foto dan pin di atasnya memakai kamera yang persis sama.
 */
object VenueCameras {
    fun span(layout: VenueLayout): Float = max(layout.footprint.width, layout.footprint.depth)

    fun overviewTarget(layout: VenueLayout): Vec3 =
        Vec3(layout.footprint.cx, 0f, layout.footprint.cz + span(layout) * 0.05f)

    fun overview(layout: VenueLayout, distance: Float = span(layout) * 1.45f): CameraPose =
        CameraPose.around(overviewTarget(layout), yawRad = 0.55f, pitchRad = 0.86f, distance = distance, fovDeg = 42f)

    fun focus(layout: VenueLayout, categoryId: String): CameraPose {
        val s = layout.sections[categoryId] ?: return overview(layout)
        val yaw = CameraPose.yawFrom(s.focusFrom, s.focusTarget)
        val pitch = if (s.kind == SectionKind.BOWL_SECTOR) 0.5f else 0.72f
        return CameraPose.around(s.focusTarget, yaw, pitch, s.focusDistance, fovDeg = 50f)
    }

    fun pov(layout: VenueLayout, categoryId: String, seatId: String?): CameraPose =
        CameraPose(eye = layout.povEye(categoryId, seatId), target = layout.stageFocus, fovDeg = 62f)
}
