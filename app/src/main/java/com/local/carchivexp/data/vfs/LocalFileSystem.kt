package com.local.carchivexp.data.vfs

import com.local.carchivexp.RemoteFileEntry
import java.io.File

/** Backend direto via java.io / java.nio para caminhos comuns (requer Acesso Total no Android 11+). */
object LocalFileSystem : FileSystemProvider {
    override val id: String = "Local"

    override fun list(path: String): List<RemoteFileEntry> = FileOps.list(path)

    override fun exists(path: String): Boolean = File(path).exists()

    override fun createDirectory(parentPath: String, name: String): String {
        val dir = File(parentPath, name)
        if (dir.exists()) throw VfsException("Já existe um item chamado \"$name\"")
        if (!dir.mkdirs()) throw VfsException("Não foi possível criar \"$name\"")
        return dir.absolutePath
    }

    override fun delete(path: String): Boolean = FileOps.deleteRecursively(path)

    override fun rename(path: String, newName: String): String {
        val src = File(path)
        val dst = File(src.parentFile, newName)
        if (dst.exists()) throw VfsException("Já existe um item chamado \"$newName\"")
        if (!FileOps.rename(src.absolutePath, dst.absolutePath)) throw VfsException("Falha ao renomear")
        return dst.absolutePath
    }

    override fun copy(srcPath: String, dstPath: String, mode: ConflictMode): Boolean =
        FileOps.copy(srcPath, dstPath, mode)

    override fun move(srcPath: String, dstPath: String, mode: ConflictMode): Boolean =
        FileOps.move(srcPath, dstPath, mode)

    override fun getDetails(path: String): RemoteFileEntry? {
        val f = File(path)
        return if (f.exists()) FileOps.entryOf(f) else null
    }
}
