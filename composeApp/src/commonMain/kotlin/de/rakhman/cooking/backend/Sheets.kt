package de.rakhman.cooking.backend

import com.google.api.client.http.HttpRequestInitializer
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import com.google.api.services.sheets.v4.Sheets

fun buildSheetsService(httpCredentialsAdapter: HttpRequestInitializer): Sheets {
    return Sheets.Builder(
        NetHttpTransport.Builder().build(),
        GsonFactory.getDefaultInstance(),
        httpCredentialsAdapter
    )
        .setApplicationName("Recipe Plan")
        .build()
}