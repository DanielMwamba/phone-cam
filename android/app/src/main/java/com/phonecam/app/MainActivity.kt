package com.phonecam.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.phonecam.app.ui.PhoneCamApp
import com.phonecam.app.ui.theme.PhoneCamTheme

/** Single activity: all UI is Compose. Streaming itself lives in StreamingService. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            PhoneCamTheme {
                PhoneCamApp()
            }
        }
    }
}
