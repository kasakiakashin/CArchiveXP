package com.local.carchivexp.data.vfs

import android.util.Xml
import com.local.carchivexp.RemoteFileEntry
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink
import okio.source
import org.xmlpull.v1.XmlPullParser
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Backend WebDAV (Nextcloud, ownCloud, pCloud, Koofr, NAS…).
 * Cópias e movimentações dentro do mesmo servidor usam COPY/MOVE nativos,
 * sem baixar nada para o celular.
 */
class WebDavFileSystem(
    baseUrl: String,
    username: String,
    password: String,
    private val locationId: String,
    private val displayName: String,
) : FileSystemProvider {
    override val id: String = "WebDAV"

    private val base: HttpUrl = (baseUrl.trimEnd('/') + "/").toHttpUrlOrNull()
        ?: throw VfsException("Endereço inválido")
    private val root = VfsPaths.virtualRoot(VfsPaths.DAV, locationId)
    private val authHeader: String? =
        if (username.isNotEmpty()) Credentials.basic(username, password, Charsets.UTF_8) else null

    private val client = sharedClient

    companion object {
        private val sharedClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(120, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
        }
        private val XML: MediaType = "application/xml; charset=utf-8".toMediaType()
        private const val PROPFIND_BODY = """<?xml version="1.0" encoding="utf-8"?>
<d:propfind xmlns:d="DAV:"><d:prop><d:displayname/><d:resourcetype/><d:getcontentlength/><d:getlastmodified/></d:prop></d:propfind>"""
    }

    // region HTTP

    private fun urlFor(path: String, trailingSlash: Boolean = false): HttpUrl {
        if (VfsPaths.relative(path).isEmpty()) return base
        val b = base.newBuilder()
        // remove o segmento vazio final da base ("…/dav/") antes de acrescentar
        if (base.pathSegments.lastOrNull() == "") b.removePathSegment(base.pathSegments.size - 1)
        VfsPaths.relative(path).split('/').filter { it.isNotEmpty() }.forEach { b.addPathSegment(it) }
        if (trailingSlash) b.addPathSegment("")
        return b.build()
    }

    private fun request(url: HttpUrl, method: String, body: RequestBody? = null, headers: Map<String, String> = emptyMap()): Response {
        val builder = Request.Builder().url(url).method(method, body)
        authHeader?.let { builder.header("Authorization", it) }
        headers.forEach { (k, v) -> builder.header(k, v) }
        val response = try {
            client.newCall(builder.build()).execute()
        } catch (e: IOException) {
            throw VfsException("Sem conexão com o servidor: ${e.message ?: e.javaClass.simpleName}")
        }
        when (response.code) {
            401 -> { response.close(); throw VfsException("Usuário ou senha incorretos") }
            403 -> { response.close(); throw VfsException("O servidor negou acesso") }
            507 -> { response.close(); throw VfsException("Sem espaço no servidor") }
        }
        return response
    }

    private inline fun <T> call(url: HttpUrl, method: String, body: RequestBody? = null, headers: Map<String, String> = emptyMap(), block: (Response) -> T): T =
        request(url, method, body, headers).use(block)

    private fun fail(response: Response, what: String): Nothing =
        throw VfsException("$what (HTTP ${response.code})")

    // endregion

    // region PROPFIND

    private data class DavItem(val segments: List<String>, val isDir: Boolean, val size: Long, val modified: Long)

    private fun propfind(path: String, depth: Int): List<DavItem>? {
        val url = urlFor(path, trailingSlash = depth == 1)
        return call(url, "PROPFIND", PROPFIND_BODY.toRequestBody(XML), mapOf("Depth" to depth.toString())) { r ->
            when (r.code) {
                207 -> parseMultistatus(r.body?.byteStream() ?: return@call emptyList())
                404 -> null
                else -> fail(r, "Falha ao listar")
            }
        }
    }

    private fun parseMultistatus(stream: InputStream): List<DavItem> {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        parser.setInput(stream, null)
        val items = ArrayList<DavItem>()
        var href: String? = null
        var isDir = false
        var size = 0L
        var modified = 0L
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "response" -> { href = null; isDir = false; size = 0L; modified = 0L }
                    "href" -> href = parser.nextText().trim()
                    "collection" -> isDir = true
                    "getcontentlength" -> size = parser.nextText().trim().toLongOrNull() ?: 0L
                    "getlastmodified" -> modified = parseDate(parser.nextText().trim())
                }
            } else if (event == XmlPullParser.END_TAG && parser.name == "response") {
                href?.let { h -> segmentsOf(h)?.let { items += DavItem(it, isDir, size, modified) } }
            }
            event = parser.next()
        }
        return items
    }

    /** Converte um href (absoluto ou só caminho) em segmentos já decodificados. */
    private fun segmentsOf(href: String): List<String>? {
        val url = if (href.startsWith("http://") || href.startsWith("https://")) href.toHttpUrlOrNull()
        else (base.scheme + "://" + base.host + (if (href.startsWith("/")) "" else "/") + href).toHttpUrlOrNull()
        return url?.pathSegments?.filter { it.isNotEmpty() }
    }

    private fun parseDate(s: String): Long = runCatching {
        SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("GMT") }.parse(s)?.time ?: 0L
    }.getOrDefault(0L)

    private fun toEntry(item: DavItem, path: String) = RemoteFileEntry(
        name = if (VfsPaths.isLocationRoot(path)) displayName else VfsPaths.name(path),
        path = path,
        isDirectory = item.isDir,
        size = if (item.isDir) 0L else item.size,
        lastModified = item.modified,
        permissions = if (item.isDir) "drw" else "-rw",
        childCount = -1,
    )

    // endregion

    /** Usado ao cadastrar: confirma URL e credenciais. */
    fun testConnection() {
        propfind(root, 0) ?: throw VfsException("Pasta não encontrada no servidor (HTTP 404)")
    }

    override fun list(path: String): List<RemoteFileEntry> {
        val items = propfind(path, 1) ?: throw VfsException("Pasta não encontrada")
        val selfSegments = urlFor(path).pathSegments.filter { it.isNotEmpty() }
        return items
            .filter { it.segments != selfSegments && it.segments.size == selfSegments.size + 1 }
            .map { toEntry(it, VfsPaths.join(path, it.segments.last())) }
    }

    override fun exists(path: String): Boolean = propfind(path, 0) != null

    override fun createDirectory(parentPath: String, name: String): String {
        val path = VfsPaths.join(parentPath, name)
        call(urlFor(path, trailingSlash = true), "MKCOL") { r ->
            when (r.code) {
                201, 200 -> Unit
                405 -> throw VfsException("Já existe um item chamado \"$name\"")
                409 -> throw VfsException("A pasta de destino não existe")
                else -> fail(r, "Não foi possível criar \"$name\"")
            }
        }
        return path
    }

    override fun delete(path: String): Boolean {
        if (VfsPaths.isLocationRoot(path)) throw VfsException("Remova o local pela gaveta lateral")
        return call(urlFor(path), "DELETE") { r -> r.isSuccessful || r.code == 404 }
    }

    override fun rename(path: String, newName: String): String {
        val parent = VfsPaths.parent(path) ?: throw VfsException("Não é possível renomear a raiz do local")
        val target = VfsPaths.join(parent, newName)
        if (!transfer("MOVE", path, target, overwrite = false)) throw VfsException("Já existe um item chamado \"$newName\"")
        return target
    }

    private fun transfer(method: String, src: String, dst: String, overwrite: Boolean): Boolean =
        call(
            urlFor(src), method,
            headers = mapOf(
                "Destination" to urlFor(dst).toString(),
                "Overwrite" to if (overwrite) "T" else "F",
                "Depth" to "infinity",
            ),
        ) { r ->
            when {
                r.isSuccessful -> true
                r.code == 412 -> false // destino existe e Overwrite: F
                else -> fail(r, if (method == "COPY") "Falha ao copiar" else "Falha ao mover")
            }
        }

    private fun resolveTarget(dstPath: String, isDir: Boolean, mode: ConflictMode): String? {
        if (!exists(dstPath)) return dstPath
        return when (mode) {
            ConflictMode.SKIP -> null
            ConflictMode.OVERWRITE -> dstPath
            ConflictMode.KEEP_BOTH -> {
                val parent = VfsPaths.parent(dstPath)!!
                val name = VfsPaths.name(dstPath)
                generateSequence(1) { it + 1 }
                    .map { VfsPaths.join(parent, VfsPaths.numbered(name, it, isDir)) }
                    .first { !exists(it) }
            }
        }
    }

    override fun copy(srcPath: String, dstPath: String, mode: ConflictMode): Boolean {
        val isDir = getDetails(srcPath)?.isDirectory ?: return false
        val target = resolveTarget(dstPath, isDir, mode) ?: return true
        return transfer("COPY", srcPath, target, overwrite = mode == ConflictMode.OVERWRITE)
    }

    override fun move(srcPath: String, dstPath: String, mode: ConflictMode): Boolean {
        if (VfsPaths.isInside(dstPath, srcPath)) throw VfsException("Não é possível mover uma pasta para dentro dela mesma")
        val isDir = getDetails(srcPath)?.isDirectory ?: return false
        val target = resolveTarget(dstPath, isDir, mode) ?: return true
        return transfer("MOVE", srcPath, target, overwrite = mode == ConflictMode.OVERWRITE)
    }

    override fun getDetails(path: String): RemoteFileEntry? =
        propfind(path, 0)?.firstOrNull()?.let { toEntry(it, path) }

    override fun read(path: String): InputStream {
        val response = request(urlFor(path), "GET")
        if (!response.isSuccessful) {
            response.use { fail(it, "Falha ao baixar") }
        }
        val body = response.body ?: run { response.close(); throw VfsException("Resposta vazia") }
        return object : FilterInputStream(body.byteStream()) {
            override fun close() {
                super.close()
                response.close()
            }
        }
    }

    override fun write(path: String, input: InputStream, size: Long) {
        val body = object : RequestBody() {
            override fun contentType(): MediaType = "application/octet-stream".toMediaType()
            override fun contentLength(): Long = size
            override fun isOneShot(): Boolean = true
            override fun writeTo(sink: BufferedSink) {
                sink.writeAll(input.source())
            }
        }
        call(urlFor(path), "PUT", body) { r ->
            if (!r.isSuccessful) fail(r, "Falha ao enviar ${VfsPaths.name(path)}")
        }
    }
}
