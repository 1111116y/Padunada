package com.padunada.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padunada.app.ui.theme.CreamBackground
import com.padunada.app.ui.theme.DeepTeal
import com.padunada.app.ui.theme.ComfortaaFontFamily
import com.padunada.app.ui.theme.VibrantOrange

/**
 * Logo resmi Padunada: siluet tiket berwarna DeepTeal (#0B3D3B) memuat dua not
 * musik terhubung (#FFF8EF dan kepala not #FF7A00), disandingkan wordmark
 * lowercase `padunada` berhuruf Comfortaa Bold.
 */
@Composable
fun PadunadaLogo(
    modifier: Modifier = Modifier,
    ticketWidth: Dp = 44.dp,
    ticketHeight: Dp = 28.dp,
    wordmarkSize: TextUnit = 22.sp,
    showWordmark: Boolean = true,
    tint: Color = DeepTeal,
    notchBackground: Color = CreamBackground
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Canvas(
            modifier = Modifier
                .width(ticketWidth)
                .height(ticketHeight)
        ) {
            val w = size.width
            val h = size.height
            val corner = h * 0.22f
            val notchR = h * 0.20f

            // Ticket silhouette with semicircular notches on left & right edges
            val ticketPath = Path().apply {
                moveTo(corner, 0f)
                lineTo(w - corner, 0f)
                quadraticTo(w, 0f, w, corner)
                lineTo(w, h * 0.5f - notchR)
                arcTo(
                    rect = Rect(w - notchR, h * 0.5f - notchR, w + notchR, h * 0.5f + notchR),
                    startAngleDegrees = -90f,
                    sweepAngleDegrees = -180f,
                    forceMoveTo = false
                )
                lineTo(w, h - corner)
                quadraticTo(w, h, w - corner, h)
                lineTo(corner, h)
                quadraticTo(0f, h, 0f, h - corner)
                lineTo(0f, h * 0.5f + notchR)
                arcTo(
                    rect = Rect(-notchR, h * 0.5f - notchR, notchR, h * 0.5f + notchR),
                    startAngleDegrees = 90f,
                    sweepAngleDegrees = -180f,
                    forceMoveTo = false
                )
                lineTo(0f, corner)
                quadraticTo(0f, 0f, corner, 0f)
                close()
            }
            drawPath(path = ticketPath, color = tint)

            // Two connected musical eighth-notes ("padu" cream + "nada" orange)
            val stemStroke = w * 0.068f
            val leftStemX = w * 0.42f
            val rightStemX = w * 0.66f
            val leftTopY = h * 0.26f
            val rightTopY = h * 0.19f
            val leftBottomY = h * 0.72f
            val rightBottomY = h * 0.63f

            // Slanted top beam
            val beamPath = Path().apply {
                moveTo(leftStemX - stemStroke * 0.5f, leftTopY)
                lineTo(rightStemX + stemStroke * 0.5f, rightTopY)
                lineTo(rightStemX + stemStroke * 0.5f, rightTopY + h * 0.13f)
                lineTo(leftStemX - stemStroke * 0.5f, leftTopY + h * 0.13f)
                close()
            }
            drawPath(path = beamPath, color = notchBackground)

            // Left stem
            drawLine(
                color = notchBackground,
                start = Offset(leftStemX, leftTopY + h * 0.04f),
                end = Offset(leftStemX, leftBottomY),
                strokeWidth = stemStroke,
                cap = StrokeCap.Round
            )
            // Right stem
            drawLine(
                color = notchBackground,
                start = Offset(rightStemX, rightTopY + h * 0.04f),
                end = Offset(rightStemX, rightBottomY),
                strokeWidth = stemStroke,
                cap = StrokeCap.Round
            )

            // Left note head (#FFF8EF)
            val headW = w * 0.17f
            val headH = h * 0.23f
            rotate(degrees = -18f, pivot = Offset(leftStemX - headW * 0.34f, leftBottomY)) {
                drawOval(
                    color = notchBackground,
                    topLeft = Offset(leftStemX - headW * 0.85f, leftBottomY - headH * 0.48f),
                    size = Size(headW, headH)
                )
            }

            // Right note head (#FF7A00)
            rotate(degrees = -18f, pivot = Offset(rightStemX - headW * 0.34f, rightBottomY)) {
                drawOval(
                    color = VibrantOrange,
                    topLeft = Offset(rightStemX - headW * 0.85f, rightBottomY - headH * 0.48f),
                    size = Size(headW, headH)
                )
            }
        }

        if (showWordmark) {
            Text(
                text = "padunada",
                fontFamily = ComfortaaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = wordmarkSize,
                color = tint,
                letterSpacing = (-0.3).sp
            )
        }
    }
}
