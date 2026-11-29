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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inbox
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.padunada.app.model.EditorialStatus
import com.padunada.app.model.ReportStatus
import com.padunada.app.model.StageConfig
import com.padunada.app.model.TicketAvailabilityStatus
import com.padunada.app.model.TicketCategory
import com.padunada.app.model.TicketUnitType
import com.padunada.app.model.VenueFamily
import com.padunada.app.ui.components.EditorialStatusBadge
import com.padunada.app.ui.components.PadunadaTopBar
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
import com.padunada.app.ui.theme.StatusCancelledFg
import com.padunada.app.ui.theme.StatusClarificationFg
import com.padunada.app.ui.theme.StatusPostponedFg
import com.padunada.app.ui.theme.StatusPublishedFg
import com.padunada.app.ui.theme.SubtleOutline
import com.padunada.app.ui.theme.VibrantOrange
import com.padunada.app.viewmodel.PadunadaViewModel
import kotlinx.coroutines.launch

/**
 * KT 15 Kotak Laporan Admin: Antrean laporan pembeli (termasuk LP-002 untuk PN-260002)
 * dengan filter status dan akses cepat ke Kelola Konser.
 */
@Composable
fun AdminInboxScreen(
    viewModel: PadunadaViewModel,
    onOpenHandleReport: (String) -> Unit,
    onOpenManageConcerts: () -> Unit,
    onOpenAccount: () -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val reports by viewModel.reports.collectAsState()
    var selectedStatus by remember { mutableStateOf<ReportStatus?>(null) }

    val filteredReports = reports.filter { selectedStatus == null || it.status == selectedStatus }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
    ) {
        PadunadaTopBar(
            title = "Kotak Laporan Admin",
            showBack = false,
            currentRole = currentRole,
            onOpenAccount = onOpenAccount
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = DeepTeal,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Panel Admin Padunada",
                                style = MaterialTheme.typography.titleMedium,
                                color = CreamBackground
                            )
                            Text(
                                text = "${reports.count { it.status == ReportStatus.WAITING }} menunggu • ${reports.size} total laporan",
                                style = MaterialTheme.typography.bodySmall,
                                color = CreamBackground.copy(alpha = 0.85f)
                            )
                        }
                        Button(
                            onClick = onOpenManageConcerts,
                            colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.EditCalendar, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Kelola Konser", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        StatusFilterChip(
                            label = "Semua (${reports.size})",
                            selected = selectedStatus == null,
                            onClick = { selectedStatus = null }
                        )
                    }
                    items(ReportStatus.entries) { status ->
                        StatusFilterChip(
                            label = "${status.label} (${reports.count { it.status == status }})",
                            selected = selectedStatus == status,
                            onClick = { selectedStatus = status }
                        )
                    }
                }
            }

            if (filteredReports.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, SubtleOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Inbox, contentDescription = null, tint = MutedSlate)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Tidak ada laporan pada filter status ini.", color = MutedSlate)
                        }
                    }
                }
            } else {
                items(filteredReports, key = { it.reportId }) { report ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, SubtleOutline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onOpenHandleReport(report.reportId) }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${report.reportId} • Pesanan ${report.orderCode}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = DeepTeal
                                )
                                ReportStatusBadge(status = report.status)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(report.subject, style = MaterialTheme.typography.titleSmall, color = CharcoalText)
                            Text(
                                text = "${report.concertTitle} • Pelapor: ${report.buyerName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlate
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = report.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = CharcoalText,
                                maxLines = 2
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(report.createdAt, style = MaterialTheme.typography.labelSmall, color = MutedSlate)
                                Text("Tangani Laporan →", style = MaterialTheme.typography.labelMedium, color = VibrantOrange)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * KT 16 Tangani Laporan: Rincian laporan, detail pesanan terkait (mis. PN-260002),
 * kolom tulis balasan admin, dan ubah status laporan (Diproses / Selesai) secara real-time.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminHandleReportScreen(
    reportId: String,
    viewModel: PadunadaViewModel,
    onBack: () -> Unit,
    onOpenAccount: () -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val reports by viewModel.reports.collectAsState()
    val orders by viewModel.orders.collectAsState()

    val report = reports.find { it.reportId == reportId }
    val linkedOrder = report?.let { rep -> orders.find { it.orderCode == rep.orderCode } }

    var selectedStatus by remember(report?.reportId, report?.status) {
        mutableStateOf(report?.status ?: ReportStatus.IN_PROGRESS)
    }
    var replyText by remember(report?.reportId) {
        mutableStateOf(report?.adminReply.orEmpty())
    }
    var savedBanner by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
    ) {
        PadunadaTopBar(
            title = "Tangani Laporan",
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
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (savedBanner) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MintTint,
                        border = BorderStroke(1.dp, DeepTeal.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = DeepTeal)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Tanggapan & status tersimpan! Penonton dapat langsung melihatnya di KT 14.",
                                style = MaterialTheme.typography.bodySmall,
                                color = DeepTeal
                            )
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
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
                            Text("${report.reportId} • ${report.category}", style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                            ReportStatusBadge(status = report.status)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(report.subject, style = MaterialTheme.typography.titleSmall, color = CharcoalText)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(report.description, style = MaterialTheme.typography.bodyMedium, color = CharcoalText)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Pelapor: ${report.buyerName} • ${report.createdAt}", style = MaterialTheme.typography.bodySmall, color = MutedSlate)
                    }
                }
            }

            // Linked Order Details (e.g. PN-260002 -> Sore di Jogja, B-12 & B-13, Rp500.000)
            if (linkedOrder != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = SoftBeige,
                        border = BorderStroke(1.dp, SubtleOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("Detail Pesanan Terkait (${linkedOrder.orderCode})", style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Acara: ${linkedOrder.concertTitle}", style = MaterialTheme.typography.bodySmall, color = CharcoalText)
                            Text("Jadwal: ${linkedOrder.dateLabel}", style = MaterialTheme.typography.bodySmall, color = CharcoalText)
                            Text("Venue: ${linkedOrder.venueName}, ${linkedOrder.city}", style = MaterialTheme.typography.bodySmall, color = CharcoalText)
                            Text(
                                text = "Unit: ${linkedOrder.categoryName} • ${linkedOrder.selectedSeatLabels.joinToString(", ")}",
                                style = MaterialTheme.typography.labelMedium,
                                color = DeepTeal
                            )
                            Text(
                                text = "Total: ${formatRupiah(linkedOrder.totalPrice)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = VibrantOrange
                            )
                        }
                    }
                }
            }

            item {
                Text("Ubah Status Laporan", style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReportStatus.entries.forEach { st ->
                        StatusFilterChip(
                            label = st.label,
                            selected = selectedStatus == st,
                            onClick = { selectedStatus = st }
                        )
                    }
                }
            }

            item {
                Text("Tulis Balasan Resmi Admin Padunada", style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        replyText = "Halo ${report.buyerName}, kursi ${linkedOrder?.selectedSeatLabels?.joinToString(", ") ?: "terkait"} berada di sektor tengah VIP Tribun dengan garis pandang bebas penghalang menara audio. Akses masuk tersedia melalui Pintu Barat."
                        selectedStatus = ReportStatus.RESOLVED
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Isi Template Balasan PN-260002", style = MaterialTheme.typography.labelMedium, color = DeepTeal)
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = replyText,
                    onValueChange = { replyText = it },
                    placeholder = { Text("Tulis tanggapan atau arahan penyelesaian untuk pembeli...") },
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
                onClick = {
                    viewModel.updateReportByAdmin(
                        reportId = report.reportId,
                        newStatus = selectedStatus,
                        replyText = replyText
                    )
                    savedBanner = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .height(50.dp)
            ) {
                Text("Simpan Status & Kirim Balasan", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * Admin Kelola Konser: Daftar seluruh acara dengan status editorial (Draf, Dalam Validasi,
 * Perlu Klarifikasi, Terbit, Ditunda, Dibatalkan), waktu pembaruan, dan tambah draf baru.
 */
@Composable
fun AdminManageConcertsScreen(
    viewModel: PadunadaViewModel,
    onCreateNewDraft: () -> Unit,
    onEditConcert: (String) -> Unit,
    onOpenAccount: () -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val concerts by viewModel.concerts.collectAsState()
    var filterStatus by remember { mutableStateOf<EditorialStatus?>(null) }

    val filteredConcerts = concerts.filter { filterStatus == null || it.editorialStatus == filterStatus }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
    ) {
        PadunadaTopBar(
            title = "Admin Kelola Konser",
            showBack = false,
            currentRole = currentRole,
            onOpenAccount = onOpenAccount
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Button(
                    onClick = onCreateNewDraft,
                    colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tambah Draf Konser Baru", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        StatusFilterChip(
                            label = "Semua (${concerts.size})",
                            selected = filterStatus == null,
                            onClick = { filterStatus = null }
                        )
                    }
                    items(EditorialStatus.entries) { st ->
                        StatusFilterChip(
                            label = "${st.label} (${concerts.count { it.editorialStatus == st }})",
                            selected = filterStatus == st,
                            onClick = { filterStatus = st }
                        )
                    }
                }
            }

            items(filteredConcerts, key = { it.id }) { concert ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, SubtleOutline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onEditConcert(concert.id) }
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            EditorialStatusBadge(status = concert.editorialStatus)
                            Text(
                                text = concert.lastUpdated,
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedSlate
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(concert.title, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                        Text(
                            text = "${concert.dateLabel} • ${concert.venueName}, ${concert.city}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSlate
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (concert.hasFloorPlan) "Denah Tersedia" else "Denah belum tersedia",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (concert.hasFloorPlan) DeepTeal else StatusClarificationFg
                            )
                            Text(
                                text = "Validasi & Edit →",
                                style = MaterialTheme.typography.labelMedium,
                                color = VibrantOrange
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Admin Validasi Jadwal: Formulir lengkap data konser dengan aksi Simpan Draf, Perlu Klarifikasi,
 * Terbitkan / Perbarui Jadwal, Ditunda / Dibatalkan, serta pencatatan riwayat audit.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminValidateScheduleScreen(
    concertId: String?,
    viewModel: PadunadaViewModel,
    onBack: () -> Unit,
    onOpenAccount: () -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val concerts by viewModel.concerts.collectAsState()
    val existing = concertId?.let { id -> concerts.find { it.id == id } }

    var activeConcertId by remember(concertId) { mutableStateOf(existing?.id) }
    var title by remember(existing?.id) { mutableStateOf(existing?.title ?: "") }
    var eventType by remember(existing?.id) { mutableStateOf(existing?.eventType ?: "Konser") }
    var artistNames by remember(existing?.id) { mutableStateOf(existing?.artistNamesDisplay ?: "") }
    var city by remember(existing?.id) { mutableStateOf(existing?.city ?: "") }
    var venueName by remember(existing?.id) { mutableStateOf(existing?.venueName ?: "") }
    var venueFamily by remember(existing?.id) { mutableStateOf(existing?.venueFamily ?: VenueFamily.INDOOR_ARENA) }
    var stageConfig by remember(existing?.id) { mutableStateOf(existing?.stageConfig ?: StageConfig.END_STAGE) }
    var dateLabel by remember(existing?.id) { mutableStateOf(existing?.dateLabel ?: "") }
    var timeAndTimezone by remember(existing?.id) { mutableStateOf(existing?.timeAndTimezone ?: "19.30 WIB") }
    var promoter by remember(existing?.id) { mutableStateOf(existing?.promoter ?: "") }
    var officialChannel by remember(existing?.id) { mutableStateOf(existing?.officialChannel ?: "LOKET") }
    var sourceUrl by remember(existing?.id) { mutableStateOf(existing?.sourceUrl ?: "https://") }
    var hasFloorPlan by remember(existing?.id) { mutableStateOf(existing?.hasFloorPlan ?: true) }
    var availabilityStatus by remember(existing?.id) { mutableStateOf(existing?.availabilityStatus ?: TicketAvailabilityStatus.AVAILABLE) }
    var statusNote by remember(existing?.id) { mutableStateOf(existing?.statusNote ?: "") }
    var officialGuidance by remember(existing?.id) { mutableStateOf(existing?.officialGuidance ?: "") }

    // Editable category list
    var categories by remember(existing?.id) {
        mutableStateOf(
            existing?.categories ?: listOf(
                TicketCategory(
                    id = "new-reg",
                    name = "Reguler Berdiri",
                    price = 250_000L,
                    unitType = TicketUnitType.STANDING_OR_FREE,
                    description = "Area reguler berdiri",
                    remainingQuota = 100,
                    zoneNormX = 0.20f,
                    zoneNormY = 0.30f,
                    zoneNormW = 0.60f,
                    zoneNormH = 0.36f
                )
            )
        )
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val currentConcert = activeConcertId?.let { id -> concerts.find { it.id == id } }

    fun saveWithStatus(targetStatus: EditorialStatus) {
        if (title.isBlank() || city.isBlank() || venueName.isBlank()) {
            scope.launch {
                snackbarHostState.showSnackbar("Lengkapi Judul Acara, Kota, dan Nama Venue terlebih dahulu.")
            }
            return
        }
        val saved = viewModel.saveConcertByAdmin(
            existingConcertId = activeConcertId,
            title = title,
            eventType = eventType,
            artistNames = artistNames.ifBlank { title },
            city = city,
            venueName = venueName,
            venueFamily = venueFamily,
            stageConfig = stageConfig,
            dateLabel = dateLabel.ifBlank { "15 Jan 2027" },
            timeAndTimezone = timeAndTimezone,
            promoter = promoter,
            officialChannel = officialChannel,
            sourceUrl = sourceUrl,
            hasFloorPlan = hasFloorPlan,
            targetEditorialStatus = targetStatus,
            availabilityStatus = availabilityStatus,
            statusNote = statusNote,
            officialGuidance = officialGuidance,
            categories = categories
        )
        activeConcertId = saved.id
        scope.launch {
            snackbarHostState.showSnackbar("Tersimpan dengan status '${targetStatus.label}' + riwayat audit tercatat.")
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(CreamBackground)) {
        Column(modifier = Modifier.fillMaxSize()) {
            PadunadaTopBar(
                title = "Admin Validasi Jadwal",
                showBack = true,
                onBack = onBack,
                currentRole = currentRole,
                onOpenAccount = onOpenAccount
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (currentConcert != null) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            EditorialStatusBadge(status = currentConcert.editorialStatus)
                            Text(
                                text = "Update: ${currentConcert.lastUpdated}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlate
                            )
                        }
                    }
                }

                item {
                    AdminTextField("Nama Acara / Konser *", title) { title = it }
                }
                item {
                    AdminTextField("Artis / Penampil", artistNames) { artistNames = it }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AdminTextField("Kota *", city, Modifier.weight(1f)) { city = it }
                        AdminTextField("Jenis Acara", eventType, Modifier.weight(1f)) { eventType = it }
                    }
                }
                item {
                    AdminTextField("Nama Venue *", venueName) { venueName = it }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AdminTextField("Tanggal", dateLabel, Modifier.weight(1f)) { dateLabel = it }
                        AdminTextField("Jam & Zona Waktu", timeAndTimezone, Modifier.weight(1f)) { timeAndTimezone = it }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AdminTextField("Promotor", promoter, Modifier.weight(1f)) { promoter = it }
                        AdminTextField("Kanal Tiket Resmi", officialChannel, Modifier.weight(1f)) { officialChannel = it }
                    }
                }
                item {
                    AdminTextField("URL Sumber Resmi", sourceUrl) { sourceUrl = it }
                }

                item {
                    Text("Tipe Venue (12 Keluarga Tata Ruang)", style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VenueFamily.entries.forEach { vf ->
                            StatusFilterChip(
                                label = vf.label,
                                selected = venueFamily == vf,
                                onClick = { venueFamily = vf }
                            )
                        }
                    }
                }

                item {
                    Text("Konfigurasi Panggung", style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StageConfig.entries.forEach { sc ->
                            StatusFilterChip(
                                label = sc.label,
                                selected = stageConfig == sc,
                                onClick = { stageConfig = sc }
                            )
                        }
                    }
                }

                item {
                    Text("Ketersediaan Tiket", style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TicketAvailabilityStatus.entries.forEach { av ->
                            StatusFilterChip(
                                label = av.label,
                                selected = availabilityStatus == av,
                                onClick = { availabilityStatus = av }
                            )
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SoftBeige,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { hasFloorPlan = !hasFloorPlan }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Checkbox(
                                checked = hasFloorPlan,
                                onCheckedChange = { hasFloorPlan = it },
                                colors = CheckboxDefaults.colors(checkedColor = DeepTeal)
                            )
                            Text(
                                text = "Denah acara sudah tersedia (jika nonaktif, tampil 'Denah belum tersedia')",
                                style = MaterialTheme.typography.bodySmall,
                                color = CharcoalText
                            )
                        }
                    }
                }

                item {
                    AdminTextField("Catatan Status / Perubahan", statusNote) { statusNote = it }
                }
                item {
                    AdminTextField("Arahan Resmi Penyelenggara (untuk Ditunda/Batal)", officialGuidance) { officialGuidance = it }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Kategori Tiket (${categories.size})", style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                        OutlinedButton(
                            onClick = {
                                val nextIdx = categories.size + 1
                                categories = categories + TicketCategory(
                                    id = "cat-added-${System.currentTimeMillis()}",
                                    name = "Kategori Tambahan $nextIdx",
                                    price = 350_000L,
                                    unitType = TicketUnitType.SYSTEM_ASSIGNED_SEAT,
                                    description = "Kategori hasil validasi admin.",
                                    remainingQuota = 50,
                                    zoneNormX = 0.20f,
                                    zoneNormY = 0.60f,
                                    zoneNormW = 0.60f,
                                    zoneNormH = 0.22f
                                )
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("+ Tambah Kategori", style = MaterialTheme.typography.labelMedium, color = DeepTeal)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    categories.forEach { cat ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = CardSurface,
                            border = BorderStroke(1.dp, SubtleOutline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${cat.name} (${cat.unitType.label})", style = MaterialTheme.typography.bodySmall, color = CharcoalText, modifier = Modifier.weight(1f))
                                Text(formatRupiah(cat.price), style = MaterialTheme.typography.labelMedium, color = VibrantOrange)
                            }
                        }
                    }
                }

                // Editorial Actions Grid
                item {
                    Text("Aksi Publikasi & Status Editorial", style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = { saveWithStatus(EditorialStatus.DRAFT) }, shape = RoundedCornerShape(12.dp)) {
                            Text("Simpan Draf", color = DeepTeal)
                        }
                        OutlinedButton(onClick = { saveWithStatus(EditorialStatus.IN_VALIDATION) }, shape = RoundedCornerShape(12.dp)) {
                            Text("Dalam Validasi", color = DeepTeal)
                        }
                        Button(
                            onClick = { saveWithStatus(EditorialStatus.NEEDS_CLARIFICATION) },
                            colors = ButtonDefaults.buttonColors(containerColor = StatusClarificationFg),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Perlu Klarifikasi", color = Color.White)
                        }
                        Button(
                            onClick = { saveWithStatus(EditorialStatus.PUBLISHED) },
                            colors = ButtonDefaults.buttonColors(containerColor = StatusPublishedFg),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = if (currentConcert?.editorialStatus == EditorialStatus.PUBLISHED) "Perbarui Jadwal" else "Terbitkan",
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Button(
                            onClick = { saveWithStatus(EditorialStatus.POSTPONED) },
                            colors = ButtonDefaults.buttonColors(containerColor = StatusPostponedFg),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Tandai Ditunda", color = Color.White)
                        }
                        Button(
                            onClick = { saveWithStatus(EditorialStatus.CANCELLED) },
                            colors = ButtonDefaults.buttonColors(containerColor = StatusCancelledFg),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Tandai Dibatalkan", color = Color.White)
                        }
                    }
                }

                // Audit Log History
                if (currentConcert != null && currentConcert.auditHistory.isNotEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = OrangeSoftTint,
                            border = BorderStroke(1.dp, VibrantOrange.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.History, contentDescription = null, tint = VibrantOrange, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Riwayat Audit (${currentConcert.auditHistory.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = CharcoalText
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                currentConcert.auditHistory.forEachIndexed { idx, entry ->
                                    if (idx > 0) HorizontalDivider(color = VibrantOrange.copy(alpha = 0.2f), modifier = Modifier.padding(vertical = 6.dp))
                                    Text(
                                        text = "${entry.fieldChanged}: ${entry.oldValue} → ${entry.newValue}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = CharcoalText
                                    )
                                    Text(
                                        text = "${entry.adminName} • ${entry.timestamp}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MutedSlate
                                    )
                                    Text(
                                        text = "Sumber: ${entry.sourceUrl}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = DeepTeal
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        )
    }
}

@Composable
private fun AdminTextField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = CardSurface,
            unfocusedContainerColor = CardSurface,
            focusedBorderColor = DeepTeal
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
private fun StatusFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) DeepTeal else SoftBeige,
        border = if (selected) null else BorderStroke(1.dp, SubtleOutline),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) CreamBackground else CharcoalText,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}
