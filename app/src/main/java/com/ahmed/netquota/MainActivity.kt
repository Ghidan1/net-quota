package com.ahmed.netquota

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ahmed.netquota.ui.AppRoot
import com.ahmed.netquota.ui.BgCool
import com.ahmed.netquota.ui.NetQuotaTheme

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NetQuotaTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = BgCool) {
                    val vm: AppViewModel = viewModel()
                    AppRoot(vm)
                }
            }
        }
    }
}
