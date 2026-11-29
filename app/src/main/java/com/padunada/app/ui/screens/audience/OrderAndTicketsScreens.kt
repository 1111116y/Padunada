package com.padunada.app.ui.screens.audience

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.padunada.app.model.EditorialStatus
import com.padunada.app.model.TicketUnitType
import com.padunada.app.ui.components.EditorialStatusBadge
import com.padunada.app.ui.components.PadunadaTopBar
import com.padunada.app.ui.components.QrCodeCanvas
import com.padunada.app.ui.components.ReportStatusBadge
import com.padunada.app.ui.components.SemanticTagBadge
import com.padunada.app.ui.components.formatRupiah
import com.padunada.app.ui.theme.CardSurface
import com.padunada.app.ui.theme.CharcoalText
import com.padunada.app.ui.theme.CreamBackground
import com.padunada.app.ui.theme.DeepTeal
import com.padunada.app.ui.theme.MintTint
import com.padunada.app.ui.theme.MutedSlate
import com.padunada.app.ui.theme.OrangeSoftTint
import com.padunada.app.ui.theme.SoftBeige
import com.padunada.app.ui.theme.StatusPublishedBg
import com.padunada.app.ui.theme.StatusPublishedFg
import com.padunada.app.ui.theme.SubtleOutline
import com.padunada.app.ui.theme.VibrantOrange
import com.padunada.app.viewmodel.PadunadaViewModel

/**
 * KT 09 Ringkasan Pesanan: Detail konser, area/kursi terpilih, jumlah tiket, rincian harga,
 * badge "Pemesanan Simulasi", dan tombol konfirmasi.
 */
@Composable
fun OrderSummaryScreen(
    viewModel: PadunadaViewModel,
    onBack: () -> Unit,
    onOrderConfirmed: (String) -> Unit,
    onOpenAccount: () -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val draft by viewModel.activeDraft.collectAsState()
    val concerts by viewModel.concerts.collectAsState()

    val concert = draft?.let { d -> concerts.find { it.id == d.concertId } }
    val category = draft?.let { d -> concert?.categories?.find { it.id == d.categoryId } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
    ) {
        PadunadaTopBar(
            title = "Ringkasan Pesanan",
            showBack = true,
            onBack = onBack,
            currentRole = currentRole,
            onOpenAccount = onOpenAccount
        )

        if (draft == null || concert == null || category == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Belum ada draf pesanan aktif.", color = MutedSlate)
            }
            return
        }

        val currentDraft = draft!!
        val qty = when (category.unitType) {
            TicketUnitType.SELF_SELECTED_SEAT -> currentDraft.selectedSeatIds.size
            TicketUnitType.TABLE_OR_SESSION -> currentDraft.selectedUnitIds.size
            else -> currentDraft.quantity
        }
        val subtotal = category.price * qty
        val selectionLabel = when (category.unitType) {
            TicketUnitType.SELF_SELECTED_SEAT -> "Kursi: ${currentDraft.selectedSeatIds.joinToString(", ")}"
            TicketUnitType.SYSTEM_ASSIGNED_SEAT -> "Kursi ditetapkan sistem: ${currentDraft.assignedSeatLabels.joinToString(", ")}"
            TicketUnitType.TABLE_OR_SESSION -> {
                val unitNames = category.tableUnits.filter { it.id in currentDraft.selectedUnitIds }.map { it.name }
                "Unit: ${unitNames.joinToString(", ")}"
            }
            TicketUnitType.STANDING_OR_FREE -> {
                val sub = category.subZones.firstOrNull()
                if (sub != null) "${category.name} (Subzona $sub)" else category.name
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SemanticTagBadge(
                    text = "Pemesanan Simulasi",
                    fgColor = DeepTeal,
                    bgColor = MintTint
                )
            }

            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, SubtleOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(concert.title, style = MaterialTheme.typography.titleLarge, color = DeepTeal)
                        Text(concert.artistNamesDisplay, style = MaterialTheme.typography.bodyMedium, color = MutedSlate)
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("${concert.dateLabel} • ${concert.timeAndTimezone}", style = MaterialTheme.typography.labelMedium, color = CharcoalText)
                        Text("${concert.venueName}, ${concert.city}", style = MaterialTheme.typography.bodySmall, color = MutedSlate)
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, SubtleOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Detail Unit & Harga", style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                        Spacer(modifier = Modifier.height(10.dp))
                        SummaryRow("Kategori", category.name)
                        SummaryRow("Pilihan Posisi", selectionLabel)
                        SummaryRow("Jumlah Tiket", "$qty unit")
                        SummaryRow("Harga Satuan", formatRupiah(category.price))
                        SummaryRow("Biaya Layanan Simulasi", "Rp0 (Gratis)")
                        HorizontalDivider(color = SubtleOutline, modifier = Modifier.padding(vertical = 10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Total Pembayaran", style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                            Text(
                                text = formatRupiah(subtotal),
                                style = MaterialTheme.typography.titleLarge,
                                color = VibrantOrange,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SoftBeige,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Catatan: Ini adalah pemesanan simulasi pada prototipe Padunada. E-tiket akan tersimpan langsung ke menu Tiket Saya.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlate,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        Surface(color = CardSurface, shadowElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    val created = viewModel.confirmOrder()
                    if (created != null) {
                        onOrderConfirmed(created.orderCode)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .height(52.dp)
            ) {
                Text("Konfirmasi Pemesanan Simulasi", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MutedSlate, modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = CharcoalText, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * KT 10 Konfirmasi Pesanan: Hasil pemesanan simulasi berhasil dengan nomor pesanan unik (PN-xxxxxx).
 */
@Composable
fun OrderConfirmationScreen(
    orderCode: String,
    viewModel: PadunadaViewModel,
    onOpenETicket: () -> Unit,
    onBackToExplore: () -> Unit
) {
    val orders by viewModel.orders.collectAsState()
    val order = orders.find { it.orderCode == orderCode }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = StatusPublishedBg,
            modifier = Modifier.size(84.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = StatusPublishedFg,
                    modifier = Modifier.size(48.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        SemanticTagBadge(text = "Pemesanan Simulasi Berhasil", fgColor = DeepTeal, bgColor = MintTint)
        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Kode Pesanan: $orderCode",
            style = MaterialTheme.typography.headlineMedium,
            color = DeepTeal
        )
        Spacer(modifier = Modifier.height(6.dp))

        if (order != null) {
            Text(
                text = order.concertTitle,
                style = MaterialTheme.typography.titleMedium,
                color = CharcoalText
            )
            Text(
                text = "${order.categoryName} • ${order.selectedSeatLabels.joinToString(", ")}",
                style = MaterialTheme.typography.bodyMedium,
                color = MutedSlate
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Total: ${formatRupiah(order.totalPrice)}",
                style = MaterialTheme.typography.titleLarge,
                color = VibrantOrange,
                fontWeight = FontWeight.ExtraBold
            )
        }

        Spacer(modifier = Modifier.height(28.dp))

        Button(
            onClick = onOpenETicket,
            colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text("Lihat E-Tiket", color = Color.White, fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedButton(
            onClick = onBackToExplore,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, DeepTeal),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Kembali ke Jelajah", color = DeepTeal, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * KT 11 Tiket Saya: Daftar semua e-tiket simulasi milik pengguna + status laporan terkait.
 */
@Composable
fun MyTicketsScreen(
    viewModel: PadunadaViewModel,
    onOpenETicket: (String) -> Unit,
    onOpenBuyerReport: (String) -> Unit,
    onOpenExplore: () -> Unit,
    onOpenAccount: () -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val orders by viewModel.orders.collectAsState()
    val reports by viewModel.reports.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
    ) {
        PadunadaTopBar(
            title = "Tiket Saya",
            showBack = false,
            currentRole = currentRole,
            onOpenAccount = onOpenAccount
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (orders.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, SubtleOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Belum ada e-tiket simulasi", style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = onOpenExplore,
                                colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange)
                            ) {
                                Text("Jelajahi Konser", color = Color.White)
                            }
                        }
                    }
                }
            } else {
                items(orders, key = { it.orderCode }) { order ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, SubtleOutline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { onOpenETicket(order.orderCode) }
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.ConfirmationNumber,
                                        contentDescription = null,
                                        tint = VibrantOrange,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = order.orderCode,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = DeepTeal,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (order.isArchiveSimulation) {
                                        SemanticTagBadge("Arsip Simulasi", DeepTeal, MintTint)
                                    }
                                    EditorialStatusBadge(status = order.concertEditorialStatus)
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text(order.concertTitle, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                            Text("${order.dateLabel} • ${order.venueName}", style = MaterialTheme.typography.bodySmall, color = MutedSlate)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${order.categoryName} • ${order.selectedSeatLabels.joinToString(", ")}",
                                style = MaterialTheme.typography.labelMedium,
                                color = CharcoalText
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = formatRupiah(order.totalPrice),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = VibrantOrange,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Buka E-Tiket →",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = DeepTeal
                                )
                            }
                        }
                    }
                }
            }

            if (reports.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Laporan Kendala Saya (${reports.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = DeepTeal
                    )
                }
                items(reports, key = { it.reportId }) { rep ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, SubtleOutline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onOpenBuyerReport(rep.reportId) }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${rep.reportId} • ${rep.orderCode}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = DeepTeal
                                )
                                ReportStatusBadge(status = rep.status)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(rep.subject, style = MaterialTheme.typography.bodyMedium, color = CharcoalText)
                            if (!rep.adminReply.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Ada balasan dari Admin Padunada • Ketuk untuk baca",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VibrantOrange
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * KT 12 Detail E-tiket: QR code simulasi deterministik, nomor pesanan, zona/kursi, venue,
 * status konser real-time, dan tombol Laporkan Kendala.
 */
@Composable
fun ETicketDetailScreen(
    orderCode: String,
    viewModel: PadunadaViewModel,
    onBack: () -> Unit,
    onReportIssue: () -> Unit,
    onOpenReportDetail: (String) -> Unit,
    onOpenConcertDetail: (String) -> Unit,
    onOpenAccount: () -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val orders by viewModel.orders.collectAsState()
    val reports by viewModel.reports.collectAsState()
    val order = orders.find { it.orderCode == orderCode }
    val linkedReports = reports.filter { it.orderCode == orderCode }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
    ) {
        PadunadaTopBar(
            title = "Detail E-Tiket",
            showBack = true,
            onBack = onBack,
            currentRole = currentRole,
            onOpenAccount = onOpenAccount
        )

        if (order == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("E-tiket tidak ditemukan.", color = MutedSlate)
            }
            return
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, SubtleOutline),
                    shadowElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SemanticTagBadge("E-Tiket Simulasi", DeepTeal, MintTint)
                            EditorialStatusBadge(status = order.concertEditorialStatus)
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        QrCodeCanvas(orderCode = order.orderCode)
                        Spacer(modifier = Modifier.height(14.dp))

                        Text(order.concertTitle, style = MaterialTheme.typography.titleLarge, color = DeepTeal)
                        Text(order.artistDisplay, style = MaterialTheme.typography.bodyMedium, color = MutedSlate)

                        HorizontalDivider(color = SubtleOutline, modifier = Modifier.padding(vertical = 14.dp))

                        SummaryRow("Nomor Pesanan", order.orderCode)
                        SummaryRow("Jadwal", order.dateLabel)
                        SummaryRow("Venue", "${order.venueName}, ${order.city}")
                        SummaryRow("Kategori", order.categoryName)
                        SummaryRow("Area / Kursi", order.selectedSeatLabels.joinToString(", "))
                        SummaryRow("Total", formatRupiah(order.totalPrice))

                        if (order.concertEditorialStatus != EditorialStatus.PUBLISHED) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = OrangeSoftTint,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Pembaruan Jadwal/Status: ${order.concertEditorialStatus.label}. Ketuk 'Lihat Detail Konser' untuk arahan resmi terbaru.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CharcoalText,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { onOpenConcertDetail(order.concertId) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, DeepTeal),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Lihat Detail Konser", color = DeepTeal, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (linkedReports.isNotEmpty()) {
                item {
                    Text(
                        text = "Laporan Terhubung (${linkedReports.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = DeepTeal
                    )
                }
                items(linkedReports, key = { it.reportId }) { rep ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SoftBeige,
                        border = BorderStroke(1.dp, SubtleOutline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onOpenReportDetail(rep.reportId) }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${rep.reportId} • ${rep.subject}", style = MaterialTheme.typography.labelLarge, color = DeepTeal)
                                Text("Ketuk untuk melihat status & balasan admin", style = MaterialTheme.typography.bodySmall, color = MutedSlate)
                            }
                            ReportStatusBadge(status = rep.status)
                        }
                    }
                }
            }
        }

        Surface(color = CardSurface, shadowElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onReportIssue,
                colors = ButtonDefaults.buttonColors(containerColor = DeepTeal),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .height(50.dp)
            ) {
                Icon(Icons.Rounded.ReportProblem, contentDescription = null, tint = VibrantOrange)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Laporkan Kendala", color = CreamBackground, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * KT 13 Laporkan Kendala: Formulir pengaduan terkait nomor pesanan tertentu yang masuk ke KT 15.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportIssueScreen(
    orderCode: String,
    viewModel: PadunadaViewModel,
    onBack: () -> Unit,
    onReportSubmitted: (String) -> Unit,
    onOpenAccount: () -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val categories = listOf(
        "Posisi Kursi & Akses",
        "Perubahan Jadwal / Venue",
        "QR Code & Check-in",
        "Lainnya"
    )
    var selectedCategory by remember { mutableStateOf(categories.first()) }
    var subject by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
    ) {
        PadunadaTopBar(
            title = "Laporkan Kendala",
            showBack = true,
            onBack = onBack,
            currentRole = currentRole,
            onOpenAccount = onOpenAccount
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SoftBeige,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Pesanan Terkait: $orderCode",
                        style = MaterialTheme.typography.titleSmall,
                        color = DeepTeal,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            item {
                Text("Kategori Kendala", style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        val active = cat == selectedCategory
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (active) DeepTeal else SoftBeige,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { selectedCategory = cat }
                        ) {
                            Text(
                                text = cat,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) CreamBackground else CharcoalText,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Subjek Laporan") },
                    placeholder = { Text("Contoh: Konfirmasi kursi / perubahan jadwal") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = CardSurface,
                        unfocusedContainerColor = CardSurface,
                        focusedBorderColor = DeepTeal
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Deskripsi Detail Kendala") },
                    placeholder = { Text("Jelaskan kendala atau pertanyaan Anda secara rinci...") },
                    minLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = CardSurface,
                        unfocusedContainerColor = CardSurface,
                        focusedBorderColor = DeepTeal
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Surface(color = CardSurface, shadowElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
            Button(
                enabled = subject.isNotBlank() && description.isNotBlank(),
                onClick = {
                    val created = viewModel.submitReport(
                        orderCode = orderCode,
                        category = selectedCategory,
                        subject = subject,
                        description = description
                    )
                    onReportSubmitted(created.reportId)
                },
                colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .height(50.dp)
            ) {
                Text("Kirim ke Kotak Laporan Admin", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * KT 14 Detail Laporan Pembeli: Menampilkan status laporan (Menunggu, Diproses, Selesai),
 * rincian keluhan, dan balasan dari Admin Padunada secara real-time.
 */
@Composable
fun BuyerReportDetailScreen(
    reportId: String,
    viewModel: PadunadaViewModel,
    onBack: () -> Unit,
    onOpenETicket: (String) -> Unit,
    onOpenAccount: () -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val reports by viewModel.reports.collectAsState()
    val report = reports.find { it.reportId == reportId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
    ) {
        PadunadaTopBar(
            title = "Detail Laporan Pembeli",
            showBack = true,
            onBack = onBack,
            currentRole = currentRole,
            onOpenAccount = onOpenAccount
        )

        if (report == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Laporan tidak ditemukan.", color = MutedSlate)
            }
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, SubtleOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Laporan ${report.reportId}",
                                style = MaterialTheme.typography.titleLarge,
                                color = DeepTeal
                            )
                            ReportStatusBadge(status = report.status)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${report.concertTitle} • Pesanan ${report.orderCode}",
                            style = MaterialTheme.typography.labelLarge,
                            color = VibrantOrange
                        )
                        Text(
                            text = "Kategori: ${report.category} • Dikirim: ${report.createdAt}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlate
                        )

                        HorizontalDivider(color = SubtleOutline, modifier = Modifier.padding(vertical = 12.dp))
                        Text(report.subject, style = MaterialTheme.typography.titleSmall, color = CharcoalText)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(report.description, style = MaterialTheme.typography.bodyMedium, color = CharcoalText)

                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { onOpenETicket(report.orderCode) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, DeepTeal)
                        ) {
                            Text("Lihat E-Tiket ${report.orderCode}", color = DeepTeal)
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (report.adminReply.isNullOrBlank()) SoftBeige else MintTint,
                    border = BorderStroke(1.dp, SubtleOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.SupportAgent, contentDescription = null, tint = DeepTeal)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Tanggapan Admin Padunada",
                                style = MaterialTheme.typography.titleMedium,
                                color = DeepTeal
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        if (report.adminReply.isNullOrBlank()) {
                            Text(
                                text = "Laporan Anda sedang dalam antrean Admin Padunada. Beralih ke peran Admin di Akun Demo (KT 17) untuk menanggapi laporan ini dan lihat pembaruannya langsung di sini.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedSlate
                            )
                        } else {
                            Text(
                                text = report.adminReply,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CharcoalText
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Diperbarui: ${report.updatedAt}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlate
                            )
                        }
                    }
                }
            }
        }
    }
}
