package ua.kpi.ecodim

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import ua.kpi.ecodim.ui.EcoDimRoot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as EcoDimApp).container
        setContent {
            CompositionLocalProvider(LocalContainer provides container) { EcoDimRoot() }
        }
    }
}
