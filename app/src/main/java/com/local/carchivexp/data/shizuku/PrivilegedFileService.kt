package com.local.carchivexp.data.shizuku

import androidx.annotation.Keep
import com.local.carchivexp.IPrivilegedFileService
import com.local.carchivexp.RemoteFileEntry
import com.local.carchivexp.data.vfs.ConflictMode
import com.local.carchivexp.data.vfs.FileOps
import java.io.File

/**
 * Serviço executado pelo Shizuku em um processo separado com UID 2000 (shell ADB).
 * Nesse contexto, java.io enxerga diretamente Android/data e Android/obb, além das
 * pastas comuns do armazenamento, então cópias e movimentações acontecem dentro do
 * processo remoto, sem transferência de bytes via IPC.
 */
@Keep
class PrivilegedFileService() : IPrivilegedFileService.Stub() {

    override fun listFiles(path: String): MutableList<RemoteFileEntry> =
        FileOps.list(path).toMutableList()

    override fun exists(path: String): Boolean = File(path).exists()

    override fun isDirectory(path: String): Boolean = File(path).isDirectory

    override fun mkdirs(path: String): Boolean = FileOps.mkdirs(path)

    override fun deleteRecursively(path: String): Boolean = FileOps.deleteRecursively(path)

    override fun renameTo(oldPath: String, newPath: String): Boolean = FileOps.rename(oldPath, newPath)

    override fun copyPath(srcPath: String, dstPath: String, conflictMode: Int): Boolean =
        FileOps.copy(srcPath, dstPath, ConflictMode.fromCode(conflictMode))

    override fun movePath(srcPath: String, dstPath: String, conflictMode: Int): Boolean =
        FileOps.move(srcPath, dstPath, ConflictMode.fromCode(conflictMode))

    override fun stat(path: String): RemoteFileEntry? {
        val f = File(path)
        return if (f.exists()) FileOps.entryOf(f) else null
    }

    override fun destroy() {
        System.exit(0)
    }
}
