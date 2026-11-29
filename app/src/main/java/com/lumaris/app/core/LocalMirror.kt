package com.lumaris.app.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.io.File

/// Local mirror of the account's D1 databases — one JSON file per table
/// under filesDir/LumarisDB/<database>/<table>.json.
/// The app reads from here first (instant + offline), then refreshes
/// from the API and rewrites the files. Mirrors LocalMirror.swift.
class LocalMirror(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val root: File get() = File(context.filesDir, "LumarisDB")

    private fun fileFor(database: String, table: String) =
        File(File(root, database), "$table.json")

    /// Persist one table's rows as JSON (pretty, sorted keys like iOS).
    suspend fun save(database: String, table: String, rows: JsonArray) = withContext(Dispatchers.IO) {
        try {
            val dir = File(root, database)
            dir.mkdirs()
            fileFor(database, table).writeText(rows.toString())
        } catch (_: Exception) {}
    }

    /// All tables of one database: { tableName: JsonArray }.
    fun loadDatabase(database: String): Map<String, JsonArray> {
        val dir = File(root, database)
        val out = mutableMapOf<String, JsonArray>()
        dir.listFiles()?.forEach { f ->
            if (f.extension == "json") {
                try {
                    val el = json.parseToJsonElement(f.readText())
                    (el as? JsonArray)?.let { out[f.nameWithoutExtension] = it }
                } catch (_: Exception) {}
            }
        }
        return out
    }

    /// Rows of one table.
    fun rows(database: String, table: String): List<Row> {
        return try {
            val el = json.parseToJsonElement(fileFor(database, table).readText())
            (el as? JsonArray)?.objects() ?: emptyList()
        } catch (_: Exception) { emptyList() }
    }

    /// First row of a table (settings-style singletons).
    fun row(database: String, table: String): Row = rows(database, table).firstOrNull() ?: JsonObject(emptyMap())
}
