package com.jeffrwatts.astroplanner.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.jeffrwatts.astroplanner.android.navigation.AstroPlannerNavigation
import com.jeffrwatts.astroplanner.android.theme.AstroPlannerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AstroPlannerTheme {
                AstroPlannerNavigation()
            }
        }
    }
}
