package com.padunada.app

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.padunada.app.navigation.PadunadaAppNavHost
import com.padunada.app.ui.theme.PadunadaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Manifest memakai Theme.Padunada.Starting: latar jendela teal + logo, sama dengan awal animasi
        // pembuka, jadi tidak ada kedipan sebelum Compose menggambar. Latar diganti krem setelah animasi
        // selesai (lihat PadunadaAppNavHost).
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Android 12+: layar pembuka sistem langsung dilepas (tanpa animasi pudar ikonnya), karena
            // frame pertama aplikasi sudah sama persis: teal + logo di tengah.
            splashScreen.setOnExitAnimationListener { it.remove() }
        }
        // Tampilan Padunada selalu terang (krem), jadi ikon bilah status/navigasi selalu gelap —
        // juga saat HP memakai mode gelap (gaya bawaan "auto" akan membuatnya putih di atas krem).
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(LIGHT_NAV_SCRIM, DARK_NAV_SCRIM)
        )
        setContent {
            PadunadaTheme {
                PadunadaAppNavHost()
            }
        }
    }

    private companion object {
        /** Scrim navigasi untuk Android 8–9 (tanpa navigasi gestur), sama dengan bawaan androidx.activity. */
        val LIGHT_NAV_SCRIM = Color.argb(0xE6, 0xFF, 0xFF, 0xFF)
        val DARK_NAV_SCRIM = Color.argb(0x80, 0x1B, 0x1B, 0x1B)
    }
}
