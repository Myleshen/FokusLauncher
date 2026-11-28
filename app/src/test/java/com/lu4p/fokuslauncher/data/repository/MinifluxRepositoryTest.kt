package com.lu4p.fokuslauncher.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.lu4p.fokuslauncher.data.local.NoteDocuments
import com.lu4p.fokuslauncher.data.local.PreferencesManager
import io.mockk.mockk
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MinifluxRepositoryTest {

    @get:Rule val folder = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store by lazy {
        PreferenceDataStoreFactory.create(scope = scope) {
            folder.newFile("miniflux.preferences_pb")
        }
    }

    private lateinit var preferences: PreferencesManager
    private lateinit var repository: MinifluxRepository
    private lateinit var mockWebServer: MockWebServer
    private var originalBaseUrlOverride: String? = null

    @Before
    fun setup() =
            runBlocking {
                mockWebServer = MockWebServer()
                mockWebServer.start()
                preferences =
                        PreferencesManager(
                                RuntimeEnvironment.getApplication(),
                                mockk<NoteDocuments>(relaxed = true),
                                store,
                        )
                preferences.setMinifluxApiToken("secret-token")
                originalBaseUrlOverride = MinifluxRepository.baseUrlOverride
                MinifluxRepository.baseUrlOverride =
                        mockWebServer.url("/").toString().trimEnd('/')
                repository = MinifluxRepository(preferences)
            }

    @After
    fun tearDown() {
        MinifluxRepository.baseUrlOverride = originalBaseUrlOverride
        mockWebServer.shutdown()
        scope.cancel()
    }

    private val entriesJson =
            """
            {
              "total": 123,
              "entries": [
                {
                  "id": 11,
                  "title": "Hello world",
                  "url": "https://example.com/a",
                  "content": "<p>Some body text</p>",
                  "published_at": "2026-01-02T10:00:00Z",
                  "feed": {"title": "Feed A", "id": 5},
                  "unread": true,
                  "extra_field": {"nested": [1, 2, 3]}
                },
                {
                  "id": 12,
                  "title": "Second",
                  "url": "https://example.com/b",
                  "content": "<b>More</b> text",
                  "published_at": "2026-01-02T12:00:00+02:00",
                  "feed": {"title": "Feed B"}
                }
              ]
            }
        """
                    .trimIndent()

    @Test
    fun `fetchUnread parses entries and total`() =
            runBlocking {
                mockWebServer.enqueue(MockResponse().setResponseCode(200).setBody(entriesJson))

                val batch = repository.fetchUnread().getOrThrow()

                assertEquals(123, batch.total)
                assertEquals(2, batch.entries.size)
                assertEquals(11L, batch.entries[0].id)
                assertEquals("Hello world", batch.entries[0].title)
                assertEquals("Feed A", batch.entries[0].feedTitle)
                assertEquals(Instant.parse("2026-01-02T10:00:00Z"), batch.entries[0].publishedAt)
                assertTrue(batch.entries[0].snippet.contains("Some body text"))
                assertEquals(Instant.parse("2026-01-02T10:00:00Z"), batch.entries[1].publishedAt)
                assertTrue(batch.entries[1].snippet.contains("More text"))
            }

    @Test
    fun `fetchUnread sends auth header and unread desc query`() =
            runBlocking {
                mockWebServer.enqueue(MockResponse().setResponseCode(200).setBody(entriesJson))

                repository.fetchUnread(offset = 100)

                val request = mockWebServer.takeRequest()
                assertEquals("secret-token", request.getHeader("X-Auth-Token"))
                assertEquals("application/json", request.getHeader("Accept"))
                assertEquals("unread", request.requestUrl!!.queryParameter("status"))
                assertEquals("desc", request.requestUrl!!.queryParameter("direction"))
                assertEquals("100", request.requestUrl!!.queryParameter("offset"))
                assertEquals("100", request.requestUrl!!.queryParameter("limit"))
            }

    @Test
    fun `fetchUnread ignores unknown entry fields`() =
            runBlocking {
                mockWebServer.enqueue(MockResponse().setResponseCode(200).setBody(entriesJson))

                val batch = repository.fetchUnread().getOrThrow()

                assertEquals(2, batch.entries.size)
            }

    @Test
    fun `fetchUnread maps 401 to invalid api key`() =
            runBlocking {
                mockWebServer.enqueue(MockResponse().setResponseCode(401))

                val result = repository.fetchUnread()

                assertTrue(result.isFailure)
                assertEquals("Invalid API key", result.exceptionOrNull()?.message)
            }

    @Test
    fun `markRead sends entry ids and read status`() =
            runBlocking {
                mockWebServer.enqueue(MockResponse().setResponseCode(204))

                val result = repository.markRead(listOf(11L, 12L))

                assertTrue(result.isSuccess)
                val request = mockWebServer.takeRequest()
                assertEquals("PUT", request.method)
                assertEquals("/v1/entries", request.path)
                val body = JSONObject(request.body.readUtf8())
                assertEquals("read", body.getString("status"))
                val ids = body.getJSONArray("entry_ids")
                assertEquals(2, ids.length())
                assertEquals(11L, ids.getLong(0))
                assertEquals(12L, ids.getLong(1))
            }

    @Test
    fun `markAllRead uses user id from me`() =
            runBlocking {
                mockWebServer.enqueue(
                        MockResponse().setResponseCode(200).setBody("""{"id":7,"username":"myles"}""")
                )
                mockWebServer.enqueue(MockResponse().setResponseCode(204))

                val result = repository.markAllRead()

                assertTrue(result.isSuccess)
                assertEquals("/v1/me", mockWebServer.takeRequest().path)
                val markAll = mockWebServer.takeRequest()
                assertEquals("PUT", markAll.method)
                assertEquals("/v1/users/7/mark-all-as-read", markAll.path)
            }

    @Test
    fun `testConnection returns username`() =
            runBlocking {
                mockWebServer.enqueue(
                        MockResponse().setResponseCode(200).setBody("""{"id":7,"username":"myles"}""")
                )

                assertEquals("myles", repository.testConnection().getOrThrow())
            }
}
