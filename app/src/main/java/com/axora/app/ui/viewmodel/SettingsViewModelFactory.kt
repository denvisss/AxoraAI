package com.axora.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.axora.app.data.local.dao.ChatDao
import com.axora.app.data.network.ConnectionCheckClient
import com.axora.app.data.repository.MediaStorage
import com.axora.app.data.repository.SettingsRepository
import com.axora.app.data.repository.TemplateStore
import com.axora.app.data.repository.UpdateManager

class SettingsViewModelFactory(
    private val settings: SettingsRepository,
    private val mediaStorage: MediaStorage,
    private val updateManager: UpdateManager,
    private val chatDao: ChatDao,
    private val templateStore: TemplateStore,
    private val connectionCheck: ConnectionCheckClient
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(SettingsViewModel::class.java)) {
            return SettingsViewModel(
                settings, mediaStorage, updateManager, chatDao, templateStore, connectionCheck
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
