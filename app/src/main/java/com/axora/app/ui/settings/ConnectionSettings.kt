package com.axora.app.ui.settings

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.axora.app.R
import com.axora.app.ui.theme.AxoraGradient
import com.axora.app.ui.viewmodel.ProviderCheck

// Раздел «Подключение сервисов»: ключи Groq и Cloudflare.
// Черновики полей сохраняются при уходе с экрана — как и раньше, через DisposableEffect.

internal const val GROQ_KEYS_URL = "https://console.groq.com/keys"
internal const val CLOUDFLARE_SIGNUP_URL = "https://dash.cloudflare.com/sign-up"
internal const val CLOUDFLARE_TOKENS_URL = "https://dash.cloudflare.com/profile/api-tokens"
@Composable
internal fun ConnectionSettings(
    groqApiKey: String,
    onGroqKeySave: (String) -> Unit,
    cfAccountId: String,
    onCfAccountIdSave: (String) -> Unit,
    cfApiToken: String,
    onCfApiTokenSave: (String) -> Unit,
    keyStorageEncrypted: Boolean,
    groqCheck: ProviderCheck,
    onCheckGroq: (String) -> Unit,
    cloudflareCheck: ProviderCheck,
    onCheckCloudflare: (String, String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current

    var groqDraft by remember(groqApiKey) { mutableStateOf(groqApiKey) }
    var accountDraft by remember(cfAccountId) { mutableStateOf(cfAccountId) }
    var tokenDraft by remember(cfApiToken) { mutableStateOf(cfApiToken) }
    val currentGroqDraft by rememberUpdatedState(groqDraft)
    val currentAccountDraft by rememberUpdatedState(accountDraft)
    val currentTokenDraft by rememberUpdatedState(tokenDraft)
    val saveGroqKey by rememberUpdatedState(onGroqKeySave)
    val saveAccountId by rememberUpdatedState(onCfAccountIdSave)
    val saveCfToken by rememberUpdatedState(onCfApiTokenSave)
    DisposableEffect(Unit) {
        onDispose {
            saveGroqKey(currentGroqDraft)
            saveAccountId(currentAccountDraft)
            saveCfToken(currentTokenDraft)
        }
    }

    if (!keyStorageEncrypted) {
        Surface(
            color = scheme.errorContainer,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = scheme.onErrorContainer,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.key_storage_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onErrorContainer
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }

    SettingsCard {
        ProviderHeader(
            icon = Icons.Rounded.SmartToy,
            title = stringResource(R.string.provider_groq_title),
            subtitle = stringResource(R.string.provider_groq_subtitle),
            connected = groqApiKey.isNotBlank()
        )
        Spacer(modifier = Modifier.height(12.dp))
        SettingsField(
            label = stringResource(R.string.groq_key_label),
            value = groqDraft,
            placeholder = stringResource(R.string.groq_key_placeholder),
            hideText = true,
            onValueChange = { groqDraft = it }
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.api_key_save_hint),
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        SummaryLine(Icons.Rounded.SmartToy, stringResource(R.string.groq_limits))
        Spacer(modifier = Modifier.height(12.dp))
        CheckProviderButton(check = groqCheck, onCheck = { onCheckGroq(groqDraft) })
        Spacer(modifier = Modifier.height(12.dp))
        GradientButton(
            icon = Icons.Rounded.Key,
            text = stringResource(R.string.get_groq_key),
            onClick = {
                context.startActivity(Intent(Intent.ACTION_VIEW, GROQ_KEYS_URL.toUri()))
            }
        )
    }

    Spacer(modifier = Modifier.height(12.dp))

    SettingsCard {
        ProviderHeader(
            icon = Icons.Rounded.Image,
            title = stringResource(R.string.provider_cf_title),
            subtitle = stringResource(R.string.provider_cf_subtitle),
            connected = cfAccountId.isNotBlank() && cfApiToken.isNotBlank()
        )
        Spacer(modifier = Modifier.height(12.dp))
        SettingsField(
            label = stringResource(R.string.cf_account_label),
            value = accountDraft,
            placeholder = stringResource(R.string.cf_account_hint),
            hideText = false,
            onValueChange = { accountDraft = it }
        )
        Spacer(modifier = Modifier.height(10.dp))
        SettingsField(
            label = stringResource(R.string.cf_token_label),
            value = tokenDraft,
            placeholder = stringResource(R.string.cf_token_placeholder),
            hideText = true,
            onValueChange = { tokenDraft = it }
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.api_key_save_hint),
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        SummaryLine(Icons.Rounded.Image, stringResource(R.string.cf_limits))
        Spacer(modifier = Modifier.height(12.dp))
        CheckProviderButton(check = cloudflareCheck, onCheck = { onCheckCloudflare(accountDraft, tokenDraft) })
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, CLOUDFLARE_SIGNUP_URL.toUri()))
                },
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, scheme.outlineVariant),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.cf_signup),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface
                    )
                }
            }
            Surface(
                onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, CLOUDFLARE_TOKENS_URL.toUri()))
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AxoraGradient)
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.get_cf_token),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

// Кнопка «Проверить» + строка результата: живой запрос к провайдеру в один тап.
@Composable
private fun CheckProviderButton(check: ProviderCheck, onCheck: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val checking = check is ProviderCheck.Checking
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(
            onClick = onCheck,
            enabled = !checking,
            shape = RoundedCornerShape(14.dp)
        ) {
            if (checking) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(stringResource(R.string.provider_check))
        }
        val status = providerCheckStatus(check)
        if (status != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = status.icon,
                    contentDescription = null,
                    tint = status.color(scheme),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = status.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = status.color(scheme)
                )
            }
        }
    }
}

private data class CheckStatus(
    val text: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val tone: Tone
) {
    enum class Tone { Ok, Warn, Error }

    @Composable
    fun color(scheme: ColorScheme): Color = when (tone) {
        Tone.Ok -> scheme.primary
        Tone.Warn -> scheme.tertiary
        Tone.Error -> scheme.error
    }
}

@Composable
private fun providerCheckStatus(check: ProviderCheck): CheckStatus? = when (check) {
    ProviderCheck.Idle, ProviderCheck.Checking -> null
    is ProviderCheck.Ok -> CheckStatus(
        text = stringResource(R.string.provider_check_ok, check.latencyMs.toInt()),
        icon = Icons.Rounded.CheckCircle,
        tone = CheckStatus.Tone.Ok
    )
    ProviderCheck.NoKeys -> CheckStatus(
        text = stringResource(R.string.provider_check_no_keys),
        icon = Icons.Rounded.WarningAmber,
        tone = CheckStatus.Tone.Warn
    )
    ProviderCheck.InvalidKey -> CheckStatus(
        text = stringResource(R.string.provider_check_invalid_key),
        icon = Icons.Rounded.CloudOff,
        tone = CheckStatus.Tone.Error
    )
    ProviderCheck.Forbidden -> CheckStatus(
        text = stringResource(R.string.provider_check_forbidden),
        icon = Icons.Rounded.CloudOff,
        tone = CheckStatus.Tone.Error
    )
    ProviderCheck.NotFound -> CheckStatus(
        text = stringResource(R.string.provider_check_not_found),
        icon = Icons.Rounded.WarningAmber,
        tone = CheckStatus.Tone.Error
    )
    ProviderCheck.Offline -> CheckStatus(
        text = stringResource(R.string.provider_check_network),
        icon = Icons.Rounded.CloudOff,
        tone = CheckStatus.Tone.Warn
    )
    is ProviderCheck.Failure -> CheckStatus(
        text = stringResource(R.string.provider_check_unknown, check.detail),
        icon = Icons.Rounded.WarningAmber,
        tone = CheckStatus.Tone.Error
    )
}