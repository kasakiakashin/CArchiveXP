package com.local.carchivexp.data.vfs

/**
 * Utilitários de caminho do VFS. Há dois formatos:
 * - Caminhos do aparelho: absolutos, ex. `/storage/emulated/0/Download`.
 * - Caminhos virtuais de locais adicionados: `<esquema>://<id>/<relativo>`,
 *   ex. `dav://a1b2/Fotos/2026` ou `saf://c3d4` (raiz do local).
 *
 * java.io.File não serve para os virtuais (colapsa o "//"), por isso tudo passa por aqui.
 */
object VfsPaths {
    const val SAF = "saf"
    const val DAV = "dav"

    fun isVirtual(path: String): Boolean = path.contains("://")

    fun scheme(path: String): String? = if (isVirtual(path)) path.substringBefore("://") else null

    fun locationId(path: String): String = path.substringAfter("://").substringBefore('/')

    /** Parte relativa sem barras nas pontas ("" na raiz do local). */
    fun relative(path: String): String = path.substringAfter("://").substringAfter('/', "").trim('/')

    fun rootOf(path: String): String = "${scheme(path)}://${locationId(path)}"

    fun virtualRoot(scheme: String, id: String) = "$scheme://$id"

    fun isLocationRoot(path: String): Boolean = isVirtual(path) && relative(path).isEmpty()

    fun parent(path: String): String? {
        if (isVirtual(path)) {
            val rel = relative(path)
            if (rel.isEmpty()) return null
            val up = rel.substringBeforeLast('/', "")
            return if (up.isEmpty()) rootOf(path) else "${rootOf(path)}/$up"
        }
        if (path == "/" || path.isEmpty()) return null
        val idx = path.trimEnd('/').lastIndexOf('/')
        return if (idx <= 0) "/" else path.substring(0, idx)
    }

    fun name(path: String): String {
        if (isVirtual(path)) {
            val rel = relative(path)
            return if (rel.isEmpty()) locationId(path) else rel.substringAfterLast('/')
        }
        return path.trimEnd('/').substringAfterLast('/').ifEmpty { "/" }
    }

    fun join(dir: String, name: String): String = if (dir.endsWith("/")) "$dir$name" else "$dir/$name"

    fun isInside(child: String, parent: String): Boolean = child.startsWith(parent.trimEnd('/') + "/")

    /** "nome.ext" -> "nome (n).ext" (pastas não têm extensão separada). */
    fun numbered(name: String, n: Int, isDirectory: Boolean): String {
        val dot = name.lastIndexOf('.')
        return if (!isDirectory && dot > 0) "${name.substring(0, dot)} ($n)${name.substring(dot)}"
        else "$name ($n)"
    }
}
