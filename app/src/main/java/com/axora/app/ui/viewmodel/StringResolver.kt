package com.axora.app.ui.viewmodel

import android.content.Context
import androidx.annotation.StringRes
import com.axora.app.data.repository.SettingsRepository

fun interface StringResolver {
    fun get(@StringRes resId: Int, vararg args: Any): String
}

/**
 * Строки под выбранный язык. Обёртка контекста кэшируется в [SettingsRepository.cachedLocale]:
 * раньше `createConfigurationContext` вызывался на каждую строку, а ViewModel собирает
 * тексты ошибок пачками.
 */
class ContextStringResolver(private val context: Context) : StringResolver {

    private val localized: Context by lazy { SettingsRepository.cachedLocale(context) }

    override fun get(resId: Int, vararg args: Any): String =
        if (args.isEmpty()) localized.getString(resId) else localized.getString(resId, *args)
}
