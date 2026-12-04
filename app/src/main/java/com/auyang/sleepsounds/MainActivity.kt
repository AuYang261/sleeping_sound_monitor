package com.auyang.sleepsounds

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.auyang.sleepsounds.ui.SleepSoundsApp
import com.auyang.sleepsounds.ui.SleepSoundsViewModel
import com.auyang.sleepsounds.ui.theme.SleepSoundsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val app = application as SleepSoundsApplication
            val sleepViewModel: SleepSoundsViewModel = viewModel(
                factory = SleepSoundsViewModel.factory(app),
            )
            val context = LocalContext.current
            val permissions = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions(),
            ) {
                sleepViewModel.updatePermissions(context)
            }
            LaunchedEffect(context) {
                sleepViewModel.updatePermissions(context)
            }
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                sleepViewModel.updatePermissions(context)
            }
            SleepSoundsTheme {
                SleepSoundsApp(
                    viewModel = sleepViewModel,
                    onRequestPermissions = { permissionLauncher.launch(permissions) },
                )
            }
        }
    }
}

