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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.padunada.app.model.EditorialStatus
import com.padunada.app.model.PaymentMethod
import com.padunada.app.model.PaymentStatus
import com.padunada.app.model.TicketUnitType
import com.padunada.app.ui.components.EditorialStatusBadge
import com.padunada.app.ui.components.PadunadaTopBar
import com.padunada.app.ui.components.PaymentInstructions
import com.padunada.app.ui.components.PaymentStatusBadge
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
import com.padunada.app.ui.theme.StatusCancelledBg
import com.padunada.app.ui.theme.StatusCancelledFg
import com.padunada.app.ui.theme.StatusClarificationBg
import com.padunada.app.ui.theme.StatusClarificationFg
import com.padunada.app.ui.theme.StatusPostponedBg
import com.padunada.app.ui.theme.StatusPostponedFg
import com.padunada.app.ui.theme.StatusPublishedBg
import com.padunada.app.ui.theme.StatusPublishedFg
import com.padunada.app.ui.theme.SubtleOutline
import com.padunada.app.ui.theme.VibrantOrange
import com.padunada.app.viewmodel.PadunadaViewModel
import kotlinx.coroutines.delay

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
    var paymentMethod by remember { mutableStateOf(PaymentMethod.BANK_TRANSFER) }
    var orderError by remember { mutableStateOf<String?>(null) }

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
                Text("Metode Pembayaran", style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaymentMethod.entries.forEach { m ->
                        PaymentMethodOption(method = m, selected = paymentMethod == m, onClick = { paymentMethod = m })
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
                        text = "Catatan: pemesanan simulasi. Kursi/kuota ditahan untuk Anda setelah pesanan dibuat. " +
                            "Kirim bukti bayar, lalu Admin Padunada memvalidasinya; e-tiket (QR) terbit setelah pembayaran diterima.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlate,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        Surface(color = CardSurface, shadowElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
          Column {
            orderError?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusCancelledFg,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)
                )
            }
            Button(
                onClick = {
                    val created = viewModel.confirmOrder(paymentMethod)
                    if (created != null) {
                        onOrderConfirmed(created.orderCode)
                    } else {
                        orderError = "Pesanan tidak bisa dibuat: kursi/kuota yang dipilih tidak lagi tersedia atau " +
                            "acara tidak menerima pesanan. Kembali dan pilih ulang."
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .height(52.dp)
            ) {
                Text("Buat Pesanan & Bayar", color = Color.White, fontWeight = FontWeight.Bold)
            }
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
        // Label dan nilai berbagi lebar agar nilai panjang (mis. rekening tujuan) tidak menghimpit label.
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MutedSlate, modifier = Modifier.weight(0.42f))
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = CharcoalText,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.58f)
        )
    }
}

/**
 * KT 10 Konfirmasi Pesanan & Pembayaran: nomor pesanan, instruksi bayar sesuai metode, formulir bukti
 * bayar (nama pengirim, nominal, referensi), lalu status validasi admin. E-tiket terbit setelah Lunas.
 */
@Composable
fun OrderConfirmationScreen(
    orderCode: String,
    viewModel: PadunadaViewModel,
    onOpenETicket: () -> Unit,
    onOpenMyTickets: () -> Unit,
    onBackToExplore: () -> Unit
) {
    val orders by viewModel.orders.collectAsState()
    // Pesanan akun lain tidak ditampilkan (kecuali untuk Admin).
    val order = orders.find { it.orderCode == orderCode }?.takeIf { viewModel.canView(it) }

    if (order == null) {
        Box(modifier = Modifier.fillMaxSize().background(CreamBackground), contentAlignment = Alignment.Center) {
            Text("Pesanan tidak ditemukan.", color = MutedSlate)
        }
        return
    }

    var payerName by remember(order.orderCode) { mutableStateOf(order.payerName.ifBlank { order.buyerName }) }
    var amountText by remember(order.orderCode) { mutableStateOf(order.totalPrice.toString()) }
    var reference by remember(order.orderCode) { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }

    val (icon, tint, bg, headline) = when (order.paymentStatus) {
        PaymentStatus.AWAITING_PAYMENT -> Quad(Icons.Rounded.Payments, VibrantOrange, OrangeSoftTint, "Pesanan dibuat • Selesaikan pembayaran")
        PaymentStatus.AWAITING_VALIDATION -> Quad(Icons.Rounded.HourglassTop, StatusClarificationFg, StatusClarificationBg, "Bukti bayar terkirim • Menunggu validasi admin")
        PaymentStatus.PAID -> Quad(Icons.Rounded.CheckCircle, StatusPublishedFg, StatusPublishedBg, "Pembayaran diterima • E-tiket terbit")
        PaymentStatus.REJECTED -> Quad(Icons.Rounded.ErrorOutline, StatusCancelledFg, StatusCancelledBg, "Pembayaran ditolak • Kirim ulang bukti")
        PaymentStatus.EXPIRED -> Quad(Icons.Rounded.TimerOff, MutedSlate, SoftBeige, "Tenggat bayar lewat • Kursi dilepas")
        PaymentStatus.CANCELLED -> Quad(Icons.Rounded.Cancel, StatusPostponedFg, StatusPostponedBg, "Pesanan dibatalkan • Kursi dilepas")
    }
    val canSubmit = order.paymentStatus.awaitsBuyer
    var confirmCancel by remember { mutableStateOf(false) }
    // Jam berjalan untuk hitung mundur tenggat bayar.
    val now by produceState(System.currentTimeMillis(), order.paymentDueAtMillis) {
        while (true) { value = System.currentTimeMillis(); delay(1_000) }
    }
    // Tepat saat tenggat habis, proses kedaluwarsa sekarang (tidak menunggu pemeriksa berkala 15 detik).
    LaunchedEffect(order.orderCode, order.paymentDueAtMillis, canSubmit) {
        val due = order.paymentDueAtMillis
        if (canSubmit && due != null) {
            delay((due - System.currentTimeMillis()).coerceAtLeast(0L))
            viewModel.expireOverduePayments()
        }
    }
    val deadlinePassed = order.paymentDueAtMillis?.let { now >= it } == true

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(12.dp))
            Surface(shape = CircleShape, color = bg, modifier = Modifier.size(76.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(42.dp))
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            PaymentStatusBadge(status = order.paymentStatus)
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = "Kode Pesanan: ${order.orderCode}", style = MaterialTheme.typography.headlineMedium, color = DeepTeal)
            Text(text = headline, style = MaterialTheme.typography.bodyMedium, color = MutedSlate)
            Spacer(modifier = Modifier.height(16.dp))

            // Ringkasan pesanan
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CardSurface,
                border = BorderStroke(1.dp, SubtleOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(order.concertTitle, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                    Text(
                        "${order.unitLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlate
                    )
                    HorizontalDivider(color = SubtleOutline, modifier = Modifier.padding(vertical = 10.dp))
                    SummaryRow("Metode", order.paymentMethod.label)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Jumlah yang harus dibayar", style = MaterialTheme.typography.bodyMedium, color = MutedSlate)
                        Text(
                            formatRupiah(order.totalPrice),
                            style = MaterialTheme.typography.titleLarge,
                            color = VibrantOrange,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            if (canSubmit) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    "Cara Bayar",
                    style = MaterialTheme.typography.titleMedium,
                    color = DeepTeal,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                PaymentInstructions(method = order.paymentMethod, orderCode = order.orderCode)
            }

            if (canSubmit && order.paymentDueAtMillis != null) {
                Spacer(modifier = Modifier.height(12.dp))
                val left = (order.paymentDueAtMillis - now).coerceAtLeast(0L)
                NoticeCard(
                    title = "Bayar sebelum ${formatClock(order.paymentDueAtMillis)} • sisa ${formatCountdown(left)}",
                    body = "Lewat dari tenggat tanpa bukti bayar, pesanan kedaluwarsa dan kursi/kuota dilepas untuk pembeli lain.",
                    fg = if (left < 5 * 60_000L) StatusCancelledFg else StatusClarificationFg,
                    bg = if (left < 5 * 60_000L) StatusCancelledBg else StatusClarificationBg
                )
            }

            if (order.paymentStatus.isClosed) {
                Spacer(modifier = Modifier.height(12.dp))
                NoticeCard(
                    title = if (order.paymentStatus == PaymentStatus.EXPIRED) "Pesanan kedaluwarsa" else "Dibatalkan ${order.cancelledBy ?: ""}".trim(),
                    body = order.paymentNote.ifBlank { "Kursi/kuota sudah dilepas." } + " Tidak ada tagihan yang perlu dibayar.",
                    fg = MutedSlate,
                    bg = SoftBeige
                )
            }

            if (order.paymentStatus == PaymentStatus.REJECTED && order.paymentNote.isNotBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                NoticeCard(
                    title = "Alasan penolakan dari Admin Padunada",
                    body = order.paymentNote,
                    fg = StatusCancelledFg,
                    bg = StatusCancelledBg
                )
            }

            if (canSubmit) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    "Kirim Bukti Pembayaran",
                    style = MaterialTheme.typography.titleMedium,
                    color = DeepTeal,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Bayar tepat sesuai nominal, lalu isi data di bawah agar admin dapat mencocokkannya.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlate,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                PaymentField("Nama pengirim / pemilik akun", payerName) { payerName = it; formError = null }
                Spacer(modifier = Modifier.height(8.dp))
                PaymentField("Nominal yang dibayar (Rp)", amountText, numeric = true) {
                    amountText = it.filter(Char::isDigit).take(10); formError = null
                }
                Spacer(modifier = Modifier.height(8.dp))
                PaymentField(order.paymentMethod.referenceHint, reference) { reference = it; formError = null }
                formError?.let {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = StatusCancelledFg, modifier = Modifier.fillMaxWidth())
                }
            } else if (order.paymentStatus == PaymentStatus.AWAITING_VALIDATION) {
                Spacer(modifier = Modifier.height(12.dp))
                NoticeCard(
                    title = "Data bukti bayar yang dikirim",
                    body = "${order.payerName} • ${formatRupiah(order.paidAmount)} • Ref. ${order.paymentReference}\n" +
                        "Dikirim ${order.paymentSubmittedAt ?: "-"}. Kursi tetap ditahan; status berubah otomatis setelah admin memeriksa.",
                    fg = DeepTeal,
                    bg = MintTint
                )
            } else if (order.paymentStatus == PaymentStatus.PAID) {
                Spacer(modifier = Modifier.height(12.dp))
                NoticeCard(
                    title = "Divalidasi ${order.paymentValidatedBy ?: "Admin Padunada"}",
                    body = "Pembayaran ${formatRupiah(order.paidAmount)} diterima ${order.paymentValidatedAt ?: ""}. E-tiket tersimpan di Tiket Saya." +
                        if (order.paymentNote.isNotBlank()) " ${order.paymentNote}" else "",
                    fg = StatusPublishedFg,
                    bg = StatusPublishedBg
                )
            }
        }

        Surface(color = CardSurface, shadowElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    canSubmit -> Button(
                        onClick = {
                            val amount = amountText.toLongOrNull() ?: 0L
                            formError = when {
                                payerName.isBlank() -> "Isi nama pengirim."
                                amount <= 0L -> "Isi nominal yang dibayar."
                                reference.isBlank() -> "Isi ${order.paymentMethod.referenceHint.lowercase()}."
                                else -> null
                            }
                            if (formError == null && !viewModel.submitPaymentProof(order.orderCode, payerName, amount, reference)) {
                                formError = "Bukti bayar tidak bisa dikirim: tenggat sudah lewat atau status pesanan berubah."
                            }
                        },
                        enabled = !deadlinePassed,
                        colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) {
                        Text(
                            if (deadlinePassed) "Tenggat bayar habis" else "Kirim Bukti Pembayaran",
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    order.paymentStatus.isClosed -> Button(
                        onClick = onBackToExplore,
                        colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) {
                        Text("Cari Tiket Lagi", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    order.isTicketIssued -> Button(
                        onClick = onOpenETicket,
                        colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) {
                        Text("Lihat E-Tiket", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    else -> Button(
                        onClick = onOpenMyTickets,
                        colors = ButtonDefaults.buttonColors(containerColor = DeepTeal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) {
                        Text("Buka Tiket Saya", color = CreamBackground, fontWeight = FontWeight.Bold)
                    }
                }
                if (canSubmit) {
                    OutlinedButton(
                        onClick = { confirmCancel = true },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, StatusCancelledFg),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Text("Batalkan Pesanan", color = StatusCancelledFg, fontWeight = FontWeight.Bold)
                    }
                } else if (!order.paymentStatus.isClosed) {
                    OutlinedButton(
                        onClick = onBackToExplore,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, DeepTeal),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Text("Kembali ke Jelajah", color = DeepTeal, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text("Batalkan pesanan ${order.orderCode}?") },
            text = { Text("Kursi/kuota yang ditahan akan dilepas untuk pembeli lain. Tindakan ini tidak bisa dibatalkan.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.cancelOrder(order.orderCode, byAdmin = false, reason = "")
                    confirmCancel = false
                }) { Text("Ya, batalkan", color = StatusCancelledFg) }
            },
            dismissButton = {
                TextButton(onClick = { confirmCancel = false }) { Text("Tidak", color = DeepTeal) }
            }
        )
    }
}

internal fun formatClock(millis: Long): String =
    java.text.SimpleDateFormat("HH:mm 'WIB'", java.util.Locale.forLanguageTag("id-ID"))
        .apply { timeZone = java.util.TimeZone.getTimeZone("Asia/Jakarta") }
        .format(java.util.Date(millis))

internal fun formatCountdown(millis: Long): String {
    val s = millis / 1000
    return "%02d:%02d".format(s / 60, s % 60)
}

private data class Quad(val icon: ImageVector, val tint: Color, val bg: Color, val headline: String)

@Composable
private fun PaymentField(label: String, value: String, numeric: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = CardSurface,
            unfocusedContainerColor = CardSurface,
            focusedBorderColor = DeepTeal
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun NoticeCard(title: String, body: String, fg: Color, bg: Color) {
    Surface(shape = RoundedCornerShape(14.dp), color = bg, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = fg)
            Spacer(modifier = Modifier.height(4.dp))
            Text(body, style = MaterialTheme.typography.bodySmall, color = CharcoalText)
        }
    }
}

@Composable
private fun PaymentMethodOption(method: PaymentMethod, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) OrangeSoftTint else CardSurface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) VibrantOrange else SubtleOutline),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(
                selected = selected,
                onClick = onClick,
                colors = RadioButtonDefaults.colors(selectedColor = VibrantOrange)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Column {
                Text(method.label, style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                Text(method.destinationFor(), style = MaterialTheme.typography.bodySmall, color = MutedSlate)
            }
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
    onOpenPayment: (String) -> Unit,
    onOpenBuyerReport: (String) -> Unit,
    onOpenExplore: () -> Unit,
    onOpenAccount: () -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val allOrders by viewModel.orders.collectAsState()
    val orders = viewModel.myOrders(allOrders)
    val allReports by viewModel.reports.collectAsState()
    // Hanya laporan akun ini (laporan pembeli lain hanya terlihat oleh admin).
    val reports = viewModel.myReports(allReports)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
    ) {
        PadunadaTopBar(
            title = "Tiket Saya",
            showBack = false,
            currentRole = currentRole,
            onOpenAccount = onOpenAccount,
            // Akun sudah ada di navbar bawah.
            showAccountButton = false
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
                            .clickable {
                                if (order.isTicketIssued) onOpenETicket(order.orderCode) else onOpenPayment(order.orderCode)
                            }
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
                                    PaymentStatusBadge(status = order.paymentStatus)
                                    if (order.isTicketIssued) EditorialStatusBadge(status = order.concertEditorialStatus)
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text(order.concertTitle, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                            Text("${order.dateLabel} • ${order.venueName}", style = MaterialTheme.typography.bodySmall, color = MutedSlate)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${order.unitLabel}",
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
                                    text = when (order.paymentStatus) {
                                        PaymentStatus.PAID -> "Buka E-Tiket →"
                                        PaymentStatus.AWAITING_VALIDATION -> "Lihat Status Bayar →"
                                        PaymentStatus.REJECTED -> "Kirim Ulang Bukti →"
                                        PaymentStatus.EXPIRED, PaymentStatus.CANCELLED -> "Lihat Detail →"
                                        PaymentStatus.AWAITING_PAYMENT -> "Bayar Sekarang →"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (order.isTicketIssued) DeepTeal else VibrantOrange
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
    onOpenPayment: () -> Unit,
    onReportIssue: () -> Unit,
    onOpenReportDetail: (String) -> Unit,
    onOpenConcertDetail: (String) -> Unit,
    onOpenAccount: () -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val orders by viewModel.orders.collectAsState()
    val reports by viewModel.reports.collectAsState()
    // Pesanan akun lain tidak ditampilkan (kecuali untuk Admin).
    val order = orders.find { it.orderCode == orderCode }?.takeIf { viewModel.canView(it) }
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
                            if (order.isTicketIssued) EditorialStatusBadge(status = order.concertEditorialStatus)
                            else PaymentStatusBadge(status = order.paymentStatus)
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        if (order.isTicketIssued) {
                            QrCodeCanvas(orderCode = order.orderCode)
                        } else {
                            // QR belum diterbitkan sebelum pembayaran divalidasi admin.
                            Surface(shape = RoundedCornerShape(16.dp), color = SoftBeige, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Rounded.HourglassTop, contentDescription = null, tint = VibrantOrange, modifier = Modifier.size(36.dp))
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text("QR terbit setelah pembayaran divalidasi", style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                                    Text(order.paymentStatus.label, style = MaterialTheme.typography.bodySmall, color = MutedSlate)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Button(
                                        onClick = onOpenPayment,
                                        colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("Buka Pembayaran", color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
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
                        SummaryRow("Pembayaran", "${order.paymentMethod.label} • ${order.paymentStatus.label}")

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
        "Pembayaran & Tagihan",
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
    // Laporan akun lain tidak ditampilkan (kecuali untuk Admin).
    val report = reports.find { it.reportId == reportId }?.takeIf { viewModel.canView(it) }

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
