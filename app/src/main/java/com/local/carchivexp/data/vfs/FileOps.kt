package com.local.carchivexp.data.vfs

import android.system.Os
import com.local.carchivexp.RemoteFileEntry
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Modo de resolução de conflitos compartilhado entre app e processo Shizuku. */
enum class ConflictMode(val code: Int, val label: String) {
    OVERWRITE(0, "Sobrescrever"),
    SKIP(1, "Pular"),
    KEEP_BOTH(2, "Manter ambos");

    companion object {
        fun fromCode(code: Int): ConflictMode = entries.firstOrNull { it.code == code } ?: SKIP
    }
}

/**
 * Operações de arquivo puras baseadas em java.io / java.nio. São usadas tanto pelo
 * [LocalFileSystem] (processo do app) quanto pelo serviço privilegiado do Shizuku
 * (processo shell, UID 2000), garantindo comportamento idêntico nos dois lados.
 */
object FileOps {

    fun entryOf(file: File): RemoteFileEntry {
        val isDir = file.isDirectory
        return RemoteFileEntry(
            name = file.name.ifEmpty { file.path },
            path = file.absolutePath,
            isDirectory = isDir,
            size = if (isDir) 0L else file.length(),
            lastModified = file.lastModified(),
            permissions = permissionString(file),
            childCount = if (isDir) (file.list()?.size ?: -1) else 0,
        )
    }

    fun list(path: String): List<RemoteFileEntry> {
        val children = File(path).listFiles() ?: throw IOException("Sem acesso a $path")
        return children.map { entryOf(it) }
    }

    fun permissionString(file: File): String = try {
        modeToString(Os.stat(file.absolutePath).st_mode)
    } catch (_: Throwable) {
        buildString {
            append(if (file.isDirectory) 'd' else '-')
            append(if (file.canRead()) 'r' else '-')
            append(if (file.canWrite()) 'w' else '-')
            append(if (file.canExecute()) 'x' else '-')
        }
    }

    private fun modeToString(mode: Int): String {
        val type = when (mode and 0xF000) {
            0x4000 -> 'd'
            0xA000 -> 'l'
            else -> '-'
        }
        val bits = "rwxrwxrwx"
        val sb = StringBuilder().append(type)
        for (i in 0 until 9) {
            val mask = 1 shl (8 - i)
            sb.append(if (mode and mask != 0) bits[i] else '-')
        }
        return sb.toString()
    }

    fun mkdirs(path: String): Boolean {
        val f = File(path)
        return f.isDirectory || f.mkdirs()
    }

    fun deleteRecursively(path: String): Boolean {
        val f = File(path)
        if (!f.exists()) return true
        return f.deleteRecursively()
    }

    fun rename(oldPath: String, newPath: String): Boolean {
        val src = File(oldPath)
        val dst = File(newPath)
        if (!src.exists() || dst.exists()) return false
        if (src.renameTo(dst)) return true
        return try {
            Files.move(src.toPath(), dst.toPath())
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Gera "nome (1).ext", "nome (2).ext"... até achar um nome livre. */
    fun uniqueTarget(target: File): File {
        if (!target.exists()) return target
        val parent = target.parentFile
        val name = target.name
        val dot = name.lastIndexOf('.')
        val hasExt = !target.isDirectory && dot > 0
        val base = if (hasExt) name.substring(0, dot) else name
        val ext = if (hasExt) name.substring(dot) else ""
        var i = 1
        while (true) {
            val candidate = File(parent, "$base ($i)$ext")
            if (!candidate.exists()) return candidate
            i++
        }
    }

    /**
     * Copia [srcPath] para [dstPath] (caminho final completo, não o diretório pai).
     * Pastas são mescladas recursivamente aplicando o modo de conflito em cada arquivo.
     */
    fun copy(srcPath: String, dstPath: String, mode: ConflictMode): Boolean {
        val src = File(srcPath)
        if (!src.exists()) return false
        var dst = File(dstPath)
        if (src.absolutePath == dst.absolutePath) {
            if (mode != ConflictMode.KEEP_BOTH) return true
        }
        if (isInside(dst, src)) throw IOException("Não é possível copiar uma pasta para dentro dela mesma")
        if (dst.exists()) {
            when (mode) {
                ConflictMode.SKIP -> return true
                ConflictMode.KEEP_BOTH -> dst = uniqueTarget(dst)
                ConflictMode.OVERWRITE -> if (src.isDirectory != dst.isDirectory) dst.deleteRecursively()
            }
        }
        return copyInternal(src, dst, mode)
    }

    private fun copyInternal(src: File, dst: File, mode: ConflictMode): Boolean {
        if (!src.isDirectory) return copyFile(src, dst)
        if (!dst.exists() && !dst.mkdirs()) return false
        val children = src.listFiles() ?: return false
        var ok = true
        for (child in children) {
            val target = File(dst, child.name)
            val result = if (target.exists() && !child.isDirectory) {
                when (mode) {
                    ConflictMode.SKIP -> true
                    ConflictMode.KEEP_BOTH -> copyFile(child, uniqueTarget(target))
                    ConflictMode.OVERWRITE -> copyFile(child, target)
                }
            } else {
                copyInternal(child, target, mode)
            }
            ok = ok && result
        }
        dst.setLastModified(src.lastModified())
        return ok
    }

    private fun copyFile(src: File, dst: File): Boolean = try {
        dst.parentFile?.mkdirs()
        Files.copy(
            src.toPath(), dst.toPath(),
            StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES
        )
        true
    } catch (_: Exception) {
        try {
            src.inputStream().use { input -> dst.outputStream().use { input.copyTo(it, 1 shl 16) } }
            dst.setLastModified(src.lastModified())
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Move tentando primeiro um rename atômico (mesmo volume) e caindo para copiar+excluir. */
    fun move(srcPath: String, dstPath: String, mode: ConflictMode): Boolean {
        val src = File(srcPath)
        if (!src.exists()) return false
        var dst = File(dstPath)
        if (src.absolutePath == dst.absolutePath) return true
        if (isInside(dst, src)) throw IOException("Não é possível mover uma pasta para dentro dela mesma")
        if (dst.exists()) {
            when (mode) {
                ConflictMode.SKIP -> return true
                ConflictMode.KEEP_BOTH -> dst = uniqueTarget(dst)
                ConflictMode.OVERWRITE -> {
                    if (src.isDirectory && dst.isDirectory) {
                        // Mescla: copia por cima e remove a origem.
                        return copyInternal(src, dst, mode) && src.deleteRecursively()
                    }
                    dst.deleteRecursively()
                }
            }
        }
        dst.parentFile?.mkdirs()
        if (src.renameTo(dst)) return true
        return copyInternal(src, dst, mode) && src.deleteRecursively()
    }

    private fun isInside(child: File, parent: File): Boolean =
        child.absolutePath.startsWith(parent.absolutePath + "/")
}
