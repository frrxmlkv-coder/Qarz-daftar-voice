package uz.qarzdaftar.pro

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import uz.qarzdaftar.pro.data.ThemeMode
import uz.qarzdaftar.pro.design.QarzProTheme
import uz.qarzdaftar.pro.feature.onboarding.OnboardingScreen
import uz.qarzdaftar.pro.feature.security.LockScreen
import uz.qarzdaftar.pro.navigation.AppShell

/** FragmentActivity – BiometricPrompt uchun kerak. */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    private val vm: MainViewModel by viewModels()
    private val openRequest = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        splash.setKeepOnScreenCondition { !vm.ready.value }
        openRequest.value = intent?.getStringExtra(EXTRA_OPEN)

        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) = vm.onBackground()
            override fun onStart(owner: LifecycleOwner) = vm.onForeground()
        })

        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            val locked by vm.locked.collectAsStateWithLifecycle()
            val ready by vm.ready.collectAsStateWithLifecycle()
            val s = settings
            androidx.compose.runtime.LaunchedEffect(s?.secureScreen) {
                if (s?.secureScreen != false) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            }
            QarzProTheme(mode = s?.theme ?: ThemeMode.SYSTEM) {
                when {
                    !ready || s == null -> Unit
                    !s.onboarded -> OnboardingScreen(onDone = { vm.unlock() })
                    s.pinEnabled && locked -> LockScreen(biometricEnabled = s.biometricEnabled, onUnlocked = { vm.unlock() })
                    else -> AppShell(openRequest = openRequest.value, onOpenHandled = { openRequest.value = null })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openRequest.value = intent.getStringExtra(EXTRA_OPEN)
    }

    companion object {
        const val EXTRA_OPEN = "open"
    }
}
