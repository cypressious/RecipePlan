package de.rakhman.cooking.states

import com.google.api.client.http.LowLevelHttpRequest
import com.google.api.client.http.LowLevelHttpResponse
import com.google.api.client.json.Json
import com.google.api.client.json.gson.GsonFactory
import com.google.api.client.testing.http.MockHttpTransport
import com.google.api.client.testing.http.MockLowLevelHttpRequest
import com.google.api.client.testing.http.MockLowLevelHttpResponse
import com.google.api.services.drive.Drive
import com.google.api.services.sheets.v4.Sheets
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import de.rakhman.cooking.backend.GoogleServices
import java.net.URI
import kotlin.test.fail

/** The cells of a spreadsheet by the names of its sheets. */
class FakeSpreadsheet(recipes: List<List<String>> = emptyList(), plan: String = "", shop: String = "") {
    val sheets = mapOf(
        "Rezepte" to recipes.map { it.toMutableList() }.toMutableList(),
        "Plan" to mutableListOf(mutableListOf(plan), mutableListOf(shop)),
    )

    private fun ids(row: Int) =
        sheets.getValue("Plan")[row].first().split(",").filter { it.isNotEmpty() }.map { it.toLong() }

    var plan: List<Long>
        get() = ids(0)
        set(value) = write("Plan!A1", listOf(listOf(value.joinToString(","))))
    var shop: List<Long>
        get() = ids(1)
        set(value) = write("Plan!A2", listOf(listOf(value.joinToString(","))))

    /** The cells in the row of the recipe with [id]. */
    fun recipe(id: Long): List<String> = sheets.getValue("Rezepte")[id.toInt() - 1]

    fun counter(id: Long): Long = recipe(id).getOrNull(3)?.toLongOrNull() ?: 0

    /** Like the Sheets API, leaves out empty cells and rows at the end. */
    fun read(range: String): List<List<String>> {
        val [sheet, columns, rows] = parse(range)
        return sheet
            .filterIndexed { index, _ -> index in rows }
            .map { row -> row.filterIndexed { index, _ -> index in columns }.dropLastWhile { it.isEmpty() } }
            .dropLastWhile { it.isEmpty() }
    }

    fun write(range: String, values: List<List<String>>) {
        val [sheet, columns, rows] = parse(range)
        for ([rowOffset, row] in values.withIndex().map { it.index to it.value }) {
            for ([columnOffset, value] in row.withIndex().map { it.index to it.value }) {
                val rowIndex = rows.first + rowOffset
                val columnIndex = columns.first + columnOffset
                check(rowIndex in rows && columnIndex in columns) { "$values doesn't fit into $range" }
                while (sheet.size <= rowIndex) sheet += mutableListOf<String>()
                while (sheet[rowIndex].size <= columnIndex) sheet[rowIndex] += ""
                sheet[rowIndex][columnIndex] = value
            }
        }
    }

    /** Returns the sheet, the columns and the rows. */
    private fun parse(range: String): Triple<MutableList<MutableList<String>>, IntRange, IntRange> {
        val sheet = sheets.getValue(range.substringBefore("!"))
        if ("!" !in range) return Triple(sheet, 0..Int.MAX_VALUE, 0..Int.MAX_VALUE)
        val corners = range.substringAfter("!").split(":").map { (it.first() - 'A') to it.drop(1).toInt() - 1 }
        return Triple(
            sheet,
            corners.first().first..corners.last().first,
            corners.first().second..corners.last().second,
        )
    }
}

/** Fakes the Sheets API. Requests to the Drive API fail. */
class FakeSheets(vararg spreadsheets: Pair<String, FakeSpreadsheet>) {
    val spreadsheets = mutableMapOf(*spreadsheets)
    @Volatile
    var failReads = false
    @Volatile
    var failWrites = false

    private val transport = object : MockHttpTransport() {
        override fun buildRequest(method: String, url: String): LowLevelHttpRequest =
            object : MockLowLevelHttpRequest(url) {
                override fun execute(): LowLevelHttpResponse {
                    val [status, json] = respond(method, URI(url).path, contentAsString)
                    return MockLowLevelHttpResponse().setStatusCode(status).setContentType(Json.MEDIA_TYPE).setContent(json)
                }
            }
    }

    val services: GoogleServices = GsonFactory.getDefaultInstance().let { json ->
        GoogleServices(
            sheets = Sheets.Builder(transport, json, null).setApplicationName("test").build(),
            drive = Drive.Builder(transport, json, null).setApplicationName("test").build(),
        )
    }

    private fun JsonObject.values(): List<List<String>> =
        getAsJsonArray("values").map { row -> (row as JsonArray).map { it.asString } }

    private fun respond(method: String, path: String, body: String): Pair<Int, String> = synchronized(this) {
        if (if (method == "GET") failReads else failWrites) {
            return 400 to """{"error":{"code":400,"message":"Failed"}}"""
        }
        val json = if (body.isEmpty()) JsonObject() else JsonParser.parseString(body).asJsonObject
        if (method == "POST" && path == "/v4/spreadsheets") {
            val titles = json.getAsJsonArray("sheets").map { it.asJsonObject["properties"].asJsonObject["title"].asString }
            check(titles == listOf("Rezepte", "Plan")) { "Unexpected sheets $titles" }
            val id = "CREATED"
            spreadsheets[id] = FakeSpreadsheet()
            return 200 to """{"spreadsheetId":"$id"}"""
        }

        val id = path.removePrefix("/v4/spreadsheets/").substringBefore("/")
        val spreadsheet = spreadsheets[id] ?: fail("Unexpected request $method $path")
        val range = path.substringAfter("/values/", "")
        when {
            method == "GET" -> 200 to Gson().toJson(
                spreadsheet.read(range).let { if (it.isEmpty()) emptyMap() else mapOf("values" to it) }
            )

            method == "PUT" -> {
                spreadsheet.write(range, json.values())
                200 to "{}"
            }

            method == "POST" && path.endsWith("/values:batchUpdate") -> {
                for (data in json.getAsJsonArray("data").map { it.asJsonObject }) {
                    spreadsheet.write(data["range"].asString, data.values())
                }
                200 to "{}"
            }

            else -> fail("Unexpected request $method $path")
        }
    }
}
