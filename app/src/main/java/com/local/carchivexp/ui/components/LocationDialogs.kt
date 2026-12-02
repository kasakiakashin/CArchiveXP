package com.local.carchivexp.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.FolderShared
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.local.carchivexp.data.locations.LocationType
import com.local.carchivexp.data.locations.StorageLocation

@Composable
fun AddLocationDialog(onSaf: () -> Unit, onWebDav: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adicionar local") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OptionCard(
                    icon = Icons.Outlined.FolderShared,
                    title = "Pasta de outro app ou dispositivo",
                    subtitle = "Cartão SD, pendrive e apps que liberam pastas (OneDrive, Nextcloud, Termux…). " +
                        "O Google Drive não libera pastas por este caminho.",
                    onClick = onSaf,
                )
                OptionCard(
                    icon = Icons.Outlined.Cloud,
                    title = "Servidor WebDAV",
                    subtitle = "Nextcloud, ownCloud, pCloud, Koofr, NAS ou PC na rede.",
                    onClick = onWebDav,
                )
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun OptionCard(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Icon(icon, null, tint = cs.primary)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.size(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun WebDavDialog(
    testing: Boolean,
    error: String?,
    onSave: (name: String, url: String, user: String, password: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var name by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    var user by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    val insecure = url.trim().startsWith("http://")

    AlertDialog(
        onDismissRequest = { if (!testing) onDismiss() },
        title = { Text("Servidor WebDAV") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Field("Nome (opcional)", name, enabled = !testing) { name = it }
                Field(
                    "Endereço", url, enabled = !testing, keyboard = KeyboardType.Uri,
                    hint = "ex.: https://nuvem.exemplo.com",
                ) { url = it }
                Field("Usuário", user, enabled = !testing) { user = it }
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Senha ou senha de app") },
                    singleLine = true,
                    enabled = !testing,
                    shape = RoundedCornerShape(12.dp),
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                if (showPassword) "Ocultar senha" else "Mostrar senha",
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "No Nextcloud basta o endereço do servidor; o caminho do WebDAV é encontrado sozinho. " +
                        "A senha fica guardada criptografada no aparelho.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                if (insecure) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Warning, null, tint = cs.error, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "http:// envia a senha sem criptografia. Use só na sua rede local.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.error,
                        )
                    }
                }
                if (error != null) {
                    Surface(color = cs.errorContainer, shape = RoundedCornerShape(12.dp)) {
                        Text(
                            error,
                            color = cs.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !testing && url.isNotBlank(),
                onClick = { onSave(name, url, user, password) },
            ) {
                if (testing) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = cs.onPrimary)
                    Spacer(Modifier.width(10.dp))
                    Text("Conectando…")
                } else Text("Conectar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun Field(
    label: String,
    value: String,
    enabled: Boolean,
    keyboard: KeyboardType = KeyboardType.Text,
    hint: String? = null,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = hint?.let { { Text(it) } },
        singleLine = true,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun ConfirmRemoveLocationDialog(location: StorageLocation, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remover \"${location.name}\"?") },
        text = {
            Text(
                if (location.type == LocationType.WEBDAV)
                    "O app esquece o endereço e a senha. Os arquivos no servidor não são apagados."
                else "O app perde o acesso a essa pasta. Os arquivos não são apagados.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = { Button(onClick = onConfirm) { Text("Remover") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
