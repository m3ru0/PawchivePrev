package io.pawviewer.app.data.network

import android.content.Context
import io.pawviewer.app.data.model.CreatorDetail
import io.pawviewer.app.data.model.CreatorSummary
import io.pawviewer.app.data.model.MediaImageItem
import io.pawviewer.app.data.model.PostDetail
import io.pawviewer.app.data.model.PostSummary
import io.pawviewer.app.data.prefs.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.Dispatcher
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.jsoup.Jsoup
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class AuthRequiredException(message: String = "Inicia sesión en tu cuenta desde WebView") : IOException(message)
class HttpStatusException(val code: Int, message: String = "Error HTTP $code") : IOException(message)

class PawchiveClient(
    context: Context,
    private val preferences: AppPreferences,
    val cookieJar: WebViewCookieJar,
) {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    @Volatile
    private var fileServersUnreachable = false

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 64
                maxRequestsPerHost = 15
            }
        )
        .cookieJar(cookieJar)
        .addInterceptor(ZipRangeReader.interceptor())
        .addInterceptor(::apiAcceptInterceptor)
        .addInterceptor(::thumbnailInterceptor)
        .addInterceptor(AdaptiveRateLimitInterceptor())
        .cache(
            Cache(
                directory = File(context.externalCacheDir ?: context.cacheDir, "pawviewer_http_cache"),
                maxSize = 50L * 1024L * 1024L,
            )
        )
        .pingInterval(20, TimeUnit.SECONDS)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.MINUTES)
        .build()

    // Dedicated client for Coil so images stay out of OkHttp's 50MiB API cache (matching Kemono.kt)
    val imageOkHttpClient: OkHttpClient = okHttpClient.newBuilder()
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .cacheControl(CacheControl.Builder().noStore().build())
                .build()
            chain.proceed(req)
        }
        .build()

    private fun apiAcceptInterceptor(chain: Interceptor.Chain): Response {
        val req = chain.request()
        if (req.url.pathSegments.firstOrNull() != "api") return chain.proceed(req)
        return chain.proceed(
            req.newBuilder()
                .header("Accept", "text/css")
                .header("User-Agent", MOBILE_USER_AGENT)
                .build()
        )
    }

    private fun thumbnailInterceptor(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.url.host == ZipRangeReader.ZIP_VIRTUAL_HOST) return chain.proceed(request)

        val settings = preferences.cachedSettings
        val fallbackUrl = request.url.toThumbnailUrl(settings.imgUrl)
            ?: return chain.proceed(request)

        if (settings.useLowResImg) {
            val thumbResp = chain.proceed(request.newBuilder().url(fallbackUrl).build())
            if (thumbResp.isSuccessful || thumbResp.code == 429) return thumbResp
            thumbResp.close()
            return chain.proceed(request)
        }

        if (!settings.fallbackLowResImg) {
            return chain.proceed(request)
        }

        val isFileServer = request.url.pathSegments.firstOrNull() == "data"
        var failedWithIo = false
        if (!isFileServer || !fileServersUnreachable) {
            try {
                val resp = chain.proceed(request)
                if (resp.isSuccessful || resp.code == 429) return resp
                resp.close()
            } catch (e: IOException) {
                if (chain.call().isCanceled()) throw e
                failedWithIo = true
            }
        }

        val fallbackResp = chain.proceed(request.newBuilder().url(fallbackUrl).build())
        if (isFileServer && failedWithIo && fallbackResp.isSuccessful) {
            fileServersUnreachable = true
        }
        if (isFileServer && (failedWithIo || fileServersUnreachable) && fallbackResp.code == 404) {
            fallbackResp.close()
            throw IOException("Servidor de imágenes inaccesible, prueba otra red")
        }
        return fallbackResp
    }

    private fun HttpUrl.toThumbnailUrl(imgUrl: String): HttpUrl? = when {
        pathSegments.firstOrNull() == "data" && encodedPath.isImageExtension() ->
            "$imgUrl/thumbnail$encodedPath".toHttpUrlOrNull()
        pathSegments.firstOrNull() == "f" && fragment?.isImageExtension() == true ->
            "$imgUrl/thumbnail/data$fragment".toHttpUrlOrNull()
        else -> null
    }

    fun resetFileServerFlag() {
        fileServersUnreachable = false
    }

    fun clearHttpCache() {
        runCatching { okHttpClient.cache?.evictAll() }
    }

    suspend fun fetchAllCreators(forceRefresh: Boolean = false): List<KemonoCreatorDto> = withContext(Dispatchers.IO) {
        val baseUrl = preferences.getCurrent().normalizedBaseUrl
        val url = "$baseUrl/$API_PATH/creators"
        val cacheControl = if (forceRefresh) {
            CacheControl.Builder().noCache().build()
        } else {
            CacheControl.Builder().maxStale(30, TimeUnit.MINUTES).build()
        }
        val body = getString(url, cacheControl)
        json.decodeFromString<List<KemonoCreatorDto>>(body)
            .filter { it.service != "discord" }
    }

    suspend fun fetchPostsPage(offset: Int, query: String): List<KemonoPostDto> = withContext(Dispatchers.IO) {
        val baseUrl = preferences.getCurrent().normalizedBaseUrl
        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegments("$API_PATH/posts")
            .addQueryParameter("o", offset.toString())
            .apply {
                if (query.isNotBlank()) addQueryParameter("q", query.trim())
            }
            .build()
            .toString()

        val raw = getString(url)
        val elem = json.decodeFromString<JsonElement>(raw)
        val arrayElem = (elem as? JsonObject)?.get("posts") ?: elem
        json.decodeFromJsonElement<List<KemonoPostDto>>(arrayElem)
    }

    suspend fun fetchCreatorDetail(service: String, userId: String): CreatorDetail = coroutineScope {
        val baseUrl = preferences.getCurrent().normalizedBaseUrl
        val showFancards = preferences.getCurrent().showFancards && service == "fanbox"

        val profileDeferred = async(Dispatchers.IO) { fetchCreatorProfileOrNull(service, userId) }
        val tagsDeferred = async(Dispatchers.IO) {
            fetchOptionalList<KemonoTagDto>("$baseUrl/$API_PATH/$service/user/$userId/tags")
        }
        val announcementsDeferred = async(Dispatchers.IO) {
            fetchOptionalList<KemonoAnnouncementDto>("$baseUrl/$API_PATH/$service/user/$userId/announcements")
        }
        val linksDeferred = async(Dispatchers.IO) {
            fetchOptionalList<KemonoCreatorDto>("$baseUrl/$API_PATH/$service/user/$userId/links")
                .filter { it.service != "discord" }
        }
        val fancardsDeferred = if (showFancards) {
            async(Dispatchers.IO) {
                fetchOptionalList<KemonoFancardDto>("$baseUrl/$API_PATH/fanbox/user/$userId/fancards")
                    .any { it.isValidImage }
            }
        } else null

        val profile = profileDeferred.await()?.toSummary()
            ?: CreatorSummary(service = service, id = userId, name = userId, publicId = null, indexedMs = 0L, updatedMs = 0L, favoritedCount = -1)
        val tags = tagsDeferred.await()
            .sortedByDescending { it.postCount }
            .mapNotNull { it.tag.trim().takeIf(String::isNotEmpty) }
            .distinct()
        val announcements = announcementsDeferred.await()
            .map { it.toModel(baseUrl) }
            .filter { it.text.isNotBlank() }
            .sortedByDescending { it.addedMs }
        val links = linksDeferred.await().map { it.toSummary() }

        CreatorDetail(
            summary = profile,
            tags = tags,
            announcements = announcements,
            linkedAccounts = links,
            hasFancards = fancardsDeferred?.await() == true,
        )
    }

    suspend fun fetchCreatorPosts(
        service: String,
        userId: String,
        offset: Int,
        creatorName: String? = null,
    ): Pair<List<PostSummary>, Boolean> = withContext(Dispatchers.IO) {
        val settings = preferences.getCurrent()
        val url = "${settings.normalizedBaseUrl}/$API_PATH/$service/user/$userId/posts?o=$offset"
        val raw = getStringWithRetry(url)
        val page = json.decodeFromString<List<KemonoPostDto>>(raw)
        val mapped = page.map { it.toSummary(creatorName, settings.normalizedBaseUrl, settings.postDatePref) }
        mapped to (page.size == PAGE_POST_LIMIT)
    }

    suspend fun fetchCreatorFancards(userId: String): List<MediaImageItem> = withContext(Dispatchers.IO) {
        val settings = preferences.getCurrent()
        val url = "${settings.normalizedBaseUrl}/$API_PATH/fanbox/user/$userId/fancards"
        val list = fetchOptionalList<KemonoFancardDto>(url).filter { it.isValidImage }
        list.map { card ->
            val full = "${settings.imgUrl}${card.thumbnailPath()}"
            MediaImageItem(url = full, fallbackThumbnailUrl = full, name = "${card.hash}${card.ext}")
        }
    }

    suspend fun fetchPostDetail(service: String, userId: String, postId: String): PostDetail = coroutineScope {
        val settings = preferences.getCurrent()
        val baseUrl = settings.normalizedBaseUrl
        val imgUrl = settings.imgUrl

        val creatorDeferred = async(Dispatchers.IO) { fetchCreatorProfileOrNull(service, userId) }
        val postDeferred = async(Dispatchers.IO) {
            val raw = getStringWithRetry("$baseUrl/$API_PATH/$service/user/$userId/post/$postId")
            decodePost(raw)
        }

        val post = postDeferred.await()
        val creatorName = creatorDeferred.await()?.name
        val summary = post.toSummary(creatorName, baseUrl, settings.postDatePref)

        val contentImages = post.contentImageItems(baseUrl)
        val fileImages = post.images.map { file ->
            val fullUrl = file.resolveImageUrl(baseUrl, imgUrl, post.hasFull, settings.fallbackLowResImg)
            val thumbUrl = "$imgUrl${file.thumbnailPath()}"
            MediaImageItem(
                url = fullUrl,
                fallbackThumbnailUrl = thumbUrl,
                name = file.name ?: file.path?.substringAfterLast('/'),
            )
        }

        val zipImages = if (settings.includeZipImages && post.zips.isNotEmpty()) {
            post.zips.map { zip ->
                async(Dispatchers.IO) {
                    val zipUrl = zip.dataUrl(baseUrl)
                    ZipRangeReader.listImagePageUrls(okHttpClient, zipUrl).map { virtualUrl ->
                        MediaImageItem(
                            url = virtualUrl,
                            name = virtualUrl.substringAfterLast('/').substringBefore('#'),
                            fromZip = true,
                        )
                    }
                }
            }.awaitAll().flatten()
        } else {
            emptyList()
        }

        val videos = post.extractVideoItems(baseUrl)
        val links = post.extractExternalLinks(baseUrl)
        val contentHtml = post.content.orEmpty()
        val plainText = if (contentHtml.isNotBlank()) {
            Jsoup.parseBodyFragment(contentHtml, baseUrl).wholeText().trim()
        } else {
            ""
        }

        PostDetail(
            summary = summary.copy(
                imageCount = contentImages.size + fileImages.size + zipImages.size,
                videoCount = videos.size,
                linkCount = links.size,
                zipCount = post.zips.size,
            ),
            contentHtml = contentHtml,
            contentPlainText = plainText,
            images = contentImages + fileImages + zipImages,
            videos = videos,
            externalLinks = links,
            zipCount = post.zips.size,
            zipImagesLoaded = settings.includeZipImages,
        )
    }

    suspend fun fetchFavoriteCreatorsFromAccount(): List<KemonoFavoritesDto> = withContext(Dispatchers.IO) {
        val baseUrl = preferences.getCurrent().normalizedBaseUrl
        val url = "$baseUrl/$API_PATH/account/favorites?type=artist"
        val req = Request.Builder().url(url).get().build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (resp.code == 401 || resp.code == 403) throw AuthRequiredException()
            if (!resp.isSuccessful) throw HttpStatusException(resp.code)
            val body = resp.body?.string() ?: "[]"
            json.decodeFromString<List<KemonoFavoritesDto>>(body)
        }
    }

    suspend fun fetchFavoritePostsFromAccount(): List<KemonoPostDto> = withContext(Dispatchers.IO) {
        val baseUrl = preferences.getCurrent().normalizedBaseUrl
        val url = "$baseUrl/$API_PATH/account/favorites?type=post"
        val req = Request.Builder().url(url).get().build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (resp.code == 401 || resp.code == 403) throw AuthRequiredException()
            if (!resp.isSuccessful) throw HttpStatusException(resp.code)
            val body = resp.body?.string() ?: "[]"
            json.decodeFromString<List<KemonoPostDto>>(body)
        }
    }

    suspend fun setCreatorFavoriteOnAccount(service: String, creatorId: String, favorite: Boolean): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                val baseUrl = preferences.getCurrent().normalizedBaseUrl
                val url = "$baseUrl/$API_PATH/favorites/creator/$service/$creatorId"
                val builder = Request.Builder().url(url)
                val req = if (favorite) builder.post("".toRequestBody(null)).build() else builder.delete().build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 401 || resp.code == 403) throw AuthRequiredException()
                    resp.isSuccessful
                }
            }
        }

    suspend fun setPostFavoriteOnAccount(
        service: String,
        userId: String,
        postId: String,
        favorite: Boolean,
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = preferences.getCurrent().normalizedBaseUrl
            val url = "$baseUrl/$API_PATH/favorites/post/$service/$userId/$postId"
            val builder = Request.Builder().url(url)
            val req = if (favorite) builder.post("".toRequestBody(null)).build() else builder.delete().build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403) throw AuthRequiredException()
                resp.isSuccessful
            }
        }
    }

    private fun decodePost(raw: String): KemonoPostDto {
        val obj = json.decodeFromString<JsonObject>(raw)
        if ("post" !in obj) {
            return json.decodeFromJsonElement(obj)
        }
        val wrapped = json.decodeFromJsonElement<KemonoPostResponseDto>(obj)
        return wrapped.post.apply { fillServers(wrapped.servers) }
    }

    private suspend fun fetchCreatorProfileOrNull(service: String, userId: String): KemonoCreatorDto? {
        val baseUrl = preferences.getCurrent().normalizedBaseUrl
        val url = "$baseUrl/$API_PATH/$service/user/$userId/profile"
        val req = Request.Builder().url(url).get().build()
        return okHttpClient.newCall(req).execute().use { resp ->
            if (resp.code == 404) return null
            if (!resp.isSuccessful) throw HttpStatusException(resp.code)
            val body = resp.body?.string() ?: return null
            json.decodeFromString<KemonoCreatorDto>(body)
        }
    }

    private inline fun <reified T> fetchOptionalList(url: String): List<T> {
        val req = Request.Builder().url(url).get().build()
        return runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string() ?: return emptyList()
                json.decodeFromString<List<T>>(body)
            }
        }.getOrDefault(emptyList())
    }

    private fun getString(url: String, cacheControl: CacheControl? = null): String {
        val builder = Request.Builder().url(url).get()
        if (cacheControl != null) builder.cacheControl(cacheControl)
        return okHttpClient.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) throw HttpStatusException(resp.code)
            resp.body?.string() ?: throw IOException("Respuesta vacía")
        }
    }

    private suspend fun getStringWithRetry(url: String): String {
        var lastCode = 0
        repeat(3) { attempt ->
            val req = Request.Builder().url(url).get().build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    return resp.body?.string() ?: throw IOException("Respuesta vacía")
                }
                lastCode = resp.code
            }
            if (lastCode !in 500..599) throw HttpStatusException(lastCode)
            if (attempt < 2) delay((1L shl attempt) * 1000L)
        }
        throw HttpStatusException(lastCode)
    }

    companion object {
        const val API_PATH = "api/v1"
        const val PAGE_POST_LIMIT = 50
        const val PAGE_CREATORS_LIMIT = 50
        const val MOBILE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
