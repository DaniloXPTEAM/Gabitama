package com.openminis.app.data.db

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Checks the Gabi import mapping against the exported Gabi Room schema v2
 * (fixture in src/test/resources). Pure JVM: no device needed.
 */
class GabiLegacyDbSchemaTest {

    private fun gabiSchema(): JSONObject {
        // Fixture copied from the Gabi exported schema (novo_agente_hb.db, version 2).
        val f = File("src/test/resources/gabi-schema/novo_agente_hb_v2.json")
        assertTrue("schema file missing: ${f.absolutePath}", f.isFile)
        return JSONObject(f.readText()).getJSONObject("database")
    }

    private fun columnNames(createSql: String): List<String> {
        val body = createSql.substringAfter("(").substringBeforeLast(")")
        return body.split(",")
            .map { it.trim() }
            .filter { it.startsWith("`") }
            .map { it.substringAfter("`").substringBefore("`") }
    }

    @Test
    fun everyGabiTableIsImportedWithItsExactColumns() {
        val entities = gabiSchema().getJSONArray("entities")
        val expected = (0 until entities.length()).map { entities.getJSONObject(it).getString("tableName") }.toSet()
        assertEquals(expected, GabiLegacyDb.COLUMNS.keys)

        for (i in 0 until entities.length()) {
            val e = entities.getJSONObject(i)
            val table = e.getString("tableName")
            val schemaCols = e.getJSONArray("fields").let { arr ->
                (0 until arr.length()).map { arr.getJSONObject(it).getString("columnName") }
            }
            val mapped = GabiLegacyDb.COLUMNS.getValue(table).split(",").map { it.trim() }
            assertEquals("columns of $table", schemaCols, mapped)
        }
    }

    @Test
    fun createStatementsMatchGabiSchemaColumns() {
        val entities = gabiSchema().getJSONArray("entities")
        val schemaByTable = (0 until entities.length()).associate { i ->
            val e = entities.getJSONObject(i)
            e.getString("tableName") to e.getString("createSql").replace("\${TABLE_NAME}", e.getString("tableName"))
        }
        for ((table, sql) in schemaByTable) {
            val created = GabiLegacyDb.CREATE_SQL.firstOrNull { it.contains("`$table`") }
            assertTrue("no CREATE for $table", created != null)
            assertEquals("columns of $table", columnNames(sql), columnNames(created!!))
        }
    }
}
