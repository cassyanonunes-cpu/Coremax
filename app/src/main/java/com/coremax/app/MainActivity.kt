package com.coremax.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.coremax.app.navigation.CoreMaxApp
import com.coremax.core.designsystem.CoreMaxTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as CoreMaxApplication).container
        setContent {
            CoreMaxTheme {
                CoreMaxApp(container)
            }
        }
    }
}
