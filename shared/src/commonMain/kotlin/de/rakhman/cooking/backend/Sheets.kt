package de.rakhman.cooking.backend

import com.google.api.client.http.HttpRequestInitializer
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import com.google.api.services.drive.Drive
import com.google.api.services.drive.DriveScopes
import com.google.api.services.sheets.v4.Sheets
import com.google.api.services.sheets.v4.SheetsScopes

private const val APPLICATION_NAME = "Recipe Plan"

/** OAuth scopes requested on all platforms. */
val GOOGLE_SCOPES: List<String> = listOf(
    SheetsScopes.SPREADSHEETS,
    // Create Google Docs and share them.
    DriveScopes.DRIVE_FILE,
    // Read the sharing settings of the spreadsheet to copy them to created Google Docs.
    DriveScopes.DRIVE_METADATA_READONLY,
)

class GoogleServices(val sheets: Sheets, val drive: Drive)

fun buildGoogleServices(httpCredentialsAdapter: HttpRequestInitializer): GoogleServices {
    val transport = NetHttpTransport.Builder().build()
    val jsonFactory = GsonFactory.getDefaultInstance()
    return GoogleServices(
        sheets = Sheets.Builder(transport, jsonFactory, httpCredentialsAdapter)
            .setApplicationName(APPLICATION_NAME)
            .build(),
        drive = Drive.Builder(transport, jsonFactory, httpCredentialsAdapter)
            .setApplicationName(APPLICATION_NAME)
            .build(),
    )
}
