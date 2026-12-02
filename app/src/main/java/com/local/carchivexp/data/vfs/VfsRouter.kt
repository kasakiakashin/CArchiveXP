package com.local.carchivexp.data.vfs

import android.net.Uri
import com.local.carchivexp.RemoteFileEntry
import com.local.carchivexp.data.locations.LocationType
import com.local.carchivexp.data.locations.LocationsRepository
import com.local.carchivexp.data.locations.StorageLocation
import com.local.carchivexp.data.shizuku.ShizukuBridge
import com.local.carchivexp.data.shizuku.ShizukuState
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Roteador silencioso do VFS: decide qual backend atende cada caminho/operação.
 *
 * - `/storage/.../Android/data|obb` → [ShizukuFileSystem].
 * - Demais caminhos do aparelho → [LocalFileSystem], com fallback para o Shizuku.
 * - `saf://id/...` → [SafFileSystem]; `dav://id/...` → [WebDavFileSystem].
 * - Copiar/recortar entre caminhos do aparelho que envolvam Android/data|obb roda
 *   inteiro no Shizuku. Entre backends diferentes (ex. celular ↔ nuvem) os bytes
 *   passam por stream; dentro do mesmo servidor WebDAV usa COPY/MOVE nativos.
 */
object VfsRouter {

    const val ROOT = "/storage/emulated/0"

    private val aliases = listOf("/sdcard", "/mnt/sdcard", "/storage/self/primary", "/mnt/user/0/primary")

    private val restrictedRegex = Regex("^/storage/(emulated/\\d+|[^/]+)/Android/(data|obb)(/.*)?$")

    data class PasteResult(val ok: Int, val failed: List<String>)

    // region Backends remotos

    private val remote = ConcurrentHashMap<String, FileSystemProvider>()

    fun buildProvider(location: StorageLocation, password: String? = null): FileSystemProvider = when (location.type) {
        LocationType.SAF -> SafFileSystem(LocationsRepository.appContext.contentResolver, location)
        LocationType.WEBDAV -> WebDavFileSystem(
            baseUrl = location.uri,
            username = location.username,
            password = password ?: LocationsRepository.password(location),
            locationId = location.id,
            displayName = location.name,
        )
    }

    fun forgetProvider(locationId: String) {
        remote.remove(locationId)
    }

    private fun remoteProvider(path: String): FileSystemProvider {
        val id = VfsPaths.locationId(path)
        return remote.getOrPut(id) {
            val loc = LocationsRepository.find(id) ?: throw VfsException("Este local foi removido")
            buildProvider(loc)
        }
    }

    // endregion

    fun normalize(raw: String): String {
        val trimmed = raw.trim()
        if (VfsPaths.isVirtual(trimmed)) {
            val scheme = trimmed.substringBefore("://")
            val rest = trimmed.substringAfter("://").replace(Regex("/+"), "/").trimEnd('/')
            return "$scheme://$rest"
        }
        var p = trimmed.replace(Regex("/+"), "/")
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

    fun isRestricted(path: String): Boolean =
        !VfsPaths.isVirtual(path) && restrictedRegex.matches(normalize(path))

    fun isRemote(path: String): Boolean = VfsPaths.scheme(path) == VfsPaths.DAV

    fun providerFor(path: String): FileSystemProvider = when {
        VfsPaths.isVirtual(path) -> remoteProvider(path)
        isRestricted(path) -> ShizukuFileSystem
        else -> LocalFileSystem
    }

    private fun shizukuReady() = ShizukuBridge.state.value == ShizukuState.READY

    /** Executa no backend; se o local falhar e o Shizuku estiver pronto, tenta por ele. */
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
        return withFallback(providerFor(p)) { it.list(p) }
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

    /** URI content:// para abrir um arquivo SAF diretamente em outro app. */
    fun contentUri(path: String): Uri? =
        (providerFor(normalize(path)) as? SafFileSystem)?.documentUri(normalize(path))

    /** Baixa um arquivo remoto para [dir] (cache) e devolve o arquivo local. */
    fun downloadTo(path: String, dir: File): File {
        val p = normalize(path)
        dir.mkdirs()
        val out = File(dir, VfsPaths.name(p))
        withFallback(providerFor(p)) { provider ->
            provider.read(p).use { input -> out.outputStream().use { input.copyTo(it, 1 shl 16) } }
        }
        return out
    }

    /** Nomes dos itens de [sources] que já existem em [destDir]. */
    fun findConflicts(sources: List<String>, destDir: String, move: Boolean): List<String> {
        val d = normalize(destDir)
        val existing = runCatching { list(d).map { it.name }.toSet() }.getOrDefault(emptySet())
        return sources.map { normalize(it) }
            .filterNot { move && VfsPaths.parent(it) == d } // recortar para a mesma pasta não faz nada
            .map { VfsPaths.name(it) }
            .filter { it in existing }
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
            val name = VfsPaths.name(src)
            onProgress(index, sources.size, name)
            val dst = VfsPaths.join(d, name)
            val success = try {
                transferOne(src, dst, d, move, mode)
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

    private fun transferOne(src: String, dst: String, destDir: String, move: Boolean, mode: ConflictMode): Boolean {
        if (move && VfsPaths.parent(src) == destDir) return true // recortar e colar na mesma pasta
        if (src == destDir || VfsPaths.isInside(destDir, src)) {
            throw VfsException("Não é possível colar uma pasta dentro dela mesma")
        }
        val srcVirtual = VfsPaths.isVirtual(src)
        val dstVirtual = VfsPaths.isVirtual(dst)

        // Aparelho ↔ aparelho: rename/cópia direta (no Shizuku se envolver Android/data|obb).
        if (!srcVirtual && !dstVirtual) {
            val provider = if (isRestricted(src) || isRestricted(dst)) ShizukuFileSystem else LocalFileSystem
            return withFallback(provider) { if (move) it.move(src, dst, mode) else it.copy(src, dst, mode) }
        }

        val sp = providerFor(src)
        val dp = providerFor(dst)
        if (sp === dp && sp.nativeTransfer) {
            return if (move) sp.move(src, dst, mode) else sp.copy(src, dst, mode)
        }
        return streamTransfer(sp, src, dp, dst, mode, move)
    }

    /** Copia (e opcionalmente remove a origem) passando os bytes pelo app. */
    private fun streamTransfer(
        sp: FileSystemProvider, src: String,
        dp: FileSystemProvider, dst: String,
        mode: ConflictMode, move: Boolean,
    ): Boolean {
        val entry = sp.getDetails(src) ?: throw VfsException("Origem não encontrada")
        val parent = VfsPaths.parent(dst) ?: throw VfsException("Destino inválido")
        val existing = dp.list(parent).associateBy { it.name }
        var target = dst
        val clash = existing[VfsPaths.name(dst)]
        if (clash != null) {
            when (mode) {
                ConflictMode.SKIP -> return true
                ConflictMode.KEEP_BOTH -> target = uniqueIn(parent, VfsPaths.name(dst), entry.isDirectory, existing.keys)
                ConflictMode.OVERWRITE -> if (!entry.isDirectory || !clash.isDirectory) dp.delete(dst)
            }
        }
        val ok = copyTree(sp, entry, dp, target, mode)
        if (ok && move) sp.delete(src)
        return ok
    }

    private fun copyTree(sp: FileSystemProvider, entry: RemoteFileEntry, dp: FileSystemProvider, dst: String, mode: ConflictMode): Boolean {
        if (!entry.isDirectory) {
            sp.read(entry.path).use { input -> dp.write(dst, input, entry.size) }
            return true
        }
        val parent = VfsPaths.parent(dst) ?: throw VfsException("Destino inválido")
        val existingHere = runCatching { dp.list(dst).associateBy { it.name } }.getOrNull()
        if (existingHere == null) dp.createDirectory(parent, VfsPaths.name(dst))
        val existing = existingHere ?: emptyMap()
        var ok = true
        for (child in sp.list(entry.path)) {
            var target = VfsPaths.join(dst, child.name)
            val clash = existing[child.name]
            if (clash != null && !child.isDirectory) {
                when (mode) {
                    ConflictMode.SKIP -> continue
                    ConflictMode.KEEP_BOTH -> target = uniqueIn(dst, child.name, false, existing.keys)
                    ConflictMode.OVERWRITE -> dp.delete(target)
                }
            }
            ok = copyTree(sp, child, dp, target, mode) && ok
        }
        return ok
    }

    private fun uniqueIn(dir: String, name: String, isDir: Boolean, taken: Set<String>): String {
        var i = 1
        while (true) {
            val candidate = VfsPaths.numbered(name, i, isDir)
            if (candidate !in taken) return VfsPaths.join(dir, candidate)
            i++
        }
    }

    fun getDetails(path: String, maxNodes: Int = 20_000): FileDetails {
        val p = normalize(path)
        val provider = providerFor(p)
        val entry = withFallback(provider) { it.getDetails(p) } ?: throw VfsException("Item não encontrado")
        if (!entry.isDirectory) return FileDetails(entry, entry.size, 1, 0, provider.id, false)
        // Em servidores remotos, limitar a varredura evita centenas de requisições.
        val limit = if (isRemote(p)) 2_000 else maxNodes
        var size = 0L
        var files = 0
        var folders = 0
        var visited = 0
        val stack = ArrayDeque<String>().apply { add(p) }
        while (stack.isNotEmpty() && visited < limit) {
            val dir = stack.removeLast()
            val children = runCatching { withFallback(providerFor(dir)) { it.list(dir) } }.getOrDefault(emptyList())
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
