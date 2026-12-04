package com.padunada.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padunada.app.model.EditorialStatus
import com.padunada.app.model.ReportStatus
import com.padunada.app.model.StageConfig
import com.padunada.app.model.TicketAvailabilityStatus
import com.padunada.app.model.UserRole
import com.padunada.app.model.VenueFamily
import com.padunada.app.ui.theme.CardSurface
import com.padunada.app.ui.theme.CharcoalText
import com.padunada.app.ui.theme.CreamBackground
import com.padunada.app.ui.theme.DeepTeal
import com.padunada.app.ui.theme.DeepTealDark
import com.padunada.app.ui.theme.LightTeal
import com.padunada.app.ui.theme.MintTint
import com.padunada.app.ui.theme.MutedSlate
import com.padunada.app.ui.theme.OrangeSoftTint
import com.padunada.app.ui.theme.RestrictedViewAmber
import com.padunada.app.ui.theme.RestrictedViewBg
import com.padunada.app.ui.theme.SoftBeige
import com.padunada.app.ui.theme.SoldOutDark
import com.padunada.app.ui.theme.SoldOutLightBg
import com.padunada.app.ui.theme.StatusCancelledBg
import com.padunada.app.ui.theme.StatusCancelledFg
import com.padunada.app.ui.theme.StatusClarificationBg
import com.padunada.app.ui.theme.StatusClarificationFg
import com.padunada.app.ui.theme.StatusDraftBg
import com.padunada.app.ui.theme.StatusDraftFg
import com.padunada.app.ui.theme.StatusPostponedBg
import com.padunada.app.ui.theme.StatusPostponedFg
import com.padunada.app.ui.theme.StatusPublishedBg
import com.padunada.app.ui.theme.StatusPublishedFg
import com.padunada.app.ui.theme.StatusValidationBg
import com.padunada.app.ui.theme.StatusValidationFg
import com.padunada.app.ui.theme.SubtleOutline
import com.padunada.app.ui.theme.VibrantOrange
import com.padunada.app.ui.theme.WheelchairBg
import com.padunada.app.ui.theme.WheelchairBlue
import java.text.NumberFormat
import java.util.Locale

fun formatRupiah(amount: Long): String {
    val formatter = NumberFormat.getInstance(Locale.forLanguageTag("id-ID"))
    return "Rp${formatter.format(amount)}"
}

@Composable
fun PadunadaTopBar(
    title: String? = null,
    showBack: Boolean = false,
    onBack: () -> Unit = {},
    currentRole: UserRole = UserRole.AUDIENCE,
    onOpenAccount: () -> Unit = {},
    showLogo: Boolean = false,
    /** false di halaman Akun sendiri (tombol akun di sana tidak ada gunanya). */
    showAccountButton: Boolean = true,
    /** Tombol tambahan di kanan atas, mis. lonceng notifikasi di Jelajah. */
    actions: @Composable () -> Unit = {}
) {
    Surface(
        color = CreamBackground,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (showBack) {
                    Surface(
                        shape = CircleShape,
                        color = SoftBeige,
                        border = BorderStroke(1.dp, SubtleOutline),
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onBack)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Kembali",
                                tint = DeepTeal,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                }

                if (showLogo) {
                    PadunadaLogo(
                        ticketWidth = 40.dp,
                        ticketHeight = 25.dp,
                        wordmarkSize = 21.sp
                    )
                } else if (!title.isNullOrBlank()) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = DeepTeal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (currentRole == UserRole.ADMIN) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = OrangeSoftTint,
                        border = BorderStroke(1.dp, VibrantOrange.copy(alpha = 0.4f)),
                        modifier = Modifier.clickable(onClick = onOpenAccount)
                    ) {
                        Text(
                            text = "ADMIN",
                            style = MaterialTheme.typography.labelSmall,
                            color = VibrantOrange,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                actions()
                if (showAccountButton) Surface(
                    shape = CircleShape,
                    color = DeepTeal,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenAccount)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (currentRole == UserRole.ADMIN) {
                                Icons.Rounded.AdminPanelSettings
                            } else {
                                Icons.Rounded.Person
                            },
                            contentDescription = "Akun",
                            tint = CreamBackground,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SemanticTagBadge(
    text: String,
    fgColor: Color,
    bgColor: Color,
    modifier: Modifier = Modifier,
    borderColor: Color? = null
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = bgColor,
        border = borderColor?.let { BorderStroke(1.dp, it) }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun EditorialStatusBadge(status: EditorialStatus, modifier: Modifier = Modifier) {
    val (fg, bg) = when (status) {
        EditorialStatus.DRAFT -> StatusDraftFg to StatusDraftBg
        EditorialStatus.IN_VALIDATION -> StatusValidationFg to StatusValidationBg
        EditorialStatus.NEEDS_CLARIFICATION -> StatusClarificationFg to StatusClarificationBg
        EditorialStatus.PUBLISHED -> StatusPublishedFg to StatusPublishedBg
        EditorialStatus.POSTPONED -> StatusPostponedFg to StatusPostponedBg
        EditorialStatus.CANCELLED -> StatusCancelledFg to StatusCancelledBg
    }
    SemanticTagBadge(text = status.label, fgColor = fg, bgColor = bg, modifier = modifier)
}

@Composable
fun ReportStatusBadge(status: ReportStatus, modifier: Modifier = Modifier) {
    val (fg, bg) = when (status) {
        ReportStatus.WAITING -> StatusClarificationFg to StatusClarificationBg
        ReportStatus.IN_PROGRESS -> StatusValidationFg to StatusValidationBg
        ReportStatus.RESOLVED -> StatusPublishedFg to StatusPublishedBg
    }
    SemanticTagBadge(text = status.label, fgColor = fg, bgColor = bg, modifier = modifier)
}

@Composable
fun PaymentStatusBadge(status: com.padunada.app.model.PaymentStatus, modifier: Modifier = Modifier) {
    val (fg, bg) = when (status) {
        com.padunada.app.model.PaymentStatus.AWAITING_PAYMENT -> StatusDraftFg to StatusDraftBg
        com.padunada.app.model.PaymentStatus.AWAITING_VALIDATION -> StatusClarificationFg to StatusClarificationBg
        com.padunada.app.model.PaymentStatus.PAID -> StatusPublishedFg to StatusPublishedBg
        com.padunada.app.model.PaymentStatus.REJECTED -> StatusCancelledFg to StatusCancelledBg
        com.padunada.app.model.PaymentStatus.EXPIRED -> StatusDraftFg to StatusDraftBg
        com.padunada.app.model.PaymentStatus.CANCELLED -> StatusPostponedFg to StatusPostponedBg
    }
    SemanticTagBadge(text = status.label, fgColor = fg, bgColor = bg, modifier = modifier)
}

@Composable
fun TicketAvailabilityBadge(
    status: TicketAvailabilityStatus,
    modifier: Modifier = Modifier
) {
    val (fg, bg) = when (status) {
        TicketAvailabilityStatus.AVAILABLE -> StatusPublishedFg to StatusPublishedBg
        TicketAvailabilityStatus.LIMITED -> RestrictedViewAmber to RestrictedViewBg
        TicketAvailabilityStatus.SOLD_OUT -> SoldOutDark to SoldOutLightBg
        TicketAvailabilityStatus.DETAILS_COMING_SOON -> StatusDraftFg to StatusDraftBg
        TicketAvailabilityStatus.ARCHIVE_SIMULATION -> DeepTeal to LightTeal.copy(alpha = 0.3f)
        TicketAvailabilityStatus.CHECK_OFFICIAL -> DeepTeal to MintTint
    }
    SemanticTagBadge(text = status.label, fgColor = fg, bgColor = bg, modifier = modifier)
}

@Composable
fun RestrictedViewBadge(modifier: Modifier = Modifier) {
    SemanticTagBadge(
        text = "Pandangan Terbatas",
        fgColor = RestrictedViewAmber,
        bgColor = RestrictedViewBg,
        modifier = modifier
    )
}

@Composable
fun WheelchairAccessBadge(modifier: Modifier = Modifier) {
    SemanticTagBadge(
        text = "Akses Kursi Roda",
        fgColor = WheelchairBlue,
        bgColor = WheelchairBg,
        modifier = modifier
    )
}

/**
 * Banner venue: ilustrasi GPT Image per jenis venue + panggung ([ConcertArt.venueBanner]), dengan
 * selubung gradasi tipis atas–bawah agar badge dan teks putih di atasnya tetap terbaca.
 */
@Composable
fun StageIllustrationBanner(
    stageConfig: StageConfig,
    venueFamily: VenueFamily,
    modifier: Modifier = Modifier,
    highlightColor: Color = VibrantOrange
) {
    Box(modifier = modifier.fillMaxWidth()) {
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(ConcertArt.venueBanner(venueFamily, stageConfig)),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.matchParentSize()
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to DeepTealDark.copy(alpha = 0.45f),
                        0.35f to Color.Transparent,
                        0.7f to Color.Transparent,
                        1f to DeepTealDark.copy(alpha = 0.5f)
                    )
                )
        )
    }
}

/** Ilustrasi panggung yang digambar kode (cadangan; tidak lagi dipakai bila gambar tersedia). */
@Composable
fun StageIllustrationCanvas(
    stageConfig: StageConfig,
    venueFamily: VenueFamily,
    modifier: Modifier = Modifier,
    highlightColor: Color = VibrantOrange
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.linearGradient(
                    colors = listOf(DeepTealDark, DeepTeal, Color(0xFF145653))
                )
            )
    ) {
        val w = size.width
        val h = size.height

        // Subtle architectural grid lines
        val gridAlpha = 0.10f
        for (i in 1..6) {
            val x = w * (i / 7f)
            drawLine(
                color = LightTeal.copy(alpha = gridAlpha),
                start = Offset(x, 0f),
                end = Offset(x, h),
                strokeWidth = 1.dp.toPx()
            )
        }
        for (j in 1..3) {
            val y = h * (j / 4f)
            drawLine(
                color = LightTeal.copy(alpha = gridAlpha),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1.dp.toPx()
            )
        }

        // Acoustic concentric arcs
        val center = Offset(w * 0.5f, h * 0.42f)
        for (r in 1..4) {
            drawCircle(
                color = LightTeal.copy(alpha = 0.16f - r * 0.025f),
                radius = h * (0.20f + r * 0.15f),
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )
        }

        when (stageConfig) {
            StageConfig.STAGE_360 -> {
                // Central 360 stage ring
                drawCircle(
                    color = highlightColor,
                    radius = h * 0.16f,
                    center = center
                )
                drawCircle(
                    color = CreamBackground.copy(alpha = 0.8f),
                    radius = h * 0.25f,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
                drawCircle(
                    color = LightTeal.copy(alpha = 0.5f),
                    radius = h * 0.36f,
                    center = center,
                    style = Stroke(width = 6.dp.toPx())
                )
            }
            StageConfig.CATWALK_B_STAGE -> {
                // Main stage + T-catwalk + B-stage
                drawRoundRect(
                    color = highlightColor,
                    topLeft = Offset(w * 0.34f, h * 0.18f),
                    size = Size(w * 0.32f, h * 0.16f),
                    cornerRadius = CornerRadius(8.dp.toPx())
                )
                drawRect(
                    color = highlightColor,
                    topLeft = Offset(w * 0.47f, h * 0.32f),
                    size = Size(w * 0.06f, h * 0.32f)
                )
                drawCircle(
                    color = CreamBackground,
                    radius = h * 0.09f,
                    center = Offset(w * 0.5f, h * 0.66f)
                )
            }
            StageConfig.MULTI_STAGE -> {
                // Three distinct festival stage blocks
                drawRoundRect(
                    color = highlightColor,
                    topLeft = Offset(w * 0.16f, h * 0.28f),
                    size = Size(w * 0.20f, h * 0.18f),
                    cornerRadius = CornerRadius(6.dp.toPx())
                )
                drawRoundRect(
                    color = LightTeal,
                    topLeft = Offset(w * 0.42f, h * 0.20f),
                    size = Size(w * 0.18f, h * 0.16f),
                    cornerRadius = CornerRadius(6.dp.toPx())
                )
                drawRoundRect(
                    color = CreamBackground.copy(alpha = 0.9f),
                    topLeft = Offset(w * 0.65f, h * 0.34f),
                    size = Size(w * 0.18f, h * 0.16f),
                    cornerRadius = CornerRadius(6.dp.toPx())
                )
            }
            else -> {
                // Architectural end stage + curved audience tiers
                drawRoundRect(
                    color = highlightColor,
                    topLeft = Offset(w * 0.30f, h * 0.18f),
                    size = Size(w * 0.40f, h * 0.18f),
                    cornerRadius = CornerRadius(10.dp.toPx())
                )
                drawArc(
                    color = LightTeal.copy(alpha = 0.65f),
                    startAngle = 20f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(w * 0.22f, h * 0.26f),
                    size = Size(w * 0.56f, h * 0.48f),
                    style = Stroke(width = 6.dp.toPx())
                )
                if (venueFamily == VenueFamily.STADIUM || venueFamily == VenueFamily.INDOOR_ARENA) {
                    drawArc(
                        color = CreamBackground.copy(alpha = 0.45f),
                        startAngle = 15f,
                        sweepAngle = 150f,
                        useCenter = false,
                        topLeft = Offset(w * 0.14f, h * 0.22f),
                        size = Size(w * 0.72f, h * 0.64f),
                        style = Stroke(width = 5.dp.toPx())
                    )
                }
            }
        }
    }
}

/**
 * Render visual QR Code deterministik berbasis Canvas dari kode pesanan (mis. PN-260002).
 */
@Composable
fun QrCodeCanvas(
    orderCode: String,
    modifier: Modifier = Modifier,
    darkColor: Color = CharcoalText,
    lightColor: Color = CardSurface
) {
    val matrix = remember(orderCode) { generateDeterministicQrMatrix(orderCode, size = 21) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = lightColor,
        border = BorderStroke(1.dp, SubtleOutline),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(14.dp)
        ) {
            Canvas(modifier = Modifier.size(168.dp)) {
                val n = matrix.size
                val cell = size.width / n
                drawRect(color = lightColor, size = size)
                for (r in 0 until n) {
                    for (c in 0 until n) {
                        if (matrix[r][c]) {
                            drawRect(
                                color = darkColor,
                                topLeft = Offset(c * cell, r * cell),
                                size = Size(cell + 0.5f, cell + 0.5f)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = orderCode,
                style = MaterialTheme.typography.labelLarge,
                color = DeepTeal,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

private fun generateDeterministicQrMatrix(seedText: String, size: Int): Array<BooleanArray> {
    val grid = Array(size) { BooleanArray(size) }

    fun placeFinder(startR: Int, startC: Int) {
        for (r in 0 until 7) {
            for (c in 0 until 7) {
                val onBorder = r == 0 || r == 6 || c == 0 || c == 6
                val inCenter = r in 2..4 && c in 2..4
                grid[startR + r][startC + c] = onBorder || inCenter
            }
        }
    }

    placeFinder(0, 0)
    placeFinder(0, size - 7)
    placeFinder(size - 7, 0)

    // Timing patterns
    for (i in 8 until size - 8) {
        grid[6][i] = i % 2 == 0
        grid[i][6] = i % 2 == 0
    }

    // Deterministic data modules from orderCode hash
    var state = seedText.fold(0x811C9DC5.toInt()) { acc, ch ->
        (acc xor ch.code) * 0x01000193
    }
    for (r in 0 until size) {
        for (c in 0 until size) {
            val inTopLeft = r < 8 && c < 8
            val inTopRight = r < 8 && c >= size - 8
            val inBottomLeft = r >= size - 8 && c < 8
            val onTiming = r == 6 || c == 6
            if (!inTopLeft && !inTopRight && !inBottomLeft && !onTiming) {
                state = state xor (state shl 13)
                state = state xor (state ushr 17)
                state = state xor (state shl 5)
                grid[r][c] = (state and 1) == 1
            }
        }
    }
    return grid
}
