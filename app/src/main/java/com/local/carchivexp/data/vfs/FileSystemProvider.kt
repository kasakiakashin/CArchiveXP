package com.local.carchivexp.data.vfs

import com.local.carchivexp.RemoteFileEntry

/** Contrato comum a todos os backends do VFS. Todas as chamadas são bloqueantes (use Dispatchers.IO). */
interface FileSystemProvider {
    val id: String

    fun list(path: String): List<RemoteFileEntry>
    fun exists(path: String): Boolean
    fun createDirectory(parentPath: String, name: String): String
    fun delete(path: String): Boolean
    /** Renomeia dentro da mesma pasta. Retorna o novo caminho completo. */
    fun rename(path: String, newName: String): String
    /** [dstPath] é o caminho final completo do item copiado. */
    fun copy(srcPath: String, dstPath: String, mode: ConflictMode): Boolean
    fun move(srcPath: String, dstPath: String, mode: ConflictMode): Boolean
    fun getDetails(path: String): RemoteFileEntry?
}

/** Propriedades agregadas exibidas no diálogo de Propriedades. */
data class FileDetails(
    val entry: RemoteFileEntry,
    val totalSize: Long,
    val fileCount: Int,
    val folderCount: Int,
    val backend: String,
    val truncated: Boolean,
)

class VfsException(message: String) : Exception(message)
