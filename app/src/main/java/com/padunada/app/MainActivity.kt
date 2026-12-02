package com.padunada.app

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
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
        enableEdgeToEdge()
        setContent {
            PadunadaTheme {
                PadunadaAppNavHost()
            }
        }
    }
}
