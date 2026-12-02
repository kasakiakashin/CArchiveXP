package com.local.carchivexp.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.local.carchivexp.BuildConfig
import com.local.carchivexp.data.settings.AccentPalette
import com.local.carchivexp.data.settings.Density
import com.local.carchivexp.data.settings.SettingsRepository
import com.local.carchivexp.data.settings.ThemeMode

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val settings by SettingsRepository.settings.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme

    Scaffold(
        containerColor = cs.surface,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.surface),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") } },
                title = { Text("Configurações") },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Section("Tema") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        ChoiceRow(
                            label = mode.label,
                            selected = settings.themeMode == mode,
                            onClick = { SettingsRepository.update { it.copy(themeMode = mode) } },
                        )
                    }
                }
            }

            Section("Cor de destaque") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(16.dp),
                ) {
                    AccentPalette.entries
                        .filter { it != AccentPalette.DYNAMIC || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S }
                        .forEach { p ->
                            Swatch(
                                palette = p,
                                selected = settings.palette == p,
                                onClick = { SettingsRepository.update { it.copy(palette = p) } },
                            )
                        }
                }
            }

            Section("Lista de arquivos") {
                Column(Modifier.padding(16.dp)) {
                    Text("Espaçamento", style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(10.dp))
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        Density.entries.forEachIndexed { i, d ->
                            SegmentedButton(
                                selected = settings.density == d,
                                onClick = { SettingsRepository.update { it.copy(density = d) } },
                                shape = SegmentedButtonDefaults.itemShape(i, Density.entries.size),
                            ) { Text(d.label) }
                        }
                    }
                }
                SwitchRow(
                    "Miniaturas de imagens", "Mostra uma prévia no lugar do ícone",
                    settings.showThumbnails,
                ) { v -> SettingsRepository.update { it.copy(showThumbnails = v) } }
                SwitchRow(
                    "Mostrar arquivos ocultos", "Itens que começam com \".\"",
                    settings.showHidden,
                ) { v -> SettingsRepository.update { it.copy(showHidden = v) } }
                SwitchRow("Pastas primeiro", null, settings.foldersFirst) { v ->
                    SettingsRepository.update { it.copy(foldersFirst = v) }
                }
            }

            Section("Sobre") {
                Column(Modifier.padding(16.dp)) {
                    Text("CArchiveXP", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Versão ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = cs.primary,
        modifier = Modifier.padding(start = 4.dp, top = 24.dp, bottom = 8.dp),
    )
    Surface(color = cs.surfaceContainer, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column { content() }
    }
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (selected) Icon(Icons.Filled.Check, null, tint = cs.primary)
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun Swatch(palette: AccentPalette, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.width(64.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (palette == AccentPalette.DYNAMIC) cs.primaryContainer else Color(palette.seed))
                .border(if (selected) 3.dp else 0.dp, if (selected) cs.onSurface else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            when {
                selected -> Icon(Icons.Filled.Check, null, tint = if (palette == AccentPalette.DYNAMIC) cs.onPrimaryContainer else Color.White)
                palette == AccentPalette.DYNAMIC -> Icon(Icons.Outlined.AutoAwesome, null, tint = cs.onPrimaryContainer)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            palette.label,
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}
