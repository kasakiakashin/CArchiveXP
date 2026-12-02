package com.local.carchivexp.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.local.carchivexp.data.settings.AppSettings
import com.local.carchivexp.data.settings.Density
import com.local.carchivexp.data.settings.SettingsRepository
import com.local.carchivexp.data.settings.SortKey
import com.local.carchivexp.data.shizuku.ShizukuState
import com.local.carchivexp.data.vfs.VfsPaths
import com.local.carchivexp.data.vfs.VfsRouter
import com.local.carchivexp.ui.components.AppDrawer
import com.local.carchivexp.ui.components.ConfirmDeleteDialog
import com.local.carchivexp.ui.components.ConflictDialog
import com.local.carchivexp.ui.components.FileRow
import com.local.carchivexp.ui.components.NameInputDialog
import com.local.carchivexp.ui.components.PropertiesDialog
import kotlinx.coroutines.launch
import com.local.carchivexp.ui.components.AddLocationDialog
import com.local.carchivexp.ui.components.ConfirmRemoveLocationDialog
import com.local.carchivexp.ui.components.WebDavDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    viewModel: BrowserViewModel,
    onRequestAllFilesAccess: () -> Unit,
    onOpenFile: (String) -> Unit,
    onOpenUri: (android.net.Uri, String) -> Unit,
    onPickSafFolder: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val shizuku by viewModel.shizukuState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val locations by viewModel.locations.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        viewModel.events.collect { e ->
            when (e) {
                is UiEvent.Message -> snackbar.showSnackbar(e.text)
                is UiEvent.OpenFile -> onOpenFile(e.path)
                is UiEvent.OpenUri -> onOpenUri(e.uri, e.name)
                UiEvent.PickSafFolder -> onPickSafFolder()
            }
        }
    }

    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }
    val canGoBack = state.dialog != DialogState.None || state.selectionMode || viewModel.canGoUp()
    BackHandler(enabled = !drawerState.isOpen && canGoBack) { viewModel.goBack() }

    fun closeDrawerThen(action: () -> Unit) {
        action()
        scope.launch { drawerState.close() }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = drawerState.isOpen || !state.selectionMode,
        drawerContent = {
            AppDrawer(
                currentPath = state.currentPath,
                storage = state.storage,
                tabs = state.tabs,
                activeTab = state.activeTab,
                allFilesAccess = state.allFilesAccess,
                shizuku = shizuku,
                locations = locations,
                onOpenLocation = { closeDrawerThen { viewModel.openLocation(it) } },
                onAddLocation = { closeDrawerThen(viewModel::requestAddLocation) },
                onRemoveLocation = viewModel::requestRemoveLocation,
                onOpen = { closeDrawerThen { viewModel.navigateTo(it) } },
                onSelectTab = { closeDrawerThen { viewModel.selectTab(it) } },
                onCloseTab = viewModel::closeTab,
                onNewTab = { closeDrawerThen { viewModel.newTab() } },
                onAccessClick = { closeDrawerThen { if (!state.allFilesAccess) onRequestAllFilesAccess() } },
                onShizukuClick = viewModel::onShizukuClick,
                onSettings = { closeDrawerThen(onOpenSettings) },
            )
        },
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                Column {
                    if (state.selectionMode) {
                        SelectionTopBar(
                            count = state.selection.size,
                            onClose = viewModel::clearSelection,
                            onSelectAll = viewModel::selectAll,
                        )
                    } else {
                        BrowserTopBar(
                            title = folderTitle(state.currentPath),
                            subtitle = if (state.loading && state.entries.isEmpty()) "Carregando…"
                            else plural(state.entries.size, "item", "itens"),
                            settings = settings,
                            onMenu = { scope.launch { drawerState.open() } },
                            onNewTab = { viewModel.newTab() },
                            onRefresh = viewModel::refresh,
                            onProperties = { viewModel.showProperties(state.currentPath) },
                        )
                    }
                    if (state.currentPath != VfsRouter.ROOT && !VfsPaths.isLocationRoot(state.currentPath)) {
                        Breadcrumbs(path = state.currentPath, onOpen = viewModel::navigateTo)
                    }
                    if (state.tabs.size > 1) {
                        TabStrip(state, viewModel::selectTab, viewModel::closeTab)
                    }
                    Box(Modifier.fillMaxWidth().height(2.dp)) {
                        if (state.busy != null || (state.loading && state.entries.isNotEmpty())) {
                            LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
                        }
                    }
                }
            },
            bottomBar = {
                AnimatedVisibility(state.selectionMode, enter = fadeIn(), exit = fadeOut()) {
                    SelectionBottomBar(
                        single = state.selection.size == 1,
                        onCopy = viewModel::copySelection,
                        onMove = viewModel::cutSelection,
                        onRename = viewModel::requestRename,
                        onDelete = viewModel::requestDelete,
                        onProperties = viewModel::showSelectionProperties,
                    )
                }
            },
            floatingActionButton = {
                if (!state.selectionMode) {
                    val clip = state.clipboard
                    if (clip != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SmallFloatingActionButton(
                                onClick = viewModel::clearClipboard,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            ) { Icon(Icons.Filled.Close, "Cancelar") }
                            Spacer(Modifier.width(12.dp))
                            ExtendedFloatingActionButton(
                                onClick = viewModel::paste,
                                icon = { Icon(if (clip.move) Icons.Filled.ContentCut else Icons.Filled.ContentPaste, null) },
                                text = { Text("Colar aqui (${clip.paths.size})") },
                            )
                        }
                    } else {
                        FloatingActionButton(onClick = viewModel::requestNewFolder) {
                            Icon(Icons.Filled.CreateNewFolder, "Nova pasta")
                        }
                    }
                }
            },
        ) { padding ->
            PullToRefreshBox(
                isRefreshing = false,
                onRefresh = viewModel::refresh,
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                Column(Modifier.fillMaxSize()) {
                    if (!state.allFilesAccess) {
                        Banner(
                            icon = Icons.Outlined.Lock,
                            text = "Permita o acesso a todos os arquivos para ver e gerenciar tudo.",
                            action = "Permitir",
                            onAction = onRequestAllFilesAccess,
                        )
                    }
                    state.busy?.let { BusyLine(it) }
                    Box(Modifier.weight(1f)) {
                        when {
                            state.error != null -> {
                                val needsShizuku = VfsRouter.isRestricted(state.currentPath) && shizuku != ShizukuState.READY
                                EmptyState(
                                    icon = if (needsShizuku) Icons.Outlined.Lock else Icons.Outlined.FolderOff,
                                    text = state.error!!,
                                    action = if (needsShizuku) "Conectar Shizuku" else "Tentar de novo",
                                    onAction = if (needsShizuku) viewModel::onShizukuClick else viewModel::refresh,
                                )
                            }
                            state.entries.isEmpty() && !state.loading ->
                                EmptyState(Icons.Outlined.FolderOff, "Esta pasta está vazia")
                            else -> FileList(state, settings, viewModel)
                        }
                    }
                }
            }
        }
    }

    Dialogs(state, viewModel)
}

@Composable
private fun FileList(state: BrowserUiState, settings: AppSettings, vm: BrowserViewModel) {
    val listState = rememberLazyListState()
    LaunchedEffect(state.currentPath, state.activeTab) { listState.scrollToItem(0) }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 112.dp),
    ) {
        items(state.entries, key = { it.path }) { entry ->
            FileRow(
                entry = entry,
                selected = entry.path in state.selection,
                compact = settings.density == Density.COMPACT,
                showThumbnail = settings.showThumbnails,
                onClick = { vm.open(entry) },
                onLongClick = { vm.toggleSelection(entry.path) },
            )
        }
    }
}

@Composable
private fun Dialogs(state: BrowserUiState, vm: BrowserViewModel) {
    when (val d = state.dialog) {
        DialogState.None -> Unit
        DialogState.NewFolder -> NameInputDialog(
            title = "Nova pasta", initial = "Nova pasta", confirmLabel = "Criar",
            onConfirm = vm::createFolder, onDismiss = vm::dismissDialog,
        )
        is DialogState.Rename -> NameInputDialog(
            title = "Renomear", initial = d.entry.name, confirmLabel = "Renomear",
            onConfirm = { vm.rename(d.entry, it) }, onDismiss = vm::dismissDialog,
        )
        is DialogState.ConfirmDelete -> ConfirmDeleteDialog(
            names = d.paths.map { VfsPaths.name(it) },
            onConfirm = { vm.confirmDelete(d.paths) }, onDismiss = vm::dismissDialog,
        )
        is DialogState.Properties -> PropertiesDialog(d.path, d.details, d.error, vm::dismissDialog)
        is DialogState.Conflict -> ConflictDialog(d.names, vm::resolveConflict, vm::dismissDialog)
        DialogState.AddLocation -> AddLocationDialog(
            onSaf = vm::chooseSafLocation, onWebDav = vm::chooseWebDavLocation, onDismiss = vm::dismissDialog,
        )
        is DialogState.WebDav -> WebDavDialog(
            testing = d.testing, error = d.error, onSave = vm::saveWebDav, onDismiss = vm::dismissDialog,
        )
        is DialogState.ConfirmRemoveLocation -> ConfirmRemoveLocationDialog(
            d.location, onConfirm = { vm.removeLocation(d.location) }, onDismiss = vm::dismissDialog,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrowserTopBar(
    title: String,
    subtitle: String,
    settings: AppSettings,
    onMenu: () -> Unit,
    onNewTab: () -> Unit,
    onRefresh: () -> Unit,
    onProperties: () -> Unit,
) {
    var sortOpen by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
        navigationIcon = { IconButton(onClick = onMenu) { Icon(Icons.Filled.Menu, "Menu") } },
        title = {
            Column {
                Text(
                    title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                )
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        actions = {
            Box {
                IconButton(onClick = { sortOpen = true }) { Icon(Icons.AutoMirrored.Filled.Sort, "Ordenar") }
                DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                    Text(
                        "Ordenar por",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    SortKey.entries.forEach { key ->
                        DropdownMenuItem(
                            text = { Text(key.label) },
                            leadingIcon = { RadioButton(selected = settings.sortKey == key, onClick = null) },
                            onClick = { SettingsRepository.update { it.copy(sortKey = key) }; sortOpen = false },
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Ordem decrescente") },
                        leadingIcon = { Checkbox(checked = !settings.ascending, onCheckedChange = null) },
                        onClick = { SettingsRepository.update { it.copy(ascending = !it.ascending) } },
                    )
                    DropdownMenuItem(
                        text = { Text("Pastas primeiro") },
                        leadingIcon = { Checkbox(checked = settings.foldersFirst, onCheckedChange = null) },
                        onClick = { SettingsRepository.update { it.copy(foldersFirst = !it.foldersFirst) } },
                    )
                }
            }
            Box {
                IconButton(onClick = { moreOpen = true }) { Icon(Icons.Filled.MoreVert, "Mais opções") }
                DropdownMenu(expanded = moreOpen, onDismissRequest = { moreOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Abrir em nova aba") },
                        leadingIcon = { Icon(Icons.Outlined.Tab, null) },
                        onClick = { onNewTab(); moreOpen = false },
                    )
                    DropdownMenuItem(
                        text = { Text(if (settings.showHidden) "Esconder ocultos" else "Mostrar ocultos") },
                        leadingIcon = {
                            Icon(if (settings.showHidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, null)
                        },
                        onClick = { SettingsRepository.update { it.copy(showHidden = !it.showHidden) }; moreOpen = false },
                    )
                    DropdownMenuItem(
                        text = { Text("Atualizar") },
                        leadingIcon = { Icon(Icons.Outlined.Refresh, null) },
                        onClick = { onRefresh(); moreOpen = false },
                    )
                    DropdownMenuItem(
                        text = { Text("Propriedades da pasta") },
                        leadingIcon = { Icon(Icons.Outlined.Info, null) },
                        onClick = { onProperties(); moreOpen = false },
                    )
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionTopBar(count: Int, onClose: () -> Unit, onSelectAll: () -> Unit) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Cancelar seleção") } },
        title = { Text(if (count == 1) "1 selecionado" else "$count selecionados") },
        actions = { IconButton(onClick = onSelectAll) { Icon(Icons.Filled.SelectAll, "Selecionar tudo") } },
    )
}

@Composable
private fun SelectionBottomBar(
    single: Boolean,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onProperties: () -> Unit,
) {
    BottomAppBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            BarAction(Icons.Filled.ContentCopy, "Copiar", onClick = onCopy)
            BarAction(Icons.Filled.ContentCut, "Recortar", onClick = onMove)
            BarAction(Icons.Outlined.DriveFileRenameOutline, "Renomear", enabled = single, onClick = onRename)
            BarAction(Icons.Outlined.Delete, "Excluir", onClick = onDelete)
            BarAction(Icons.Outlined.Info, "Detalhes", enabled = single, onClick = onProperties)
        }
    }
}

@Composable
private fun BarAction(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val color = if (enabled) cs.onSurface else cs.onSurface.copy(alpha = 0.35f)
    Column(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = color)
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

@Composable
private fun Breadcrumbs(path: String, onOpen: (String) -> Unit) {
    val crumbs = remember(path) { buildCrumbs(path) }
    val listState = rememberLazyListState()
    LaunchedEffect(path) { if (crumbs.isNotEmpty()) listState.animateScrollToItem(crumbs.lastIndex) }
    val cs = MaterialTheme.colorScheme
    LazyRow(
        state = listState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(crumbs) { index, (label, full) ->
            val last = index == crumbs.lastIndex
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (last) cs.primary else cs.onSurfaceVariant,
                fontWeight = if (last) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !last) { onOpen(full) }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            )
            if (!last) Icon(Icons.Filled.ChevronRight, null, tint = cs.outline, modifier = Modifier.size(16.dp))
        }
    }
}

private fun buildCrumbs(path: String): List<Pair<String, String>> {
    val root = VfsRouter.ROOT
    if (VfsPaths.isVirtual(path)) {
        val locRoot = VfsPaths.rootOf(path)
        val list = mutableListOf(folderTitle(locRoot) to locRoot)
        var acc = locRoot
        VfsPaths.relative(path).split('/').filter { it.isNotEmpty() }.forEach { seg ->
            acc = "$acc/$seg"
            list += seg to acc
        }
        return list
    }
    return if (path == root || path.startsWith("$root/")) {
        val list = mutableListOf("Interno" to root)
        var acc = root
        path.removePrefix(root).trim('/').split('/').filter { it.isNotEmpty() }.forEach { seg ->
            acc = "$acc/$seg"
            list += seg to acc
        }
        list
    } else {
        val list = mutableListOf("/" to "/")
        var acc = ""
        path.trim('/').split('/').filter { it.isNotEmpty() }.forEach { seg ->
            acc = "$acc/$seg"
            list += seg to acc
        }
        list
    }
}

@Composable
private fun TabStrip(state: BrowserUiState, onSelect: (Int) -> Unit, onClose: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(state.tabs, key = { _, t -> t.id }) { index, tab ->
            val active = index == state.activeTab
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (active) cs.secondaryContainer else cs.surfaceContainerHigh,
                onClick = { onSelect(index) },
            ) {
                Row(
                    Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        tab.title,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) cs.onSecondaryContainer else cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 140.dp),
                    )
                    IconButton(onClick = { onClose(index) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Filled.Close, "Fechar aba", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Banner(icon: ImageVector, text: String, action: String, onAction: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        color = cs.secondaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = cs.onSecondaryContainer)
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = cs.onSecondaryContainer, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
private fun BusyLine(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 20.dp, vertical = 8.dp),
    )
}

@Composable
private fun EmptyState(icon: ImageVector, text: String, action: String? = null, onAction: () -> Unit = {}) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().padding(40.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(72.dp).clip(RoundedCornerShape(24.dp)).background(cs.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(32.dp)) }
        Spacer(Modifier.height(16.dp))
        Text(text, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAction) { Text(action) }
        }
    }
}
