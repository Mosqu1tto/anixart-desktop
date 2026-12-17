package com.anixart.desktop.data.api

import com.anixart.desktop.data.model.*
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.request.forms.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.serialization.json.Json
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class AnixartApiClient(
    var token: String? = null
) {
    private val client = HttpClient {
        install(io.ktor.client.plugins.HttpTimeout) {
            requestTimeoutMillis = 20_000
            connectTimeoutMillis = 15_000
        }
        install(ContentNegotiation) {
            json(Json {
                ignoreUnknownKeys = true
                isLenient = true
                coerceInputValues = true
            })
        }
    }

    private val baseUrl get() = ApiHost.current

    var lastError by mutableStateOf<String?>(null)

    private fun safeMessage(e: Exception): String? = e.message?.replace(Regex("(token=)[^&\\s\\],\"']+"), "$1***")

    private fun reportError(e: Exception) {
        println("[API] ${e::class.simpleName}: ${safeMessage(e)}")
        lastError = when (e) {
            is java.net.UnknownHostException, is java.net.ConnectException ->
                "Нет соединения с сервером Anixart"
            is io.ktor.client.plugins.HttpRequestTimeoutException, is java.net.SocketTimeoutException ->
                "Сервер Anixart не отвечает (таймаут)"
            is kotlinx.serialization.SerializationException, is io.ktor.serialization.JsonConvertException ->
                "Неожиданный ответ сервера"
            else -> safeMessage(e) ?: "Ошибка сети"
        }
    }

    fun clearError() {
        lastError = null
    }

    suspend fun signIn(login: String, password: String): SignInApiResponse? {
        return try {
            val response: SignInApiResponse = client.submitForm(
                url = "$baseUrl/auth/signIn",
                formParameters = parameters {
                    append("login", login)
                    append("password", password)
                }
            ) {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
            }.body()
            response
        } catch (e: Exception) {
            reportError(e)
            null
        }
    }

    suspend fun getProfile(profileId: Long): ProfileData? {
        return try {
            val response: ProfileApiResponse = client.get("$baseUrl/profile/$profileId") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                token?.let { parameter("token", it) }
            }.body()
            response.profile
        } catch (e: Exception) {
            reportError(e)
            null
        }
    }

    suspend fun getReleases(
        page: Int = 0,
        filter: FilterRequestBody = FilterRequestBody()
    ): List<AnixRelease> {
        return try {
            val response: PageableResponse<AnixRelease> = client.post("$baseUrl/filter/$page?extended_mode=true") {
                contentType(ContentType.Application.Json)
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                setBody(filter)
                token?.let { parameter("token", it) }
            }.body()
            response.content
        } catch (e: Exception) {
            reportError(e)
            emptyList()
        }
    }

    suspend fun getProfileList(status: Int, page: Int = 0): List<AnixRelease> {
        val userToken = token ?: return emptyList()
        return try {
            val response: PageableResponse<AnixRelease> = client.get("$baseUrl/profile/list/all/$status/$page") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                parameter("token", userToken)
            }.body()
            response.content
        } catch (e: Exception) {
            reportError(e)
            emptyList()
        }
    }

    suspend fun addToProfileList(status: Int, releaseId: Long): Boolean {
        val userToken = token ?: return false
        return try {
            client.get("$baseUrl/profile/list/add/$status/$releaseId") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                parameter("token", userToken)
            }
            true
        } catch (e: Exception) {
            reportError(e)
            false
        }
    }

    suspend fun deleteFromProfileList(status: Int, releaseId: Long): Boolean {
        val userToken = token ?: return false
        return try {
            client.get("$baseUrl/profile/list/delete/$status/$releaseId") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                parameter("token", userToken)
            }
            true
        } catch (e: Exception) {
            reportError(e)
            false
        }
    }

    suspend fun getFavorites(page: Int = 0): List<AnixRelease> {
        val userToken = token ?: return emptyList()
        return try {
            val response: PageableResponse<AnixRelease> = client.get("$baseUrl/favorite/all/$page") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                parameter("token", userToken)
            }.body()
            response.content
        } catch (e: Exception) {
            reportError(e)
            emptyList()
        }
    }

    suspend fun addToFavorites(releaseId: Long): Boolean {
        val userToken = token ?: return false
        return try {
            client.get("$baseUrl/favorite/add/$releaseId") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                parameter("token", userToken)
            }
            true
        } catch (e: Exception) {
            reportError(e)
            false
        }
    }

    suspend fun deleteFromFavorites(releaseId: Long): Boolean {
        val userToken = token ?: return false
        return try {
            client.get("$baseUrl/favorite/delete/$releaseId") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                parameter("token", userToken)
            }
            true
        } catch (e: Exception) {
            reportError(e)
            false
        }
    }

    suspend fun markEpisodeWatched(releaseId: Long, sourceId: Long, position: Int): Boolean {
        val userToken = token ?: return false
        return try {
            client.post("$baseUrl/episode/watch/$releaseId/$sourceId/$position") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                parameter("token", userToken)
            }
            true
        } catch (e: Exception) {
            reportError(e)
            false
        }
    }

    suspend fun unmarkEpisodeWatched(releaseId: Long, sourceId: Long, position: Int): Boolean {
        val userToken = token ?: return false
        return try {
            client.post("$baseUrl/episode/unwatch/$releaseId/$sourceId/$position") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                parameter("token", userToken)
            }
            true
        } catch (e: Exception) {
            reportError(e)
            false
        }
    }

    suspend fun getWatchedEpisodes(releaseId: Long): List<Int> {
        val userToken = token ?: return emptyList()
        return try {
            val response: EpisodeWatchedResponse = client.get("$baseUrl/episode/watched") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                parameter("release_ids", releaseId.toString())
                parameter("token", userToken)
            }.body()
            response.sources.flatMap { it.positions }.distinct()
        } catch (e: Exception) {
            reportError(e)
            emptyList()
        }
    }

    suspend fun countWatched(): Pair<Int, Long>? {
        val userToken = token ?: return null
        return try {
            val releases = LinkedHashMap<Long, AnixRelease>()
            for (page in 0 until 100) {
                val response: PageableResponse<AnixRelease> = client.get("$baseUrl/history/$page") {
                    header("User-Agent", SignGenerator.userAgent())
                    header("Sign", SignGenerator.generate())
                    parameter("token", userToken)
                }.body()
                val before = releases.size
                response.content.forEach { releases[it.id] = it }
                if (releases.size == before) break
            }
            var episodes = 0
            var minutes = 0L
            for (ids in releases.keys.chunked(50)) {
                val response: EpisodeWatchedResponse = client.get("$baseUrl/episode/watched") {
                    header("User-Agent", SignGenerator.userAgent())
                    header("Sign", SignGenerator.generate())
                    parameter("release_ids", ids.joinToString(","))
                    parameter("token", userToken)
                }.body()
                response.sources.groupBy { it.releaseId }.forEach { (id, sources) ->
                    val count = sources.flatMap { it.positions }.distinct().size
                    episodes += count
                    minutes += count.toLong() * (releases[id]?.duration ?: 0)
                }
            }
            episodes to minutes
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            println("[API] countWatched: ${safeMessage(e)}"); null
        }
    }

    suspend fun getHistory(page: Int = 0): List<AnixRelease> {
        val userToken = token ?: return emptyList()
        return try {
            val response: PageableResponse<AnixRelease> = client.get("$baseUrl/history/$page") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                parameter("token", userToken)
            }.body()
            response.content
        } catch (e: Exception) {
            reportError(e)
            emptyList()
        }
    }

    suspend fun addToHistory(releaseId: Long, sourceId: Long, position: Int): Boolean {
        val userToken = token ?: return false
        return try {
            client.get("$baseUrl/history/add/$releaseId/$sourceId/$position") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                parameter("token", userToken)
            }
            true
        } catch (e: Exception) {
            reportError(e)
            false
        }
    }

    suspend fun getReleaseDetails(releaseId: Long): AnixRelease? {
        return try {
            val response: ReleaseDetailsApiResponse = client.get("$baseUrl/release/$releaseId?extended_mode=true") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                token?.let { parameter("token", it) }
            }.body()
            response.release
        } catch (e: Exception) {
            try {
                val fallback: AnixRelease = client.get("$baseUrl/release/$releaseId?extended_mode=true") {
                    header("User-Agent", SignGenerator.userAgent())
                    header("Sign", SignGenerator.generate())
                    token?.let { parameter("token", it) }
                }.body()
                fallback
            } catch (err: Exception) {
                err.printStackTrace()
                null
            }
        }
    }

    suspend fun getVoiceoverTypes(releaseId: Long): List<VoiceoverType> {
        return try {
            val response: TypesApiResponse = client.get("$baseUrl/episode/$releaseId") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                token?.let { parameter("token", it) }
            }.body()
            response.types
        } catch (e: Exception) {
            reportError(e)
            emptyList()
        }
    }

    suspend fun getSources(releaseId: Long, typeId: Long): List<VoiceoverSource> {
        return try {
            val response: SourcesApiResponse = client.get("$baseUrl/episode/$releaseId/$typeId") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                token?.let { parameter("token", it) }
            }.body()
            response.sources
        } catch (e: Exception) {
            reportError(e)
            emptyList()
        }
    }

    suspend fun getEpisodes(releaseId: Long, typeId: Long, sourceId: Long): List<EpisodeItem> {
        return try {
            val response: EpisodesApiResponse = client.get("$baseUrl/episode/$releaseId/$typeId/$sourceId") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                token?.let { parameter("token", it) }
            }.body()
            response.episodes
        } catch (e: Exception) {
            reportError(e)
            emptyList()
        }
    }

    suspend fun getEpisodeTarget(releaseId: Long, sourceId: Long, position: Int): EpisodeTargetData? {
        return try {
            val response: EpisodeTargetApiResponse = client.get("$baseUrl/episode/target/$releaseId/$sourceId/$position") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                token?.let { parameter("token", it) }
            }.body()
            response.episode
        } catch (e: Exception) {
            reportError(e)
            null
        }
    }

    suspend fun searchReleases(query: String, page: Int = 0): List<AnixRelease> {
        return try {
            val response: ReleaseSearchResponse = client.post("$baseUrl/search/releases/$page") {
                contentType(ContentType.Application.Json)
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                header("API-Version", "v2")
                token?.let { parameter("token", it) }
                setBody(SearchRequestBody(query = query, searchBy = 0))
            }.body()
            response.items
        } catch (e: Exception) {
            reportError(e)
            emptyList()
        }
    }

    suspend fun getSchedule(): ScheduleResponse? {
        return try {
            client.get("$baseUrl/schedule") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
            }.body()
        } catch (e: Exception) {
            reportError(e)
            null
        }
    }

    suspend fun getRecommendations(page: Int = 0): List<AnixRelease> {
        return try {
            val response: PageableResponse<AnixRelease> = client.post("$baseUrl/discover/recommendations/$page") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                parameter("previous_page", (page - 1).coerceAtLeast(0))
                token?.let { parameter("token", it) }
            }.body()
            response.content
        } catch (e: Exception) {
            reportError(e)
            emptyList()
        }
    }

    suspend fun getWatchingNow(page: Int = 0): List<AnixRelease> {
        return try {
            val response: PageableResponse<AnixRelease> = client.post("$baseUrl/discover/watching/$page") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                token?.let { parameter("token", it) }
            }.body()
            response.content
        } catch (e: Exception) {
            reportError(e)
            emptyList()
        }
    }

    suspend fun getFavoriteCollections(page: Int = 0): List<CollectionItem> {
        val userToken = token ?: return emptyList()
        return try {
            val response: PageableResponse<CollectionItem> = client.get("$baseUrl/collectionFavorite/all/$page") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                parameter("token", userToken)
            }.body()
            response.content
        } catch (e: Exception) {
            reportError(e)
            emptyList()
        }
    }

    suspend fun getCollections(page: Int = 0): List<CollectionItem> {
        return try {
            val response: PageableResponse<CollectionItem> = client.get("$baseUrl/collection/all/$page") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                token?.let { parameter("token", it) }
            }.body()
            response.content
        } catch (e: Exception) {
            reportError(e)
            emptyList()
        }
    }

    suspend fun getReleaseComments(releaseId: Long, page: Int = 0, sort: Int = 1): List<ReleaseComment> {
        return try {
            val response: PageableResponse<ReleaseComment> = client.get("$baseUrl/release/comment/all/$releaseId/$page") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                parameter("sort", sort)
                token?.let { parameter("token", it) }
            }.body()
            response.content
        } catch (e: Exception) {
            reportError(e)
            emptyList()
        }
    }

    private suspend fun addComment(path: String, message: String, spoiler: Boolean, parent: ReleaseComment?): Int? {
        val userToken = token ?: return null
        return try {
            val text: String = client.post("$baseUrl$path") {
                contentType(ContentType.Application.Json)
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                parameter("token", userToken)
                setBody(CommentAddRequest(
                    message = message,
                    parentCommentId = parent?.let { it.parentCommentId ?: it.id },
                    replyToProfileId = parent?.profile?.id,
                    spoiler = spoiler
                ))
            }.body()
            codeOf(looseJson.parseToJsonElement(text) as? kotlinx.serialization.json.JsonObject)
        } catch (e: Exception) {
            reportError(e)
            null
        }
    }

    suspend fun addReleaseComment(releaseId: Long, message: String, spoiler: Boolean, parent: ReleaseComment? = null): Int? =
        addComment("/release/comment/add/$releaseId", message, spoiler, parent)

    private val looseJson = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun getNotifications(page: Int = 0): List<AppNotification> {
        val userToken = token ?: return emptyList()
        return try {
            val text: String = client.get("$baseUrl/notification/all/$page") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                parameter("token", userToken)
            }.body()
            val root = looseJson.parseToJsonElement(text) as? kotlinx.serialization.json.JsonObject ?: return emptyList()
            val content = root["content"] as? kotlinx.serialization.json.JsonArray ?: return emptyList()
            content.mapNotNull { AppNotification.fromJson(it) }
        } catch (e: Exception) {
            println("[API] notifications failed: ${safeMessage(e)}")
            emptyList()
        }
    }

    suspend fun getNotificationCount(): Int {
        val userToken = token ?: return 0
        return try {
            val text: String = client.get("$baseUrl/notification/count") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                parameter("token", userToken)
            }.body()
            val root = looseJson.parseToJsonElement(text) as? kotlinx.serialization.json.JsonObject
            (root?.get("count") as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() ?: 0
        } catch (e: Exception) {
            0
        }
    }

    suspend fun markNotificationsRead(): Boolean {
        val userToken = token ?: return false
        return try {
            client.get("$baseUrl/notification/read") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                parameter("token", userToken)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    suspend fun deleteAllNotifications(): Boolean {
        val userToken = token ?: return false
        return try {
            client.get("$baseUrl/notification/delete/all") {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
                parameter("token", userToken)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    private suspend fun getJson(path: String, configure: io.ktor.client.request.HttpRequestBuilder.() -> Unit = {}): kotlinx.serialization.json.JsonObject? {
        val text: String = client.get("$baseUrl$path") {
            header("User-Agent", SignGenerator.userAgent())
            header("Sign", SignGenerator.generate())
            token?.let { parameter("token", it) }
            configure()
        }.body()
        return looseJson.parseToJsonElement(text) as? kotlinx.serialization.json.JsonObject
    }

    private fun <T> decodeObjects(arr: kotlinx.serialization.json.JsonElement?, ser: kotlinx.serialization.KSerializer<T>): List<T> =
        (arr as? kotlinx.serialization.json.JsonArray).orEmpty()
            .filterIsInstance<kotlinx.serialization.json.JsonObject>()
            .mapNotNull { runCatching { looseJson.decodeFromJsonElement(ser, it) }.getOrNull() }

    private suspend fun <T> getPage(path: String, ser: kotlinx.serialization.KSerializer<T>, configure: io.ktor.client.request.HttpRequestBuilder.() -> Unit = {}): List<T> =
        try {
            decodeObjects(getJson(path, configure)?.get("content"), ser)
        } catch (e: Exception) {
            reportError(e)
            emptyList()
        }

    private suspend fun getOk(path: String): Boolean = try {
        val code = (getJson(path)?.get("code") as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
        code == 0
    } catch (e: Exception) {
        reportError(e)
        false
    }

    suspend fun getCollection(collectionId: Long): CollectionItem? = try {
        getJson("/collection/$collectionId")?.get("collection")?.let { looseJson.decodeFromJsonElement(CollectionItem.serializer(), it) }
    } catch (e: Exception) {
        reportError(e); null
    }

    suspend fun getCollectionReleases(collectionId: Long, page: Int): List<AnixRelease> =
        getPage("/collection/$collectionId/releases/$page", AnixRelease.serializer())

    suspend fun getProfileCollections(profileId: Long, page: Int): List<CollectionItem> =
        getPage("/collection/all/profile/$profileId/$page", CollectionItem.serializer())

    suspend fun getReleaseCollections(releaseId: Long, page: Int, sort: Int = 0): List<CollectionItem> =
        getPage("/collection/all/release/$releaseId/$page", CollectionItem.serializer()) { parameter("sort", sort) }

    suspend fun addFavoriteCollection(collectionId: Long): Boolean = token != null && getOk("/collectionFavorite/add/$collectionId")
    suspend fun deleteFavoriteCollection(collectionId: Long): Boolean = token != null && getOk("/collectionFavorite/delete/$collectionId")

    suspend fun getRelated(relatedId: Long, page: Int = 0): List<AnixRelease> =
        getPage("/related/$relatedId/$page", AnixRelease.serializer()) { header("API-Version", "v2") }

    suspend fun getProfileDetails(profileId: Long): ProfileDetails? = try {
        val p = getJson("/profile/$profileId")?.get("profile") as? kotlinx.serialization.json.JsonObject
        p?.let {
            ProfileDetails(
                profile = looseJson.decodeFromJsonElement(ProfileFull.serializer(), it),
                history = decodeObjects(it["history"], AnixRelease.serializer()),
                friends = decodeObjects(it["friends_preview"], CommentProfile.serializer()),
                collections = decodeObjects(it["collections_preview"], CollectionItem.serializer()),
                comments = ProfileComment.listFrom(it["comments_preview"], it),
                watchDynamics = (it["watch_dynamics"] as? kotlinx.serialization.json.JsonArray).orEmpty()
                    .filterIsInstance<kotlinx.serialization.json.JsonObject>()
                    .mapNotNull { d ->
                        val day = (d["day"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                        val cnt = (d["count"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
                        if (day != null && cnt != null) day to cnt else null
                    }
            )
        }
    } catch (e: Exception) {
        reportError(e); null
    }

    suspend fun getFriends(profileId: Long, page: Int): List<CommentProfile> =
        getPage("/profile/friend/all/$profileId/$page", CommentProfile.serializer())

    suspend fun getProfileComments(kind: CommentKind, profileId: Long, page: Int, sort: Int): ProfileCommentPage? = try {
        val o = getJson("/${kind.path}/comment/all/profile/$profileId/$page") { parameter("sort", sort) }
        ProfileCommentPage(
            items = o?.let { ProfileComment.listFrom(it["content"], it) }.orEmpty(),
            total = (o?.get("total_count") as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() ?: 0
        )
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        reportError(e); null
    }

    suspend fun getComment(kind: CommentKind, commentId: Long): ReleaseComment? = try {
        getJson("/${kind.path}/comment/$commentId")
            ?.let { looseJson.decodeFromJsonElement(ReleaseComment.serializer(), it) }?.takeIf { it.id != 0L }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        println("[API] comment $commentId: ${safeMessage(e)}"); null
    }

    suspend fun getProfileListOf(profileId: Long, status: Int, page: Int): List<AnixRelease> =
        getPage("/profile/list/all/$profileId/$status/$page", AnixRelease.serializer()) { parameter("sort", 1) }

    suspend fun sendFriendRequest(profileId: Long, current: FriendState): FriendResult = friendRequest("send", profileId) { code, status ->
        when (code) {
            0, 2, 3 -> FriendResult(status.takeIf { it != FriendState.NONE }
                ?: if (code == 2 || current == FriendState.INCOMING) FriendState.FRIENDS else FriendState.OUTGOING)
            4 -> FriendResult(error = "Вы заблокировали этого пользователя")
            5 -> FriendResult(error = "Пользователь заблокировал вас")
            6 -> FriendResult(error = "Вы превысили допустимый лимит по количеству друзей")
            7 -> FriendResult(error = "Пользователь превысил допустимый лимит по количеству друзей")
            8 -> FriendResult(error = "Пользователь ограничил входящие заявки")
            9 -> FriendResult(error = "Вы отправили слишком много заявок в друзья")
            else -> null
        }
    }

    suspend fun removeFriendRequest(profileId: Long): FriendResult = friendRequest("remove", profileId) { code, status ->
        if (code == 0 || code == 2 || code == 3) FriendResult(status) else null
    }

    suspend fun hideFriendRequest(profileId: Long): Boolean = token != null && getOk("/profile/friend/request/hide/$profileId")

    private suspend fun friendRequest(action: String, profileId: Long, read: (Int?, FriendState) -> FriendResult?): FriendResult = try {
        val o = getJson("/profile/friend/request/$action/$profileId")
        val code = codeOf(o)
        val status = (o?.get("friend_status") as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
        val myId = com.anixart.desktop.data.session.SessionManager.currentSession?.profileId ?: 0L
        read(code, FriendState.of(myId, profileId, status)) ?: FriendResult(
            error = when (code) {
                401 -> "Нужно войти в аккаунт заново"
                402, 403 -> "Ваш аккаунт заблокирован"
                else -> "Не получилось, попробуйте позже"
            }
        )
    } catch (e: Exception) {
        reportError(e); FriendResult(error = lastError ?: "Не получилось, попробуйте позже")
    }

    suspend fun getFriendRequests(incoming: Boolean, page: Int): ProfilePage = try {
        val o = getJson("/profile/friend/requests/${if (incoming) "in" else "out"}/$page")
        ProfilePage(
            decodeObjects(o?.get("content"), CommentProfile.serializer()),
            (o?.get("total_count") as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() ?: 0
        )
    } catch (e: Exception) { reportError(e); ProfilePage(emptyList(), 0) }

    suspend fun getFriendRecommendations(): List<CommentProfile> =
        getPage("/profile/friend/recommendations", CommentProfile.serializer())

    suspend fun searchProfiles(query: String, page: Int): List<CommentProfile> = searchPeople("/search/profiles/$page", query)

    suspend fun searchFriends(profileId: Long, query: String, page: Int): List<CommentProfile> =
        searchPeople("/search/profile/friends/$profileId/$page", query)

    private suspend fun searchPeople(path: String, query: String): List<CommentProfile> = try {
        val body = "{\"query\":" + kotlinx.serialization.json.JsonPrimitive(query).toString() + ",\"searchBy\":0}"
        decodeObjects(postJson(path, body)?.get("content"), CommentProfile.serializer())
    } catch (e: Exception) { reportError(e); emptyList() }

    suspend fun getCommentReplies(commentId: Long, page: Int = 0, sort: Int = 2): List<ReleaseComment> = try {
        val text: String = client.post("$baseUrl/release/comment/replies/$commentId/$page") {
            header("User-Agent", SignGenerator.userAgent())
            header("Sign", SignGenerator.generate())
            parameter("sort", sort)
            token?.let { parameter("token", it) }
        }.body()
        decodeObjects((looseJson.parseToJsonElement(text) as? kotlinx.serialization.json.JsonObject)?.get("content"), ReleaseComment.serializer())
    } catch (e: Exception) {
        reportError(e); emptyList()
    }

    suspend fun voteComment(commentId: Long, vote: Int): Boolean = token != null && getOk("/release/comment/vote/$commentId/$vote")

    suspend fun deleteComment(commentId: Long): Boolean = token != null && getOk("/release/comment/delete/$commentId")

    enum class VoteResult { OK, FAILED, OLD_REMOVED }

    suspend fun voteRelease(releaseId: Long, vote: Int, previous: Int?): VoteResult {
        if (token == null) return VoteResult.FAILED
        val code = try {
            codeOf(getJson("/release/vote/add/$releaseId/$vote"))
        } catch (e: Exception) { reportError(e); null }
        if (code == 0) return VoteResult.OK
        if (code == null || previous == null || !deleteReleaseVote(releaseId)) return VoteResult.FAILED
        return if (getOk("/release/vote/add/$releaseId/$vote")) VoteResult.OK else VoteResult.OLD_REMOVED
    }

    suspend fun deleteReleaseVote(releaseId: Long): Boolean = token != null && getOk("/release/vote/delete/$releaseId")

    private fun articlesFrom(obj: kotlinx.serialization.json.JsonObject?): List<ArticleItem> =
        (obj?.get("content") as? kotlinx.serialization.json.JsonArray).orEmpty().mapNotNull { ArticleItem.fromJson(it) }

    private suspend fun postJson(path: String, body: String? = null, configure: io.ktor.client.request.HttpRequestBuilder.() -> Unit = {}): kotlinx.serialization.json.JsonObject? {
        val text: String = client.post("$baseUrl$path") {
            header("User-Agent", SignGenerator.userAgent())
            header("Sign", SignGenerator.generate())
            token?.let { parameter("token", it) }
            if (body != null) {
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            configure()
        }.body()
        return looseJson.parseToJsonElement(text) as? kotlinx.serialization.json.JsonObject
    }

    private fun codeOf(o: kotlinx.serialization.json.JsonObject?): Int? =
        (o?.get("code") as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()

    suspend fun getFeedMy(page: Int = 0): List<ArticleItem> = if (token == null) emptyList() else try {
        articlesFrom(getJson("/feed/all/$page") { parameter("date", 0) })
    } catch (e: Exception) { reportError(e); emptyList() }

    suspend fun getFeedLatest(page: Int = 0): List<ArticleItem> = if (token == null) emptyList() else try {
        articlesFrom(getJson("/feed/latest/all/$page"))
    } catch (e: Exception) { reportError(e); emptyList() }

    suspend fun getArticle(articleId: Long): ArticleItem? = try {
        ArticleItem.fromJson(getJson("/article/$articleId")?.get("article"))
    } catch (e: Exception) { reportError(e); null }

    suspend fun voteArticle(articleId: Long, vote: Int): Int? = if (token == null) null else try {
        codeOf(getJson("/article/vote/$articleId/$vote"))
    } catch (e: Exception) { reportError(e); null }

    suspend fun searchFeedArticles(page: Int, query: String): List<ArticleItem> = try {
        val body = "{\"query\":" + kotlinx.serialization.json.JsonPrimitive(query).toString() + ",\"searchBy\":0}"
        articlesFrom(postJson("/search/feed/$page", body)?.get("articles") as? kotlinx.serialization.json.JsonObject)
    } catch (e: Exception) { reportError(e); emptyList() }

    suspend fun searchChannelArticles(page: Int, channelId: Long, query: String): List<ArticleItem> = try {
        val body = "{\"query\":" + kotlinx.serialization.json.JsonPrimitive(query).toString() + ",\"channel_id\":$channelId}"
        articlesFrom(postJson("/search/articles/$page", body))
    } catch (e: Exception) { reportError(e); emptyList() }

    suspend fun getArticleReposts(articleId: Long, page: Int): List<ArticleItem> = try {
        articlesFrom(getJson("/article/reposts/$articleId/$page") { parameter("sort", 0) })
    } catch (e: Exception) { reportError(e); emptyList() }

    suspend fun getChannels(page: Int, isBlog: Boolean? = null, sort: Int = 1): List<ArticleChannel> = try {
        val body = buildString {
            append("{\"sort\":").append(sort)
            if (isBlog != null) append(",\"is_blog\":").append(isBlog)
            append("}")
        }
        decodeObjects(postJson("/channel/all/$page", body)?.get("content"), ArticleChannel.serializer())
    } catch (e: Exception) { reportError(e); emptyList() }

    suspend fun searchChannels(page: Int, query: String, isBlog: Boolean? = null): List<ArticleChannel> = try {
        val body = buildString {
            append("{\"query\":").append(kotlinx.serialization.json.JsonPrimitive(query).toString())
            if (isBlog != null) append(",\"is_blog\":").append(isBlog)
            append("}")
        }
        decodeObjects(postJson("/search/channels/$page", body)?.get("content"), ArticleChannel.serializer())
    } catch (e: Exception) { reportError(e); emptyList() }

    suspend fun getChannelRecommendations(page: Int = 0): List<ArticleChannel> =
        getPage("/channel/recommendations/$page", ArticleChannel.serializer())

    suspend fun getSubscriptions(page: Int = 0): List<ArticleChannel> =
        if (token == null) emptyList() else getPage("/channel/subscription/all/$page", ArticleChannel.serializer()) { parameter("sort", 0) }

    suspend fun getChannel(channelId: Long): ArticleChannel? = try {
        getJson("/channel/$channelId")?.get("channel")?.let { looseJson.decodeFromJsonElement(ArticleChannel.serializer(), it) }
    } catch (e: Exception) { reportError(e); null }

    suspend fun getBlog(profileId: Long): ArticleChannel? = try {
        getJson("/channel/blog/$profileId")?.get("channel")?.takeIf { it is kotlinx.serialization.json.JsonObject }?.let { looseJson.decodeFromJsonElement(ArticleChannel.serializer(), it) }
    } catch (e: Exception) { reportError(e); null }

    suspend fun getChannelArticles(channelId: Long, page: Int): List<ArticleItem> = try {
        articlesFrom(postJson("/channel/$channelId/article/all/$page"))
    } catch (e: Exception) { reportError(e); emptyList() }

    suspend fun subscribeChannel(channelId: Long): Boolean = token != null && try {
        codeOf(postJson("/channel/subscribe/$channelId")) == 0
    } catch (e: Exception) { reportError(e); false }

    suspend fun unsubscribeChannel(channelId: Long): Boolean = token != null && try {
        codeOf(postJson("/channel/unsubscribe/$channelId")) == 0
    } catch (e: Exception) { reportError(e); false }

    suspend fun getArticleComments(articleId: Long, page: Int, sort: Int = 0): List<ReleaseComment> =
        getPage("/article/comment/all/$articleId/$page", ReleaseComment.serializer()) { parameter("sort", sort) }

    suspend fun getArticleCommentReplies(commentId: Long, page: Int = 0): List<ReleaseComment> = try {
        decodeObjects(postJson("/article/comment/replies/$commentId/$page") { parameter("sort", 2) }?.get("content"), ReleaseComment.serializer())
    } catch (e: Exception) { reportError(e); emptyList() }

    suspend fun getReleaseCommentVotes(commentId: Long, page: Int, sort: Int): List<Voter> = try {
        decodeObjects(getJson("/release/comment/votes/$commentId/$page") { parameter("sort", sort) }?.get("content"), Voter.serializer())
    } catch (e: Exception) { reportError(e); emptyList() }

    suspend fun getCollectionCommentVotes(commentId: Long, page: Int, sort: Int): List<Voter> = try {
        decodeObjects(getJson("/collection/comment/votes/$commentId/$page") { parameter("sort", sort) }?.get("content"), Voter.serializer())
    } catch (e: Exception) { reportError(e); emptyList() }

    suspend fun getArticleCommentVotes(commentId: Long, page: Int, sort: Int): List<Voter> = try {
        decodeObjects(postJson("/article/comment/votes/$commentId/$page") { parameter("sort", sort) }?.get("content"), Voter.serializer())
    } catch (e: Exception) { reportError(e); emptyList() }

    suspend fun getArticleVotes(articleId: Long, page: Int, sort: Int = 0): List<Voter> = try {
        decodeObjects(postJson("/article/votes/$articleId/$page") { parameter("sort", sort) }?.get("content"), Voter.serializer())
    } catch (e: Exception) { reportError(e); emptyList() }

    suspend fun voteArticleComment(commentId: Long, vote: Int): Boolean = token != null && getOk("/article/comment/vote/$commentId/$vote")
    suspend fun deleteArticleComment(commentId: Long): Boolean = token != null && getOk("/article/comment/delete/$commentId")

    suspend fun addArticleComment(articleId: Long, message: String, spoiler: Boolean, parent: ReleaseComment? = null): Int? =
        addComment("/article/comment/add/$articleId", message, spoiler, parent)

    suspend fun getTop(tab: Int, page: Int): List<AnixRelease> = getReleases(
        page,
        when (tab) {
            0 -> FilterRequestBody(statusId = 2, sort = 3, episodesFrom = 1, episodesTo = 48)
            1 -> FilterRequestBody(statusId = 1, sort = 3)
            2 -> FilterRequestBody(categoryId = 2, sort = 3)
            else -> FilterRequestBody(categoryId = 3, sort = 3)
        }
    )

    suspend fun getCollectionComments(collectionId: Long, page: Int, sort: Int = 0): List<ReleaseComment> =
        getPage("/collection/comment/all/$collectionId/$page", ReleaseComment.serializer()) { parameter("sort", sort) }

    suspend fun getCollectionCommentReplies(commentId: Long, page: Int = 0): List<ReleaseComment> = try {
        decodeObjects(postJson("/collection/comment/replies/$commentId/$page") { parameter("sort", 2) }?.get("content"), ReleaseComment.serializer())
    } catch (e: Exception) { reportError(e); emptyList() }

    suspend fun voteCollectionComment(commentId: Long, vote: Int): Boolean = token != null && getOk("/collection/comment/vote/$commentId/$vote")
    suspend fun deleteCollectionComment(commentId: Long): Boolean = token != null && getOk("/collection/comment/delete/$commentId")

    suspend fun addCollectionComment(collectionId: Long, message: String, spoiler: Boolean, parent: ReleaseComment? = null): Int? =
        addComment("/collection/comment/add/$collectionId", message, spoiler, parent)

    private fun codeAndCollection(o: kotlinx.serialization.json.JsonObject?): CollectionEditResult {
        val col = (o?.get("collection") as? kotlinx.serialization.json.JsonObject)
            ?.let { runCatching { looseJson.decodeFromJsonElement(CollectionItem.serializer(), it) }.getOrNull() }
        return CollectionEditResult(codeOf(o) ?: -1, col)
    }

    suspend fun createCollection(req: CollectionEditRequest): CollectionEditResult = if (token == null) CollectionEditResult(-1, null) else try {
        codeAndCollection(postJson("/collectionMy/create", looseJson.encodeToString(CollectionEditRequest.serializer(), req)))
    } catch (e: Exception) { reportError(e); CollectionEditResult(-1, null) }

    suspend fun editCollection(collectionId: Long, req: CollectionEditRequest): CollectionEditResult = if (token == null) CollectionEditResult(-1, null) else try {
        codeAndCollection(postJson("/collectionMy/edit/$collectionId", looseJson.encodeToString(CollectionEditRequest.serializer(), req)))
    } catch (e: Exception) { reportError(e); CollectionEditResult(-1, null) }

    suspend fun deleteCollection(collectionId: Long): Boolean = token != null && getOk("/collectionMy/delete/$collectionId")

    suspend fun getMyCollectionReleases(collectionId: Long): List<AnixRelease> =
        if (token == null) emptyList() else getPage("/collectionMy/$collectionId/releases", AnixRelease.serializer())

    suspend fun getMyCollectionsForRelease(releaseId: Long, page: Int): List<CollectionItem> =
        if (token == null) emptyList() else getPage("/collectionMy/all/release/$releaseId/$page", CollectionItem.serializer())

    suspend fun addReleaseToCollection(collectionId: Long, releaseId: Long): Int = if (token == null) -1 else try {
        codeOf(getJson("/collectionMy/release/add/$collectionId") { parameter("release_id", releaseId) }) ?: -1
    } catch (e: Exception) { reportError(e); -1 }

    suspend fun removeReleaseFromCollection(collectionId: Long, releaseId: Long): Boolean = token != null && try {
        codeOf(getJson("/collectionMy/release/remove/$collectionId") { parameter("release_id", releaseId) }) == 0
    } catch (e: Exception) { reportError(e); false }

    private suspend fun uploadImage(path: String, file: java.io.File): kotlinx.serialization.json.JsonObject? {
        val userToken = token ?: return null
        val mime = when (file.extension.lowercase()) { "png" -> "image/png"; "webp" -> "image/webp"; "gif" -> "image/gif"; else -> "image/jpeg" }
        val text: String = client.submitFormWithBinaryData(
            url = "$baseUrl$path?token=$userToken",
            formData = formData {
                append("image", file.readBytes(), Headers.build {
                    append(HttpHeaders.ContentType, mime)
                    append(HttpHeaders.ContentDisposition, "filename=\"${file.name}\"")
                })
                append("name", file.name)
            }
        ) {
            header("User-Agent", SignGenerator.userAgent())
            header("Sign", SignGenerator.generate())
        }.body()
        return looseJson.parseToJsonElement(text) as? kotlinx.serialization.json.JsonObject
    }

    suspend fun editCollectionImage(collectionId: Long, file: java.io.File): String? = try {
        val o = uploadImage("/collectionMy/editImage/$collectionId", file)
        if (codeOf(o) == 0) (o?.get("url") as? kotlinx.serialization.json.JsonPrimitive)?.content else null
    } catch (e: Exception) { reportError(e); null }

    suspend fun getNotificationPreferences(): NotificationPreferences? = if (token == null) null else try {
        getJson("/profile/preference/notification/my")?.let { NotificationPreferences.fromJson(it) }
    } catch (e: Exception) { reportError(e); null }

    suspend fun toggleNotificationPreference(key: String): Boolean = token != null && getOk("/profile/preference/notification/$key/edit")

    suspend fun editNotificationStatuses(statuses: Set<Int>): Boolean = token != null && try {
        codeOf(postJson("/profile/preference/notification/status/edit", "{\"profileStatusNotificationPreferences\":[" + statuses.sorted().joinToString(",") + "]}")) == 0
    } catch (e: Exception) { reportError(e); false }

    suspend fun editNotificationTypes(typeIds: Set<Long>): Boolean = token != null && try {
        codeOf(postJson("/profile/preference/notification/type/edit", "{\"profileTypeNotificationPreferences\":[" + typeIds.sorted().joinToString(",") + "]}")) == 0
    } catch (e: Exception) { reportError(e); false }

    suspend fun getAllTypes(): List<VoiceoverType> = try {
        decodeObjects(getJson("/type/all")?.get("types"), VoiceoverType.serializer())
    } catch (e: Exception) { reportError(e); emptyList() }

    suspend fun exportBookmarks(lists: List<Int>, sort: Int? = null): List<AnixRelease>? = if (token == null) null else try {
        val resp = postJson("/export/bookmarks", "{\"bookmarksExportProfileLists\":[" + lists.joinToString(",") + "]}") {
            sort?.let { parameter("sort", it) }
        }
        if (codeOf(resp) != 0) null else decodeObjects(resp?.get("releases"), AnixRelease.serializer())
    } catch (e: Exception) { reportError(e); null }

    suspend fun getPreferences(): ProfilePreferences? = if (token == null) null else try {
        getJson("/profile/preference/my")?.let { looseJson.decodeFromJsonElement(ProfilePreferences.serializer(), it) }
    } catch (e: Exception) { reportError(e); null }

    suspend fun editStatus(status: String): Boolean = token != null && try {
        codeOf(postJson("/profile/preference/status/edit", "{\"status\":" + kotlinx.serialization.json.JsonPrimitive(status) + "}")) == 0
    } catch (e: Exception) { reportError(e); false }

    suspend fun getSocialPages(): SocialPages? = if (token == null) null else try {
        getJson("/profile/preference/social")?.let { looseJson.decodeFromJsonElement(SocialPages.serializer(), it) }
    } catch (e: Exception) { reportError(e); null }

    suspend fun editSocialPages(p: SocialPages): Boolean = token != null && try {
        val body = looseJson.encodeToString(SocialPagesEditRequest.serializer(), SocialPagesEditRequest(p.vk, p.tg, p.inst, p.tt, p.discord))
        codeOf(postJson("/profile/preference/social/edit", body)) == 0
    } catch (e: Exception) { reportError(e); false }

    suspend fun editPrivacy(kind: String, permission: Int): Boolean = token != null && try {
        codeOf(postJson("/profile/preference/privacy/$kind/edit", "{\"permission\":$permission}")) == 0
    } catch (e: Exception) { reportError(e); false }

    suspend fun toggleIncognito(): Boolean = token != null && getOk("/profile/preference/privacy/incognito/edit")

    suspend fun getLoginChangeInfo(): LoginChangeInfo? = if (token == null) null else try {
        postJson("/profile/preference/login/info")?.let { looseJson.decodeFromJsonElement(LoginChangeInfo.serializer(), it) }
    } catch (e: Exception) { reportError(e); null }

    suspend fun changeLogin(login: String): LoginChangeResult = if (token == null) LoginChangeResult(-1) else try {
        postJson("/profile/preference/login/change") { parameter("login", login) }
            ?.let { looseJson.decodeFromJsonElement(LoginChangeResult.serializer(), it) } ?: LoginChangeResult(-1)
    } catch (e: Exception) { reportError(e); LoginChangeResult(-1) }

    suspend fun changePassword(current: String, new: String): PasswordChangeResult {
        val userToken = token ?: return PasswordChangeResult(-1)
        return try {
            val text: String = client.submitForm(
                url = "$baseUrl/profile/preference/password/change?token=$userToken",
                formParameters = parameters { append("current", current); append("new", new) }
            ) {
                header("User-Agent", SignGenerator.userAgent())
                header("Sign", SignGenerator.generate())
            }.body()
            looseJson.decodeFromString(PasswordChangeResult.serializer(), text)
        } catch (e: Exception) { reportError(e); PasswordChangeResult(-1) }
    }

    suspend fun editAvatar(file: java.io.File): String? = try {
        val o = uploadImage("/profile/preference/avatar/edit", file)
        if (codeOf(o) == 0) (o?.get("avatar") as? kotlinx.serialization.json.JsonPrimitive)?.content else null
    } catch (e: Exception) { reportError(e); null }

    suspend fun deleteAvatar(): Boolean = token != null && getOk("/profile/preference/avatar/delete")

    private suspend fun postForm(path: String, vararg fields: Pair<String, String?>, withToken: Boolean = false, longCode: Boolean = false): String =
        client.submitForm(
            url = "$baseUrl$path" + (if (withToken && token != null) "?token=$token" else ""),
            formParameters = parameters { fields.forEach { (k, v) -> if (v != null) append(k, v) } }
        ) {
            header("User-Agent", SignGenerator.userAgent())
            header("Sign", SignGenerator.generate())
            if (longCode) header("X-Long-Code", "1")
        }.body()

    suspend fun createQrAuth(device: String): QrAuthResponse? = try {
        looseJson.decodeFromString(QrAuthResponse.serializer(), postForm("/auth/qr/create", "device" to device))
    } catch (e: Exception) { reportError(e); null }

    suspend fun qrAuthStatus(key: String, secret: String): QrAuthResponse? = try {
        looseJson.decodeFromString(QrAuthResponse.serializer(), postForm("/auth/qr/status", "key" to key, "secret" to secret))
    } catch (e: Exception) { reportError(e); null }

    suspend fun signInWithTelegram(idToken: String): SocialAuthResponse? = try {
        looseJson.decodeFromString(SocialAuthResponse.serializer(), postForm("/auth/telegram", "telegramIdToken" to idToken))
    } catch (e: Exception) { reportError(e); null }

    suspend fun signUpWithTelegram(login: String, email: String, idToken: String): SocialAuthResponse? = try {
        looseJson.decodeFromString(
            SocialAuthResponse.serializer(),
            postForm("/auth/telegram", "login" to login, "email" to email, "telegramIdToken" to idToken, longCode = true)
        )
    } catch (e: Exception) { reportError(e); null }

    suspend fun verifyTelegramSignUp(login: String, email: String, idToken: String, hash: String, code: String): VerifyAuthResponse? = try {
        looseJson.decodeFromString(
            VerifyAuthResponse.serializer(),
            postForm("/auth/verify", "login" to login, "email" to email, "telegramIdToken" to idToken, "hash" to hash, "code" to code)
        )
    } catch (e: Exception) { reportError(e); null }

    suspend fun resendTelegramSignUpCode(login: String, email: String, idToken: String, hash: String): Int = try {
        val text = postForm("/auth/resend", "login" to login, "email" to email, "telegramIdToken" to idToken, "hash" to hash, longCode = true)
        codeOf(looseJson.parseToJsonElement(text) as? kotlinx.serialization.json.JsonObject) ?: -1
    } catch (e: Exception) { reportError(e); -1 }

    suspend fun exchangeTelegramCode(clientId: String, code: String, redirectUri: String, verifier: String): Result<String> = try {
        val text: String = client.submitForm(
            url = "https://oauth.telegram.org/token",
            formParameters = parameters {
                append("grant_type", "authorization_code")
                append("client_id", clientId)
                append("code", code)
                append("redirect_uri", redirectUri)
                append("code_verifier", verifier)
            }
        ) { header("Accept", "application/json") }.body()
        val o = looseJson.parseToJsonElement(text) as? kotlinx.serialization.json.JsonObject
        fun str(e: kotlinx.serialization.json.JsonElement?) = (e as? kotlinx.serialization.json.JsonPrimitive)?.content?.takeIf { it.isNotBlank() && it != "null" }
        val idToken = str(o?.get("id_token")) ?: str((o?.get("result") as? kotlinx.serialization.json.JsonObject)?.get("id_token")) ?: str(o?.get("result"))
        if (idToken != null) Result.success(idToken) else Result.failure(IllegalStateException("Telegram не вернул id_token: ${text.take(200)}"))
    } catch (e: Exception) { Result.failure(e) }
}
