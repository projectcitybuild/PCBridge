package com.projectcitybuild.pcbridge.core.filestorage

import com.google.gson.FieldNamingPolicy
import com.google.gson.GsonBuilder
import com.google.gson.InstanceCreator
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.channels.FileChannel
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

class JsonFileStorage<T>(
    private val typeToken: TypeToken<T>,
    instanceCreator: InstanceCreator<T>? = null,
    prettyPrint: Boolean = false,
) : FileStorage<T> {
    private val gson =
        GsonBuilder()
            .apply {
                if (instanceCreator != null) {
                    registerTypeAdapter(typeToken.type, instanceCreator)
                }
            }
            .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
            .disableHtmlEscaping()
            .apply {
                if (prettyPrint) {
                    setPrettyPrinting()
                }
            }
            .create()

    override suspend fun read(file: File): T? =
        withContext(Dispatchers.IO) {
            readSync(file)
        }

    override suspend fun write(
        file: File,
        data: T,
    ) = withContext(Dispatchers.IO) {
        writeSync(file, data)
    }

    override fun readSync(file: File): T? {
        if (!file.exists()) return null
        return gson.fromJson(file.readText(UTF_8), typeToken.type)
    }

    override fun writeSync(
        file: File,
        data: T,
    ) {
        val parent = file.absoluteFile.parentFile
        Files.createDirectories(parent.toPath())
        val temporary = Files.createTempFile(parent.toPath(), "${file.name}.", ".tmp")
        try {
            Files.writeString(temporary, gson.toJson(data, typeToken.type), UTF_8)
            // Without this, a power failure after the move can leave an empty file.
            FileChannel.open(temporary, StandardOpenOption.WRITE).use { it.force(true) }
            try {
                Files.move(
                    temporary,
                    file.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(
                    temporary,
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }
}
