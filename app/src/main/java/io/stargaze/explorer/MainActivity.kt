package io.stargaze.explorer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import io.stargaze.explorer.ui.App
import io.stargaze.explorer.ui.SkyModel

class MainActivity : ComponentActivity() {

    private val model: SkyModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val clear = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(clear, clear)
        setContent { App(model) }
    }

    override fun onResume() {
        super.onResume()
        model.onForeground()
    }
}
