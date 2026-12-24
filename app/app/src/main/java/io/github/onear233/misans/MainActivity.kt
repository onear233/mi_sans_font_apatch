package io.github.onear233.misans

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.onear233.misans.ui.MiSansScreen
import io.github.onear233.misans.ui.MiSansViewModel
import io.github.onear233.misans.ui.theme.MiSansTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MiSansTheme {
                val vm: MiSansViewModel = viewModel()
                MiSansScreen(viewModel = vm)
            }
        }
    }
}
