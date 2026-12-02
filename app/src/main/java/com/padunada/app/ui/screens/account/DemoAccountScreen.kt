package com.padunada.app.ui.screens.account

import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.padunada.app.model.EditorialStatus
import com.padunada.app.model.ReportStatus
import com.padunada.app.model.UserRole
import com.padunada.app.ui.components.PadunadaTopBar
import com.padunada.app.ui.components.SemanticTagBadge
import com.padunada.app.ui.theme.CardSurface
import com.padunada.app.ui.theme.CharcoalText
import com.padunada.app.ui.theme.CreamBackground
import com.padunada.app.ui.theme.DeepTeal
import com.padunada.app.ui.theme.MintTint
import com.padunada.app.ui.theme.MutedSlate
import com.padunada.app.ui.theme.OrangeSoftTint
import com.padunada.app.ui.theme.SoftBeige
import com.padunada.app.ui.theme.SubtleOutline
import com.padunada.app.ui.theme.VibrantOrange
import com.padunada.app.viewmodel.PadunadaViewModel

/**
 * KT 17 Akun Demo: Layar peralihan peran antara Penonton dan Admin Padunada (Admin Tiket).
 */
@Composable
fun DemoAccountScreen(
    viewModel: PadunadaViewModel,
    onSwitchToAudience: () -> Unit,
    onSwitchToAdmin: () -> Unit,
    onOpenMyTickets: () -> Unit,
    onOpenSampleReport: () -> Unit,
    onOpenAdminConcerts: () -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val account by viewModel.currentAccount.collectAsState()
    var confirmLogout by remember { mutableStateOf(false) }
    val concerts by viewModel.concerts.collectAsState()
    val orders by viewModel.orders.collectAsState()
    val reports by viewModel.reports.collectAsState()

    val openReportsCount = reports.count { it.status != ReportStatus.RESOLVED }
    var confirmReset by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }
    val myOrders = viewModel.myOrders(orders)
    val paymentsToValidate = orders.count { it.paymentStatus == com.padunada.app.model.PaymentStatus.AWAITING_VALIDATION }
    val draftOrClarificationCount = concerts.count {
        it.editorialStatus == EditorialStatus.DRAFT ||
            it.editorialStatus == EditorialStatus.IN_VALIDATION ||
            it.editorialStatus == EditorialStatus.NEEDS_CLARIFICATION
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
    ) {
        PadunadaTopBar(
            title = "Akun & Peran",
            showBack = false,
            currentRole = currentRole,
            onOpenAccount = {}
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            account?.let { acc ->
                item {
                    ProfileCard(
                        name = acc.name,
                        contact = acc.email ?: acc.phone?.let { com.padunada.app.data.AuthRules.formatPhone(it) } ?: "",
                        providerLabel = when {
                            acc.provider == com.padunada.app.model.AuthProvider.GOOGLE && acc.googleVerified -> "Google (terverifikasi)"
                            acc.provider == com.padunada.app.model.AuthProvider.GOOGLE -> "Google (akun perangkat)"
                            else -> acc.provider.label
                        },
                        onLogout = { confirmLogout = true }
                    )
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = DeepTeal,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, tint = VibrantOrange)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Sinkronisasi Real-Time Antar Peran",
                                style = MaterialTheme.typography.titleMedium,
                                color = CreamBackground
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Validasi pembayaran, perubahan jadwal/denah, dan balasan laporan oleh Admin Padunada langsung terlihat saat Anda kembali ke peran Penonton.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CreamBackground.copy(alpha = 0.88f)
                        )
                    }
                }
            }

            item {
                RoleCard(
                    role = UserRole.AUDIENCE,
                    isActive = currentRole == UserRole.AUDIENCE,
                    icon = Icons.Rounded.Person,
                    statText = "${myOrders.size} Pesanan • ${myOrders.count { it.isTicketIssued }} E-Tiket • ${viewModel.myReports(reports).size} Laporan",
                    description = "Jelajah konser, ikuti band, uji denah spasial & POV kursi, pesan simulasi, dan laporkan kendala.",
                    onSelect = {
                        viewModel.switchRole(UserRole.AUDIENCE)
                        onSwitchToAudience()
                    }
                )
            }

            // Peran Admin hanya untuk akun ber-peran Admin.
            if (viewModel.canUseAdmin()) item {
                RoleCard(
                    role = UserRole.ADMIN,
                    isActive = currentRole == UserRole.ADMIN,
                    icon = Icons.Rounded.AdminPanelSettings,
                    statText = "$paymentsToValidate Bayar • $draftOrClarificationCount Jadwal • $openReportsCount Laporan",
                    description = "Tiga tugas: validasi pembayaran pesanan agar e-tiket terbit, update jadwal konser (validasi, terbitkan, ubah venue, catat audit), dan layanan pelanggan lewat kotak laporan pembeli.",
                    onSelect = {
                        viewModel.switchRole(UserRole.ADMIN)
                        onSwitchToAdmin()
                    }
                )
            }

            item {
                Text(
                    text = "Pintasan Uji Cepat Skenario PDF",
                    style = MaterialTheme.typography.titleMedium,
                    color = DeepTeal
                )
            }

            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, SubtleOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                viewModel.switchRole(UserRole.AUDIENCE)
                                onOpenMyTickets()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (viewModel.isDemoAudience()) "Buka Tiket Saya (PN-260002 • Sore di Jogja)" else "Buka Tiket Saya",
                                color = DeepTeal
                            )
                        }
                        // Laporan contoh LP-002 milik akun demo penonton: hanya untuk akun itu (atau Admin).
                        if (viewModel.isDemoAudience() || viewModel.canUseAdmin()) OutlinedButton(
                            onClick = {
                                viewModel.switchRole(UserRole.AUDIENCE)
                                onOpenSampleReport()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Buka Status Laporan Pembeli (LP-002 / KT 14)", color = DeepTeal)
                        }
                        if (viewModel.canUseAdmin()) Button(
                            onClick = {
                                viewModel.switchRole(UserRole.ADMIN)
                                onOpenAdminConcerts()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Buka Panel Admin Update Jadwal", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        // Reset menghapus pesanan semua akun di perangkat: khusus Admin.
                        if (viewModel.canUseAdmin()) OutlinedButton(
                            onClick = { confirmReset = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Reset Data Demo ke Awal", color = MutedSlate)
                        }
                        TextButton(onClick = { showLicenses = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Lisensi Sumber Terbuka", color = MutedSlate)
                        }
                    }
                }
            }
        }
    }
    if (showLicenses) {
        LicensesDialog(onDismiss = { showLicenses = false })
    }
    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Keluar dari akun?") },
            text = { Text("Pesanan dan e-tiket tetap tersimpan di akun ini dan muncul lagi saat Anda masuk kembali.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmLogout = false
                    viewModel.logout()
                }) { Text("Keluar") }
            },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Batal") } }
        )
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset data demo?") },
            text = { Text("Semua pesanan, pembayaran, perubahan jadwal, dan laporan yang tersimpan di perangkat ini dihapus dan kembali ke data contoh awal.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.resetDemoData()
                    confirmReset = false
                    onSwitchToAudience()
                }) { Text("Ya, reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Batal") } }
        )
    }
}

@Composable
private fun RoleCard(
    role: UserRole,
    isActive: Boolean,
    icon: ImageVector,
    statText: String,
    description: String,
    onSelect: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (isActive) OrangeSoftTint else CardSurface,
        border = BorderStroke(
            width = if (isActive) 2.dp else 1.dp,
            color = if (isActive) VibrantOrange else SubtleOutline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onSelect)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = if (isActive) VibrantOrange else DeepTeal,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(icon, contentDescription = null, tint = Color.White)
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(role.label, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                        Text("${role.displayName} • ${role.subtitle}", style = MaterialTheme.typography.bodySmall, color = MutedSlate)
                    }
                }

                if (isActive) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Aktif", tint = VibrantOrange)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            SemanticTagBadge(text = statText, fgColor = DeepTeal, bgColor = if (isActive) CardSurface else MintTint)
            Spacer(modifier = Modifier.height(8.dp))
            Text(description, style = MaterialTheme.typography.bodySmall, color = CharcoalText)
            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = onSelect,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isActive) DeepTeal else VibrantOrange
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isActive) "Masuk Dashboard ${role.label}" else "Beralih ke ${role.label}",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ProfileCard(name: String, contact: String, providerLabel: String, onLogout: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = CardSurface,
        border = BorderStroke(1.dp, SubtleOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
            Surface(shape = CircleShape, color = DeepTeal, modifier = Modifier.size(48.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() },
                        color = VibrantOrange,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                Text(contact, style = MaterialTheme.typography.bodySmall, color = MutedSlate)
                Text("Masuk lewat $providerLabel", style = MaterialTheme.typography.labelSmall, color = MutedSlate)
            }
            OutlinedButton(onClick = onLogout, shape = RoundedCornerShape(12.dp)) {
                Text("Keluar", color = DeepTeal, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Lisensi font terbundel (SIL Open Font License 1.1 mewajibkan teks lisensi ikut didistribusikan). */
@Composable
private fun LicensesDialog(onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val text = remember {
        listOf("Montserrat" to "licenses/OFL-Montserrat.txt", "Plus Jakarta Sans" to "licenses/OFL-PlusJakartaSans.txt",
            "Comfortaa" to "licenses/OFL-Comfortaa.txt")
            .joinToString(separator = "\n\n") { (name, path) ->
                val body = runCatching { context.assets.open(path).bufferedReader().use { it.readText() } }.getOrDefault("")
                "— $name —\n\n$body"
            }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lisensi Sumber Terbuka") },
        text = {
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .height(420.dp)
                    .verticalScroll(androidx.compose.foundation.rememberScrollState())
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}
