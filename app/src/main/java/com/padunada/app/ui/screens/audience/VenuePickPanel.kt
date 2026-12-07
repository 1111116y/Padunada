package com.padunada.app.ui.screens.audience

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padunada.app.model.Concert
import com.padunada.app.model.TicketCategory
import com.padunada.app.model.TicketUnitType
import com.padunada.app.ui.components.formatRupiah
import com.padunada.app.ui.theme.CharcoalText
import com.padunada.app.ui.theme.CreamBackground
import com.padunada.app.ui.theme.DeepTeal
import com.padunada.app.ui.theme.MutedSlate
import com.padunada.app.ui.theme.SoftBeige
import com.padunada.app.ui.theme.SubtleOutline
import com.padunada.app.ui.theme.VibrantOrange

/** Warna panel pilih: gelap (di atas foto) atau terang (kartu di atas denah 3D). */
internal class PickColors(
    val title: Color,
    val body: Color,
    val muted: Color,
    val chip: Color,
    val chipBorder: Color,
    val outline: Color,
    val disabled: Color
) {
    companion object {
        val Dark = PickColors(
            title = CreamBackground,
            body = CreamBackground,
            muted = CreamBackground.copy(alpha = 0.75f),
            chip = Color.White.copy(alpha = 0.08f),
            chipBorder = Color.White.copy(alpha = 0.18f),
            outline = CreamBackground,
            disabled = Color.White.copy(alpha = 0.12f)
        )
        val Light = PickColors(
            title = DeepTeal,
            body = CharcoalText,
            muted = MutedSlate,
            chip = SoftBeige,
            chipBorder = SubtleOutline,
            outline = DeepTeal,
            disabled = SoftBeige
        )
    }
}

/**
 * Isi panel langkah "pilih" di denah: kursi terpilih (diketuk di denah), jumlah tiket, atau meja/sesi,
 * lalu tombol pandangan 360°/POV dan "Ringkasan" yang langsung membuat draf pesanan.
 */
@Composable
internal fun PickControls(
    concert: Concert,
    category: TicketCategory,
    pick: VenuePick,
    colors: PickColors,
    viewLabel: String,
    onView: () -> Unit,
    onOrder: () -> Unit,
    legend: @Composable () -> Unit
) {
    val type = category.unitType
    val pickSeats = type == TicketUnitType.SELF_SELECTED_SEAT
    val seats = pick.seats(category)
    val count = pick.count(category)
    val orderable = concert.isOrderable && !category.isSoldOut

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(category.name, style = MaterialTheme.typography.titleMedium, color = colors.title, maxLines = 1)
                Text(
                    when {
                        category.isSoldOut -> "Habis"
                        else -> "${category.unitType.label} · ${category.remainingQuota} tersisa"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                    maxLines = 1
                )
            }
            // Total langsung terlihat begitu ada pilihan; sebelum itu harga satuan.
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    if (orderable && count > 0) formatRupiah(pick.total(category))
                    else if (pickSeats) "${formatRupiah(category.price)}/kursi" else formatRupiah(category.price),
                    color = VibrantOrange,
                    fontWeight = FontWeight.ExtraBold,
                    style = MaterialTheme.typography.titleSmall
                )
                if (orderable && count > 0) {
                    Text("$count × ${formatRupiah(category.price)}", color = colors.muted, style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        if (orderable) {
            Spacer(Modifier.height(10.dp))
            when {
                pickSeats && category.seats.isEmpty() -> Text(
                    "Nomor kursi zona ini belum dirilis penyelenggara.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted
                )
                pickSeats && seats.isEmpty() -> {
                    Text(
                        "Ketuk kursi di denah untuk memilih (maks. ${VenuePick.MAX_SEATS} kursi).",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted
                    )
                    Spacer(Modifier.height(6.dp))
                    legend()
                }
                pickSeats -> Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    seats.forEach { s ->
                        Chip(
                            text = "Baris ${s.row} · ${s.number}  ✕",
                            selected = true,
                            colors = colors,
                            onClick = { pick.toggleSeat(category, s) }
                        )
                    }
                }
                type == TicketUnitType.TABLE_OR_SESSION -> Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    val chosen = pick.unitIds(category)
                    category.tableUnits.forEach { u ->
                        Chip(
                            text = if (u.isSold) "${u.name} · Habis" else "${u.name} · ${u.capacityLabel}",
                            selected = u.id in chosen,
                            enabled = !u.isSold,
                            colors = colors,
                            onClick = { pick.toggleUnit(category, u.id) }
                        )
                    }
                }
                else -> QuantityStepper(
                    quantity = pick.quantity(category),
                    max = VenuePick.maxQuantity(category),
                    note = if (type == TicketUnitType.SYSTEM_ASSIGNED_SEAT) "Nomor kursi ditetapkan sistem" else null,
                    colors = colors,
                    onChange = { pick.setQuantity(category, it) }
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onView,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.5.dp, colors.outline),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Rounded.Visibility, contentDescription = null, tint = colors.outline, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(viewLabel, color = colors.outline, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            OrderButton(
                orderable = orderable,
                count = count,
                colors = colors,
                onOrder = onOrder,
                modifier = Modifier.weight(1.35f).height(48.dp)
            )
        }
    }
}

/** Tombol "Ringkasan": aktif hanya bila pilihan lengkap dan acara masih bisa dipesan. */
@Composable
internal fun OrderButton(
    orderable: Boolean,
    count: Int,
    colors: PickColors,
    onOrder: () -> Unit,
    modifier: Modifier = Modifier
) {
    val enabled = orderable && count > 0
    Button(
        onClick = onOrder,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange, disabledContainerColor = colors.disabled),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Text(
            when {
                !orderable -> "Tidak tersedia"
                count == 0 -> "Pilih kursi dulu"
                else -> "Ringkasan ($count) →"
            },
            color = if (enabled) Color.White else colors.muted,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, colors: PickColors, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) VibrantOrange else colors.chip,
        border = BorderStroke(1.dp, if (selected) VibrantOrange else colors.chipBorder),
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled, onClick = onClick)
    ) {
        Text(
            text,
            color = when {
                selected -> Color.White
                !enabled -> colors.muted.copy(alpha = 0.5f)
                else -> colors.body
            },
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun QuantityStepper(quantity: Int, max: Int, note: String?, colors: PickColors, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StepButton(Icons.Rounded.Remove, "Kurangi", enabled = quantity > 1, colors = colors) { onChange(quantity - 1) }
        Text(
            "$quantity tiket",
            style = MaterialTheme.typography.titleSmall,
            color = colors.body,
            modifier = Modifier.padding(horizontal = 14.dp)
        )
        StepButton(Icons.Rounded.Add, "Tambah", enabled = quantity < max, colors = colors) { onChange(quantity + 1) }
        if (note != null) {
            Spacer(Modifier.width(12.dp))
            Text(note, style = MaterialTheme.typography.bodySmall, color = colors.muted, fontSize = 11.sp, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun StepButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean,
    colors: PickColors,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (enabled) VibrantOrange else colors.disabled,
        modifier = Modifier.size(34.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = description, tint = if (enabled) Color.White else colors.muted, modifier = Modifier.size(18.dp))
        }
    }
}
