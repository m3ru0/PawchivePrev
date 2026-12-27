package io.pawviewer.app.data.repository

import io.pawviewer.app.data.local.AppDatabase
import io.pawviewer.app.data.local.FavoriteCreatorEntity
import io.pawviewer.app.data.local.FavoritePostEntity
import io.pawviewer.app.data.local.HistoryEntity
import io.pawviewer.app.data.model.BackupCreator
import io.pawviewer.app.data.model.BackupPost
import io.pawviewer.app.data.model.CreatorDetail
import io.pawviewer.app.data.model.CreatorSummary
import io.pawviewer.app.data.model.ExploreFilter
import io.pawviewer.app.data.model.FavoritesBackup
import io.pawviewer.app.data.model.FavoritesFilterMode
import io.pawviewer.app.data.model.MediaImageItem
import io.pawviewer.app.data.model.PostDetail
import io.pawviewer.app.data.model.PostSummary
import io.pawviewer.app.data.model.SortOption
import io.pawviewer.app.data.model.SyncSummary
import io.pawviewer.app.data.model.TriStateFilter
import io.pawviewer.app.data.model.serviceDisplayName
import io.pawviewer.app.data.network.AuthRequiredException
import io.pawviewer.app.data.network.KemonoCreatorDto
import io.pawviewer.app.data.network.KemonoPostDto
import io.pawviewer.app.data.network.PawchiveClient
import io.pawviewer.app.data.prefs.AppPreferences
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString

data class PagedResult<T>(
    val items: List<T>,
    val hasMore: Boolean,
)

class PawchiveRepository(
    val client: PawchiveClient,
    private val db: AppDatabase,
    val preferences: AppPreferences,
) {
    private var cachedCreators: List<KemonoCreatorDto>? = null

    val favoriteCreatorsFlow: Flow<List<FavoriteCreatorEntity>> = db.favoriteCreatorDao().observeAll()
    val favoritePostsFlow: Flow<List<FavoritePostEntity>> = db.favoritePostDao().observeAll()
    val favoriteCreatorKeysFlow: Flow<List<String>> = db.favoriteCreatorDao().observeAllKeys()
    val favoritePostKeysFlow: Flow<List<String>> = db.favoritePostDao().observeAllKeys()
    val historyFlow: Flow<List<HistoryEntity>> = db.historyDao().observeRecent()

    fun observeIsCreatorFavorite(key: String): Flow<Boolean> =
        db.favoriteCreatorDao().observeIsFavorite(key)

    fun observeIsPostFavorite(key: String): Flow<Boolean> =
        db.favoritePostDao().observeIsFavorite(key)

    suspend fun searchCreators(
        page: Int,
        query: String,
        filter: ExploreFilter,
        forceRefresh: Boolean = false,
    ): PagedResult<CreatorSummary> = coroutineScope {
        val allCreators = if (!forceRefresh && cachedCreators != null) {
            cachedCreators!!
        } else {
            client.fetchAllCreators(forceRefresh).also { cachedCreators = it }
        }

        val favSeqMap: Map<Pair<String, String>, Long> =
            if (filter.accountFavMode != FavoritesFilterMode.ALL || filter.sort == SortOption.DATE_FAVORITED) {
                if (filter.sort == SortOption.DATE_FAVORITED && filter.accountFavMode != FavoritesFilterMode.ONLY_FAVS) {
                    throw IllegalStateException("Activa 'Solo favs de cuenta' para ordenar por fecha de favorito.")
                }
                client.fetchFavoriteCreatorsFromAccount().associate { (it.service to it.id) to it.favedSeq }
            } else {
                emptyMap()
            }

        val trimmed = query.trim()
        val filtered = allCreators.filter { c ->
            val serviceAllowed = matchesServiceFilter(c.service, filter)
            val favAllowed = when (filter.accountFavMode) {
                FavoritesFilterMode.ALL -> true
                FavoritesFilterMode.ONLY_FAVS -> (c.service to c.id) in favSeqMap
                FavoritesFilterMode.EXCLUDE_FAVS -> (c.service to c.id) !in favSeqMap
            }
            val queryAllowed = trimmed.isEmpty() ||
                c.name.contains(trimmed, ignoreCase = true) ||
                c.publicId?.contains(trimmed, ignoreCase = true) == true ||
                c.id == trimmed
            serviceAllowed && favAllowed && queryAllowed
        }

        val sorted = when (filter.sort) {
            SortOption.POPULARITY -> if (filter.ascending) filtered.sortedBy { it.favorited } else filtered.sortedByDescending { it.favorited }
            SortOption.ALPHABETICAL -> if (filter.ascending) filtered.sortedBy { it.name.lowercase() } else filtered.sortedByDescending { it.name.lowercase() }
            SortOption.SERVICE -> if (filter.ascending) filtered.sortedBy { it.service } else filtered.sortedByDescending { it.service }
            SortOption.DATE_INDEXED -> if (filter.ascending) filtered.sortedBy { it.indexedMs } else filtered.sortedByDescending { it.indexedMs }
            SortOption.DATE_FAVORITED -> {
                if (filter.ascending) filtered.sortedBy { favSeqMap[it.service to it.id] ?: 0L }
                else filtered.sortedByDescending { favSeqMap[it.service to it.id] ?: 0L }
            }
            SortOption.DATE_UPDATED -> if (filter.ascending) filtered.sortedBy { it.updatedMs } else filtered.sortedByDescending { it.updatedMs }
        }

        val start = (page - 1) * PawchiveClient.PAGE_CREATORS_LIMIT
        if (start >= sorted.size) return@coroutineScope PagedResult(emptyList(), false)
        val end = minOf(start + PawchiveClient.PAGE_CREATORS_LIMIT, sorted.size)
        PagedResult(
            items = sorted.subList(start, end).map { it.toSummary() },
            hasMore = end < sorted.size,
        )
    }

    suspend fun searchPosts(
        page: Int,
        query: String,
        filter: ExploreFilter,
    ): PagedResult<PostSummary> = coroutineScope {
        val settings = preferences.getCurrent()
        val trimmed = query.trim()

        if (filter.accountFavMode == FavoritesFilterMode.ONLY_FAVS) {
            val favs = client.fetchFavoritePostsFromAccount()
                .filter { matchesServiceFilter(it.service, filter) && matchesPostQuery(it, trimmed) }
                .sortedByDescending { it.favedSeq }
            val start = (page - 1) * PawchiveClient.PAGE_POST_LIMIT
            if (start >= favs.size) return@coroutineScope PagedResult(emptyList(), false)
            val end = minOf(start + PawchiveClient.PAGE_POST_LIMIT, favs.size)
            return@coroutineScope PagedResult(
                items = favs.subList(start, end).map { it.toSummary(null, settings.normalizedBaseUrl, settings.postDatePref) },
                hasMore = end < favs.size,
            )
        }

        val favKeysDeferred = if (filter.accountFavMode == FavoritesFilterMode.EXCLUDE_FAVS) {
            async { client.fetchFavoritePostsFromAccount().mapTo(HashSet()) { "${it.service}:${it.user}:${it.id}" } }
        } else null

        val offset = (page - 1) * PawchiveClient.PAGE_POST_LIMIT
        val rawPosts = client.fetchPostsPage(offset, trimmed)
        val excludedKeys = favKeysDeferred?.await().orEmpty()

        val filtered = rawPosts
            .filter { matchesServiceFilter(it.service, filter) && "${it.service}:${it.user}:${it.id}" !in excludedKeys }
            .map { it.toSummary(null, settings.normalizedBaseUrl, settings.postDatePref) }

        PagedResult(filtered, rawPosts.size == PawchiveClient.PAGE_POST_LIMIT)
    }

    suspend fun getCreatorDetail(service: String, userId: String): CreatorDetail =
        client.fetchCreatorDetail(service, userId)

    suspend fun getCreatorPosts(service: String, userId: String, offset: Int, creatorName: String?): PagedResult<PostSummary> {
        val (items, hasMore) = client.fetchCreatorPosts(service, userId, offset, creatorName)
        return PagedResult(items, hasMore)
    }

    suspend fun getCreatorFancards(userId: String): List<MediaImageItem> =
        client.fetchCreatorFancards(userId)

    suspend fun getPostDetail(service: String, userId: String, postId: String): PostDetail =
        client.fetchPostDetail(service, userId, postId)

    suspend fun toggleCreatorFavorite(creator: CreatorSummary): String {
        val exists = db.favoriteCreatorDao().exists(creator.key)
        val now = System.currentTimeMillis()
        if (exists) {
            db.favoriteCreatorDao().deleteByKey(creator.key)
        } else {
            db.favoriteCreatorDao().upsert(
                FavoriteCreatorEntity(
                    key = creator.key,
                    service = creator.service,
                    creatorId = creator.id,
                    name = creator.name,
                    publicId = creator.publicId,
                    iconPath = creator.iconPath,
                    favedAtMs = now,
                    syncedFromAccount = false,
                )
            )
        }

        val settings = preferences.getCurrent()
        if (settings.syncMutationsToAccount && client.cookieJar.hasSessionCookies(settings.normalizedBaseUrl)) {
            val res = client.setCreatorFavoriteOnAccount(creator.service, creator.id, !exists)
            val ok = res.getOrNull() == true
            return when {
                ok && !exists -> "Guardado en local y sincronizado en tu cuenta"
                ok && exists -> "Eliminado de local y de tu cuenta"
                res.exceptionOrNull() is AuthRequiredException -> "Guardado local. Inicia sesión para sincronizar con la cuenta."
                !exists -> "Guardado local (la API remota no aceptó el cambio; puedes guardarlo en WebView)"
                else -> "Eliminado de local"
            }
        }
        return if (!exists) "Guardado en favoritos" else "Eliminado de favoritos"
    }

    suspend fun togglePostFavorite(post: PostSummary): String {
        val exists = db.favoritePostDao().exists(post.key)
        val now = System.currentTimeMillis()
        if (exists) {
            db.favoritePostDao().deleteByKey(post.key)
        } else {
            db.favoritePostDao().upsert(
                FavoritePostEntity(
                    key = post.key,
                    service = post.service,
                    userId = post.userId,
                    postId = post.postId,
                    title = post.title,
                    creatorName = post.creatorName,
                    thumbnailPath = post.thumbnailPath,
                    publishedAtMs = post.dateMs,
                    favedAtMs = now,
                    imageCount = post.imageCount,
                    videoCount = post.videoCount,
                    linkCount = post.linkCount,
                    syncedFromAccount = false,
                )
            )
        }

        val settings = preferences.getCurrent()
        if (settings.syncMutationsToAccount && client.cookieJar.hasSessionCookies(settings.normalizedBaseUrl)) {
            val res = client.setPostFavoriteOnAccount(post.service, post.userId, post.postId, !exists)
            val ok = res.getOrNull() == true
            return when {
                ok && !exists -> "Guardado en local y sincronizado en tu cuenta"
                ok && exists -> "Eliminado de local y de tu cuenta"
                res.exceptionOrNull() is AuthRequiredException -> "Guardado local. Inicia sesión para sincronizar con la cuenta."
                !exists -> "Guardado local (la API remota no aceptó el cambio; puedes guardarlo en WebView)"
                else -> "Eliminado de local"
            }
        }
        return if (!exists) "Post guardado en favoritos" else "Post eliminado de favoritos"
    }

    suspend fun syncAccountFavorites(): Result<SyncSummary> = runCatching {
        val settings = preferences.getCurrent()
        val favCreators = client.fetchFavoriteCreatorsFromAccount()
        val favPosts = client.fetchFavoritePostsFromAccount()

        val catalogMap = runCatching {
            (cachedCreators ?: client.fetchAllCreators(false).also { cachedCreators = it })
                .associateBy { "${it.service}:${it.id}" }
        }.getOrDefault(emptyMap())

        val now = System.currentTimeMillis()
        val creatorEntities = favCreators.map { fav ->
            val key = "${fav.service}:${fav.id}"
            val info = catalogMap[key]
            FavoriteCreatorEntity(
                key = key,
                service = fav.service,
                creatorId = fav.id,
                name = info?.name?.ifBlank { info.publicId ?: fav.id } ?: "${serviceDisplayName(fav.service)} #${fav.id}",
                publicId = info?.publicId,
                iconPath = "/icons/${fav.service}/${fav.id}",
                favedAtMs = if (fav.favedSeq > 0L) fav.favedSeq else now,
                syncedFromAccount = true,
            )
        }

        val postEntities = favPosts.map { post ->
            val summary = post.toSummary(
                creatorName = catalogMap["${post.service}:${post.user}"]?.name,
                baseUrl = settings.normalizedBaseUrl,
                datePref = settings.postDatePref,
            )
            FavoritePostEntity(
                key = summary.key,
                service = summary.service,
                userId = summary.userId,
                postId = summary.postId,
                title = summary.title,
                creatorName = summary.creatorName,
                thumbnailPath = summary.thumbnailPath,
                publishedAtMs = summary.dateMs,
                favedAtMs = if (post.favedSeq > 0L) post.favedSeq else now,
                imageCount = summary.imageCount,
                videoCount = summary.videoCount,
                linkCount = summary.linkCount,
                syncedFromAccount = true,
            )
        }

        if (creatorEntities.isNotEmpty()) db.favoriteCreatorDao().upsertAll(creatorEntities)
        if (postEntities.isNotEmpty()) db.favoritePostDao().upsertAll(postEntities)

        preferences.setSyncStatus(loggedIn = true, lastSyncMs = now)
        SyncSummary(
            creatorsSynced = creatorEntities.size,
            postsSynced = postEntities.size,
            message = "Sincronizados ${creatorEntities.size} creadores y ${postEntities.size} posts",
        )
    }.onFailure { err ->
        if (err is AuthRequiredException) {
            preferences.setSyncStatus(loggedIn = false)
        }
    }

    suspend fun recordCreatorVisit(creator: CreatorSummary) {
        db.historyDao().upsert(
            HistoryEntity(
                key = "creator:${creator.key}",
                type = "creator",
                service = creator.service,
                userId = creator.id,
                postId = null,
                title = creator.name,
                subtitle = creator.serviceLabel,
                thumbnailPath = creator.iconPath,
                visitedAtMs = System.currentTimeMillis(),
            )
        )
    }

    suspend fun recordPostVisit(post: PostSummary) {
        db.historyDao().upsert(
            HistoryEntity(
                key = "post:${post.key}",
                type = "post",
                service = post.service,
                userId = post.userId,
                postId = post.postId,
                title = post.title,
                subtitle = post.creatorName?.let { "$it · ${post.serviceLabel}" } ?: post.serviceLabel,
                thumbnailPath = post.thumbnailPath,
                visitedAtMs = System.currentTimeMillis(),
            )
        )
    }

    suspend fun clearHistory() = db.historyDao().clearAll()

    suspend fun deleteHistoryItem(key: String) = db.historyDao().deleteByKey(key)

    suspend fun exportFavoritesJson(): String {
        val creators = db.favoriteCreatorDao().getAll().map {
            BackupCreator(it.service, it.creatorId, it.name, it.publicId, it.iconPath, it.favedAtMs)
        }
        val posts = db.favoritePostDao().getAll().map {
            BackupPost(
                it.service, it.userId, it.postId, it.title, it.creatorName,
                it.thumbnailPath, it.publishedAtMs, it.favedAtMs,
                it.imageCount, it.videoCount, it.linkCount,
            )
        }
        val backup = FavoritesBackup(
            version = 1,
            exportedAtMs = System.currentTimeMillis(),
            creators = creators,
            posts = posts,
        )
        return client.json.encodeToString(backup)
    }

    suspend fun importFavoritesJson(raw: String): Result<String> = runCatching {
        val backup = client.json.decodeFromString<FavoritesBackup>(raw)
        val creators = backup.creators.map {
            FavoriteCreatorEntity(
                key = "${it.service}:${it.creatorId}",
                service = it.service,
                creatorId = it.creatorId,
                name = it.name,
                publicId = it.publicId,
                iconPath = it.iconPath,
                favedAtMs = it.favedAtMs,
                syncedFromAccount = false,
            )
        }
        val posts = backup.posts.map {
            FavoritePostEntity(
                key = "${it.service}:${it.userId}:${it.postId}",
                service = it.service,
                userId = it.userId,
                postId = it.postId,
                title = it.title,
                creatorName = it.creatorName,
                thumbnailPath = it.thumbnailPath,
                publishedAtMs = it.publishedAtMs,
                favedAtMs = it.favedAtMs,
                imageCount = it.imageCount,
                videoCount = it.videoCount,
                linkCount = it.linkCount,
                syncedFromAccount = false,
            )
        }
        if (creators.isNotEmpty()) db.favoriteCreatorDao().upsertAll(creators)
        if (posts.isNotEmpty()) db.favoritePostDao().upsertAll(posts)
        "Importados ${creators.size} creadores y ${posts.size} posts"
    }

    fun clearSessionAndCache() {
        client.cookieJar.clearCookiesForHost()
        client.clearHttpCache()
        cachedCreators = null
    }

    private fun matchesServiceFilter(service: String, filter: ExploreFilter): Boolean {
        val s = service.lowercase()
        val state = when (s) {
            "patreon" -> filter.patreon
            "fanbox" -> filter.fanbox
            else -> TriStateFilter.ANY
        }
        val anyIncluded = filter.patreon == TriStateFilter.INCLUDE || filter.fanbox == TriStateFilter.INCLUDE
        return when {
            state == TriStateFilter.EXCLUDE -> false
            anyIncluded && state != TriStateFilter.INCLUDE -> false
            else -> true
        }
    }

    private fun matchesPostQuery(post: KemonoPostDto, query: String): Boolean =
        query.isEmpty() ||
            post.title?.contains(query, ignoreCase = true) == true ||
            (post.content ?: post.substring)?.contains(query, ignoreCase = true) == true
}
