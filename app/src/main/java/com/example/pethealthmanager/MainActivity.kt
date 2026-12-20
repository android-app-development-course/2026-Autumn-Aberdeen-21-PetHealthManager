package com.example.pethealthmanager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pethealthmanager.data.ThemeMode
import com.example.pethealthmanager.i18n.AppLanguage
import com.example.pethealthmanager.i18n.AppLocale
import com.example.pethealthmanager.i18n.LocalChinese
import com.example.pethealthmanager.ui.AppRoot
import com.example.pethealthmanager.ui.SplashScreen
import com.example.pethealthmanager.ui.theme.PetHealthTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (applicationContext as PetHealthApp).container

        setContent {
            val themeMode by container.settings.themeMode.collectAsStateWithLifecycle()
            val textSize by container.settings.textSize.collectAsStateWithLifecycle()
            val language by container.settings.language.collectAsStateWithLifecycle()
            val dark = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            val systemLocale = LocalConfiguration.current.locales[0]
            val chinese = when (language) {
                AppLanguage.SYSTEM -> systemLocale.language.startsWith("zh")
                AppLanguage.ENGLISH -> false
                AppLanguage.CHINESE -> true
            }
            AppLocale.chinese = chinese

            var showSplash by rememberSaveable { mutableStateOf(true) }
            LaunchedEffect(Unit) {
                if (showSplash) {
                    delay(SPLASH_DURATION_MS)
                    showSplash = false
                }
            }

            SideEffect {
                val transparent = android.graphics.Color.TRANSPARENT
                enableEdgeToEdge(
                    statusBarStyle = if (dark) {
                        SystemBarStyle.dark(transparent)
                    } else {
                        SystemBarStyle.light(transparent, transparent)
                    },
                    navigationBarStyle = if (dark) {
                        SystemBarStyle.dark(transparent)
                    } else {
                        SystemBarStyle.light(transparent, transparent)
                    }
                )
            }

            PetHealthTheme(darkTheme = dark, textScale = textSize.scale) {
                CompositionLocalProvider(LocalChinese provides chinese) {
                    key(chinese) {
                        AnimatedContent(
                            targetState = showSplash,
                            transitionSpec = {
                                fadeIn(tween(420)) togetherWith fadeOut(tween(420))
                            },
                            label = "splash-to-app"
                        ) { splash ->
                            if (splash) SplashScreen() else AppRoot()
                        }
                    }
                }
            }
        }
    }

    private companion object {
        const val SPLASH_DURATION_MS = 1700L
    }
}
