package com.local.carchivexp.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.local.carchivexp.RemoteFileEntry
import com.local.carchivexp.data.settings.AppSettings
import com.local.carchivexp.data.settings.SettingsRepository
import com.local.carchivexp.data.settings.SortKey
import com.local.carchivexp.data.shizuku.ShizukuBridge
import com.local.carchivexp.data.shizuku.ShizukuState
import com.local.carchivexp.data.vfs.ConflictMode
import com.local.carchivexp.data.vfs.FileDetails
import com.local.carchivexp.data.vfs.VfsRouter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class BrowserTab(val id: Long, val path: String) {
    val title: String get() = folderTitle(path)
}

fun folderTitle(path: String): String = when (path) {
    VfsRouter.ROOT -> "Armazenamento interno"
    "/" -> "Raiz"
    else -> File(path).name.ifEmpty { path }
}

data class Clipboard(val paths: List<String>, val move: Boolean)

data class StorageInfo(val total: Long, val free: Long) {
    val used: Long get() = total - free
    val fraction: Float get() = if (total > 0) used.toFloat() / total else 0f
}

sealed interface DialogState {
    data object None : DialogState
    data object NewFolder : DialogState
    data class Rename(val entry: RemoteFileEntry) : DialogState
    data class ConfirmDelete(val paths: List<String>) : DialogState
    data class Properties(val path: String, val details: FileDetails?, val error: String? = null) : DialogState
    data class Conflict(val names: List<String>, val clipboard: Clipboard, val destDir: String) : DialogState
}

sealed interface UiEvent {
    data class Message(val text: String) : UiEvent
    data class OpenFile(val path: String) : UiEvent
}

data class BrowserUiState(
    val tabs: List<BrowserTab> = listOf(BrowserTab(0, VfsRouter.ROOT)),
    val activeTab: Int = 0,
    val entries: List<RemoteFileEntry> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val selection: Set<String> = emptySet(),
    val clipboard: Clipboard? = null,
    val allFilesAccess: Boolean = false,
    val storage: StorageInfo? = null,
    val busy: String? = null,
    val dialog: DialogState = DialogState.None,
) {
    val currentPath: String get() = tabs[activeTab].path
    val selectionMode: Boolean get() = selection.isNotEmpty()
}

class BrowserViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(BrowserUiState())
    val state: StateFlow<BrowserUiState> = _state.asStateFlow()

    val shizukuState: StateFlow<ShizukuState> = ShizukuBridge.state
    val settings: StateFlow<AppSettings> = SettingsRepository.settings

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    /** Cache das listagens brutas para troca instantânea de abas / voltar. */
    private val cache = object : LinkedHashMap<String, List<RemoteFileEntry>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<RemoteFileEntry>>?) = size > 48
    }
    private var loadJob: Job? = null
    private var nextTabId = 1L

    init {
        refreshAccess()
        load()
        viewModelScope.launch {
            ShizukuBridge.state.collect { s -> if (s == ShizukuState.READY) load(force = true) }
        }
        viewModelScope.launch {
            SettingsRepository.settings.collect { resort() }
        }
    }

    private fun message(text: String) = _events.tryEmit(UiEvent.Message(text))

    // region Acesso / ciclo de vida

    fun onResume() {
        val before = _state.value.allFilesAccess
        refreshAccess()
        load(force = before != _state.value.allFilesAccess || _state.value.error != null)
    }

    private fun refreshAccess() {
        val ctx = getApplication<Application>()
        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }
        val storage = runCatching {
            val st = StatFs(Environment.getExternalStorageDirectory().absolutePath)
            StorageInfo(st.totalBytes, st.availableBytes)
        }.getOrNull()
        _state.update { it.copy(allFilesAccess = granted, storage = storage) }
    }

    fun onShizukuClick() {
        if (ShizukuBridge.state.value == ShizukuState.NOT_INSTALLED) {
            ShizukuBridge.refresh()
            if (ShizukuBridge.state.value == ShizukuState.NOT_INSTALLED) {
                message("O Shizuku não está em execução. Instale e inicie o app Shizuku.")
            }
            return
        }
        ShizukuBridge.requestOrReconnect()
    }

    // endregion

    // region Navegação

    fun navigateTo(path: String) {
        val p = VfsRouter.normalize(path)
        _state.update { s ->
            val tabs = s.tabs.toMutableList()
            tabs[s.activeTab] = tabs[s.activeTab].copy(path = p)
            s.copy(tabs = tabs, selection = emptySet(), error = null)
        }
        load()
    }

    fun open(entry: RemoteFileEntry) {
        if (_state.value.selectionMode) {
            toggleSelection(entry.path)
            return
        }
        when {
            entry.isDirectory -> navigateTo(entry.path)
            VfsRouter.isRestricted(entry.path) -> showProperties(entry.path)
            else -> _events.tryEmit(UiEvent.OpenFile(entry.path))
        }
    }

    fun canGoUp(): Boolean {
        val p = _state.value.currentPath
        return p != VfsRouter.ROOT && p != "/" && File(p).parent != null
    }

    /** @return true se consumiu o "voltar". */
    fun goBack(): Boolean {
        val s = _state.value
        if (s.dialog != DialogState.None) {
            dismissDialog(); return true
        }
        if (s.selectionMode) {
            clearSelection(); return true
        }
        if (!canGoUp()) return false
        navigateTo(File(s.currentPath).parent!!)
        return true
    }

    fun refresh() {
        refreshAccess()
        load(force = true)
    }

    private fun load(force: Boolean = false) {
        val path = _state.value.currentPath
        val cached = synchronized(cache) { cache[path] }
        if (cached != null) {
            _state.update { it.copy(entries = sortEntries(cached), error = null, loading = force) }
        } else {
            _state.update { it.copy(entries = emptyList(), loading = true, error = null) }
        }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { VfsRouter.list(path) } }
            if (_state.value.currentPath != path) return@launch
            result.onSuccess { list ->
                synchronized(cache) { cache[path] = list }
                _state.update { it.copy(entries = sortEntries(list), loading = false, error = null) }
            }.onFailure { e ->
                synchronized(cache) { cache.remove(path) }
                _state.update {
                    it.copy(entries = emptyList(), loading = false, error = describeError(path, e))
                }
            }
        }
    }

    private fun describeError(path: String, e: Throwable): String = when {
        VfsRouter.isRestricted(path) && ShizukuBridge.state.value != ShizukuState.READY ->
            "Esta pasta é protegida pelo Android.\nConecte o Shizuku para abri-la."
        !_state.value.allFilesAccess ->
            "Sem permissão para ler esta pasta.\nPermita o acesso a todos os arquivos."
        else -> e.message ?: "Não foi possível abrir a pasta"
    }

    private fun invalidate(vararg paths: String) = synchronized(cache) {
        paths.forEach { cache.remove(VfsRouter.normalize(it)) }
    }

    // endregion

    // region Abas

    fun newTab(path: String = _state.value.currentPath) {
        _state.update { s ->
            val tabs = s.tabs + BrowserTab(nextTabId++, VfsRouter.normalize(path))
            s.copy(tabs = tabs, activeTab = tabs.lastIndex, selection = emptySet())
        }
        load()
    }

    fun selectTab(index: Int) {
        if (index == _state.value.activeTab) return
        _state.update { it.copy(activeTab = index, selection = emptySet(), error = null) }
        load()
    }

    fun closeTab(index: Int) {
        val s = _state.value
        if (s.tabs.size <= 1) return
        val tabs = s.tabs.toMutableList().apply { removeAt(index) }
        val active = when {
            index < s.activeTab -> s.activeTab - 1
            index == s.activeTab -> s.activeTab.coerceAtMost(tabs.lastIndex)
            else -> s.activeTab
        }
        _state.update { it.copy(tabs = tabs, activeTab = active, selection = emptySet()) }
        load()
    }

    // endregion

    // region Seleção e ordenação

    fun toggleSelection(path: String) {
        _state.update { s ->
            val sel = if (path in s.selection) s.selection - path else s.selection + path
            s.copy(selection = sel)
        }
    }

    fun selectAll() = _state.update { s -> s.copy(selection = s.entries.map { it.path }.toSet()) }

    fun clearSelection() = _state.update { it.copy(selection = emptySet()) }

    private fun resort() {
        val raw = synchronized(cache) { cache[_state.value.currentPath] } ?: return
        _state.update { it.copy(entries = sortEntries(raw)) }
    }

    private fun sortEntries(list: List<RemoteFileEntry>): List<RemoteFileEntry> {
        val s = SettingsRepository.settings.value
        val filtered = if (s.showHidden) list else list.filterNot { it.name.startsWith(".") }
        val byName = compareBy<RemoteFileEntry, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
        val cmp: Comparator<RemoteFileEntry> = when (s.sortKey) {
            SortKey.NAME -> byName
            SortKey.SIZE -> compareBy<RemoteFileEntry> { if (it.isDirectory) it.childCount.toLong() else it.size }.then(byName)
            SortKey.DATE -> compareBy<RemoteFileEntry> { it.lastModified }.then(byName)
            SortKey.TYPE -> compareBy<RemoteFileEntry> {
                it.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
            }.then(byName)
        }
        val directed = if (s.ascending) cmp else cmp.reversed()
        val final = if (s.foldersFirst) compareBy<RemoteFileEntry> { !it.isDirectory }.then(directed) else directed
        return filtered.sortedWith(final)
    }

    // endregion

    // region Ações

    fun copySelection() = toClipboard(move = false)
    fun cutSelection() = toClipboard(move = true)

    private fun toClipboard(move: Boolean) {
        val sel = _state.value.selection.toList()
        if (sel.isEmpty()) return
        _state.update { it.copy(clipboard = Clipboard(sel, move), selection = emptySet()) }
        message("${plural(sel.size, "item", "itens")} ${if (move) "recortado(s)" else "copiado(s)"}. Abra a pasta de destino e toque em Colar aqui.")
    }

    fun clearClipboard() = _state.update { it.copy(clipboard = null) }

    fun paste() {
        val clip = _state.value.clipboard ?: return
        val dest = _state.value.currentPath
        viewModelScope.launch {
            val conflicts = withContext(Dispatchers.IO) {
                runCatching { VfsRouter.findConflicts(clip.paths, dest) }.getOrDefault(emptyList())
            }
            if (conflicts.isNotEmpty()) {
                _state.update { it.copy(dialog = DialogState.Conflict(conflicts, clip, dest)) }
            } else {
                runPaste(clip, dest, ConflictMode.SKIP)
            }
        }
    }

    fun resolveConflict(mode: ConflictMode) {
        val d = _state.value.dialog as? DialogState.Conflict ?: return
        _state.update { it.copy(dialog = DialogState.None) }
        runPaste(d.clipboard, d.destDir, mode)
    }

    private fun runPaste(clip: Clipboard, dest: String, mode: ConflictMode) {
        viewModelScope.launch {
            val verb = if (clip.move) "Movendo" else "Copiando"
            _state.update { it.copy(busy = "$verb…") }
            val result = withContext(Dispatchers.IO) {
                VfsRouter.paste(clip.paths, dest, clip.move, mode) { done, total, name ->
                    _state.update { it.copy(busy = "$verb ${(done + 1).coerceAtMost(total)} de $total · $name") }
                }
            }
            invalidate(dest, *clip.paths.mapNotNull { File(it).parent }.toTypedArray())
            _state.update {
                it.copy(busy = null, clipboard = if (clip.move && result.failed.isEmpty()) null else it.clipboard)
            }
            report(result.ok, result.failed, if (clip.move) "movido(s)" else "copiado(s)")
            load(force = true)
        }
    }

    fun requestNewFolder() = _state.update { it.copy(dialog = DialogState.NewFolder) }

    fun createFolder(name: String) {
        val dest = _state.value.currentPath
        dismissDialog()
        launchIo("Pasta criada") {
            VfsRouter.createDirectory(dest, name.trim())
            invalidate(dest)
        }
    }

    fun requestRename() {
        val s = _state.value
        val path = s.selection.singleOrNull() ?: return
        val entry = s.entries.firstOrNull { it.path == path } ?: return
        _state.update { it.copy(dialog = DialogState.Rename(entry)) }
    }

    fun rename(entry: RemoteFileEntry, newName: String) {
        dismissDialog()
        if (newName.trim() == entry.name) return
        launchIo("Renomeado") {
            VfsRouter.rename(entry.path, newName.trim())
            invalidate(File(entry.path).parent ?: "")
            clearSelection()
        }
    }

    fun requestDelete() {
        val sel = _state.value.selection.toList()
        if (sel.isNotEmpty()) _state.update { it.copy(dialog = DialogState.ConfirmDelete(sel)) }
    }

    fun confirmDelete(paths: List<String>) {
        dismissDialog()
        viewModelScope.launch {
            _state.update { it.copy(busy = "Excluindo…") }
            val failed = mutableListOf<String>()
            var ok = 0
            withContext(Dispatchers.IO) {
                paths.forEach { p ->
                    val success = runCatching { VfsRouter.delete(p) }.getOrDefault(false)
                    if (success) ok++ else failed += File(p).name
                }
            }
            invalidate(*paths.mapNotNull { File(it).parent }.toTypedArray())
            _state.update { s -> s.copy(busy = null, selection = emptySet()) }
            report(ok, failed, "excluído(s)")
            load(force = true)
        }
    }

    fun showSelectionProperties() {
        val path = _state.value.selection.singleOrNull() ?: _state.value.currentPath
        showProperties(path)
    }

    fun showProperties(path: String) {
        _state.update { it.copy(dialog = DialogState.Properties(path, null)) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { VfsRouter.getDetails(path) } }
            val current = _state.value.dialog
            if (current is DialogState.Properties && current.path == path) {
                _state.update {
                    it.copy(dialog = DialogState.Properties(path, result.getOrNull(), result.exceptionOrNull()?.message))
                }
            }
        }
    }

    fun dismissDialog() = _state.update { it.copy(dialog = DialogState.None) }

    private fun launchIo(success: String, block: () -> Unit) {
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching(block) }
            r.onSuccess { message(success) }.onFailure { message(it.message ?: "Falha na operação") }
            load(force = true)
        }
    }

    private fun report(ok: Int, failed: List<String>, verb: String) {
        val msg = if (failed.isEmpty()) "${plural(ok, "item", "itens")} $verb"
        else "$ok $verb, ${failed.size} com falha: ${failed.take(2).joinToString("; ")}"
        message(msg)
    }

    // endregion
}

fun plural(n: Int, one: String, many: String) = "$n ${if (n == 1) one else many}"
