package com.example.pethealthmanager.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.pethealthmanager.data.SettingsStore
import com.example.pethealthmanager.data.TextSizeOption
import com.example.pethealthmanager.data.ThemeMode
import com.example.pethealthmanager.i18n.AppLanguage
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(private val settings: SettingsStore) : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = settings.themeMode
    val textSize: StateFlow<TextSizeOption> = settings.textSize
    val language: StateFlow<AppLanguage> = settings.language

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settings.setThemeMode(mode) }
    }

    fun setTextSize(size: TextSizeOption) {
        viewModelScope.launch { settings.setTextSize(size) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { settings.setLanguage(language) }
    }
}
