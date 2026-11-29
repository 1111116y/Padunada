package com.padunada.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.padunada.app.model.StageConfig
import com.padunada.app.ui.theme.CardSurface
import com.padunada.app.ui.theme.CharcoalText
import com.padunada.app.ui.theme.CreamBackground
import com.padunada.app.ui.theme.DeepTeal
import com.padunada.app.ui.theme.DeepTealDark
import com.padunada.app.ui.theme.LightTeal
import com.padunada.app.ui.theme.MutedSlate
import com.padunada.app.ui.theme.RestrictedViewAmber
import com.padunada.app.ui.theme.SoftBeige
import com.padunada.app.ui.theme.VibrantOrange
import kotlin.math.abs

/**
 * Simulasi "Lihat dari Kursi" (POV Pandangan Panggung 2.5D/3D dinamis).
 * Membedakan panggung ujung, panggung tengah 360°, catwalk/B-stage, elevasi tribun/lapangan,
 * penghalang pandangan terbatas, dan selalu mencantumkan label "POV perkiraan".
 */
@Composable
fun StagePovDialog(
    positionLabel: String,
    stageConfig: StageConfig,
    elevationMeters: Float,
    angleFromStageDeg: Float,
    distanceMeters: Float,
    isRestrictedView: Boolean,
    onDismiss: () -> Unit
) {
    var headPanDeg by remember { mutableFloatStateOf(0f) }
    val effectiveAngle = angleFromStageDeg + headPanDeg

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = CardSurface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Lihat dari Kursi",
                            style = MaterialTheme.typography.titleLarge,
                            color = DeepTeal
                        )
                        Text(
                            text = positionLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedSlate
                        )
                    }
                    SemanticTagBadge(
                        text = "POV perkiraan",
                        fgColor = DeepTeal,
                        bgColor = SoftBeige
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xFF061E1D), DeepTealDark, Color(0xFF143C3A))
                            )
                        )
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val w = size.width
                        val h = size.height

                        // Horizon & perspective shift from elevation and angle
                        val horizonY = h * (0.42f + (elevationMeters.coerceIn(0f, 10f) / 10f) * 0.16f)
                        val panShiftX = (-effectiveAngle / 60f) * (w * 0.28f)
                        val scaleByDist = (32f / distanceMeters.coerceIn(10f, 60f)).coerceIn(0.48f, 1.35f)

                        // Venue roof trusses / spotlight beams
                        val stageCenterX = w * 0.5f + panShiftX
                        for (beam in -2..2) {
                            val bx = stageCenterX + beam * 26.dp.toPx() * scaleByDist
                            drawLine(
                                color = LightTeal.copy(alpha = 0.16f),
                                start = Offset(bx, 0f),
                                end = Offset(stageCenterX + beam * 42.dp.toPx() * scaleByDist, horizonY),
                                strokeWidth = 14.dp.toPx() * scaleByDist
                            )
                        }

                        // Perspective audience floor lines converging toward stage
                        for (lineIdx in -3..3) {
                            val bottomX = w * 0.5f + lineIdx * (w * 0.22f)
                            val topX = stageCenterX + lineIdx * (w * 0.08f) * scaleByDist
                            drawLine(
                                color = LightTeal.copy(alpha = 0.18f),
                                start = Offset(topX, horizonY),
                                end = Offset(bottomX, h),
                                strokeWidth = 1.dp.toPx()
                            )
                        }

                        // Stage geometry based on StageConfig
                        val foreshorten = (1f - (abs(effectiveAngle).coerceAtMost(60f) / 140f))
                        val stageW = w * 0.44f * scaleByDist * foreshorten
                        val stageH = h * 0.16f * scaleByDist

                        when (stageConfig) {
                            StageConfig.STAGE_360 -> {
                                // Central circular stage viewed from surrounding sector
                                drawOval(
                                    color = VibrantOrange,
                                    topLeft = Offset(stageCenterX - stageW * 0.52f, horizonY - stageH * 0.3f),
                                    size = Size(stageW * 1.04f, stageH * 0.85f)
                                )
                                drawOval(
                                    color = CreamBackground.copy(alpha = 0.7f),
                                    topLeft = Offset(stageCenterX - stageW * 0.58f, horizonY - stageH * 0.42f),
                                    size = Size(stageW * 1.16f, stageH * 1.05f),
                                    style = Stroke(width = 1.5.dp.toPx())
                                )
                            }
                            StageConfig.CATWALK_B_STAGE -> {
                                // Main stage + protruding T-catwalk toward camera
                                drawRoundRect(
                                    color = VibrantOrange,
                                    topLeft = Offset(stageCenterX - stageW * 0.5f, horizonY - stageH),
                                    size = Size(stageW, stageH),
                                    cornerRadius = CornerRadius(6.dp.toPx())
                                )
                                val catwalkPath = Path().apply {
                                    moveTo(stageCenterX - stageW * 0.10f, horizonY)
                                    lineTo(stageCenterX + stageW * 0.10f, horizonY)
                                    lineTo(stageCenterX + stageW * 0.16f, horizonY + stageH * 0.95f)
                                    lineTo(stageCenterX - stageW * 0.16f, horizonY + stageH * 0.95f)
                                    close()
                                }
                                drawPath(path = catwalkPath, color = VibrantOrange.copy(alpha = 0.92f))
                            }
                            else -> {
                                // Main end-stage + back LED screen
                                drawRoundRect(
                                    color = LightTeal.copy(alpha = 0.25f),
                                    topLeft = Offset(stageCenterX - stageW * 0.44f, horizonY - stageH * 1.9f),
                                    size = Size(stageW * 0.88f, stageH * 0.9f),
                                    cornerRadius = CornerRadius(6.dp.toPx())
                                )
                                drawRoundRect(
                                    color = VibrantOrange,
                                    topLeft = Offset(stageCenterX - stageW * 0.5f, horizonY - stageH),
                                    size = Size(stageW, stageH),
                                    cornerRadius = CornerRadius(8.dp.toPx())
                                )
                            }
                        }

                        // Performer silhouettes on stage
                        for (p in -1..1) {
                            drawCircle(
                                color = CreamBackground,
                                radius = 3.5.dp.toPx() * scaleByDist,
                                center = Offset(stageCenterX + p * 16.dp.toPx() * scaleByDist, horizonY - stageH * 0.5f)
                            )
                        }

                        // Foreground seats/heads silhouette if elevated
                        if (elevationMeters > 1.0f) {
                            for (i in 0..8) {
                                val fx = w * (0.06f + i * 0.11f)
                                drawCircle(
                                    color = Color(0xFF051413),
                                    radius = 12.dp.toPx(),
                                    center = Offset(fx, h * 0.95f)
                                )
                            }
                        }

                        // Restricted view obstruction overlay (speaker tower / rig pillar)
                        if (isRestrictedView) {
                            val pillarX = if (angleFromStageDeg < 0f) w * 0.68f else w * 0.22f
                            drawRect(
                                color = Color(0xFF15171A),
                                topLeft = Offset(pillarX, 0f),
                                size = Size(w * 0.10f, h)
                            )
                            drawRect(
                                color = RestrictedViewAmber.copy(alpha = 0.85f),
                                topLeft = Offset(pillarX - 2.dp.toPx(), h * 0.16f),
                                size = Size(w * 0.10f + 4.dp.toPx(), h * 0.18f),
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.55f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "${stageConfig.label} • Elevasi ${elevationMeters.toInt()}m • Jarak ~${distanceMeters.toInt()}m",
                            style = MaterialTheme.typography.labelSmall,
                            color = CreamBackground,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (isRestrictedView) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = com.padunada.app.ui.theme.RestrictedViewBg,
                        border = BorderStroke(1.dp, RestrictedViewAmber.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Peringatan Pandangan Terbatas: Posisi ini memiliki potensi penghalang menara audio/rig panggung di sisi tepi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CharcoalText,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                Text(
                    text = "Geser arah pandang kamera (${headPanDeg.toInt()}°)",
                    style = MaterialTheme.typography.labelMedium,
                    color = DeepTeal
                )
                Slider(
                    value = headPanDeg,
                    onValueChange = { headPanDeg = it },
                    valueRange = -35f..35f,
                    colors = SliderDefaults.colors(
                        thumbColor = VibrantOrange,
                        activeTrackColor = VibrantOrange,
                        inactiveTrackColor = SoftBeige
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = DeepTeal),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Tutup Simulasi", color = CreamBackground, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
