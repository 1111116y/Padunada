package com.padunada.app.ui.screens.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.padunada.app.ui.components.PadunadaTopBar
import com.padunada.app.ui.theme.CharcoalText
import com.padunada.app.ui.theme.CreamBackground
import com.padunada.app.ui.theme.DeepTeal
import com.padunada.app.ui.theme.MutedSlate

/** Halaman informasi yang dibuka dari menu Akun. [key] dipakai di rute navigasi. */
enum class AccountInfoDoc(val key: String, val title: String, val updated: String?, val sections: List<Pair<String, String>>) {
    HELP(
        key = "bantuan",
        title = "Pusat bantuan",
        updated = null,
        sections = listOf(
            "Bagaimana cara memesan tiket?" to
                "Pilih konser di Jelajah, tekan Pilih Tiket, pilih kategori (atau kursi di denah), lalu ikuti ringkasan pesanan. " +
                "Pemesanan di Padunada adalah simulasi: tidak ada uang yang ditarik.",
            "Kapan e-tiket saya terbit?" to
                "Bayar sesuai petunjuk di halaman pembayaran, lalu tekan Sudah Bayar. Admin Padunada mengonfirmasi pembayaran, dan " +
                "e-tiket muncul di Tiket Saya begitu pembayaran dinyatakan lunas. Tekan Sudah Bayar sebelum batas waktu, " +
                "kalau tidak kursi dilepas kembali.",
            "Ada masalah dengan pesanan?" to
                "Buka Tiket Saya, pilih pesanannya, lalu tekan Laporkan Kendala. Status dan balasan Admin bisa dilihat di " +
                "bagian Laporan Kendala Saya.",
            "Lupa kata sandi?" to
                "Untuk saat ini, masuk dengan nomor HP atau Google bila akun Anda memakainya. Kata sandi bisa diganti dari " +
                "Akun → Ganti kata sandi setelah masuk.",
            "Bagaimana menghapus akun?" to
                "Buka Akun → Hapus akun. Akun, pesanan, dan laporan Anda di perangkat ini dihapus permanen, dan kursi yang " +
                "masih ditahan dikembalikan."
        )
    ),
    PRIVACY(
        key = "privasi",
        title = "Kebijakan privasi",
        updated = "Berlaku sejak 2 Desember 2026",
        sections = listOf(
            "Data yang kami simpan" to
                "• Nama, serta email atau nomor HP yang Anda pakai untuk masuk.\n" +
                "• Kata sandi, hanya dalam bentuk hash PBKDF2 bergaram (bukan teks aslinya).\n" +
                "• Bila masuk dengan Google: nama dan alamat email akun Google yang Anda pilih.\n" +
                "• Pesanan, laporan kendala, dan band yang Anda ikuti.",
            "Di mana data disimpan" to
                "Semua data di atas disimpan hanya di perangkat ini. Padunada tidak mengirimkannya ke server Padunada, " +
                "tidak menjualnya, dan tidak membagikannya kepada pihak lain.",
            "Layanan pihak ketiga" to
                "• Masuk dengan Google diproses oleh layanan Google di perangkat Anda.\n" +
                "• Tombol Buka di Google Maps mengirim nama venue ke aplikasi Google Maps.\n" +
                "Penggunaan data oleh layanan tersebut tunduk pada kebijakan privasi Google.",
            "Kode OTP" to
                "Kode verifikasi nomor HP saat ini disimulasikan di aplikasi; tidak ada SMS yang dikirim.",
            "Menghapus data" to
                "Anda bisa menghapus akun kapan saja lewat Akun → Hapus akun. Menghapus aplikasi juga menghapus seluruh data " +
                "Padunada dari perangkat ini.",
            "Perubahan kebijakan" to
                "Bila kebijakan ini berubah, versi terbarunya ditampilkan di halaman ini beserta tanggal berlakunya."
        )
    ),
    TERMS(
        key = "syarat",
        title = "Syarat dan ketentuan",
        updated = "Berlaku sejak 2 Desember 2026",
        sections = listOf(
            "Tentang Padunada" to
                "Padunada adalah aplikasi untuk menjelajah konser dan mencoba memilih kursi lewat denah serta foto venue. " +
                "Pemesanan tiket di aplikasi ini adalah simulasi.",
            "Pesanan dan e-tiket" to
                "Pembayaran lewat QRIS adalah pembayaran sungguhan ke merchant yang tertera saat kode dipindai; " +
                "nomor Transfer Bank, Virtual Account, dan Dompet Digital masih data simulasi. " +
                "E-tiket yang terbit di Padunada bukan tiket resmi penyelenggara dan tidak bisa dipakai untuk masuk ke acara.",
            "Jadwal dan venue" to
                "Jadwal, harga, dan denah dapat berubah. Venue yang ditandai \"simulasi\" tidak mewakili tempat sungguhan.",
            "Akun Anda" to
                "Jaga kerahasiaan kata sandi Anda. Anda bertanggung jawab atas aktivitas di akun Anda, dan bisa menghapusnya " +
                "kapan saja dari menu Akun.",
            "Perubahan" to
                "Syarat ini dapat diperbarui. Versi terbaru selalu tersedia di halaman ini."
        )
    );

    companion object {
        fun fromKey(key: String?): AccountInfoDoc = entries.firstOrNull { it.key == key } ?: HELP
    }
}

@Composable
fun AccountInfoScreen(doc: AccountInfoDoc, onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
    ) {
        PadunadaTopBar(title = doc.title, showBack = true, onBack = onBack, showAccountButton = false)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            doc.updated?.let { item { Text(it, style = MaterialTheme.typography.bodySmall, color = MutedSlate) } }
            items(doc.sections) { (heading, body) ->
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(heading, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                    Text(body, style = MaterialTheme.typography.bodyMedium, color = CharcoalText)
                }
            }
        }
    }
}
