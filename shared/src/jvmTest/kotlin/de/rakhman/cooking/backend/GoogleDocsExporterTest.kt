package de.rakhman.cooking.backend

import com.google.api.client.http.LowLevelHttpRequest
import com.google.api.client.http.LowLevelHttpResponse
import com.google.api.client.json.Json
import com.google.api.client.json.gson.GsonFactory
import com.google.api.client.testing.http.MockHttpTransport
import com.google.api.client.testing.http.MockLowLevelHttpRequest
import com.google.api.client.testing.http.MockLowLevelHttpResponse
import com.google.api.services.drive.Drive
import com.google.gson.JsonParser
import java.net.URI
import kotlin.test.*

/** Tests [copyPermissions] against a fake Drive API. */
class GoogleDocsExporterTest {
    private class Request(val method: String, val query: String, val body: String)

    private val requests = mutableListOf<Request>()

    private fun fakeDrive(respond: (method: String, path: String) -> Pair<Int, String>): Drive {
        val transport = object : MockHttpTransport() {
            override fun buildRequest(method: String, url: String): LowLevelHttpRequest =
                object : MockLowLevelHttpRequest(url) {
                    override fun execute(): LowLevelHttpResponse {
                        val uri = URI(url)
                        requests += Request(method, uri.query.orEmpty(), contentAsString)
                        val [status, json] = respond(method, uri.path)
                        return MockLowLevelHttpResponse()
                            .setStatusCode(status)
                            .setContentType(Json.MEDIA_TYPE)
                            .setContent(json)
                    }
                }
        }
        return Drive.Builder(transport, GsonFactory.getDefaultInstance(), null).setApplicationName("test").build()
    }

    /** Answers the requests [copyPermissions] makes, with [permissions] as the response of listing the sheet's. */
    private fun respond(method: String, path: String, permissions: Pair<Int, String>): Pair<Int, String> =
        when {
            path == "/drive/v3/about" -> 200 to """{"user":{"emailAddress":"me@example.com"}}"""
            method == "GET" && path == "/drive/v3/files/SHEET/permissions" -> permissions
            method == "GET" && path == "/drive/v3/files/SHEET" -> 200 to """{"owners":[{"emailAddress":"owner@example.com"}]}"""
            method == "POST" && path == "/drive/v3/files/DOC/permissions" -> 200 to """{"id":"new"}"""
            else -> fail("Unexpected request $method $path")
        }

    /** The permissions created on the Doc as "type role email-or-domain". */
    private fun createdPermissions(): List<String> =
        requests.filter { it.method == "POST" }.map { request ->
            val json = JsonParser.parseString(request.body).asJsonObject
            listOfNotNull(
                json["type"].asString,
                json["role"].asString,
                (json["emailAddress"] ?: json["domain"])?.asString,
            ).joinToString(" ")
        }

    @Test
    fun copiesPermissionsOfTheSheet() {
        val permissions = """
            {"permissions":[
              {"type":"user","role":"owner","emailAddress":"owner@example.com"},
              {"type":"user","role":"writer","emailAddress":"Me@example.com"},
              {"type":"user","role":"reader","emailAddress":"reader@example.com"},
              {"type":"group","role":"commenter","emailAddress":"family@example.com"},
              {"type":"domain","role":"reader","domain":"example.com","allowFileDiscovery":false},
              {"type":"user","role":"writer","emailAddress":"gone@example.com","deleted":true}
            ]}
        """.trimIndent()
        val drive = fakeDrive { method, path -> respond(method, path, 200 to permissions) }

        val result = copyPermissions(drive, fromFileId = "SHEET", toFileId = "DOC")

        assertNull(result.listError)
        assertEquals(4, result.copied)
        assertEquals(emptyList(), result.failures)
        assertEquals(
            listOf(
                "user writer owner@example.com",
                "user reader reader@example.com",
                "group commenter family@example.com",
                "domain reader example.com",
            ),
            createdPermissions(),
        )
        // Users and groups are not notified; the API rejects the parameter for other types.
        val posts = requests.filter { it.method == "POST" }
        assertTrue(posts.take(3).all { "sendNotificationEmail=false" in it.query })
        assertFalse("sendNotificationEmail" in posts[3].query)
    }

    @Test
    fun sharesWithOwnerIfThePermissionsOfTheSheetCantBeRead() {
        val forbidden = 403 to """
            {"error":{"code":403,"message":"The user does not have sufficient permissions for this file.",
            "errors":[{"domain":"global","reason":"insufficientFilePermissions"}]}}
        """.trimIndent()
        val drive = fakeDrive { method, path -> respond(method, path, forbidden) }

        val result = copyPermissions(drive, fromFileId = "SHEET", toFileId = "DOC")

        assertNotNull(result.listError)
        assertEquals(1, result.copied)
        assertEquals(emptyList(), result.failures)
        assertEquals(listOf("user writer owner@example.com"), createdPermissions())
    }

    @Test
    fun reportsPermissionsThatCantBeCreated() {
        val permissions = """
            {"permissions":[
              {"type":"user","role":"reader","emailAddress":"a@example.com"},
              {"type":"user","role":"reader","emailAddress":"b@example.com"}
            ]}
        """.trimIndent()
        var posts = 0
        val drive = fakeDrive { method, path ->
            if (method == "POST" && posts++ == 0) {
                400 to """{"error":{"code":400,"message":"Bad Request"}}"""
            } else {
                respond(method, path, 200 to permissions)
            }
        }

        val result = copyPermissions(drive, fromFileId = "SHEET", toFileId = "DOC")

        assertEquals(1, result.copied)
        assertEquals(1, result.failures.size)
    }
}
