package com.padunada.app.ui.screens.account

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.padunada.app.BuildConfig
import com.padunada.app.data.AuthResult
import com.padunada.app.data.AuthRules
import com.padunada.app.data.PadunadaRepository
import com.padunada.app.model.AuthProvider
import com.padunada.app.model.UserAccount
import com.padunada.app.model.UserRole
import com.padunada.app.ui.components.CoverPhotos
import com.padunada.app.ui.components.PadunadaTopBar
import com.padunada.app.ui.theme.CardSurface
import com.padunada.app.ui.theme.CharcoalText
import com.padunada.app.ui.theme.CreamBackground
import com.padunada.app.ui.theme.DeepTeal
import com.padunada.app.ui.theme.MintTint
import com.padunada.app.ui.theme.MutedSlate
import com.padunada.app.ui.theme.StatusCancelledFg
import com.padunada.app.ui.theme.SubtleOutline
import com.padunada.app.ui.theme.VibrantOrange
import com.padunada.app.viewmodel.PadunadaViewModel
import kotlinx.coroutines.launch

/**
 * KT 17 Akun: profil pengguna dengan pola halaman akun aplikasi mobile pada umumnya — kartu profil,
 * ringkasan aktivitas, keamanan akun, bantuan & info hukum, lalu Keluar / Hapus akun di bawah.
 * Pintasan uji dan peralihan peran hanya muncul di bagian "Mode demo" untuk akun contoh dan Admin.
 */
@Composable
fun DemoAccountScreen(
    viewModel: PadunadaViewModel,
    onSwitchToAudience: () -> Unit,
    onSwitchToAdmin: () -> Unit,
    onOpenMyTickets: () -> Unit,
    onOpenSampleReport: () -> Unit,
    onOpenAdminConcerts: () -> Unit,
    onOpenBands: () -> Unit,
    onOpenInfo: (AccountInfoDoc) -> Unit
) {
    val currentRole by viewModel.currentRole.collectAsState()
    val account by viewModel.currentAccount.collectAsState()
    val orders by viewModel.orders.collectAsState()
    val reports by viewModel.reports.collectAsState()
    val bands by viewModel.bands.collectAsState()

    var dialog by remember { mutableStateOf<AccountDialog?>(null) }

    val myOrders = viewModel.myOrders(orders)
    val ticketCount = myOrders.count { it.isTicketIssued }
    val reportCount = viewModel.myReports(reports).size
    val followedCount = bands.count { it.isFollowed }
    val isAdmin = viewModel.canUseAdmin()
    val isDemo = viewModel.isDemoAccount()
    val canDelete = account != null && !isDemo && account?.role != UserRole.ADMIN

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
    ) {
        PadunadaTopBar(title = "Akun", currentRole = currentRole)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            account?.let { acc ->
                item { ProfileHeader(acc, onEdit = { dialog = AccountDialog.EDIT_PROFILE }) }
            }
            // Ringkasan & aktivitas pembeli: hanya di peran Penonton (peran Admin punya tab tugasnya sendiri).
            if (account != null && currentRole == UserRole.AUDIENCE) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        StatTile("Pesanan", myOrders.size, Modifier.weight(1f), onOpenMyTickets)
                        StatTile("E-tiket", ticketCount, Modifier.weight(1f), onOpenMyTickets)
                        StatTile("Laporan", reportCount, Modifier.weight(1f), onOpenMyTickets)
                    }
                }
            }

            if (currentRole == UserRole.AUDIENCE) item {
                SettingsSection("Aktivitas") {
                    SettingsRow(Icons.Rounded.ConfirmationNumber, "Tiket saya", trailing = countLabel(ticketCount, "tiket"), onClick = onOpenMyTickets)
                    SettingsRow(Icons.Rounded.ReportProblem, "Laporan kendala", trailing = countLabel(reportCount, "laporan"), onClick = onOpenMyTickets)
                    SettingsRow(Icons.Rounded.Groups, "Band yang diikuti", trailing = countLabel(followedCount, "band"), onClick = onOpenBands, last = true)
                }
            }

            account?.let { acc ->
                item {
                    SettingsSection("Akun dan keamanan") {
                        SettingsRow(Icons.Rounded.Edit, "Edit profil", onClick = { dialog = AccountDialog.EDIT_PROFILE })
                        if (acc.passwordHash != null) {
                            SettingsRow(Icons.Rounded.Lock, "Ganti kata sandi", onClick = { dialog = AccountDialog.CHANGE_PASSWORD })
                        }
                        SettingsRow(Icons.AutoMirrored.Rounded.Login, "Metode masuk", trailing = providerLabel(acc), onClick = null, last = true)
                    }
                }
            }

            // Pintasan uji dan peralihan peran: hanya untuk akun contoh dan Admin.
            if (isDemo || isAdmin) item {
                SettingsSection(
                    title = "Mode demo",
                    footnote = "Perubahan oleh Admin (validasi pembayaran, jadwal, balasan laporan) langsung terlihat di akun Penonton."
                ) {
                    if (isAdmin) {
                        val toAdmin = currentRole != UserRole.ADMIN
                        SettingsRow(
                            Icons.Rounded.SwapHoriz,
                            if (toAdmin) "Beralih ke peran Admin" else "Beralih ke peran Penonton",
                            onClick = {
                                if (toAdmin) {
                                    viewModel.switchRole(UserRole.ADMIN); onSwitchToAdmin()
                                } else {
                                    viewModel.switchRole(UserRole.AUDIENCE); onSwitchToAudience()
                                }
                            }
                        )
                    }
                    if (viewModel.isDemoAudience()) {
                        SettingsRow(Icons.Rounded.ConfirmationNumber, "Tiket contoh PN-260002", onClick = onOpenMyTickets)
                    }
                    if (viewModel.isDemoAudience() || isAdmin) {
                        SettingsRow(Icons.Rounded.ReportProblem, "Laporan contoh LP-002", onClick = {
                            viewModel.switchRole(UserRole.AUDIENCE); onOpenSampleReport()
                        }, last = !isAdmin)
                    }
                    if (isAdmin) {
                        SettingsRow(Icons.Rounded.EditCalendar, "Panel update jadwal", onClick = {
                            viewModel.switchRole(UserRole.ADMIN); onOpenAdminConcerts()
                        })
                        SettingsRow(Icons.Rounded.RestartAlt, "Reset data demo", onClick = { dialog = AccountDialog.RESET }, last = true)
                    }
                }
            }

            item {
                SettingsSection("Bantuan dan info") {
                    SettingsRow(Icons.AutoMirrored.Rounded.HelpOutline, "Pusat bantuan", onClick = { onOpenInfo(AccountInfoDoc.HELP) })
                    SettingsRow(Icons.Rounded.PrivacyTip, "Kebijakan privasi", onClick = { onOpenInfo(AccountInfoDoc.PRIVACY) })
                    SettingsRow(Icons.Rounded.Gavel, "Syarat dan ketentuan", onClick = { onOpenInfo(AccountInfoDoc.TERMS) })
                    SettingsRow(Icons.AutoMirrored.Rounded.Article, "Lisensi sumber terbuka", onClick = { dialog = AccountDialog.LICENSES }, last = true)
                }
            }

            if (account != null) item {
                SettingsSection(null) {
                    SettingsRow(Icons.AutoMirrored.Rounded.Logout, "Keluar", tint = StatusCancelledFg, showChevron = false,
                        onClick = { dialog = AccountDialog.LOGOUT }, last = !canDelete)
                    if (canDelete) {
                        SettingsRow(Icons.Rounded.DeleteForever, "Hapus akun", tint = StatusCancelledFg, showChevron = false,
                            onClick = { dialog = AccountDialog.DELETE }, last = true)
                    }
                }
            }

            item {
                Text(
                    "Padunada versi ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlate,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    when (dialog) {
        AccountDialog.EDIT_PROFILE -> account?.let { EditProfileDialog(it, viewModel, onDismiss = { dialog = null }) }
        AccountDialog.CHANGE_PASSWORD -> ChangePasswordDialog(viewModel, onDismiss = { dialog = null })
        AccountDialog.DELETE -> DeleteAccountDialog(
            orderCount = myOrders.size,
            reportCount = reportCount,
            onConfirm = {
                dialog = null
                viewModel.deleteCurrentAccount()
            },
            onDismiss = { dialog = null }
        )
        AccountDialog.LOGOUT -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Keluar dari akun?") },
            text = { Text("Pesanan dan e-tiket tetap tersimpan di akun ini dan muncul lagi saat Anda masuk kembali.") },
            confirmButton = {
                TextButton(onClick = {
                    dialog = null
                    viewModel.logout()
                }) { Text("Keluar", color = StatusCancelledFg) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Batal") } }
        )
        AccountDialog.RESET -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Reset data demo?") },
            text = { Text("Semua pesanan, pembayaran, perubahan jadwal, dan laporan yang tersimpan di perangkat ini dihapus dan kembali ke data contoh awal.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.resetDemoData()
                    dialog = null
                    onSwitchToAudience()
                }) { Text("Ya, reset") }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Batal") } }
        )
        AccountDialog.LICENSES -> LicensesDialog(onDismiss = { dialog = null })
        null -> Unit
    }
}

private enum class AccountDialog { EDIT_PROFILE, CHANGE_PASSWORD, DELETE, LOGOUT, RESET, LICENSES }

private fun countLabel(count: Int, noun: String) = if (count == 0) "Belum ada" else "$count $noun"

private fun providerLabel(acc: UserAccount): String = when {
    acc.provider == AuthProvider.GOOGLE && acc.googleVerified -> "Google"
    acc.provider == AuthProvider.GOOGLE -> "Google (akun perangkat)"
    else -> acc.provider.label
}

private fun contactOf(acc: UserAccount): String = acc.email ?: acc.phone?.let { AuthRules.formatPhone(it) } ?: ""

private fun initialsOf(name: String): String =
    name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }

@Composable
private fun ProfileHeader(acc: UserAccount, onEdit: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = CardSurface,
        border = BorderStroke(1.dp, SubtleOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
            Surface(shape = CircleShape, color = DeepTeal, modifier = Modifier.size(60.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        initialsOf(acc.name),
                        color = VibrantOrange,
                        fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(acc.name, style = MaterialTheme.typography.titleMedium, color = DeepTeal, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(contactOf(acc), style = MaterialTheme.typography.bodySmall, color = MutedSlate, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (acc.role == UserRole.ADMIN) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Admin Padunada", style = MaterialTheme.typography.labelSmall, color = VibrantOrange)
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(onClick = onEdit, shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 14.dp)) {
                Text("Edit", color = DeepTeal, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: Int, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MintTint,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClickLabel = "Buka Tiket Saya", role = Role.Button, onClick = onClick)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 12.dp)) {
            Text("$value", style = MaterialTheme.typography.titleLarge, color = DeepTeal, fontWeight = FontWeight.ExtraBold)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MutedSlate)
        }
    }
}

@Composable
private fun SettingsSection(title: String?, footnote: String? = null, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MutedSlate, modifier = Modifier.padding(start = 4.dp))
        }
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = CardSurface,
            border = BorderStroke(1.dp, SubtleOutline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column { content() }
        }
        if (footnote != null) {
            Text(footnote, style = MaterialTheme.typography.bodySmall, color = MutedSlate, modifier = Modifier.padding(horizontal = 4.dp))
        }
    }
}

/** Satu baris menu: ikon, label, keterangan di kanan, dan tanda › bila bisa diketuk. */
@Composable
private fun SettingsRow(
    icon: ImageVector,
    label: String,
    trailing: String? = null,
    tint: Color = DeepTeal,
    showChevron: Boolean = true,
    last: Boolean = false,
    onClick: (() -> Unit)?
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (tint == DeepTeal) CharcoalText else tint,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            if (trailing != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(trailing, style = MaterialTheme.typography.bodySmall, color = MutedSlate, textAlign = TextAlign.End)
            }
            if (onClick != null && showChevron) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MutedSlate)
            }
        }
        if (!last) HorizontalDivider(color = SubtleOutline, modifier = Modifier.padding(start = 52.dp))
    }
}

@Composable
private fun EditProfileDialog(acc: UserAccount, viewModel: PadunadaViewModel, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(acc.name) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit profil") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(PadunadaRepository.MAX_NAME_LENGTH); error = null },
                    label = { Text("Nama lengkap") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth()
                )
                val contactKind = if (acc.email != null) "Email" else "Nomor HP"
                Text("$contactKind: ${contactOf(acc)}", style = MaterialTheme.typography.bodySmall, color = MutedSlate)
                Text(
                    "$contactKind dipakai untuk masuk, jadi tidak bisa diubah di sini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlate
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when (val r = viewModel.updateProfileName(name)) {
                    is AuthResult.Success -> onDismiss()
                    is AuthResult.Failure -> error = r.message
                }
            }) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun ChangePasswordDialog(viewModel: PadunadaViewModel, onDismiss: () -> Unit) {
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Ganti kata sandi") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PasswordField(current, { current = it; error = null }, "Kata sandi saat ini")
                PasswordField(new, { new = it; error = null }, "Kata sandi baru")
                PasswordField(confirm, { confirm = it; error = null }, "Ulangi kata sandi baru")
                Text(
                    error ?: "Minimal ${AuthRules.MIN_PASSWORD_LENGTH} karakter, berisi huruf dan angka.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (error != null) StatusCancelledFg else MutedSlate
                )
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                if (new != confirm) {
                    error = "Kata sandi baru dan ulangannya tidak sama."
                    return@TextButton
                }
                busy = true
                scope.launch {
                    val r = viewModel.changePassword(current, new)
                    busy = false
                    when (r) {
                        is AuthResult.Success -> onDismiss()
                        is AuthResult.Failure -> error = r.message
                    }
                }
            }) { Text(if (busy) "Menyimpan…" else "Simpan") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun DeleteAccountDialog(orderCount: Int, reportCount: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    val confirmed = typed.trim().equals("HAPUS", ignoreCase = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hapus akun?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Akun Anda beserta $orderCount pesanan dan $reportCount laporan di perangkat ini akan dihapus permanen. " +
                        "Kursi yang masih ditahan dikembalikan. Tindakan ini tidak bisa dibatalkan."
                )
                Text("Ketik HAPUS untuk melanjutkan.", style = MaterialTheme.typography.bodySmall, color = MutedSlate)
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(enabled = confirmed, onClick = onConfirm) {
                Text("Hapus akun", color = if (confirmed) StatusCancelledFg else MutedSlate)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

/** Kredit foto sampul dan lisensi font terbundel (SIL OFL 1.1 mewajibkan teks lisensi ikut didistribusikan). */
@Composable
private fun LicensesDialog(onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val text = remember {
        val photos = "- Foto sampul -\n\n" + CoverPhotos.all.joinToString("\n\n") { it.notice } + "\n\n"
        photos + listOf(
            "Montserrat" to "licenses/OFL-Montserrat.txt",
            "Plus Jakarta Sans" to "licenses/OFL-PlusJakartaSans.txt",
            "Comfortaa" to "licenses/OFL-Comfortaa.txt"
        ).joinToString(separator = "\n\n") { (name, path) ->
            val body = runCatching { context.assets.open(path).bufferedReader().use { it.readText() } }.getOrDefault("")
            "- $name -\n\n$body"
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lisensi sumber terbuka") },
        text = {
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .height(420.dp)
                    .verticalScroll(rememberScrollState())
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}
