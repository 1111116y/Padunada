package com.padunada.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padunada.app.model.PaymentMethod
import com.padunada.app.ui.theme.CardSurface
import com.padunada.app.ui.theme.DeepTeal
import com.padunada.app.ui.theme.MutedSlate
import com.padunada.app.ui.theme.SoftBeige
import com.padunada.app.ui.theme.SubtleOutline

/**
 * Instruksi bayar untuk satu pesanan: nomor tujuan (angka dummy) dengan tombol salin, dan kode QR bila
 * file `assets/payment_qr/<metode>.png` tersedia. QRIS tanpa file QR menampilkan tempat kosong
 * "Kode QR menyusul", jadi gambar QR tinggal ditambahkan tanpa mengubah kode.
 */
@Composable
fun PaymentInstructions(method: PaymentMethod, orderCode: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val qr = remember(method) {
        runCatching { context.assets.open(method.qrAssetPath).use { BitmapFactory.decodeStream(it) } }.getOrNull()
    }
    val number = method.numberFor(orderCode)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (qr != null || method == PaymentMethod.QRIS) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, SubtleOutline),
                    modifier = Modifier.size(240.dp)
                ) {
                    if (qr != null) {
                        Image(
                            bitmap = qr.asImageBitmap(),
                            contentDescription = "Kode QR pembayaran ${method.label}",
                            filterQuality = FilterQuality.High,
                            modifier = Modifier.padding(8.dp)
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.background(SoftBeige)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                                Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = MutedSlate, modifier = Modifier.size(72.dp))
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    "Kode QR menyusul",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = DeepTeal,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    "Kode QR untuk pembayaran ini akan tampil di sini.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSlate,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    if (qr != null) "Pindai dengan aplikasi bank atau dompet digital yang mendukung QRIS, lalu ketik nominal tagihan."
                    else "Pindai dengan aplikasi bank atau dompet digital • a.n. ${method.holder}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlate,
                    textAlign = TextAlign.Center
                )
            }
        }

        if (number != null && method.numberLabel != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SoftBeige,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${method.numberLabel} • ${method.provider}", style = MaterialTheme.typography.bodySmall, color = MutedSlate)
                        Text(
                            number,
                            style = MaterialTheme.typography.titleLarge,
                            color = DeepTeal,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.5.sp
                        )
                        Text("a.n. ${method.holder}", style = MaterialTheme.typography.bodySmall, color = MutedSlate)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = { copyToClipboard(context, method.numberLabel, number.filter(Char::isDigit)) },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = DeepTeal, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Salin", color = DeepTeal, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Text(
            if (qr != null && number == null) "Ini kode QRIS sungguhan: dana masuk ke merchant yang tampil saat dipindai. " +
                "Periksa nama merchant dan nominal sebelum membayar."
            else "Nomor dan kode di atas adalah data simulasi, bukan rekening sungguhan.",
            style = MaterialTheme.typography.labelSmall,
            color = MutedSlate,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    // Android 13+ sudah menampilkan konfirmasi salin dari sistem.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, "$label disalin", Toast.LENGTH_SHORT).show()
    }
}
