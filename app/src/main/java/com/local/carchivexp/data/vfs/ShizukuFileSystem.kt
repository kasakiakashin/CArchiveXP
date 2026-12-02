package com.local.carchivexp.data.vfs

import com.local.carchivexp.RemoteFileEntry
import com.local.carchivexp.data.shizuku.ShizukuBridge
import java.io.File
import java.io.InputStream

/** Backend privilegiado: delega tudo ao [com.local.carchivexp.IPrivilegedFileService] (UID shell). */
object ShizukuFileSystem : FileSystemProvider {
    override val id: String = "Shizuku"

    private val svc get() = try {
        ShizukuBridge.requireService()
    } catch (e: IllegalStateException) {
        throw VfsException(e.message ?: "Shizuku não conectado")
    }

    override fun list(path: String): List<RemoteFileEntry> = svc.listFiles(path) ?: emptyList()

    override fun exists(path: String): Boolean = svc.exists(path)

    override fun createDirectory(parentPath: String, name: String): String {
        val target = File(parentPath, name).absolutePath
        val s = svc
        if (s.exists(target)) throw VfsException("Já existe um item chamado \"$name\"")
        if (!s.mkdirs(target)) throw VfsException("Não foi possível criar \"$name\"")
        return target
    }

    override fun delete(path: String): Boolean = svc.deleteRecursively(path)

    override fun rename(path: String, newName: String): String {
        val dst = File(File(path).parentFile, newName).absolutePath
        val s = svc
        if (s.exists(dst)) throw VfsException("Já existe um item chamado \"$newName\"")
        if (!s.renameTo(path, dst)) throw VfsException("Falha ao renomear")
        return dst
    }

    override fun copy(srcPath: String, dstPath: String, mode: ConflictMode): Boolean =
        svc.copyPath(srcPath, dstPath, mode.code)

    override fun move(srcPath: String, dstPath: String, mode: ConflictMode): Boolean =
        svc.movePath(srcPath, dstPath, mode.code)

    override fun getDetails(path: String): RemoteFileEntry? = svc.stat(path)

    private fun streamsUnsupported(): Nothing = throw VfsException(
        "Transferir entre pastas protegidas (Android/data, obb) e a nuvem ainda não é suportado. " +
            "Passe pelo armazenamento interno primeiro."
    )

    override fun read(path: String): InputStream = streamsUnsupported()

    override fun write(path: String, input: InputStream, size: Long) = streamsUnsupported()
}
