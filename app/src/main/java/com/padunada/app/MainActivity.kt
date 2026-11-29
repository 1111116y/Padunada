package com.padunada.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.padunada.app.navigation.PadunadaAppNavHost
import com.padunada.app.ui.theme.PadunadaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PadunadaTheme {
                PadunadaAppNavHost()
            }
        }
    }
}
