package com.local.carchivexp.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.local.carchivexp.data.vfs.ConflictMode
import com.local.carchivexp.data.vfs.FileDetails
import com.local.carchivexp.ui.plural

@Composable
fun NameInputDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val selEnd = initial.lastIndexOf('.').takeIf { it > 0 } ?: initial.length
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, selEnd))) }
    val focus = remember { FocusRequester() }
    val valid = value.text.isNotBlank() && !value.text.contains('/')
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                label = { Text("Nome") },
                isError = value.text.contains('/'),
                supportingText = if (value.text.contains('/')) ({ Text("O nome não pode conter \"/\"") }) else null,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (valid) onConfirm(value.text) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            LaunchedEffect(Unit) { focus.requestFocus() }
        },
        confirmButton = {
            Button(enabled = valid, onClick = { onConfirm(value.text) }) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
fun ConfirmDeleteDialog(names: List<String>, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (names.size == 1) "Excluir \"${names.first()}\"?" else "Excluir ${names.size} itens?")
        },
        text = {
            Column {
                if (names.size > 1) {
                    Text(
                        names.take(5).joinToString("\n") + (if (names.size > 5) "\n… e mais ${names.size - 5}" else ""),
                        color = cs.onSurfaceVariant,
                    )
                    Spacer(Modifier.size(12.dp))
                }
                Text("Isso não pode ser desfeito.", color = cs.onSurfaceVariant)
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError),
            ) { Text("Excluir") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
fun ConflictDialog(names: List<String>, onChoose: (ConflictMode) -> Unit, onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Já existe no destino") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    if (names.size == 1) "\"${names.first()}\" já existe nesta pasta. O que fazer?"
                    else "${names.size} itens já existem nesta pasta:\n" +
                        names.take(4).joinToString("\n") + if (names.size > 4) "\n…" else "",
                    color = cs.onSurfaceVariant,
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onChoose(ConflictMode.KEEP_BOTH) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Manter ambos (renomear cópia)")
                    }
                    OutlinedButton(onClick = { onChoose(ConflictMode.OVERWRITE) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Substituir")
                    }
                    OutlinedButton(onClick = { onChoose(ConflictMode.SKIP) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Pular existentes")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
fun PropertiesDialog(path: String, details: FileDetails?, error: String?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(details?.entry?.name ?: "Propriedades") },
        text = {
            when {
                error != null -> Text(error, color = cs.error)
                details == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Calculando…", color = cs.onSurfaceVariant)
                }
                else -> SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val e = details.entry
                        Prop("Local", path, mono = true)
                        HorizontalDivider(color = cs.outlineVariant)
                        Prop("Tipo", if (e.isDirectory) "Pasta" else (e.name.substringAfterLast('.', "").uppercase().ifEmpty { "Arquivo" }))
                        Prop(
                            "Tamanho",
                            formatSize(details.totalSize) + (if (details.truncated) "+" else "") +
                                "  (${"%,d".format(details.totalSize).replace(',', '.')} bytes)"
                        )
                        if (e.isDirectory) {
                            Prop(
                                "Conteúdo",
                                "${plural(details.fileCount, "arquivo", "arquivos")}, ${plural(details.folderCount, "pasta", "pastas")}"
                            )
                        }
                        Prop("Modificado", formatDateLong(ctx, e.lastModified))
                        Prop("Permissões", e.permissions, mono = true)
                        Prop("Acesso via", if (details.backend == "Shizuku") "Shizuku (privilegiado)" else "Armazenamento comum")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } },
    )
}

@Composable
private fun Prop(label: String, value: String, mono: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium.let { if (mono) it.copy(fontFamily = FontFamily.Monospace) else it },
            color = cs.onSurface,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
