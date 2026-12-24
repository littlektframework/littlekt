package com.littlekt.file

import com.littlekt.log.Logger
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import kotlin.concurrent.thread
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Keeps strings together in one JSON file and bytes in a file of their own.
 *
 * Strings are written in the background shortly after they are stored, and whatever is left when the
 * JVM exits. The JSON file is always replaced as a whole, so a crash never leaves half of one. If it
 * can't be read it is renamed instead of overwritten.
 *
 * @author Colton Daily
 * @date 8/23/2024
 */
class JvmKeyValueStorage(private val logger: Logger, storageBaseDir: String) : KeyValueStorage {
    private val storageDir = File(storageBaseDir)
    private val keyValueFile = File(storageDir, KEY_VALUE_STORAGE_NAME)
    private val keyValueStore = mutableMapOf<String, String>()
    private val unsaved = mutableMapOf<String, String>()
    private var writing = false
    private var exiting = false

    init {
        if (!storageDir.exists() && !storageDir.mkdirs()) {
            logger.error { "Failed to create storage directory at $storageBaseDir" }
        }

        try {
            withFileLock { readKeyValues() }?.let { keyValueStore += it }
        } catch (e: Exception) {
            logger.error { "Failed loading key value store: $e" }
        }
        Runtime.getRuntime()
            .addShutdownHook(
                thread(start = false) {
                    synchronized(keyValueStore) { exiting = true }
                    flush()
                }
            )
    }

    override fun store(key: String, data: ByteArray): Boolean {
        return try {
            val file = File(storageDir, key)
            FileOutputStream(file).use { it.write(data) }
            logger.debug { "Wrote to ${file.absolutePath}" }
            true
        } catch (e: IOException) {
            e.printStackTrace()
            false
        }
    }

    override fun store(key: String, data: String): Boolean {
        val writeNow =
            synchronized(keyValueStore) {
                if (keyValueStore.put(key, data) == data) return true
                unsaved[key] = data
                if (!writing && !exiting) {
                    writing = true
                    thread(isDaemon = true, name = "KeyValueStorage") { writeInBackground() }
                }
                exiting
            }
        if (writeNow) flush()
        return true
    }

    override fun load(key: String): ByteBuffer? {
        val file = File(storageDir, key)
        if (!file.canRead()) {
            return null
        }
        return try {
            ByteBufferImpl(file.readBytes())
        } catch (e: IOException) {
            e.printStackTrace()
            null
        }
    }

    override fun loadString(key: String): String? {
        return synchronized(keyValueStore) { keyValueStore[key] }
    }

    /**
     * Writes the strings that were stored since the last write.
     *
     * @return false if they couldn't be written
     */
    internal fun flush(): Boolean {
        if (synchronized(keyValueStore) { unsaved.isEmpty() }) return true
        return try {
            withFileLock { writeKeyValues() }
            true
        } catch (e: Exception) {
            logger.error { "Failed writing key value store: $e" }
            false
        }
    }

    /** Writes until nothing is left, and waits longer each time it fails. */
    private fun writeInBackground() {
        var delay = WRITE_DELAY
        do {
            Thread.sleep(delay)
            delay = if (flush()) WRITE_DELAY else minOf(delay * 2, MAX_WRITE_DELAY)
            val unfinished =
                synchronized(keyValueStore) { unsaved.isNotEmpty().also { writing = it } }
        } while (unfinished)
    }

    private fun writeKeyValues() {
        val stored: Map<String, String>
        val changes: Map<String, String>
        synchronized(keyValueStore) {
            stored = keyValueStore.toMap()
            changes = unsaved.toMap()
        }
        if (changes.isEmpty()) return
        val keyValues = (readKeyValues() ?: stored) + changes
        val kvStore = KeyValueStore(keyValues.map { (k, v) -> KeyValueEntry(k, v) })
        val target = keyValueFile.canonicalFile
        val written = File("${target.path}.tmp")
        FileOutputStream(written).use {
            it.write(Json.encodeToString(kvStore).encodeToByteArray())
            it.fd.sync()
        }
        retry { Files.move(written.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE) }
        synchronized(keyValueStore) { changes.forEach { (k, v) -> unsaved.remove(k, v) } }
    }

    /**
     * Reads the JSON file, if there is one. This happens before every write, as another running copy
     * of the game may have stored something in it.
     */
    private fun readKeyValues(): Map<String, String>? {
        if (!keyValueFile.exists()) return null
        val text = retry { keyValueFile.readText() }
        try {
            return Json.decodeFromString<KeyValueStore>(text).keyValues.associate { it.k to it.v }
        } catch (e: IllegalArgumentException) {
            val renamed = File("${keyValueFile.path}.${System.currentTimeMillis()}.bak")
            logger.error { "Failed loading key value store, renaming it to $renamed: $e" }
            retry { Files.move(keyValueFile.toPath(), renamed.toPath()) }
            return null
        }
    }

    /** Runs [action] while no other running copy of the game reads or writes the JSON file. */
    private inline fun <T> withFileLock(action: () -> T): T =
        synchronized(fileLock) {
            val channel =
                try {
                    val file = File(storageDir, LOCK_NAME).toPath()
                    FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE)
                } catch (_: IOException) {
                    null
                }
            channel.use {
                try {
                    it?.lock()
                } catch (e: IOException) {
                    logger.debug { "Failed locking the key value store: $e" }
                }
                action()
            }
        }

    /** Runs [action] again if it fails, as programs like virus scanners hold files for a moment. */
    private inline fun <T> retry(action: () -> T): T {
        repeat(FILE_TRIES - 1) {
            try {
                return action()
            } catch (_: IOException) {
                Thread.sleep(FILE_RETRY_DELAY)
            }
        }
        return action()
    }

    companion object {
        private const val KEY_VALUE_STORAGE_NAME = ".keyValueStorage.json"
        private const val LOCK_NAME = ".keyValueStorage.lock"
        private const val WRITE_DELAY = 500L
        private const val MAX_WRITE_DELAY = 30_000L
        private const val FILE_TRIES = 20
        private const val FILE_RETRY_DELAY = 25L
        private val fileLock = Any()
    }

    @Serializable private data class KeyValueEntry(val k: String, val v: String)

    @Serializable private data class KeyValueStore(val keyValues: List<KeyValueEntry>)
}
