package io.pawviewer.app.data.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.zip.Inflater

@Serializable
data class ZipPageDescriptor(
    val url: String,
    val name: String,
    val offset: Long,
    val compressedSize: Long,
    val method: Int,
    val fileNameLength: Int,
    val totalSize: Long,
)

object ZipRangeReader {
    const val ZIP_VIRTUAL_HOST = "pawviewer-zip.local"
    private val JSON = Json { ignoreUnknownKeys = true }
    private const val MAX_ENTRY_BYTES = 45L * 1024L * 1024L

    fun listImagePageUrls(client: OkHttpClient, zipUrl: String): List<String> {
        val totalSize = fetchTotalSize(client, zipUrl) ?: return emptyList()
        if (totalSize < 22L) return emptyList()

        val tailSize = minOf(65_557L, totalSize)
        val tailStart = totalSize - tailSize
        val tail = fetchRange(client, zipUrl, tailStart, totalSize - 1) ?: return emptyList()

        var eocdPos = -1
        for (i in tail.size - 22 downTo 0) {
            if (tail[i] == 0x50.toByte() &&
                tail[i + 1] == 0x4b.toByte() &&
                tail[i + 2] == 0x05.toByte() &&
                tail[i + 3] == 0x06.toByte()
            ) {
                eocdPos = i
                break
            }
        }
        if (eocdPos < 0) return emptyList()

        val buf = ByteBuffer.wrap(tail).order(ByteOrder.LITTLE_ENDIAN)
        val entryCount = buf.getShort(eocdPos + 10).toInt() and 0xFFFF
        val cdSize = buf.getInt(eocdPos + 12).toLong() and 0xFFFFFFFFL
        val cdOffset = buf.getInt(eocdPos + 16).toLong() and 0xFFFFFFFFL

        if (entryCount == 0 || entryCount == 0xFFFF || cdSize <= 0L || cdOffset + cdSize > totalSize) {
            return emptyList()
        }

        val cdBytes = fetchRange(client, zipUrl, cdOffset, cdOffset + cdSize - 1) ?: return emptyList()
        val cdBuf = ByteBuffer.wrap(cdBytes).order(ByteOrder.LITTLE_ENDIAN)

        val entries = mutableListOf<ZipPageDescriptor>()
        var pos = 0
        var parsed = 0
        while (parsed < entryCount && pos + 46 <= cdBytes.size) {
            if (cdBuf.getInt(pos) != 0x02014b50) break
            val flags = cdBuf.getShort(pos + 8).toInt() and 0xFFFF
            val method = cdBuf.getShort(pos + 10).toInt() and 0xFFFF
            val compressedSize = cdBuf.getInt(pos + 20).toLong() and 0xFFFFFFFFL
            val nameLen = cdBuf.getShort(pos + 28).toInt() and 0xFFFF
            val extraLen = cdBuf.getShort(pos + 30).toInt() and 0xFFFF
            val commentLen = cdBuf.getShort(pos + 32).toInt() and 0xFFFF
            val localOffset = cdBuf.getInt(pos + 42).toLong() and 0xFFFFFFFFL
            val nameStart = pos + 46
            if (nameStart + nameLen > cdBytes.size) break

            val charset = if ((flags and 0x0800) != 0) StandardCharsets.UTF_8 else StandardCharsets.ISO_8859_1
            val name = String(cdBytes, nameStart, nameLen, charset)
            val encrypted = (flags and 0x0001) != 0

            if (!encrypted &&
                (method == 0 || method == 8) &&
                compressedSize in 1..MAX_ENTRY_BYTES &&
                !name.startsWith("__MACOSX/") &&
                !name.endsWith("/") &&
                name.isImageExtension()
            ) {
                entries.add(
                    ZipPageDescriptor(
                        url = zipUrl,
                        name = name,
                        offset = localOffset,
                        compressedSize = compressedSize,
                        method = method,
                        fileNameLength = nameLen,
                        totalSize = totalSize,
                    )
                )
            }

            pos = nameStart + nameLen + extraLen + commentLen
            parsed++
        }

        return entries
            .sortedWith { a, b -> naturalCompare(a.name, b.name) }
            .map { desc ->
                val encoded = android.net.Uri.encode(JSON.encodeToString(desc))
                val safeName = android.net.Uri.encode(desc.name.substringAfterLast('/'))
                "https://$ZIP_VIRTUAL_HOST/$safeName#$encoded"
            }
    }

    fun interceptor(): Interceptor = Interceptor { chain ->
        val request = chain.request()
        if (request.url.host != ZIP_VIRTUAL_HOST) return@Interceptor chain.proceed(request)

        val fragment = request.url.fragment
            ?: throw IOException("Descriptor ZIP faltante")
        val desc = JSON.decodeFromString<ZipPageDescriptor>(android.net.Uri.decode(fragment))

        val maxEnd = minOf(
            desc.offset + 30L + desc.fileNameLength + 1024L + desc.compressedSize - 1L,
            desc.totalSize - 1L,
        )
        val rangeReq = Request.Builder()
            .url(desc.url)
            .header("Range", "bytes=${desc.offset}-$maxEnd")
            .build()

        val rangeResp = chain.proceed(rangeReq)
        if (!rangeResp.isSuccessful && rangeResp.code != 206) {
            val code = rangeResp.code
            rangeResp.close()
            throw IOException("HTTP $code al leer entrada ZIP")
        }

        val raw = rangeResp.use { it.body?.bytes() } ?: throw IOException("Respuesta ZIP vacía")
        if (raw.size < 30) throw IOException("Cabecera local ZIP truncada")
        val buf = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        if (buf.getInt(0) != 0x04034b50) throw IOException("Firma ZIP local inválida")

        val localNameLen = buf.getShort(26).toInt() and 0xFFFF
        val localExtraLen = buf.getShort(28).toInt() and 0xFFFF
        val dataStart = 30 + localNameLen + localExtraLen
        val dataLen = desc.compressedSize.toInt()
        if (dataStart + dataLen > raw.size) {
            throw IOException("Entrada ZIP incompleta")
        }

        val imageBytes = if (desc.method == 0) {
            raw.copyOfRange(dataStart, dataStart + dataLen)
        } else {
            inflateRaw(raw, dataStart, dataLen)
        }

        val ext = desc.name.substringAfterLast('.').lowercase().let { if (it == "jpg") "jpeg" else it }
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(imageBytes.toResponseBody("image/$ext".toMediaType()))
            .build()
    }

    private fun inflateRaw(data: ByteArray, offset: Int, length: Int): ByteArray {
        val inflater = Inflater(true)
        return try {
            inflater.setInput(data, offset, length)
            val out = ByteArrayOutputStream(length * 2)
            val tmp = ByteArray(16 * 1024)
            while (!inflater.finished()) {
                val count = inflater.inflate(tmp)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    out.write(tmp, 0, count)
                }
            }
            out.toByteArray()
        } finally {
            inflater.end()
        }
    }

    private fun fetchTotalSize(client: OkHttpClient, url: String): Long? {
        val headReq = Request.Builder().url(url).head().build()
        runCatching {
            client.newCall(headReq).execute().use { resp ->
                val len = resp.header("Content-Length")?.toLongOrNull()
                if (resp.isSuccessful && len != null && len > 0L) return len
            }
        }
        val probeReq = Request.Builder().url(url).header("Range", "bytes=0-0").build()
        return runCatching {
            client.newCall(probeReq).execute().use { resp ->
                val cr = resp.header("Content-Range") ?: return null
                cr.substringAfter('/').toLongOrNull()
            }
        }.getOrNull()
    }

    private fun fetchRange(client: OkHttpClient, url: String, start: Long, end: Long): ByteArray? {
        val req = Request.Builder().url(url).header("Range", "bytes=$start-$end").build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) return null
                resp.body?.bytes()
            }
        }.getOrNull()
    }
}

fun naturalCompare(a: String, b: String): Int {
    var ia = 0
    var ib = 0
    while (ia < a.length && ib < b.length) {
        val ca = a[ia]
        val cb = b[ib]
        if (ca.isDigit() && cb.isDigit()) {
            var ea = ia
            while (ea < a.length && a[ea].isDigit()) ea++
            var eb = ib
            while (eb < b.length && b[eb].isDigit()) eb++
            val na = a.substring(ia, ea).trimStart('0').ifEmpty { "0" }
            val nb = b.substring(ib, eb).trimStart('0').ifEmpty { "0" }
            if (na.length != nb.length) return na.length - nb.length
            val cmp = na.compareTo(nb)
            if (cmp != 0) return cmp
            ia = ea
            ib = eb
        } else {
            val cmp = ca.lowercaseChar().compareTo(cb.lowercaseChar())
            if (cmp != 0) return cmp
            ia++
            ib++
        }
    }
    return a.length - b.length
}
