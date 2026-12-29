package com.myair.manager.ui.wifi

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myair.manager.domain.model.WifiBandConfig
import com.myair.manager.domain.model.WifiBandType
import com.myair.manager.domain.model.WifiOption
import com.myair.manager.domain.model.WifiOptions
import com.myair.manager.ui.common.Formatters
import com.myair.manager.ui.common.ModernCard
import com.myair.manager.ui.common.SectionHeader
import com.myair.manager.ui.theme.CyanAccent
import com.myair.manager.ui.theme.StatusConnected
import com.myair.manager.ui.theme.StatusFair
import com.myair.manager.ui.theme.TealPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WifiManagementScreen(
    viewModel: WifiManagementViewModel,
    onBack: () -> Unit,
    onSessionExpired: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var passwordVisible by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.sessionExpired) {
        if (state.sessionExpired) onSessionExpired()
    }

    state.pendingConfirmBand?.let { band ->
        val original = if (band == WifiBandType.BAND_24G) state.original24 else state.original5
        val draft = if (band == WifiBandType.BAND_24G) state.draft24 else state.draft5
        ConfirmWifiSaveDialog(
            band = band,
            original = original,
            updated = draft,
            onConfirm = viewModel::confirmAndSave,
            onDismiss = viewModel::dismissSaveConfirmation
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
    ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            ),
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Kembali"
                    )
                }
            },
            title = {
                Column {
                    Text(
                        text = "Wi-Fi Management",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Pengaturan 2.4 GHz & 5 GHz • ZTE MC8501",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            actions = {
                IconButton(
                    onClick = viewModel::loadConfig,
                    enabled = !state.isLoading && !state.isSaving
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(imageVector = Icons.Rounded.Refresh, contentDescription = "Muat ulang")
                    }
                }
            }
        )

        if (state.isLoading && !state.original24.isAvailable && !state.original5.isAvailable) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = TealPrimary)
                    Text(
                        text = "Membaca konfigurasi Wi-Fi dari modem...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Segmented Band Switcher (2.4 GHz vs 5 GHz)
            item {
                BandSelectorTabs(
                    selectedBand = state.selectedBand,
                    band24Enabled = state.draft24.enabled,
                    band5Enabled = state.draft5.enabled,
                    onSelectBand = {
                        passwordVisible = false
                        viewModel.selectBand(it)
                    }
                )
            }

            // Status / Disconnect / Error Banners
            item {
                AnimatedVisibility(visible = state.statusMessage != null) {
                    val accent = if (state.disconnectedWarning) StatusFair else StatusConnected
                    Surface(
                        color = accent.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (state.disconnectedWarning) {
                                    Icons.Rounded.Warning
                                } else {
                                    Icons.Rounded.CheckCircle
                                },
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = state.statusMessage.orEmpty(),
                                color = accent,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            item {
                AnimatedVisibility(visible = state.errorMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.errorMessage.orEmpty(),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            val draft = state.activeDraft
            if (!draft.isAvailable) {
                item {
                    ModernCard {
                        Text(
                            text = "Pengaturan Wi-Fi ${draft.bandType.label} tidak tersedia pada firmware modem ini.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                // 1. Basic Wi-Fi Settings Card
                item {
                    BasicWifiSettingsCard(
                        config = draft,
                        passwordVisible = passwordVisible,
                        onTogglePasswordVisible = { passwordVisible = !passwordVisible },
                        onToggleEnabled = { enabled ->
                            viewModel.updateActiveDraft { it.copy(enabled = enabled) }
                        },
                        onSsidChange = { ssid ->
                            viewModel.updateActiveDraft { it.copy(ssid = ssid) }
                        },
                        onPasswordChange = { pwd ->
                            viewModel.updateActiveDraft { it.copy(password = pwd) }
                        },
                        onToggleHidden = { hidden ->
                            viewModel.updateActiveDraft { it.copy(hidden = hidden) }
                        }
                    )
                }

                // 2. Advanced Wi-Fi Settings Card
                item {
                    AdvancedWifiSettingsCard(
                        config = draft,
                        onChannelChange = { ch ->
                            viewModel.updateActiveDraft { it.copy(channel = ch) }
                        },
                        onBandwidthChange = { bw ->
                            viewModel.updateActiveDraft { it.copy(htmode = bw) }
                        },
                        onModeChange = { mode ->
                            viewModel.updateActiveDraft { it.copy(hwmode = mode) }
                        },
                        onTxPowerChange = { power ->
                            viewModel.updateActiveDraft { it.copy(txPowerPercent = power) }
                        }
                    )
                }

                // 3. Action Buttons
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = viewModel::requestSaveConfirmation,
                            enabled = !state.isSaving && state.hasChangesOnActiveBand,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TealPrimary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                        ) {
                            if (state.isSaving) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Menerapkan ke Modem...")
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Save,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Simpan Pengaturan ${draft.bandType.label}")
                            }
                        }

                        if (state.hasChangesOnActiveBand && !state.isSaving) {
                            OutlinedButton(
                                onClick = viewModel::resetActiveDraft,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Batalkan Perubahan")
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun BandSelectorTabs(
    selectedBand: WifiBandType,
    band24Enabled: Boolean,
    band5Enabled: Boolean,
    onSelectBand: (WifiBandType) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                WifiBandType.BAND_24G to band24Enabled,
                WifiBandType.BAND_5G to band5Enabled
            ).forEach { (band, isOn) ->
                val selected = selectedBand == band
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                        )
                        .clickable { onSelectBand(band) }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Wifi,
                            contentDescription = null,
                            tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = band.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isOn) "• ON" else "• OFF",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) {
                                Color.White.copy(alpha = 0.85f)
                            } else if (isOn) {
                                StatusConnected
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BasicWifiSettingsCard(
    config: WifiBandConfig,
    passwordVisible: Boolean,
    onTogglePasswordVisible: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSsidChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onToggleHidden: (Boolean) -> Unit
) {
    val isOpen = config.encryption.equals("none", ignoreCase = true)

    ModernCard {
        SectionHeader(
            icon = Icons.Rounded.Wifi,
            title = "Pengaturan Wi-Fi ${config.bandType.label}",
            subtitle = "Keamanan: ${WifiOptions.formatAuthMode(config.encryption)}",
            trailing = {
                Switch(
                    checked = config.enabled,
                    onCheckedChange = onToggleEnabled
                )
            }
        )

        OutlinedTextField(
            value = config.ssid,
            onValueChange = onSsidChange,
            label = { Text("Nama Wi-Fi (SSID) ${config.bandType.label}") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        if (!isOpen) {
            OutlinedTextField(
                value = config.password,
                onValueChange = onPasswordChange,
                label = { Text("Password Wi-Fi ${config.bandType.label}") },
                placeholder = {
                    if (!config.passwordReadable) {
                        Text("Masukkan password baru (8–63 karakter)")
                    }
                },
                supportingText = {
                    Text(
                        if (config.passwordReadable) {
                            "Minimal 8 karakter, maksimal 63 karakter."
                        } else {
                            "Password lama terenkripsi dan tidak terbaca; isi jika ingin mengganti."
                        }
                    )
                },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = onTogglePasswordVisible) {
                        Icon(
                            imageVector = if (passwordVisible) {
                                Icons.Rounded.VisibilityOff
                            } else {
                                Icons.Rounded.Visibility
                            },
                            contentDescription = if (passwordVisible) {
                                "Sembunyikan password"
                            } else {
                                "Tampilkan password"
                            }
                        )
                    }
                },
                visualTransformation = if (passwordVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Text(
                text = "Jaringan ini menggunakan keamanan Terbuka (tanpa password).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Sembunyikan SSID",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Nama Wi-Fi tidak disiarkan ke perangkat sekitar",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = config.hidden,
                onCheckedChange = onToggleHidden
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdvancedWifiSettingsCard(
    config: WifiBandConfig,
    onChannelChange: (String) -> Unit,
    onBandwidthChange: (String) -> Unit,
    onModeChange: (String) -> Unit,
    onTxPowerChange: (String) -> Unit
) {
    val channelOptions = WifiOptions.channelOptionsFor(config.bandType, config.channel)
    val bandwidthOptions = WifiOptions.bandwidthOptionsFor(config.bandType, config.htmode, config.hwmode)
    val modeOptions = WifiOptions.modeOptionsFor(config.bandType)

    ModernCard {
        SectionHeader(
            icon = Icons.Rounded.Tune,
            title = "Pengaturan Lanjutan (${config.bandType.label})",
            subtitle = "Channel, Bandwidth, Mode Wi-Fi & Transmit Power"
        )

        // Channel Selection (Auto + Manual)
        if (config.channel != null) {
            WifiDropdownField(
                label = "Channel Wi-Fi",
                selectedValue = config.channel,
                options = channelOptions,
                onSelect = onChannelChange
            )
        } else {
            UnavailableSettingRow("Channel Wi-Fi")
        }

        // Bandwidth / Channel Width
        if (config.htmode != null && bandwidthOptions.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Bandwidth / Channel Width",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    bandwidthOptions.forEach { option ->
                        FilterChip(
                            selected = config.htmode.equals(option.value, ignoreCase = true),
                            onClick = { onBandwidthChange(option.value) },
                            label = { Text(option.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }
        } else {
            UnavailableSettingRow("Bandwidth / Channel Width")
        }

        // Wi-Fi Mode
        if (config.hwmode != null) {
            val mergedModes = if (modeOptions.any { it.value.equals(config.hwmode, ignoreCase = true) }) {
                modeOptions
            } else {
                modeOptions + WifiOption(config.hwmode, config.hwmode)
            }
            WifiDropdownField(
                label = "Mode Wi-Fi",
                selectedValue = config.hwmode,
                options = mergedModes,
                onSelect = onModeChange
            )
        } else {
            UnavailableSettingRow("Mode Wi-Fi")
        }

        // Transmit Power
        if (config.txPowerPercent != null) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Transmit Power",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WifiOptions.TX_POWER_OPTIONS.forEach { option ->
                        FilterChip(
                            selected = config.txPowerPercent == option.value,
                            onClick = { onTxPowerChange(option.value) },
                            label = { Text(option.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }
        } else {
            UnavailableSettingRow("Transmit Power")
        }

        if (config.maxAssoc != null || !config.country.isNullOrBlank()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Maks. Klien: ${config.maxAssoc ?: Formatters.UNAVAILABLE}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Region: ${config.country ?: Formatters.UNAVAILABLE}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WifiDropdownField(
    label: String,
    selectedValue: String,
    options: List<WifiOption>,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.firstOrNull { it.value.equals(selectedValue, ignoreCase = true) }?.label
        ?: selectedValue

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded }
    ) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    onClick = {
                        onSelect(option.value)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun UnavailableSettingRow(label: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = Formatters.UNAVAILABLE,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ConfirmWifiSaveDialog(
    band: WifiBandType,
    original: WifiBandConfig,
    updated: WifiBandConfig,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val mayDisconnect = original.ssid != updated.ssid ||
        original.password != updated.password ||
        (original.enabled && !updated.enabled) ||
        original.channel != updated.channel ||
        original.htmode != updated.htmode

    val message = buildString {
        append("Perubahan pengaturan Wi-Fi ${band.label} akan langsung diterapkan ke modem ZTE MC8501.")
        if (mayDisconnect) {
            append("\n\nPerhatian: Koneksi Wi-Fi perangkat Anda kemungkinan akan terputus sementara. Setelah selesai, sambungkan kembali ke SSID \"${updated.ssid}\".")
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Terapkan Pengaturan Wi-Fi?", fontWeight = FontWeight.Bold) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text("Ya, Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
