package sharedstorage.coop

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonParseException
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/** [data] is null for a chest that no longer exists. */
data class Upload(val key: String, val time: Long, val data: String?)

/** [owner] is empty for island chests, which everyone shares. */
class SyncedContainer(val owner: String, val key: String, val time: Long, val player: String, val data: String?)

class SyncResponse(val members: List<CoopMember>, val rev: Long, val more: Boolean, val containers: List<SyncedContainer>)

/** An error with a message that can be shown to the player. */
class CoopException(message: String) : IOException(message)

/** Talks to the sync server in `backend/`. All calls block, so never use this on the main thread. */
class CoopClient(serverUrl: String, private val uuid: String, private val name: String) {

    private val baseUrl = serverUrl.trim().trimEnd('/').ifEmpty { DEFAULT_SERVER }.also {
        val uri = runCatching { URI(it) }.getOrNull()
        // The co-op code is sent with every request, so it must not travel unencrypted.
        if (uri?.scheme != "https" && !(uri?.scheme == "http" && uri.host in LOCAL_HOSTS)) {
            throw CoopException("The sync server address must start with https://")
        }
    }

    private val member = mapOf("uuid" to uuid, "name" to name)

    fun createCoop(): String = GSON.fromJson(post("/v1/coops", null, null), CreateResponse::class.java).code

    fun sync(code: String, since: Long, containers: List<Upload>): SyncResponse = GSON.fromJson(
        post("/v1/sync", code, mapOf("member" to member, "since" to since, "containers" to containers)),
        SyncResponse::class.java,
    )

    fun leave(code: String) {
        post("/v1/leave", code, mapOf("member" to member))
    }

    private fun post(path: String, code: String?, body: Any?): String {
        val request = HttpRequest.newBuilder(URI(baseUrl + path))
            .timeout(Duration.ofSeconds(30))
            .header("Content-Type", "application/json")
            .apply { if (code != null) header("Authorization", "Bearer $code") }
            .POST(body?.let { HttpRequest.BodyPublishers.ofString(GSON.toJson(it)) } ?: HttpRequest.BodyPublishers.noBody())
            .build()
        val response = try {
            HTTP.send(request, HttpResponse.BodyHandlers.ofString())
        } catch (_: IOException) {
            throw CoopException("Couldn't reach the sync server")
        }
        if (response.statusCode() == 200) return response.body()
        val error = try {
            GSON.fromJson(response.body(), ErrorResponse::class.java)?.error
        } catch (_: JsonParseException) {
            null
        }
        throw CoopException(error ?: "The sync server answered with error ${response.statusCode()}")
    }

    private class CreateResponse(val code: String)
    private class ErrorResponse(val error: String?)

    companion object {
        /** Where `backend/` is deployed. */
        const val DEFAULT_SERVER = "https://chests41-sync.kupcic-jan.workers.dev"

        private val LOCAL_HOSTS = setOf("localhost", "127.0.0.1")
        private val GSON: Gson = GsonBuilder().disableHtmlEscaping().create()
        private val HTTP: HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
    }
}
