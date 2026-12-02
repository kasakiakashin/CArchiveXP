package com.local.carchivexp.data.vfs

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.local.carchivexp.RemoteFileEntry
import com.local.carchivexp.data.locations.StorageLocation
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * Backend para pastas concedidas pelo seletor do Android (Storage Access Framework):
 * cartão SD, pendrive, e apps que expõem pastas (Nextcloud, OneDrive, Termux…).
 *
 * O SAF identifica itens por "document id", não por caminho. Mantemos um cache
 * caminho relativo -> document id, preenchido a cada listagem, e resolvemos
 * segmento a segmento quando o cache não tem a entrada.
 */
class SafFileSystem(
    private val resolver: ContentResolver,
    private val location: StorageLocation,
) : FileSystemProvider {
    override val id: String = "SAF"
    override val nativeTransfer: Boolean = false

    private val treeUri: Uri = Uri.parse(location.uri)
    private val rootDocId: String = DocumentsContract.getTreeDocumentId(treeUri)
    private val root = VfsPaths.virtualRoot(VfsPaths.SAF, location.id)
    private val idCache = ConcurrentHashMap<String, String>()

    private val projection = arrayOf(
        Document.COLUMN_DOCUMENT_ID,
        Document.COLUMN_DISPLAY_NAME,
        Document.COLUMN_MIME_TYPE,
        Document.COLUMN_SIZE,
        Document.COLUMN_LAST_MODIFIED,
        Document.COLUMN_FLAGS,
    )

    private fun docUri(docId: String): Uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)

    fun documentUri(path: String): Uri = docUri(docIdFor(path))

    private fun rel(path: String) = VfsPaths.relative(path)

    private fun pathOf(relPath: String) = if (relPath.isEmpty()) root else "$root/$relPath"

    private fun forgetUnder(relPath: String) {
        idCache.keys.removeAll { it == relPath || it.startsWith("$relPath/") }
    }

    private fun docIdFor(path: String): String {
        val relPath = rel(path)
        if (relPath.isEmpty()) return rootDocId
        idCache[relPath]?.let { return it }
        var current = rootDocId
        var acc = ""
        for (segment in relPath.split('/')) {
            acc = if (acc.isEmpty()) segment else "$acc/$segment"
            current = idCache[acc] ?: run {
                queryChildren(current, acc.substringBeforeLast('/', ""))
                idCache[acc]
            } ?: throw VfsException("\"$segment\" não foi encontrado")
        }
        return current
    }

    /** Lista os filhos de [parentDocId] e atualiza o cache. [parentRel] é o relativo do pai. */
    private fun queryChildren(parentDocId: String, parentRel: String): List<RemoteFileEntry> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val cursor = resolver.query(uri, projection, null, null, null)
            ?: throw VfsException("O app que fornece este local não respondeu")
        val result = ArrayList<RemoteFileEntry>()
        cursor.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1) ?: continue
                val childRel = if (parentRel.isEmpty()) name else "$parentRel/$name"
                idCache[childRel] = c.getString(0)
                result += entryFrom(c, pathOf(childRel))
            }
        }
        return result
    }

    private fun entryFrom(c: Cursor, path: String): RemoteFileEntry {
        val isDir = c.getString(2) == Document.MIME_TYPE_DIR
        val flags = if (c.isNull(5)) 0 else c.getInt(5)
        val writable = flags and (Document.FLAG_SUPPORTS_WRITE or Document.FLAG_DIR_SUPPORTS_CREATE) != 0
        return RemoteFileEntry(
            name = c.getString(1) ?: VfsPaths.name(path),
            path = path,
            isDirectory = isDir,
            size = if (isDir || c.isNull(3)) 0L else c.getLong(3),
            lastModified = if (c.isNull(4)) 0L else c.getLong(4),
            permissions = (if (isDir) "d" else "-") + "r" + (if (writable) "w" else "-"),
            childCount = -1,
        )
    }

    override fun list(path: String): List<RemoteFileEntry> {
        val relPath = rel(path)
        return queryChildren(docIdFor(path), relPath)
    }

    override fun exists(path: String): Boolean {
        val parent = VfsPaths.parent(path) ?: return true
        val name = VfsPaths.name(path)
        return runCatching { list(parent).any { it.name == name } }.getOrDefault(false)
    }

    override fun createDirectory(parentPath: String, name: String): String {
        if (exists(VfsPaths.join(parentPath, name))) throw VfsException("Já existe um item chamado \"$name\"")
        val created = DocumentsContract.createDocument(resolver, docUri(docIdFor(parentPath)), Document.MIME_TYPE_DIR, name)
            ?: throw VfsException("Não foi possível criar \"$name\"")
        val path = VfsPaths.join(parentPath, displayName(created) ?: name)
        idCache[rel(path)] = DocumentsContract.getDocumentId(created)
        return path
    }

    override fun delete(path: String): Boolean {
        if (VfsPaths.isLocationRoot(path)) throw VfsException("Remova o local pela gaveta lateral")
        val ok = DocumentsContract.deleteDocument(resolver, documentUri(path))
        forgetUnder(rel(path))
        return ok
    }

    override fun rename(path: String, newName: String): String {
        val parent = VfsPaths.parent(path) ?: throw VfsException("Não é possível renomear a raiz do local")
        if (exists(VfsPaths.join(parent, newName))) throw VfsException("Já existe um item chamado \"$newName\"")
        val renamed = DocumentsContract.renameDocument(resolver, documentUri(path), newName)
            ?: throw VfsException("Falha ao renomear")
        forgetUnder(rel(path))
        val newPath = VfsPaths.join(parent, displayName(renamed) ?: newName)
        idCache[rel(newPath)] = DocumentsContract.getDocumentId(renamed)
        return newPath
    }

    // Cópias dentro do SAF passam pelo roteador (stream), pois nem todo provedor suporta copyDocument.
    override fun copy(srcPath: String, dstPath: String, mode: ConflictMode): Boolean =
        throw UnsupportedOperationException()

    override fun move(srcPath: String, dstPath: String, mode: ConflictMode): Boolean =
        throw UnsupportedOperationException()

    override fun getDetails(path: String): RemoteFileEntry? {
        val docId = runCatching { docIdFor(path) }.getOrNull() ?: return null
        val cursor = resolver.query(docUri(docId), projection, null, null, null) ?: return null
        return cursor.use { c ->
            if (!c.moveToFirst()) null
            else entryFrom(c, path).let { if (VfsPaths.isLocationRoot(path)) it.copy(name = location.name) else it }
        }
    }

    override fun read(path: String): InputStream =
        resolver.openInputStream(documentUri(path)) ?: throw VfsException("Não foi possível abrir o arquivo")

    override fun write(path: String, input: InputStream, size: Long) {
        val parent = VfsPaths.parent(path) ?: throw VfsException("Destino inválido")
        val name = VfsPaths.name(path)
        // application/octet-stream evita que o provedor acrescente extensão ao nome.
        val created = DocumentsContract.createDocument(
            resolver, docUri(docIdFor(parent)), "application/octet-stream", name
        ) ?: throw VfsException("Não foi possível criar \"$name\"")
        try {
            resolver.openOutputStream(created, "w")?.use { out -> input.copyTo(out, 1 shl 16) }
                ?: throw VfsException("Não foi possível gravar \"$name\"")
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, created) }
            throw e
        }
        idCache[rel(VfsPaths.join(parent, displayName(created) ?: name))] = DocumentsContract.getDocumentId(created)
    }

    private fun displayName(uri: Uri): String? = runCatching {
        resolver.query(uri, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
