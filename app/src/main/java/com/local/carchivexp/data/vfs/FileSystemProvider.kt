package com.local.carchivexp.data.vfs

import com.local.carchivexp.RemoteFileEntry
import java.io.InputStream

/** Contrato comum a todos os backends do VFS. Todas as chamadas são bloqueantes (use Dispatchers.IO). */
interface FileSystemProvider {
    val id: String

    /**
     * true se [copy]/[move] funcionam entre dois caminhos deste mesmo backend sem
     * passar os bytes pelo app (rename do sistema, COPY/MOVE do servidor…).
     */
    val nativeTransfer: Boolean get() = true

    fun list(path: String): List<RemoteFileEntry>
    fun exists(path: String): Boolean
    /** Cria [name] dentro de [parentPath]. Retorna o caminho completo criado. */
    fun createDirectory(parentPath: String, name: String): String
    fun delete(path: String): Boolean
    /** Renomeia dentro da mesma pasta. Retorna o novo caminho completo. */
    fun rename(path: String, newName: String): String
    /** [dstPath] é o caminho final completo do item copiado. */
    fun copy(srcPath: String, dstPath: String, mode: ConflictMode): Boolean
    fun move(srcPath: String, dstPath: String, mode: ConflictMode): Boolean
    fun getDetails(path: String): RemoteFileEntry?

    /** Abre o conteúdo de um arquivo para leitura. Quem chama fecha o stream. */
    fun read(path: String): InputStream
    /** Cria (ou substitui) o arquivo [path] com o conteúdo de [input]. [size] pode ser -1. */
    fun write(path: String, input: InputStream, size: Long)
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
