package io.pawviewer.app.data.network

import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class MegaException(message: String, val code: Int? = null) : IOException(message)

sealed class MegaLinkRef {
    data class FileLink(
        val fileId: String,
        val keyB64: String,
    ) : MegaLinkRef()

    data class FolderLink(
        val folderId: String,
        val keyB64: String,
        val focusId: String? = null,
        val focusIsFolder: Boolean = false,
    ) : MegaLinkRef()
}

data class MegaNode(
    val id: String,
    val parentId: String,
    val name: String,
    val isFolder: Boolean,
    val size: Long,
    val timestamp: Long,
    val aesKey: ByteArray,
    val nonce: ByteArray,
    val thumbHandle: String? = null,
    val previewHandle: String? = null,
    val folderId: String? = null,
    val publicFileId: String? = null,
) {
    val extension: String
        get() = name.substringAfterLast('.', "").lowercase()
}

data class MegaFolderListing(
    val rootId: String,
    val rootName: String,
    val nodesById: Map<String, MegaNode>,
    val childrenByParent: Map<String, List<MegaNode>>,
)

data class MegaDownloadInfo(
    val downloadUrl: String,
    val size: Long,
    val fileName: String?,
)

data class MegaZipEntry(
    val name: String,
    val compressionMethod: Int,
    val compressedSize: Long,
    val uncompressedSize: Long,
    val localHeaderOffset: Long,
) {
    val extension: String
        get() = name.substringAfterLast('.', "").lowercase()
}

sealed class MegaLoadResult {
    data class Folder(
        val listing: MegaFolderListing,
        val initialFolderId: String,
    ) : MegaLoadResult()

    data class SingleFile(
        val node: MegaNode,
        val downloadInfo: MegaDownloadInfo,
    ) : MegaLoadResult()
}

object MegaCrypto {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val NEW_FOLDER_REGEX = Regex(
        """mega\.(?:co\.)?(?:nz|io)/folder/([A-Za-z0-9_-]+)#([A-Za-z0-9_-]+)(?:/(folder|file)/([A-Za-z0-9_-]+))?""",
        RegexOption.IGNORE_CASE,
    )
    private val NEW_FILE_REGEX = Regex(
        """mega\.(?:co\.)?(?:nz|io)/file/([A-Za-z0-9_-]+)#([A-Za-z0-9_-]+)""",
        RegexOption.IGNORE_CASE,
    )
    private val OLD_FOLDER_REGEX = Regex(
        """mega\.(?:co\.)?(?:nz|io)/#F!([A-Za-z0-9_-]+)!([A-Za-z0-9_-]+)""",
        RegexOption.IGNORE_CASE,
    )
    private val OLD_FILE_REGEX = Regex(
        """mega\.(?:co\.)?(?:nz|io)/#!([A-Za-z0-9_-]+)!([A-Za-z0-9_-]+)""",
        RegexOption.IGNORE_CASE,
    )

    fun parseLink(url: String): MegaLinkRef? {
        val clean = url.trim()
        NEW_FOLDER_REGEX.find(clean)?.let { m ->
            return MegaLinkRef.FolderLink(
                folderId = m.groupValues[1],
                keyB64 = m.groupValues[2],
                focusIsFolder = m.groupValues[3].equals("folder", ignoreCase = true),
                focusId = m.groupValues[4].takeIf { it.isNotBlank() },
            )
        }
        NEW_FILE_REGEX.find(clean)?.let { m ->
            return MegaLinkRef.FileLink(
                fileId = m.groupValues[1],
                keyB64 = m.groupValues[2],
            )
        }
        OLD_FOLDER_REGEX.find(clean)?.let { m ->
            return MegaLinkRef.FolderLink(
                folderId = m.groupValues[1],
                keyB64 = m.groupValues[2],
            )
        }
        OLD_FILE_REGEX.find(clean)?.let { m ->
            return MegaLinkRef.FileLink(
                fileId = m.groupValues[1],
                keyB64 = m.groupValues[2],
            )
        }
        return null
    }

    fun b64UrlDecode(input: String): ByteArray {
        val normalized = input.trim().trimEnd('=').replace('-', '+').replace('_', '/')
        val pad = (4 - normalized.length % 4) % 4
        if (pad == 3) throw MegaException("Clave o atributo MEGA inválido")
        val padded = if (pad in 1..2) normalized + "=".repeat(pad) else normalized
        return Base64.decode(padded, Base64.DEFAULT)
    }

    fun deriveFileKey(packedKey: ByteArray): Pair<ByteArray, ByteArray> {
        if (packedKey.size < 24) throw MegaException("Clave de archivo MEGA incompleta")
        val aesKey = if (packedKey.size >= 32) {
            ByteArray(16) { i -> (packedKey[i].toInt() xor packedKey[i + 16].toInt()).toByte() }
        } else {
            packedKey.copyOf(16)
        }
        val nonce = packedKey.copyOfRange(16, 24)
        return aesKey to nonce
    }

    fun decryptEcbNoPadding(data: ByteArray, key: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/ECB/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"))
        return cipher.doFinal(data)
    }

    fun decryptAesCbcZeroIv(data: ByteArray, key: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/CBC/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(ByteArray(16)))
        return cipher.doFinal(data)
    }

    fun decryptAttributesName(encAttrB64: String, nodeAesKey: ByteArray): String? {
        return runCatching {
            val raw = b64UrlDecode(encAttrB64)
            if (raw.isEmpty() || raw.size % 16 != 0) return null
            val plain = decryptAesCbcZeroIv(raw, nodeAesKey)
            val text = String(plain, Charsets.UTF_8).trimEnd('\u0000')
            if (!text.startsWith("MEGA{")) return null
            val jsonPart = text.removePrefix("MEGA")
            val endIdx = jsonPart.lastIndexOf('}')
            if (endIdx < 0) return null
            val obj = json.parseToJsonElement(jsonPart.substring(0, endIdx + 1)).jsonObject
            obj["n"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun counterBlock(nonce: ByteArray, blockIndex: Long): ByteArray {
        val iv = ByteArray(16)
        System.arraycopy(nonce, 0, iv, 0, minOf(8, nonce.size))
        var idx = blockIndex
        for (i in 15 downTo 8) {
            iv[i] = (idx and 0xFFL).toByte()
            idx = idx ushr 8
        }
        return iv
    }

    fun createCtrCipher(aesKey: ByteArray, nonce: ByteArray, blockIndex: Long): Cipher {
        val cipher = Cipher.getInstance("AES/CTR/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(aesKey, "AES"),
            IvParameterSpec(counterBlock(nonce, blockIndex)),
        )
        return cipher
    }
}

object MegaClient {
    private const val API_ENDPOINT = "https://g.api.mega.co.nz/cs"
    private const val DOWNLOAD_BUFFER_SIZE = 64 * 1024
    private const val MAX_ZIP_PREVIEW_BYTES = 80L * 1024L * 1024L
    private const val MAX_CD_BYTES = 20L * 1024L * 1024L

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val BINARY_MEDIA_TYPE = "application/octet-stream".toMediaType()
    private val seqCounter = AtomicInteger(1)

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "avif")
    private val VIDEO_EXTS = setOf("mp4", "mkv", "webm", "mov", "m4v", "avi", "3gp", "ts")
    private val ZIP_EXTS = setOf("zip", "cbz")

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.MINUTES)
        .followRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    private val thumbCache = object : LruCache<String, ByteArray>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray): Int = value.size
    }

    fun getCachedThumbnail(nodeId: String): ByteArray? = thumbCache.get(nodeId)

    fun isImageName(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in IMAGE_EXTS
    fun isVideoName(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in VIDEO_EXTS
    fun isZipName(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in ZIP_EXTS

    suspend fun loadTarget(link: MegaLinkRef): MegaLoadResult = withContext(Dispatchers.IO) {
        when (link) {
            is MegaLinkRef.FolderLink -> {
                val listing = fetchFolderListing(link)
                val initial = if (link.focusIsFolder && link.focusId != null && link.focusId in listing.nodesById) {
                    link.focusId
                } else {
                    listing.rootId
                }
                MegaLoadResult.Folder(listing, initial)
            }
            is MegaLinkRef.FileLink -> {
                val packedKey = MegaCrypto.b64UrlDecode(link.keyB64)
                val (aesKey, nonce) = MegaCrypto.deriveFileKey(packedKey)
                val tempNode = MegaNode(
                    id = link.fileId,
                    parentId = "",
                    name = "archivo_${link.fileId}",
                    isFolder = false,
                    size = 0L,
                    timestamp = 0L,
                    aesKey = aesKey,
                    nonce = nonce,
                    publicFileId = link.fileId,
                )
                val info = getDownloadInfoBlocking(tempNode)
                val finalNode = tempNode.copy(
                    name = info.fileName ?: tempNode.name,
                    size = info.size,
                )
                MegaLoadResult.SingleFile(finalNode, info)
            }
        }
    }

    private fun fetchFolderListing(link: MegaLinkRef.FolderLink): MegaFolderListing {
        val folderKey = MegaCrypto.b64UrlDecode(link.keyB64)
        if (folderKey.size != 16) throw MegaException("Clave de carpeta MEGA inválida")

        val body = buildJsonArray {
            add(buildJsonObject {
                put("a", "f")
                put("c", 1)
                put("r", 1)
            })
        }.toString()

        val firstObj = postApiFirstObject(body, folderId = link.folderId)
        val rawArr = firstObj["f"]?.jsonArray ?: throw MegaException("La carpeta de MEGA está vacía o no se pudo leer")

        data class RawNode(
            val id: String,
            val parentId: String,
            val type: Int,
            val size: Long,
            val attr: String,
            val keyField: String,
            val fa: String?,
            val ts: Long,
        )

        val rawNodes = rawArr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val id = obj["h"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val type = obj["t"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            if (type != 0 && type != 1) return@mapNotNull null
            RawNode(
                id = id,
                parentId = obj["p"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                type = type,
                size = obj["s"]?.jsonPrimitive?.longOrNull ?: 0L,
                attr = obj["a"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                keyField = obj["k"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                fa = obj["fa"]?.jsonPrimitive?.contentOrNull,
                ts = obj["ts"]?.jsonPrimitive?.longOrNull ?: 0L,
            )
        }

        if (rawNodes.isEmpty()) throw MegaException("La carpeta de MEGA no contiene archivos accesibles")

        val allIds = rawNodes.map { it.id }.toSet()
        val rootRaw = rawNodes.firstOrNull { it.type == 1 && it.parentId !in allIds }
            ?: rawNodes.firstOrNull { it.type == 1 }
            ?: throw MegaException("No se encontró el nodo raíz de la carpeta")

        val nodesById = LinkedHashMap<String, MegaNode>(rawNodes.size)
        for (raw in rawNodes) {
            val isFolder = raw.type == 1
            val decoded = resolveNodeSecrets(
                keyField = raw.keyField,
                attrB64 = raw.attr,
                rootHandle = rootRaw.id,
                folderKey = folderKey,
                isFolder = isFolder,
            ) ?: continue

            val (aesKey, nonce, name) = decoded
            val (thumbHandle, previewHandle) = parseFileAttrs(raw.fa)
            nodesById[raw.id] = MegaNode(
                id = raw.id,
                parentId = raw.parentId,
                name = name ?: if (isFolder) "Carpeta" else "archivo_${raw.id}",
                isFolder = isFolder,
                size = raw.size,
                timestamp = raw.ts,
                aesKey = aesKey,
                nonce = nonce,
                thumbHandle = thumbHandle,
                previewHandle = previewHandle,
                folderId = link.folderId,
            )
        }

        val rootNode = nodesById[rootRaw.id]
            ?: throw MegaException("No se pudo desencriptar la carpeta raíz de MEGA")

        val childrenMap = HashMap<String, MutableList<MegaNode>>()
        for (node in nodesById.values) {
            if (node.id == rootNode.id) continue
            childrenMap.getOrPut(node.parentId) { mutableListOf() }.add(node)
        }

        val sortedChildren = childrenMap.mapValues { (_, list) ->
            list.sortedWith(
                compareBy<MegaNode> { if (it.isFolder) 0 else 1 }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            )
        }

        return MegaFolderListing(
            rootId = rootNode.id,
            rootName = rootNode.name,
            nodesById = nodesById,
            childrenByParent = sortedChildren,
        )
    }

    private fun resolveNodeSecrets(
        keyField: String,
        attrB64: String,
        rootHandle: String,
        folderKey: ByteArray,
        isFolder: Boolean,
    ): Triple<ByteArray, ByteArray, String?>? {
        if (keyField.isBlank()) return null
        val candidates = keyField.split('/').mapNotNull { part ->
            val colon = part.indexOf(':')
            if (colon <= 0 || colon >= part.lastIndex) return@mapNotNull null
            part.substring(0, colon) to part.substring(colon + 1)
        }.sortedBy { if (it.first == rootHandle) 0 else 1 }

        var fallback: Triple<ByteArray, ByteArray, String?>? = null
        for ((_, encKeyB64) in candidates) {
            val encBytes = runCatching { MegaCrypto.b64UrlDecode(encKeyB64) }.getOrNull() ?: continue
            val expectedLen = if (isFolder) 16 else 32
            if (encBytes.size != expectedLen && encBytes.size != 16 && encBytes.size != 32) continue
            val decKey = runCatching { MegaCrypto.decryptEcbNoPadding(encBytes, folderKey) }.getOrNull() ?: continue
            val (aesKey, nonce) = if (isFolder) {
                decKey.copyOf(16) to ByteArray(8)
            } else {
                runCatching { MegaCrypto.deriveFileKey(decKey) }.getOrNull() ?: continue
            }
            val decryptedName = if (attrB64.isNotBlank()) {
                MegaCrypto.decryptAttributesName(attrB64, aesKey)
            } else {
                null
            }
            if (decryptedName != null) {
                return Triple(aesKey, nonce, decryptedName)
            }
            if (fallback == null) {
                fallback = Triple(aesKey, nonce, null)
            }
        }
        return fallback
    }

    private fun parseFileAttrs(fa: String?): Pair<String?, String?> {
        if (fa.isNullOrBlank()) return null to null
        var thumb: String? = null
        var preview: String? = null
        fa.split('/').forEach { entry ->
            val starIdx = entry.indexOf('*')
            if (starIdx <= 0 || starIdx >= entry.lastIndex) return@forEach
            val handle = entry.substring(starIdx + 1).trim()
            val prefix = entry.substring(0, starIdx)
            val typeCode = prefix.substringAfter(':', prefix).trim()
            when (typeCode) {
                "0" -> thumb = handle
                "1" -> preview = handle
            }
        }
        return thumb to preview
    }

    suspend fun getDownloadInfo(node: MegaNode): MegaDownloadInfo = withContext(Dispatchers.IO) {
        getDownloadInfoBlocking(node)
    }

    fun getDownloadInfoBlocking(node: MegaNode): MegaDownloadInfo {
        val body = buildJsonArray {
            add(buildJsonObject {
                put("a", "g")
                put("g", 1)
                put("ssl", 2)
                if (!node.folderId.isNullOrBlank()) {
                    put("n", node.id)
                } else {
                    put("p", node.publicFileId ?: node.id)
                }
            })
        }.toString()

        val obj = postApiFirstObject(body, folderId = node.folderId)
        val dlUrl = obj["g"]?.jsonPrimitive?.contentOrNull
            ?: throw MegaException("MEGA no devolvió enlace de descarga (posible límite o archivo eliminado)")
        val size = obj["s"]?.jsonPrimitive?.longOrNull ?: node.size
        val encAttr = obj["at"]?.jsonPrimitive?.contentOrNull
        val fileName = if (!encAttr.isNullOrBlank()) {
            MegaCrypto.decryptAttributesName(encAttr, node.aesKey)
        } else {
            null
        }
        return MegaDownloadInfo(downloadUrl = dlUrl, size = size, fileName = fileName)
    }

    suspend fun fetchThumbnailBytes(node: MegaNode): ByteArray? = withContext(Dispatchers.IO) {
        thumbCache.get(node.id)?.let { return@withContext it }
        val handle = node.thumbHandle ?: node.previewHandle ?: return@withContext null
        val result = runCatching {
            val apiBody = buildJsonArray {
                add(buildJsonObject {
                    put("a", "ufa")
                    put("fah", handle)
                    put("ssl", 2)
                })
            }.toString()
            val obj = postApiFirstObject(apiBody, folderId = node.folderId)
            val baseUrl = obj["p"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null
            val handleBytes = MegaCrypto.b64UrlDecode(handle)
            if (handleBytes.size != 8) return@runCatching null

            val req = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/0")
                .post(handleBytes.toRequestBody(BINARY_MEDIA_TYPE))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val raw = resp.body?.bytes() ?: return@runCatching null
                if (raw.size < 28) return@runCatching null
                val encLen = readU32LE(raw, 8).toInt()
                val avail = raw.size - 12
                val alignedLen = (avail / 16) * 16
                if (alignedLen <= 0) return@runCatching null
                val plain = MegaCrypto.decryptAesCbcZeroIv(raw.copyOfRange(12, 12 + alignedLen), node.aesKey)
                val isJpeg = plain.size >= 4 &&
                    (plain[0].toInt() and 0xFF) == 0xFF &&
                    (plain[1].toInt() and 0xFF) == 0xD8
                if (!isJpeg) return@runCatching null
                val outLen = if (encLen in 1..plain.size) encLen else plain.size
                plain.copyOf(outLen)
            }
        }.getOrNull()

        if (result != null) {
            thumbCache.put(node.id, result)
        }
        result
    }

    suspend fun downloadToFile(
        node: MegaNode,
        targetFile: File,
        onProgress: (Long, Long) -> Unit = { _, _ -> },
    ): File = withContext(Dispatchers.IO) {
        targetFile.parentFile?.mkdirs()
        try {
            FileOutputStream(targetFile).use { out ->
                streamDecryptedToOutput(node, out, onProgress)
            }
            targetFile
        } catch (t: Throwable) {
            targetFile.delete()
            throw t
        }
    }

    suspend fun streamDecryptedToOutput(
        node: MegaNode,
        output: OutputStream,
        onProgress: (Long, Long) -> Unit = { _, _ -> },
    ) = withContext(Dispatchers.IO) {
        val info = getDownloadInfoBlocking(node)
        val total = info.size.takeIf { it > 0L } ?: node.size
        openDecryptStream(info.downloadUrl, node, start = 0L, exactLength = total).use { input ->
            val buf = ByteArray(DOWNLOAD_BUFFER_SIZE)
            var done = 0L
            onProgress(0L, total)
            while (true) {
                val read = input.read(buf)
                if (read == -1) break
                output.write(buf, 0, read)
                done += read.toLong()
                onProgress(done, total)
            }
            output.flush()
        }
    }

    suspend fun listZipEntries(node: MegaNode): List<MegaZipEntry> = withContext(Dispatchers.IO) {
        val info = getDownloadInfoBlocking(node)
        val fileSize = info.size.takeIf { it > 0L } ?: node.size
        if (fileSize < 22L) throw MegaException("El archivo ZIP parece estar vacío o dañado")

        val tailLen = minOf(fileSize, 65557L).toInt()
        val tailStart = fileSize - tailLen
        val tail = readExactRangeBlocking(info.downloadUrl, node, tailStart, tailLen)

        var eocdPos = -1
        for (i in tail.size - 22 downTo 0) {
            if (tail[i] == 0x50.toByte() &&
                tail[i + 1] == 0x4B.toByte() &&
                tail[i + 2] == 0x05.toByte() &&
                tail[i + 3] == 0x06.toByte()
            ) {
                eocdPos = i
                break
            }
        }
        if (eocdPos < 0) throw MegaException("No se encontró el índice ZIP. Descárgalo para abrirlo.")

        val totalEntries = readU16LE(tail, eocdPos + 10)
        val cdSize = readU32LE(tail, eocdPos + 12)
        val cdOffset = readU32LE(tail, eocdPos + 16)

        if (totalEntries == 0xFFFF || cdSize == 0xFFFFFFFFL || cdOffset == 0xFFFFFFFFL) {
            throw MegaException("Este archivo usa formato ZIP64; descárgalo para abrirlo.")
        }
        if (cdSize <= 0L || cdSize > MAX_CD_BYTES) {
            throw MegaException("El índice del ZIP es demasiado grande para vista previa.")
        }

        val cdBytes = if (cdOffset >= tailStart && cdOffset + cdSize <= fileSize) {
            val relStart = (cdOffset - tailStart).toInt()
            tail.copyOfRange(relStart, relStart + cdSize.toInt())
        } else {
            readExactRangeBlocking(info.downloadUrl, node, cdOffset, cdSize.toInt())
        }

        val entries = mutableListOf<MegaZipEntry>()
        var pos = 0
        while (pos + 46 <= cdBytes.size) {
            if (readU32LE(cdBytes, pos) != 0x02014B50L) break
            val method = readU16LE(cdBytes, pos + 10)
            val compSize = readU32LE(cdBytes, pos + 20)
            val uncompSize = readU32LE(cdBytes, pos + 24)
            val nameLen = readU16LE(cdBytes, pos + 28)
            val extraLen = readU16LE(cdBytes, pos + 30)
            val commentLen = readU16LE(cdBytes, pos + 32)
            val localOffset = readU32LE(cdBytes, pos + 42)
            val nameStart = pos + 46
            if (nameStart + nameLen > cdBytes.size) break
            val name = String(cdBytes, nameStart, nameLen, Charsets.UTF_8)
            pos = nameStart + nameLen + extraLen + commentLen
            if (!name.endsWith("/")) {
                entries.add(
                    MegaZipEntry(
                        name = name,
                        compressionMethod = method,
                        compressedSize = compSize,
                        uncompressedSize = uncompSize,
                        localHeaderOffset = localOffset,
                    )
                )
            }
        }

        entries.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    suspend fun extractZipEntryToFile(
        node: MegaNode,
        entry: MegaZipEntry,
        targetFile: File,
    ): File = withContext(Dispatchers.IO) {
        if (entry.compressedSize == 0xFFFFFFFFL || entry.localHeaderOffset == 0xFFFFFFFFL) {
            throw MegaException("Entrada ZIP64 no soportada en vista previa. Descarga el ZIP.")
        }
        if (entry.compressedSize > MAX_ZIP_PREVIEW_BYTES || entry.uncompressedSize > MAX_ZIP_PREVIEW_BYTES) {
            throw MegaException("El archivo dentro del ZIP es muy pesado para vista previa.")
        }
        val info = getDownloadInfoBlocking(node)
        val lh = readExactRangeBlocking(info.downloadUrl, node, entry.localHeaderOffset, 30)
        if (lh.size < 30 || readU32LE(lh, 0) != 0x04034B50L) {
            throw MegaException("Cabecera ZIP inválida para ${entry.name}")
        }
        val localNameLen = readU16LE(lh, 26)
        val localExtraLen = readU16LE(lh, 28)
        val dataOffset = entry.localHeaderOffset + 30L + localNameLen + localExtraLen

        targetFile.parentFile?.mkdirs()
        try {
            openDecryptStream(info.downloadUrl, node, dataOffset, entry.compressedSize).use { encStream ->
                when (entry.compressionMethod) {
                    0 -> FileOutputStream(targetFile).use { out -> encStream.copyTo(out, DOWNLOAD_BUFFER_SIZE) }
                    8 -> {
                        val inflater = Inflater(true)
                        try {
                            InflaterInputStream(encStream, inflater).use { inf ->
                                FileOutputStream(targetFile).use { out -> inf.copyTo(out, DOWNLOAD_BUFFER_SIZE) }
                            }
                        } finally {
                            inflater.end()
                        }
                    }
                    else -> throw MegaException("Compresión ZIP no soportada (método ${entry.compressionMethod})")
                }
            }
            targetFile
        } catch (t: Throwable) {
            targetFile.delete()
            throw t
        }
    }

    internal fun openRangeResponse(downloadUrl: String, alignedStart: Long, rangeEndInclusive: Long?): Response {
        val suffix = if (rangeEndInclusive != null) "$alignedStart-$rangeEndInclusive" else "$alignedStart-"
        val req = Request.Builder()
            .url("${downloadUrl.trimEnd('/')}/$suffix")
            .get()
            .build()
        val resp = httpClient.newCall(req).execute()
        if (resp.code == 509) {
            resp.close()
            throw MegaException("Cuota gratuita de MEGA alcanzada (HTTP 509)", 509)
        }
        return resp
    }

    private fun openDecryptStream(
        downloadUrl: String,
        node: MegaNode,
        start: Long,
        exactLength: Long,
    ): InputStream {
        if (exactLength <= 0L) return ByteArray(0).inputStream()
        val alignedStart = (start / 16L) * 16L
        val skip = (start - alignedStart).toInt()
        val blockIndex = start / 16L
        val rangeEnd = (start + exactLength - 1L).coerceAtLeast(alignedStart)

        var resp = openRangeResponse(downloadUrl, alignedStart, rangeEnd)
        if (resp.code == 403) {
            resp.close()
            val refreshed = getDownloadInfoBlocking(node)
            resp = openRangeResponse(refreshed.downloadUrl, alignedStart, rangeEnd)
        }
        if (!resp.isSuccessful) {
            val code = resp.code
            resp.close()
            throw MegaException("MEGA devolvió HTTP $code", code)
        }
        val bodyStream = resp.body?.byteStream() ?: run {
            resp.close()
            throw MegaException("Respuesta vacía de MEGA")
        }
        val cipher = MegaCrypto.createCtrCipher(node.aesKey, node.nonce, blockIndex)
        return MegaDecryptInputStream(resp, bodyStream, cipher, skip, exactLength)
    }

    private fun readExactRangeBlocking(
        downloadUrl: String,
        node: MegaNode,
        start: Long,
        length: Int,
    ): ByteArray {
        val out = ByteArray(length)
        openDecryptStream(downloadUrl, node, start, length.toLong()).use { input ->
            var offset = 0
            while (offset < length) {
                val read = input.read(out, offset, length - offset)
                if (read == -1) break
                offset += read
            }
            return if (offset == length) out else out.copyOf(offset)
        }
    }

    private fun postApiFirstObject(payloadJson: String, folderId: String?): JsonObject {
        val url = buildString {
            append(API_ENDPOINT)
            append("?id=")
            append(seqCounter.getAndIncrement())
            if (!folderId.isNullOrBlank()) {
                append("&n=")
                append(Uri.encode(folderId))
            }
        }
        val req = Request.Builder()
            .url(url)
            .post(payloadJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val raw = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw MegaException("Error al contactar MEGA (HTTP ${resp.code})", resp.code)
            }
            resp.body?.string() ?: throw MegaException("Respuesta vacía de MEGA")
        }

        val rootElem = runCatching { json.parseToJsonElement(raw) }.getOrElse {
            throw MegaException("Respuesta inesperada de la API de MEGA")
        }

        if (rootElem is JsonPrimitive) {
            val code = rootElem.intOrNull
            if (code != null && code < 0) throw MegaException(mapMegaErrorCode(code), code)
        }

        if (rootElem is JsonArray) {
            val first = rootElem.firstOrNull() ?: throw MegaException("MEGA devolvió una respuesta vacía")
            if (first is JsonPrimitive) {
                val code = first.intOrNull
                if (code != null && code < 0) throw MegaException(mapMegaErrorCode(code), code)
            }
            if (first is JsonObject) return first
        }

        throw MegaException("Formato inesperado de respuesta MEGA")
    }

    private fun mapMegaErrorCode(code: Int): String = when (code) {
        -2 -> "Enlace MEGA inválido o mal formado."
        -3, -4 -> "MEGA está ocupado temporalmente. Reintenta en unos segundos."
        -6 -> "Demasiadas solicitudes a MEGA. Espera un momento."
        -9 -> "Archivo o carpeta no encontrado en MEGA (borrado o movido)."
        -11 -> "Acceso denegado por MEGA."
        -14 -> "Clave de desencriptación inválida."
        -16 -> "Enlace bloqueado por MEGA."
        -17 -> "Límite de cuota de transferencia de MEGA excedido."
        -18 -> "Archivo temporalmente no disponible en MEGA."
        else -> "Error de MEGA (código $code)."
    }

    private fun readU16LE(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun readU32LE(bytes: ByteArray, offset: Int): Long =
        (bytes[offset].toLong() and 0xFFL) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFFL) shl 24)
}

private class MegaDecryptInputStream(
    private val response: Response,
    private val source: InputStream,
    private val cipher: Cipher,
    private var skipRemaining: Int,
    private var bytesRemaining: Long,
) : InputStream() {
    private val encBuf = ByteArray(16 * 1024)
    private val decBuf = ByteArray(16 * 1024 + 16)
    private val oneByte = ByteArray(1)

    override fun read(): Int {
        val n = read(oneByte, 0, 1)
        return if (n <= 0) -1 else (oneByte[0].toInt() and 0xFF)
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        if (bytesRemaining <= 0L) return -1

        while (skipRemaining > 0) {
            val toRead = minOf(skipRemaining, encBuf.size)
            val r = source.read(encBuf, 0, toRead)
            if (r == -1) return -1
            cipher.update(encBuf, 0, r, decBuf, 0)
            skipRemaining -= r
        }

        val maxRead = minOf(len.toLong(), bytesRemaining, encBuf.size.toLong()).toInt()
        val r = source.read(encBuf, 0, maxRead)
        if (r == -1) return -1
        val produced = cipher.update(encBuf, 0, r, decBuf, 0)
        val count = minOf(produced, len)
        if (count > 0) {
            System.arraycopy(decBuf, 0, b, off, count)
            bytesRemaining -= count.toLong()
        }
        return count
    }

    override fun close() {
        runCatching { source.close() }
        runCatching { response.close() }
    }
}

@UnstableApi
class MegaDecryptDataSource(
    private val node: MegaNode,
    initialDownloadUrl: String? = null,
) : BaseDataSource(true) {
    private var cachedUrl: String? = initialDownloadUrl
    private var activeUri: Uri? = null
    private var response: Response? = null
    private var sourceStream: InputStream? = null
    private var cipher: Cipher? = null
    private var skipRemaining = 0
    private var bytesRemaining = 0L
    private var opened = false

    private val encBuf = ByteArray(64 * 1024)
    private val decBuf = ByteArray(64 * 1024 + 16)

    override fun open(dataSpec: DataSpec): Long {
        activeUri = dataSpec.uri
        transferInitializing(dataSpec)

        val info = if (cachedUrl == null || node.size <= 0L) {
            val fresh = MegaClient.getDownloadInfoBlocking(node)
            cachedUrl = fresh.downloadUrl
            fresh
        } else {
            MegaDownloadInfo(cachedUrl!!, node.size, node.name)
        }

        val totalSize = info.size.takeIf { it > 0L } ?: node.size
        val pos = dataSpec.position
        if (pos > totalSize) {
            throw EOFException("Posición fuera de rango en archivo MEGA")
        }
        if (pos == totalSize) {
            bytesRemaining = 0L
            opened = true
            transferStarted(dataSpec)
            return 0L
        }

        val length = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            minOf(dataSpec.length, totalSize - pos)
        } else {
            totalSize - pos
        }
        bytesRemaining = length

        val alignedStart = (pos / 16L) * 16L
        skipRemaining = (pos - alignedStart).toInt()
        val blockIndex = pos / 16L
        val endInclusive = pos + length - 1L

        var resp = MegaClient.openRangeResponse(info.downloadUrl, alignedStart, endInclusive)
        if (resp.code == 403) {
            resp.close()
            val refreshed = MegaClient.getDownloadInfoBlocking(node)
            cachedUrl = refreshed.downloadUrl
            resp = MegaClient.openRangeResponse(refreshed.downloadUrl, alignedStart, endInclusive)
        }
        if (!resp.isSuccessful) {
            val code = resp.code
            resp.close()
            throw MegaException("MEGA devolvió HTTP $code", code)
        }

        val stream = resp.body?.byteStream() ?: run {
            resp.close()
            throw MegaException("Respuesta vacía de MEGA")
        }

        response = resp
        sourceStream = stream
        cipher = MegaCrypto.createCtrCipher(node.aesKey, node.nonce, blockIndex)
        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining <= 0L) return C.RESULT_END_OF_INPUT
        val stream = sourceStream ?: return C.RESULT_END_OF_INPUT
        val activeCipher = cipher ?: return C.RESULT_END_OF_INPUT

        while (skipRemaining > 0) {
            val toRead = minOf(skipRemaining, encBuf.size)
            val r = stream.read(encBuf, 0, toRead)
            if (r == -1) return C.RESULT_END_OF_INPUT
            activeCipher.update(encBuf, 0, r, decBuf, 0)
            skipRemaining -= r
        }

        val maxRead = minOf(length.toLong(), bytesRemaining, encBuf.size.toLong()).toInt()
        val r = stream.read(encBuf, 0, maxRead)
        if (r == -1) return C.RESULT_END_OF_INPUT
        val produced = activeCipher.update(encBuf, 0, r, decBuf, 0)
        val count = minOf(produced, length)
        if (count > 0) {
            System.arraycopy(decBuf, 0, buffer, offset, count)
            bytesRemaining -= count.toLong()
            bytesTransferred(count)
        }
        return count
    }

    override fun getUri(): Uri? = activeUri

    override fun close() {
        activeUri = null
        runCatching { sourceStream?.close() }
        runCatching { response?.close() }
        sourceStream = null
        response = null
        cipher = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    class Factory(
        private val node: MegaNode,
        private val initialDownloadUrl: String? = null,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = MegaDecryptDataSource(node, initialDownloadUrl)
    }
}
