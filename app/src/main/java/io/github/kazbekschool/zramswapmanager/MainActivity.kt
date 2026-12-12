package io.github.kazbekschool.zramswapmanager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import io.github.kazbekschool.zramswapmanager.ui.DashboardScreen
import io.github.kazbekschool.zramswapmanager.ui.ZramSwapTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ZramSwapTheme {
                DashboardScreen()
            }
        }
    }
}
