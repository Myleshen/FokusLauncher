package com.lu4p.fokuslauncher.data.repository

import android.text.Html
import androidx.annotation.VisibleForTesting
import com.lu4p.fokuslauncher.data.local.PreferencesManager
import com.lu4p.fokuslauncher.data.model.FeedBatch
import com.lu4p.fokuslauncher.data.model.FeedEntry
import java.net.HttpURLConnection
import java.net.URL
import java.time.OffsetDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Read/unread access to a self-hosted Miniflux instance. Uses plain [HttpURLConnection] and
 * [org.json] to avoid additional dependencies.
 */
@Singleton
class MinifluxRepository @Inject constructor(private val preferences: PreferencesManager) {

    companion object {
        /** Test seam, mirroring [WeatherRepository]'s mutable base URLs. */
        @VisibleForTesting var baseUrlOverride: String? = null

        private const val TIMEOUT_MS = 10_000
        private const val SNIPPET_LENGTH = 200
        private const val INVALID_TOKEN_MESSAGE = "Invalid API key"
        private const val UNREACHABLE_MESSAGE = "Can't reach the server"
        private const val BAD_RESPONSE_MESSAGE = "Unexpected response from server"
        private val WHITESPACE = Regex("\\s+")
    }

    suspend fun fetchUnread(offset: Int = 0, limit: Int = 100): Result<FeedBatch> =
            runRequest { base, token ->
                val body =
                        execute(
                                base,
                                token,
                                "GET",
                                "/v1/entries?status=unread&direction=desc&limit=$limit&offset=$offset",
                                null,
                        )
                val root = JSONObject(body)
                val entries = root.optJSONArray("entries") ?: JSONArray()
                FeedBatch(
                        total = root.optInt("total", entries.length()),
                        entries =
                                List(entries.length()) { index ->
                                    parseEntry(entries.getJSONObject(index))
                                },
                )
            }

    suspend fun markRead(ids: List<Long>): Result<Unit> =
            runRequest { base, token ->
                if (ids.isNotEmpty()) {
                    val payload =
                            JSONObject()
                                    .put("entry_ids", JSONArray(ids))
                                    .put("status", "read")
                                    .toString()
                    execute(base, token, "PUT", "/v1/entries", payload)
                }
                Unit
            }

    /** Marks every unread entry read; Miniflux needs the user id from `/v1/me` for this. */
    suspend fun markAllRead(): Result<Unit> =
            runRequest { base, token ->
                val me = JSONObject(execute(base, token, "GET", "/v1/me", null))
                execute(
                        base,
                        token,
                        "PUT",
                        "/v1/users/${me.getLong("id")}/mark-all-as-read",
                        null,
                )
                Unit
            }

    /** @return the authenticated username, or a human-readable failure. */
    suspend fun testConnection(): Result<String> =
            runRequest { base, token ->
                val me = JSONObject(execute(base, token, "GET", "/v1/me", null))
                me.getString("username")
            }

    suspend fun isConfigured(): Boolean =
            baseUrl().isNotBlank() && token().isNotBlank()

    private suspend fun <T> runRequest(block: (base: String, token: String) -> T): Result<T> =
            try {
                val base = baseUrl()
                val token = token()
                Result.success(withContext(Dispatchers.IO) { block(base, token) })
            } catch (e: ApiException) {
                Result.failure(Exception(e.message))
            } catch (_: org.json.JSONException) {
                Result.failure(Exception(BAD_RESPONSE_MESSAGE))
            } catch (_: Exception) {
                Result.failure(Exception(UNREACHABLE_MESSAGE))
            }

    private suspend fun baseUrl(): String =
            (baseUrlOverride ?: preferences.minifluxBaseUrlFlow.first()).trim().trimEnd('/')

    private suspend fun token(): String = preferences.minifluxApiTokenFlow.first().trim()

    private fun execute(
            base: String,
            token: String,
            method: String,
            path: String,
            body: String?,
    ): String {
        val connection = URL(base + path).openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = method
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("X-Auth-Token", token)
            connection.setRequestProperty("Accept", "application/json")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            when {
                code == 401 -> throw ApiException(INVALID_TOKEN_MESSAGE)
                code !in 200..299 -> throw ApiException("Server returned HTTP $code")
                else -> connection.inputStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun parseEntry(entry: JSONObject): FeedEntry =
            FeedEntry(
                    id = entry.getLong("id"),
                    title = entry.optString("title"),
                    url = entry.optString("url"),
                    feedTitle = entry.optJSONObject("feed")?.optString("title").orEmpty(),
                    publishedAt = OffsetDateTime.parse(entry.getString("published_at")).toInstant(),
                    snippet = snippet(entry.optString("content")),
            )

    private fun snippet(content: String): String {
        val text =
                Html.fromHtml(content, Html.FROM_HTML_MODE_LEGACY)
                        .toString()
                        .replace(WHITESPACE, " ")
                        .trim()
        return if (text.length > SNIPPET_LENGTH) text.take(SNIPPET_LENGTH).trimEnd() + "…" else text
    }

    private class ApiException(message: String) : Exception(message)
}
