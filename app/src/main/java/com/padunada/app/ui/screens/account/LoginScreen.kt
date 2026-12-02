package com.padunada.app.ui.screens.account

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padunada.app.BuildConfig
import com.padunada.app.R
import com.padunada.app.data.AuthResult
import com.padunada.app.data.AuthRules
import com.padunada.app.data.seed.PadunadaSeedData
import com.padunada.app.model.UserAccount
import com.padunada.app.ui.theme.CardSurface
import com.padunada.app.ui.theme.CharcoalText
import com.padunada.app.ui.theme.ComfortaaFontFamily
import com.padunada.app.ui.theme.CreamBackground
import com.padunada.app.ui.theme.DeepTeal
import com.padunada.app.ui.theme.DeepTealDark
import com.padunada.app.ui.theme.MintTint
import com.padunada.app.ui.theme.MontserratFontFamily
import com.padunada.app.ui.theme.MutedSlate
import com.padunada.app.ui.theme.OrangeSoftTint
import com.padunada.app.ui.theme.StatusCancelledFg
import com.padunada.app.ui.theme.SubtleOutline
import com.padunada.app.ui.theme.VibrantOrange
import com.padunada.app.viewmodel.PadunadaViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class LoginMethod(val label: String, val icon: ImageVector) {
    EMAIL("Email", Icons.Rounded.Email),
    PHONE("Nomor HP", Icons.Rounded.PhoneAndroid)
}

/**
 * Halaman masuk: email + kata sandi (masuk/daftar), nomor HP + kode OTP, atau akun Google.
 * Akun disimpan di perangkat (aplikasi simulasi tanpa server); kode OTP tampil sebagai "SMS simulasi".
 */
@Composable
fun LoginScreen(viewModel: PadunadaViewModel, onLoggedIn: (UserAccount) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current

    var method by rememberSaveable { mutableStateOf(LoginMethod.EMAIL) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun handle(result: AuthResult?) {
        when (result) {
            is AuthResult.Success -> {
                error = null
                onLoggedIn(result.account)
            }
            is AuthResult.Failure -> error = result.message
            null -> error = null
        }
    }

    // ---- Google ----
    val pickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        when (val outcome = GoogleSignIn.fromAccountPicker(res.data)) {
            is GoogleSignInOutcome.Signed -> handle(viewModel.loginWithGoogle(outcome.identity.email, outcome.identity.displayName, outcome.identity.verified))
            is GoogleSignInOutcome.Error -> error = outcome.message
            GoogleSignInOutcome.Cancelled -> Unit
        }
    }

    fun signInWithGoogle() {
        error = null
        val activity = context.findActivity()
        if (GoogleSignIn.hasClientId && activity != null) {
            busy = true
            scope.launch {
                try {
                    when (val outcome = GoogleSignIn.signInWithCredentialManager(activity)) {
                        is GoogleSignInOutcome.Signed -> handle(viewModel.loginWithGoogle(outcome.identity.email, outcome.identity.displayName, true))
                        is GoogleSignInOutcome.Error -> error = outcome.message
                        GoogleSignInOutcome.Cancelled -> Unit
                    }
                } finally {
                    busy = false
                }
            }
        } else {
            runCatching { pickerLauncher.launch(GoogleSignIn.accountPickerIntent()) }
                .onFailure { error = "Pemilih akun Google tidak tersedia di perangkat ini." }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
        ) {
            LoginHeader()

            Surface(
                shape = RoundedCornerShape(26.dp),
                color = CardSurface,
                border = BorderStroke(1.dp, SubtleOutline),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .offset(y = (-36).dp)
                    .fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    MethodSwitch(method) {
                        method = it
                        error = null
                    }
                    Spacer(Modifier.height(16.dp))
                    when (method) {
                        LoginMethod.EMAIL -> EmailForm(
                            busy = busy,
                            onSubmit = { register, name, email, password ->
                                focus.clearFocus()
                                busy = true
                                error = null
                                scope.launch {
                                    try {
                                        handle(
                                            if (register) viewModel.registerWithEmail(name, email, password)
                                            else viewModel.loginWithEmail(email, password)
                                        )
                                    } finally {
                                        busy = false
                                    }
                                }
                            },
                            onModeChange = { error = null }
                        )
                        LoginMethod.PHONE -> PhoneForm(viewModel, onResult = { handle(it) })
                    }

                    error?.let {
                        Spacer(Modifier.height(10.dp))
                        Text(it, color = StatusCancelledFg, style = MaterialTheme.typography.bodySmall)
                    }

                    Spacer(Modifier.height(18.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        HorizontalDivider(Modifier.weight(1f), color = SubtleOutline)
                        Text("  atau  ", color = MutedSlate, style = MaterialTheme.typography.labelMedium)
                        HorizontalDivider(Modifier.weight(1f), color = SubtleOutline)
                    }
                    Spacer(Modifier.height(14.dp))
                    GoogleButton(enabled = !busy, onClick = { signInWithGoogle() })
                    if (!GoogleSignIn.hasClientId) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Memakai akun Google di HP ini (simulasi, tanpa verifikasi server).",
                            color = MutedSlate,
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            // Masuk cepat tanpa kata sandi hanya di build debug (uji skenario), tidak di rilis.
            if (BuildConfig.DEBUG) DemoAccounts(
                onAudience = { handle(viewModel.loginDemo(PadunadaSeedData.DEMO_AUDIENCE_ID)) },
                onAdmin = { handle(viewModel.loginDemo(PadunadaSeedData.DEMO_ADMIN_ID)) },
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .offset(y = (-20).dp)
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun LoginHeader() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(250.dp)
    ) {
        Image(
            painter = painterResource(R.drawable.banner_theater_end),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to DeepTealDark.copy(alpha = 0.55f),
                        0.6f to DeepTealDark.copy(alpha = 0.35f),
                        1f to DeepTealDark.copy(alpha = 0.92f)
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 24.dp, end = 24.dp, bottom = 52.dp)
        ) {
            Text(
                "padunada",
                color = CreamBackground,
                fontFamily = ComfortaaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 34.sp
            )
            Text(
                "Masuk untuk memesan tiket, melihat denah, dan menyimpan e-tiket Anda.",
                color = CreamBackground.copy(alpha = 0.88f),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun MethodSwitch(selected: LoginMethod, onSelect: (LoginMethod) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MintTint)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        LoginMethod.entries.forEach { m ->
            val active = m == selected
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (active) DeepTeal else Color.Transparent)
                    .clickable { onSelect(m) }
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(m.icon, contentDescription = null, tint = if (active) VibrantOrange else DeepTeal, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    m.label,
                    color = if (active) CreamBackground else DeepTeal,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = DeepTeal,
    focusedLabelColor = DeepTeal,
    cursorColor = VibrantOrange,
    unfocusedBorderColor = SubtleOutline
)

@Composable
private fun ColumnScope.EmailForm(
    busy: Boolean,
    onSubmit: (register: Boolean, name: String, email: String, password: String) -> Unit,
    onModeChange: () -> Unit
) {
    var register by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    Text(
        if (register) "Buat akun baru" else "Masuk dengan email",
        style = MaterialTheme.typography.titleMedium,
        color = DeepTeal
    )
    Spacer(Modifier.height(10.dp))
    if (register) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Nama lengkap") },
            leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
            singleLine = true,
            colors = fieldColors(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
    }
    OutlinedTextField(
        value = email,
        onValueChange = { email = it },
        label = { Text("Email") },
        leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) },
        singleLine = true,
        colors = fieldColors(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = password,
        onValueChange = { password = it },
        label = { Text("Kata sandi") },
        leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
        trailingIcon = {
            IconButton(onClick = { showPassword = !showPassword }) {
                Icon(
                    if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (showPassword) "Sembunyikan kata sandi" else "Tampilkan kata sandi"
                )
            }
        },
        supportingText = if (register) {
            { Text("Minimal ${AuthRules.MIN_PASSWORD_LENGTH} karakter, berisi huruf dan angka.") }
        } else null,
        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
        singleLine = true,
        colors = fieldColors(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (!busy) onSubmit(register, name, email, password) }),
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(14.dp))
    PrimaryButton(
        text = if (register) "Daftar & masuk" else "Masuk",
        busy = busy,
        enabled = email.isNotBlank() && password.isNotEmpty() && (!register || name.isNotBlank()),
        onClick = { onSubmit(register, name, email, password) }
    )
    TextButton(
        onClick = {
            register = !register
            onModeChange()
        },
        modifier = Modifier.align(Alignment.CenterHorizontally)
    ) {
        Text(
            buildAnnotatedString {
                append(if (register) "Sudah punya akun? " else "Belum punya akun? ")
                withStyle(SpanStyle(color = VibrantOrange, fontWeight = FontWeight.Bold)) {
                    append(if (register) "Masuk" else "Daftar")
                }
            },
            color = MutedSlate
        )
    }
}

@Composable
private fun ColumnScope.PhoneForm(viewModel: PadunadaViewModel, onResult: (AuthResult?) -> Unit) {
    val otp by viewModel.otp.collectAsState()
    var phone by rememberSaveable { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val normalized = AuthRules.normalizePhone(phone)
    val codeSent = otp != null && otp?.phone == normalized
    val isNewNumber = codeSent && !viewModel.hasPhoneAccount(phone)

    // Hitung mundur kirim ulang / masa berlaku kode.
    LaunchedEffect(codeSent) {
        while (codeSent) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }

    Text("Masuk dengan nomor HP", style = MaterialTheme.typography.titleMedium, color = DeepTeal)
    Text(
        "Kami kirim kode verifikasi 6 digit. Nomor baru otomatis dibuatkan akun.",
        style = MaterialTheme.typography.bodySmall,
        color = MutedSlate
    )
    Spacer(Modifier.height(10.dp))
    OutlinedTextField(
        value = phone,
        onValueChange = { v ->
            phone = v.filter { it.isDigit() || it == '+' || it == ' ' || it == '-' }.take(18)
            code = ""
        },
        label = { Text("Nomor HP") },
        placeholder = { Text("0812 3456 7890") },
        leadingIcon = { Icon(Icons.Rounded.PhoneAndroid, contentDescription = null) },
        singleLine = true,
        colors = fieldColors(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(10.dp))

    if (!codeSent) {
        PrimaryButton(
            text = "Kirim kode verifikasi",
            busy = false,
            enabled = phone.isNotBlank(),
            onClick = { onResult(viewModel.requestPhoneOtp(phone)) }
        )
        return
    }

    val challenge = otp ?: return
    SimulatedSms(phone = challenge.phone, code = challenge.code)
    Spacer(Modifier.height(10.dp))
    OutlinedTextField(
        value = code,
        onValueChange = { v -> code = v.filter { it.isDigit() }.take(AuthRules.OTP_LENGTH) },
        label = { Text("Kode verifikasi") },
        leadingIcon = { Icon(Icons.Rounded.Sms, contentDescription = null) },
        singleLine = true,
        colors = fieldColors(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth()
    )
    if (isNewNumber) {
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Nama Anda (akun baru)") },
            leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
            singleLine = true,
            colors = fieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
    }
    Spacer(Modifier.height(12.dp))
    PrimaryButton(
        text = "Verifikasi & masuk",
        busy = false,
        enabled = code.length == AuthRules.OTP_LENGTH && (!isNewNumber || name.isNotBlank()),
        onClick = { onResult(viewModel.verifyPhoneOtp(phone, code, name)) }
    )
    val waitSec = ((challenge.resendAvailableAtMillis - now + 999) / 1000).coerceAtLeast(0)
    TextButton(
        onClick = { onResult(viewModel.requestPhoneOtp(phone)); code = "" },
        enabled = waitSec == 0L,
        modifier = Modifier.align(Alignment.CenterHorizontally)
    ) {
        Text(if (waitSec > 0) "Kirim ulang kode dalam ${waitSec} dtk" else "Kirim ulang kode", color = if (waitSec > 0) MutedSlate else VibrantOrange)
    }
}

/** Kode OTP ditampilkan di aplikasi karena belum ada penyedia SMS (diberi label jelas). */
@Composable
private fun SimulatedSms(phone: String, code: String) {
    Surface(shape = RoundedCornerShape(14.dp), color = OrangeSoftTint, border = BorderStroke(1.dp, VibrantOrange.copy(alpha = 0.35f))) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Icon(Icons.Rounded.Sms, contentDescription = null, tint = VibrantOrange)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("SMS simulasi ke ${AuthRules.formatPhone(phone)}", style = MaterialTheme.typography.labelMedium, color = MutedSlate)
                Text(
                    "Kode Padunada: $code",
                    color = DeepTeal,
                    fontFamily = MontserratFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    letterSpacing = 2.sp
                )
                Text("Berlaku 5 menit. Belum ada server SMS, jadi kode tampil di sini.", style = MaterialTheme.typography.bodySmall, color = MutedSlate, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun PrimaryButton(text: String, busy: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        colors = ButtonDefaults.buttonColors(containerColor = VibrantOrange),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
    ) {
        if (busy) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        } else {
            Text(text, color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun GoogleButton(enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, SubtleOutline),
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
    ) {
        // Logo "G" resmi Google sesuai panduan branding tombol Sign in with Google.
        Image(
            painter = painterResource(R.drawable.ic_google_logo),
            contentDescription = null,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text("Lanjutkan dengan Google", color = CharcoalText, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun DemoAccounts(onAudience: () -> Unit, onAdmin: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text("Coba akun demo", style = MaterialTheme.typography.titleSmall, color = DeepTeal)
        Text(
            "Untuk menguji skenario tanpa mendaftar.",
            style = MaterialTheme.typography.bodySmall,
            color = MutedSlate
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DemoChip("Penonton", "Raka Pratama", Icons.Rounded.Person, onAudience, Modifier.weight(1f))
            DemoChip("Admin", "Dina Kusuma", Icons.Rounded.AdminPanelSettings, onAdmin, Modifier.weight(1f))
        }
    }
}

@Composable
private fun DemoChip(title: String, name: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CardSurface,
        border = BorderStroke(1.dp, SubtleOutline),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
            Surface(shape = RoundedCornerShape(10.dp), color = DeepTeal, modifier = Modifier.size(34.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, tint = VibrantOrange, modifier = Modifier.size(18.dp)) }
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(title, style = MaterialTheme.typography.labelLarge, color = DeepTeal, fontWeight = FontWeight.Bold)
                Text(name, style = MaterialTheme.typography.bodySmall, color = MutedSlate, maxLines = 1)
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
