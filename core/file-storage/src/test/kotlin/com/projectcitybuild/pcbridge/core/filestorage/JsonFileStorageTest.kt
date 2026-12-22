package com.projectcitybuild.pcbridge.core.filestorage

import com.google.gson.JsonParseException
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class JsonFileStorageTest {
    @TempDir
    lateinit var tempDirectory: Path

    private val recordStorage = JsonFileStorage(
        TypeToken.get(StoredRecord::class.java),
    )

    @Test
    fun `write sync should create parent directories and serialize using snake case`() {
        val file = tempDirectory.resolve("nested/data.json").toFile()
        val record = StoredRecord(itemName = "warp", totalCount = 3)

        recordStorage.writeSync(file, record)

        assertTrue(file.exists())
        assertTrue(file.readText().contains("\"item_name\":\"warp\""))
        assertTrue(file.readText().contains("\"total_count\":3"))
        assertEquals(record, recordStorage.readSync(file))
    }

    @Test
    fun `read sync should return null when file does not exist`() {
        val file = tempDirectory.resolve("missing.json").toFile()

        assertNull(recordStorage.readSync(file))
    }

    @Test
    fun `read sync rejects corrupt json and leaves the file for recovery`() {
        val file = tempDirectory.resolve("invalid.json").toFile()
        val truncated = """{"item_name":"war"""
        file.writeText(truncated)

        assertThrows(JsonParseException::class.java) {
            recordStorage.readSync(file)
        }
        assertEquals(truncated, file.readText())
    }

    @Test
    fun `write sync replaces existing data and leaves no temporary files`() {
        val file = tempDirectory.resolve("state.json").toFile()
        recordStorage.writeSync(file, StoredRecord(itemName = "a longer name than the next one"))

        recordStorage.writeSync(file, StoredRecord(itemName = "after"))

        assertEquals(StoredRecord(itemName = "after"), recordStorage.readSync(file))
        assertEquals(listOf("state.json"), tempDirectory.toFile().list()!!.toList())
    }

    @Test
    fun `a failed write keeps the previous data and leaves no temporary files`() {
        val file = tempDirectory.resolve("state.json").toFile()
        val storage = JsonFileStorage(TypeToken.get(StoredMeasurement::class.java))
        storage.writeSync(file, StoredMeasurement(1.5))

        // JSON cannot represent NaN, thus serialization fails
        assertThrows(IllegalArgumentException::class.java) {
            storage.writeSync(file, StoredMeasurement(Double.NaN))
        }

        assertEquals(StoredMeasurement(1.5), storage.readSync(file))
        assertEquals(listOf("state.json"), tempDirectory.toFile().list()!!.toList())
    }

    @Test
    fun `read and write should support generic types asynchronously`() =
        runTest {
            val storage = JsonFileStorage(object : TypeToken<List<StoredRecord>>() {})
            val file = tempDirectory.resolve("records.json").toFile()
            val records = listOf(
                StoredRecord(itemName = "home", totalCount = 1),
                StoredRecord(itemName = "warp", totalCount = 2),
            )
            storage.write(file, records)

            assertEquals(records, storage.read(file))
        }

    private data class StoredMeasurement(
        val value: Double = 0.0,
    )

    private data class StoredRecord(
        val itemName: String = "",
        val totalCount: Int = 0,
    )
}
