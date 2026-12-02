package com.local.carchivexp.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.local.carchivexp.BuildConfig
import androidx.compose.material.icons.outlined.AddLink
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.FolderShared
import androidx.compose.material.icons.outlined.LinkOff
import com.local.carchivexp.data.locations.LocationType
import com.local.carchivexp.data.locations.StorageLocation
import com.local.carchivexp.data.shizuku.ShizukuState
import com.local.carchivexp.data.vfs.VfsPaths
import com.local.carchivexp.data.vfs.VfsRouter
import com.local.carchivexp.ui.BrowserTab
import com.local.carchivexp.ui.StorageInfo
import com.local.carchivexp.ui.theme.StatusColors

private data class Place(val label: String, val path: String, val icon: ImageVector)

private val places = listOf(
    Place("Downloads", "${VfsRouter.ROOT}/Download", Icons.Outlined.Download),
    Place("Câmera", "${VfsRouter.ROOT}/DCIM", Icons.Outlined.CameraAlt),
    Place("Imagens", "${VfsRouter.ROOT}/Pictures", Icons.Outlined.Image),
    Place("Documentos", "${VfsRouter.ROOT}/Documents", Icons.Outlined.Description),
)

private val protectedPlaces = listOf(
    Place("Android/data", "${VfsRouter.ROOT}/Android/data", Icons.Outlined.FolderSpecial),
    Place("Android/obb", "${VfsRouter.ROOT}/Android/obb", Icons.Outlined.SportsEsports),
)

@Composable
fun AppDrawer(
    currentPath: String,
    storage: StorageInfo?,
    tabs: List<BrowserTab>,
    activeTab: Int,
    allFilesAccess: Boolean,
    shizuku: ShizukuState,
    locations: List<StorageLocation>,
    onOpenLocation: (StorageLocation) -> Unit,
    onAddLocation: () -> Unit,
    onRemoveLocation: (StorageLocation) -> Unit,
    onOpen: (String) -> Unit,
    onSelectTab: (Int) -> Unit,
    onCloseTab: (Int) -> Unit,
    onNewTab: () -> Unit,
    onAccessClick: () -> Unit,
    onShizukuClick: () -> Unit,
    onSettings: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    ModalDrawerSheet(drawerContainerColor = cs.surfaceContainerLow) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
        ) {
            Row(Modifier.padding(start = 16.dp, top = 24.dp, bottom = 16.dp), verticalAlignment = Alignment.Bottom) {
                Text("CArchiveXP", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.size(8.dp))
                Text(
                    "v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 3.dp),
                )
            }

            // Armazenamento interno com barra de uso
            NavigationDrawerItem(
                icon = { Icon(Icons.Outlined.Storage, null) },
                label = {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Text("Armazenamento interno")
                        if (storage != null) {
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { storage.fraction },
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                strokeCap = StrokeCap.Round,
                                trackColor = cs.outline.copy(alpha = 0.35f),
                                gapSize = 0.dp,
                                drawStopIndicator = {},
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "${formatSize(storage.free)} livres de ${formatSize(storage.total)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }
                },
                selected = currentPath == VfsRouter.ROOT,
                onClick = { onOpen(VfsRouter.ROOT) },
            )
            places.forEach { p ->
                NavigationDrawerItem(
                    icon = { Icon(p.icon, null) },
                    label = { Text(p.label) },
                    selected = currentPath == p.path,
                    onClick = { onOpen(p.path) },
                )
            }

            SectionTitle("Pastas protegidas")
            protectedPlaces.forEach { p ->
                NavigationDrawerItem(
                    icon = { Icon(p.icon, null) },
                    label = { Text(p.label) },
                    badge = {
                        if (shizuku != ShizukuState.READY) {
                            Text("Shizuku", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        }
                    },
                    selected = currentPath == p.path,
                    onClick = { onOpen(p.path) },
                )
            }

            SectionTitle("Nuvem e outros locais")
            locations.forEach { loc ->
                val path = VfsPaths.virtualRoot(if (loc.type == LocationType.SAF) VfsPaths.SAF else VfsPaths.DAV, loc.id)
                NavigationDrawerItem(
                    icon = { Icon(if (loc.type == LocationType.WEBDAV) Icons.Outlined.Cloud else Icons.Outlined.FolderShared, null) },
                    label = {
                        Column {
                            Text(loc.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (loc.type == LocationType.WEBDAV) "WebDAV" else "Pasta de outro app",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                    },
                    badge = {
                        IconButton(onClick = { onRemoveLocation(loc) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Outlined.LinkOff, "Remover local", modifier = Modifier.size(18.dp))
                        }
                    },
                    selected = currentPath == path || currentPath.startsWith("$path/"),
                    onClick = { onOpenLocation(loc) },
                )
            }
            NavigationDrawerItem(
                icon = { Icon(Icons.Outlined.AddLink, null) },
                label = { Text("Adicionar local") },
                selected = false,
                onClick = onAddLocation,
            )

            SectionTitle("Abas")
            tabs.forEachIndexed { index, tab ->
                NavigationDrawerItem(
                    icon = { Icon(Icons.Outlined.Folder, null) },
                    label = { Text(tab.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    badge = {
                        if (tabs.size > 1) {
                            IconButton(onClick = { onCloseTab(index) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Filled.Close, "Fechar aba", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    selected = index == activeTab,
                    onClick = { onSelectTab(index) },
                )
            }
            NavigationDrawerItem(
                icon = { Icon(Icons.Filled.Add, null) },
                label = { Text("Nova aba") },
                selected = false,
                onClick = onNewTab,
            )

            SectionTitle("Permissões")
            NavigationDrawerItem(
                icon = { Icon(Icons.Outlined.Badge, null) },
                label = { Text("Acesso a todos os arquivos") },
                badge = { StatusText(if (allFilesAccess) "Ativo" else "Permitir", if (allFilesAccess) StatusColors.Ok else cs.error) },
                selected = false,
                onClick = onAccessClick,
            )
            NavigationDrawerItem(
                icon = { Icon(Icons.Outlined.Shield, null) },
                label = { Text("Shizuku") },
                badge = {
                    when (shizuku) {
                        ShizukuState.READY -> StatusText("Conectado", StatusColors.Ok)
                        ShizukuState.CONNECTING -> StatusText("Conectando", StatusColors.Warn)
                        ShizukuState.NO_PERMISSION -> StatusText("Autorizar", StatusColors.Warn)
                        ShizukuState.NOT_INSTALLED -> StatusText("Desligado", cs.onSurfaceVariant)
                    }
                },
                selected = false,
                onClick = onShizukuClick,
            )

            HorizontalDivider(Modifier.padding(vertical = 12.dp, horizontal = 16.dp), color = cs.outlineVariant)
            NavigationDrawerItem(
                icon = { Icon(Icons.Outlined.Settings, null) },
                label = { Text("Configurações e temas") },
                selected = false,
                onClick = onSettings,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp),
    )
}

@Composable
private fun StatusText(text: String, color: Color) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = color)
}
