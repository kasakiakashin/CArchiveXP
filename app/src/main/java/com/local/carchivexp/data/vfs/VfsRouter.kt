package com.local.carchivexp.data.vfs

import com.local.carchivexp.RemoteFileEntry
import com.local.carchivexp.data.shizuku.ShizukuBridge
import com.local.carchivexp.data.shizuku.ShizukuState
import java.io.File

/**
 * Roteador silencioso do VFS: decide qual backend atende cada caminho/operação.
 *
 * - Caminhos dentro de `.../Android/data` e `.../Android/obb` → [ShizukuFileSystem].
 * - Copiar/mover em que origem **ou** destino é restrito → operação inteira no Shizuku,
 *   que enxerga os dois lados diretamente (sem stream de bytes via IPC).
 * - Demais caminhos → [LocalFileSystem], com fallback para Shizuku se o acesso local falhar.
 */
object VfsRouter {

    const val ROOT = "/storage/emulated/0"

    private val aliases = listOf(
        "/sdcard",
        "/mnt/sdcard",
        "/storage/self/primary",
        "/mnt/user/0/primary",
    )

    private val restrictedRegex =
        Regex("^/storage/(emulated/\\d+|[^/]+)/Android/(data|obb)(/.*)?$")

    data class PasteResult(val ok: Int, val failed: List<String>)

    fun normalize(raw: String): String {
        var p = raw.trim().replace(Regex("/+"), "/")
        if (p.isEmpty()) return ROOT
        for (alias in aliases) {
            if (p == alias || p.startsWith("$alias/")) {
                p = ROOT + p.removePrefix(alias)
                break
            }
        }
        if (p.length > 1) p = p.trimEnd('/')
        return p
    }

    fun isRestricted(path: String): Boolean = restrictedRegex.matches(normalize(path))

    fun providerFor(path: String): FileSystemProvider =
        if (isRestricted(path)) ShizukuFileSystem else LocalFileSystem

    private fun providerForPair(src: String, dst: String): FileSystemProvider =
        if (isRestricted(src) || isRestricted(dst)) ShizukuFileSystem else LocalFileSystem

    private fun shizukuReady() = ShizukuBridge.state.value == ShizukuState.READY

    /** Executa no backend primário; se o local falhar e o Shizuku estiver pronto, tenta por ele. */
    private inline fun <T> withFallback(primary: FileSystemProvider, block: (FileSystemProvider) -> T): T =
        try {
            block(primary)
        } catch (e: VfsException) {
            throw e
        } catch (e: Exception) {
            if (primary === LocalFileSystem && shizukuReady()) block(ShizukuFileSystem)
            else throw VfsException(e.message ?: e.javaClass.simpleName)
        }

    fun list(path: String): List<RemoteFileEntry> {
        val p = normalize(path)
        val primary = providerFor(p)
        val result = withFallback(primary) { it.list(p) }
        // Android/data listado pelo backend local retorna vazio no Android 11+; nesse caso
        // o roteamento já é Shizuku. Para pastas comuns sem acesso, o fallback acima cobre.
        return result
    }

    fun exists(path: String): Boolean {
        val p = normalize(path)
        return withFallback(providerFor(p)) { it.exists(p) }
    }

    fun createDirectory(parent: String, name: String): String {
        validateName(name)
        val p = normalize(parent)
        return withFallback(providerFor(p)) { it.createDirectory(p, name) }
    }

    fun delete(path: String): Boolean {
        val p = normalize(path)
        return withFallback(providerFor(p)) { it.delete(p) }
    }

    fun rename(path: String, newName: String): String {
        validateName(newName)
        val p = normalize(path)
        return withFallback(providerFor(p)) { it.rename(p, newName) }
    }

    /** Nomes dos itens de [sources] que já existem em [destDir]. */
    fun findConflicts(sources: List<String>, destDir: String): List<String> {
        val d = normalize(destDir)
        val provider = providerFor(d)
        return sources.map { File(normalize(it)).name }
            .filter { name -> runCatching { provider.exists("$d/$name") }.getOrDefault(false) }
    }

    fun paste(
        sources: List<String>,
        destDir: String,
        move: Boolean,
        mode: ConflictMode,
        onProgress: (done: Int, total: Int, current: String) -> Unit = { _, _, _ -> },
    ): PasteResult {
        val d = normalize(destDir)
        var ok = 0
        val failed = mutableListOf<String>()
        sources.forEachIndexed { index, raw ->
            val src = normalize(raw)
            val name = File(src).name
            onProgress(index, sources.size, name)
            val dst = "$d/$name"
            val success = try {
                if (move && File(src).parent == d) {
                    true // mover para a mesma pasta: nada a fazer
                } else {
                    val provider = providerForPair(src, d)
                    withFallback(provider) {
                        if (move) it.move(src, dst, mode) else it.copy(src, dst, mode)
                    }
                }
            } catch (e: Exception) {
                failed += "$name: ${e.message}"
                null
            }
            when (success) {
                true -> ok++
                false -> failed += name
                null -> Unit
            }
        }
        onProgress(sources.size, sources.size, "")
        return PasteResult(ok, failed)
    }

    fun getDetails(path: String, maxNodes: Int = 20_000): FileDetails {
        val p = normalize(path)
        val provider = providerFor(p)
        val entry = withFallback(provider) { it.getDetails(p) }
            ?: throw VfsException("Item não encontrado")
        if (!entry.isDirectory) {
            return FileDetails(entry, entry.size, 1, 0, provider.id, false)
        }
        var size = 0L
        var files = 0
        var folders = 0
        var visited = 0
        val stack = ArrayDeque<String>().apply { add(p) }
        while (stack.isNotEmpty() && visited < maxNodes) {
            val dir = stack.removeLast()
            val children = runCatching { withFallback(providerFor(dir)) { it.list(dir) } }
                .getOrDefault(emptyList())
            for (c in children) {
                visited++
                if (c.isDirectory) {
                    folders++
                    stack.add(c.path)
                } else {
                    files++
                    size += c.size
                }
            }
        }
        return FileDetails(entry, size, files, folders, provider.id, stack.isNotEmpty())
    }

    private fun validateName(name: String) {
        if (name.isBlank() || name == "." || name == ".." || name.contains('/') || name.contains('\u0000')) {
            throw VfsException("Nome inválido")
        }
    }
}
