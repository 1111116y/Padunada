package com.padunada.app.ui.screens.admin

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.padunada.app.model.EditorialStatus
import com.padunada.app.model.PaymentStatus
import com.padunada.app.model.ReportStatus
import com.padunada.app.model.TicketOrder
import com.padunada.app.ui.components.PadunadaTopBar
import com.padunada.app.ui.components.PaymentStatusBadge
import com.padunada.app.ui.components.ReportStatusBadge
import com.padunada.app.ui.components.formatRupiah
import com.padunada.app.ui.theme.CardSurface
import com.padunada.app.ui.theme.CharcoalText
import com.padunada.app.ui.theme.CreamBackground
import com.padunada.app.ui.theme.DeepTeal
import com.padunada.app.ui.theme.MutedSlate
import com.padunada.app.ui.theme.SoftBeige
import com.padunada.app.ui.theme.StatusCancelledBg
import com.padunada.app.ui.theme.StatusCancelledFg
import com.padunada.app.ui.theme.StatusPublishedBg
import com.padunada.app.ui.theme.StatusPublishedFg
import com.padunada.app.ui.theme.SubtleOutline
import com.padunada.app.ui.theme.VibrantOrange
import com.padunada.app.viewmodel.PadunadaViewModel

/** Tiga tugas Admin Padunada, sekaligus tab bawah panel admin. */
enum class AdminTask(val title: String, val icon: ImageVector) {
    PAYMENTS("Validasi Pembayaran", Icons.Rounded.Payments),
    SCHEDULE("Update Jadwal", Icons.Rounded.EditCalendar),
    SERVICE("Layanan Pelanggan", Icons.Rounded.SupportAgent)
}

/** Jadwal yang masih perlu ditindak admin sebelum/selama terbit. */
internal val scheduleWorkStatuses = setOf(
    EditorialStatus.DRAFT, EditorialStatus.IN_VALIDATION, EditorialStatus.NEEDS_CLARIFICATION
)

/**
 * Ringkasan tiga tugas admin dengan jumlah pekerjaan terbuka; ketuk untuk berpindah tugas.
 * Ditampilkan di atas tab Pembayaran, Jadwal, dan Layanan agar admin melihat antrean semuanya.
 */
@Composable
fun AdminTaskHeader(
    viewModel: PadunadaViewModel,
    current: AdminTask,
    onSelect: (AdminTask) -> Unit
) {
    val orders by viewModel.orders.collectAsState()
    val concerts by viewModel.concerts.collectAsState()
    val reports by viewModel.reports.collectAsState()
    val counts = mapOf(
        AdminTask.PAYMENTS to (orders.count { it.paymentStatus == PaymentStatus.AWAITING_VALIDATION } to "menunggu dicek"),
        AdminTask.SCHEDULE to (concerts.count { it.editorialStatus in scheduleWorkStatuses } to "draf / validasi"),
        AdminTask.SERVICE to (reports.count { it.status != ReportStatus.RESOLVED } to "laporan aktif")
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        AdminTask.entries.forEach { task ->
            val selected = task == current
            val (n, caption) = counts.getValue(task)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (selected) DeepTeal else CardSurface,
                border = if (selected) null else BorderStroke(1.dp, SubtleOutline),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { if (!selected) onSelect(task) }
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            task.icon,
                            contentDescription = null,
                            tint = if (selected) VibrantOrange else DeepTeal,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "$n",
                            style = MaterialTheme.typography.titleLarge,
                            color = if (selected) CreamBackground else if (n > 0) VibrantOrange else DeepTeal
                        )
                    }
                    Text(
                        task.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) CreamBackground else DeepTeal,
                        maxLines = 2
                    )
                    Text(
                        caption,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selected) CreamBackground.copy(alpha = 0.8f) else MutedSlate,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Admin Validasi Pembayaran: antrean pesanan berdasarkan status bayar. Default menampilkan yang
 * menunggu validasi, paling lama dikirim lebih dulu.
 */
@Composable
fun AdminPaymentsScreen(
    viewModel: PadunadaViewModel,
    onOpenPayment: (String) -> Unit,
    onSelectTask: (AdminTask) -> Unit,
    onOpenAccount: () -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val orders by viewModel.orders.collectAsState()
    var filter by remember { mutableStateOf<PaymentStatus?>(PaymentStatus.AWAITING_VALIDATION) }
    val shown = orders.filter { filter == null || it.paymentStatus == filter }

    Column(modifier = Modifier.fillMaxSize().background(CreamBackground)) {
        PadunadaTopBar(title = "Validasi Pembayaran", showBack = false, currentRole = currentRole, onOpenAccount = onOpenAccount)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { AdminTaskHeader(viewModel, AdminTask.PAYMENTS, onSelectTask) }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        StatusFilterChip("Semua (${orders.size})", selected = filter == null) { filter = null }
                    }
                    items(PaymentStatus.entries) { st ->
                        StatusFilterChip("${st.label} (${orders.count { it.paymentStatus == st }})", selected = filter == st) { filter = st }
                    }
                }
            }
            if (shown.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, SubtleOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Tidak ada pesanan pada status ini.",
                            color = MutedSlate,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                items(shown, key = { it.orderCode }) { order -> PaymentQueueCard(order) { onOpenPayment(order.orderCode) } }
            }
        }
    }
}

@Composable
private fun PaymentQueueCard(order: TicketOrder, onClick: () -> Unit) {
    val mismatch = order.paymentStatus == PaymentStatus.AWAITING_VALIDATION && order.paidAmount < order.totalPrice
    val surplus = order.paymentStatus == PaymentStatus.AWAITING_VALIDATION && order.paidAmount > order.totalPrice
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CardSurface,
        border = BorderStroke(1.dp, SubtleOutline),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${order.orderCode} • ${order.buyerName}", style = MaterialTheme.typography.labelLarge, color = DeepTeal)
                PaymentStatusBadge(order.paymentStatus)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(order.concertTitle, style = MaterialTheme.typography.titleSmall, color = CharcoalText)
            Text(
                "${order.categoryName} • ${order.quantity} tiket • ${order.paymentMethod.label}",
                style = MaterialTheme.typography.bodySmall,
                color = MutedSlate
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Tagihan ${formatRupiah(order.totalPrice)}", style = MaterialTheme.typography.labelLarge, color = VibrantOrange)
                    if (order.paymentStatus.awaitsBuyer && order.paymentDueAtMillis != null) {
                        Text(
                            "Tenggat bayar ${com.padunada.app.ui.screens.audience.formatClock(order.paymentDueAtMillis)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlate
                        )
                    } else if (order.paymentSubmittedAt != null) {
                        Text(
                            "Dibayar ${formatRupiah(order.paidAmount)}" + when {
                                mismatch -> " • kurang bayar"
                                surplus -> " • lebih bayar"
                                else -> ""
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (mismatch) StatusCancelledFg else MutedSlate
                        )
                    }
                }
                Text(
                    if (order.paymentStatus == PaymentStatus.AWAITING_VALIDATION) "Periksa →" else "Detail →",
                    style = MaterialTheme.typography.labelMedium,
                    color = VibrantOrange
                )
            }
        }
    }
}

/**
 * Admin Detail Pembayaran: cocokkan data bukti bayar dengan tagihan, lalu Terima (e-tiket terbit)
 * atau Tolak dengan alasan (pembeli diminta mengirim ulang). Laporan pembeli terkait ikut tampil.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminPaymentDetailScreen(
    orderCode: String,
    viewModel: PadunadaViewModel,
    onBack: () -> Unit,
    onOpenReport: (String) -> Unit,
    onOpenAccount: () -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val orders by viewModel.orders.collectAsState()
    val reports by viewModel.reports.collectAsState()
    val order = orders.find { it.orderCode == orderCode }

    var fundsConfirmed by remember(orderCode) { mutableStateOf(false) }
    var rejectReason by remember(orderCode) { mutableStateOf("") }
    var cancelReason by remember(orderCode) { mutableStateOf("") }
    var cancelError by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize().background(CreamBackground)) {
        PadunadaTopBar(title = "Detail Pembayaran", showBack = true, onBack = onBack, currentRole = currentRole, onOpenAccount = onOpenAccount)

        if (order == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Pesanan tidak ditemukan.", color = MutedSlate)
            }
            return
        }
        val pending = order.paymentStatus == PaymentStatus.AWAITING_VALIDATION
        // Kurang bayar tidak bisa diterima; lebih bayar boleh diterima dan selisihnya dicatat untuk dikembalikan.
        val amountOk = order.paidAmount >= order.totalPrice
        val overpaid = order.paidAmount - order.totalPrice
        val payerOk = order.payerName.isNotBlank()
        val refOk = order.paymentReference.isNotBlank()
        val linkedReports = reports.filter { it.orderCode == order.orderCode }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Surface(shape = RoundedCornerShape(18.dp), color = CardSurface, border = BorderStroke(1.dp, SubtleOutline), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(order.orderCode, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                            PaymentStatusBadge(order.paymentStatus)
                        }
                        Text("Pembeli: ${order.buyerName} • dibuat ${order.createdAt}", style = MaterialTheme.typography.bodySmall, color = MutedSlate)
                        HorizontalDivider(color = SubtleOutline, modifier = Modifier.padding(vertical = 10.dp))
                        DetailRow("Acara", order.concertTitle)
                        DetailRow("Jadwal", order.dateLabel)
                        DetailRow("Unit", order.unitLabel)
                        DetailRow("Tagihan", formatRupiah(order.totalPrice), emphasize = true)
                    }
                }
            }

            item {
                Surface(shape = RoundedCornerShape(18.dp), color = SoftBeige, border = BorderStroke(1.dp, SubtleOutline), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Konfirmasi Bayar dari Pembeli", style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                        Spacer(modifier = Modifier.height(6.dp))
                        if (order.paymentSubmittedAt == null) {
                            Text("Pembeli belum menekan Sudah Bayar. Pesanan menunggu pembayaran.", style = MaterialTheme.typography.bodySmall, color = MutedSlate)
                        } else {
                            DetailRow("Metode", order.paymentMethod.label)
                            DetailRow("Tujuan", order.paymentMethod.destinationFor(order.orderCode))
                            DetailRow("Nama pengirim", order.payerName)
                            DetailRow("Nominal dibayar", formatRupiah(order.paidAmount))
                            DetailRow("Referensi", order.paymentReference)
                            DetailRow("Dikirim", order.paymentSubmittedAt)
                        }
                    }
                }
            }

            if (pending) {
                item {
                    Text("Pemeriksaan", style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                    Spacer(modifier = Modifier.height(6.dp))
                    CheckLine(amountOk, when {
                        overpaid == 0L -> "Nominal sesuai tagihan"
                        overpaid > 0L -> "Lebih ${formatRupiah(overpaid)} • bisa diterima, selisih dicatat untuk dikembalikan"
                        else -> "Kurang ${formatRupiah(-overpaid)} dari tagihan"
                    })
                    CheckLine(payerOk, "Nama pengirim terisi")
                    CheckLine(refOk, "Nomor referensi terisi")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { fundsConfirmed = !fundsConfirmed; error = null }
                    ) {
                        Checkbox(
                            checked = fundsConfirmed,
                            onCheckedChange = { fundsConfirmed = it; error = null },
                            colors = CheckboxDefaults.colors(checkedColor = DeepTeal)
                        )
                        Text(
                            "Dana sudah saya cek masuk di mutasi rekening / dasbor pembayaran",
                            style = MaterialTheme.typography.bodySmall,
                            color = CharcoalText
                        )
                    }
                }
                item {
                    Text("Alasan bila ditolak", style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "Nominal kurang dari tagihan ${formatRupiah(order.totalPrice)}. Mohon transfer kekurangannya lalu kirim ulang bukti.",
                            "Referensi tidak ditemukan di mutasi. Mohon periksa nomor referensi lalu kirim ulang.",
                            "Nama pengirim tidak cocok dengan data transfer. Mohon kirim ulang dengan nama pemilik rekening."
                        ).forEachIndexed { i, text ->
                            StatusFilterChip(
                                label = listOf("Nominal tidak sesuai", "Referensi tak ditemukan", "Nama tidak cocok")[i],
                                selected = rejectReason == text
                            ) { rejectReason = text; error = null }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = rejectReason,
                        onValueChange = { rejectReason = it; error = null },
                        placeholder = { Text("Tulis alasan penolakan untuk pembeli...") },
                        minLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = CardSurface,
                            unfocusedContainerColor = CardSurface,
                            focusedBorderColor = DeepTeal
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    error?.let {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(it, style = MaterialTheme.typography.bodySmall, color = StatusCancelledFg)
                    }
                }
            } else if (order.paymentStatus != PaymentStatus.AWAITING_PAYMENT) {
                item {
                    val (title, fg, bg) = when (order.paymentStatus) {
                        PaymentStatus.PAID -> Triple("Diterima • e-tiket terbit", StatusPublishedFg, StatusPublishedBg)
                        PaymentStatus.REJECTED -> Triple("Ditolak • menunggu pembeli kirim ulang", StatusCancelledFg, StatusCancelledBg)
                        PaymentStatus.EXPIRED -> Triple("Kedaluwarsa • kursi dilepas otomatis", MutedSlate, SoftBeige)
                        else -> Triple("Dibatalkan ${order.cancelledBy.orEmpty()} • kursi dilepas", StatusCancelledFg, StatusCancelledBg)
                    }
                    Surface(shape = RoundedCornerShape(14.dp), color = bg, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(title, style = MaterialTheme.typography.titleSmall, color = fg)
                            if (order.paymentValidatedBy != null && order.paymentStatus != PaymentStatus.EXPIRED) {
                                Text("${order.paymentValidatedBy} • ${order.paymentValidatedAt.orEmpty()}", style = MaterialTheme.typography.bodySmall, color = CharcoalText)
                            }
                            if (order.paymentNote.isNotBlank()) {
                                Text("Catatan: ${order.paymentNote}", style = MaterialTheme.typography.bodySmall, color = CharcoalText)
                            }
                        }
                    }
                }
            }

            if (order.paymentStatus.awaitsBuyer && order.paymentDueAtMillis != null) {
                item {
                    Text(
                        "Tenggat bayar pembeli: ${com.padunada.app.ui.screens.audience.formatClock(order.paymentDueAtMillis)}. " +
                            "Lewat tenggat tanpa konfirmasi bayar dari pembeli, pesanan kedaluwarsa dan kursi dilepas otomatis.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlate
                    )
                }
            }

            // Pembatalan oleh admin (mis. pesanan ganda/penipuan): wajib alasan, kursi dilepas.
            if (order.paymentStatus.awaitsBuyer || pending) {
                item {
                    Text("Batalkan Pesanan", style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = cancelReason,
                        onValueChange = { cancelReason = it; cancelError = null },
                        placeholder = { Text("Alasan pembatalan (mis. pesanan ganda)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = CardSurface,
                            unfocusedContainerColor = CardSurface,
                            focusedBorderColor = DeepTeal
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            if (cancelReason.isBlank()) cancelError = "Tulis alasan pembatalan."
                            else viewModel.cancelOrder(order.orderCode, byAdmin = true, reason = cancelReason)
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, StatusCancelledFg)
                    ) {
                        Text("Batalkan & Lepas Kursi", color = StatusCancelledFg, fontWeight = FontWeight.Bold)
                    }
                    cancelError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = StatusCancelledFg) }
                }
            }

            if (linkedReports.isNotEmpty()) {
                item { Text("Laporan Pembeli Terkait (${linkedReports.size})", style = MaterialTheme.typography.titleSmall, color = DeepTeal) }
                items(linkedReports, key = { it.reportId }) { rep ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, SubtleOutline),
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onOpenReport(rep.reportId) }
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${rep.reportId} • ${rep.subject}", style = MaterialTheme.typography.bodySmall, color = CharcoalText, modifier = Modifier.weight(1f))
                            ReportStatusBadge(rep.status)
                        }
                    }
                }
            }
        }

        if (pending) {
            Surface(color = CardSurface, shadowElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (rejectReason.isBlank()) error = "Tulis atau pilih alasan penolakan."
                            else viewModel.validatePayment(order.orderCode, approve = false, note = rejectReason)
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.5.dp, StatusCancelledFg),
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) {
                        Icon(Icons.Rounded.Cancel, contentDescription = null, tint = StatusCancelledFg, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Tolak", color = StatusCancelledFg, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            error = when {
                                !amountOk -> "Pembayaran kurang dari tagihan; tolak dengan alasan agar pembeli melengkapi."
                                !fundsConfirmed -> "Centang konfirmasi bahwa dana sudah dicek masuk."
                                else -> null
                            }
                            if (error == null) {
                                viewModel.validatePayment(
                                    order.orderCode,
                                    approve = true,
                                    note = if (overpaid > 0L) "Lebih bayar ${formatRupiah(overpaid)}; selisih dicatat untuk dikembalikan ke pembeli." else ""
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1.6f).height(50.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Terima & Terbitkan", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, emphasize: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MutedSlate, modifier = Modifier.width(118.dp))
        Text(
            value,
            style = if (emphasize) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodySmall,
            color = if (emphasize) VibrantOrange else CharcoalText,
            fontWeight = if (emphasize) FontWeight.Bold else FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun CheckLine(ok: Boolean, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
        Icon(
            if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
            contentDescription = null,
            tint = if (ok) StatusPublishedFg else StatusCancelledFg,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = if (ok) CharcoalText else StatusCancelledFg)
    }
}

