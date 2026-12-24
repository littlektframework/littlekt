package com.littlekt.file

import com.littlekt.log.Logger
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** Stores a string as a program of its own, which then crashes or exits. */
internal object StoringGame {
    @JvmStatic
    fun main(args: Array<String>) {
        val (dir, end, key) = args
        val storage = JvmKeyValueStorage(Logger("StoringGame"), dir)
        when (end) {
            "crash" -> {
                storage.store(key, "level 7")
                while (!File(dir, ".keyValueStorage.json").exists()) Thread.sleep(10)
                Runtime.getRuntime().halt(1)
            }
            "exit" -> storage.store(key, "level 7")
            "storeWhileExiting" ->
                Runtime.getRuntime()
                    .addShutdownHook(
                        thread(start = false) {
                            Thread.sleep(200)
                            storage.store(key, "level 7")
                        }
                    )
            "exitTogether" -> {
                File(dir, "$key.ready").createNewFile()
                while (!File(dir, "go").exists()) Thread.sleep(1)
                storage.store(key, "level 7")
            }
        }
    }
}

class JvmKeyValueStorageTests {
    private val dir = createTempDirectory("littlekt").toFile()
    private val file = File(dir, ".keyValueStorage.json")

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun storage() = JvmKeyValueStorage(Logger("JvmKeyValueStorageTests"), dir.path)

    private fun play(end: String, key: String = "hero"): Process {
        val java = File(System.getProperty("java.home"), "bin/java").path
        val builder = ProcessBuilder(java, StoringGame::class.java.name, dir.path, end, key)
        builder.environment()["CLASSPATH"] = System.getProperty("java.class.path")
        return builder.redirectErrorStream(true).redirectOutput(output(key)).start()
    }

    private fun output(key: String) = File(dir, "$key.txt")

    private fun Process.finish(key: String = "hero"): Int {
        if (!waitFor(60, TimeUnit.SECONDS)) {
            destroyForcibly().waitFor()
            throw AssertionError("The game never ended: ${output(key).readText()}")
        }
        return exitValue()
    }

    private fun waitUntil(condition: () -> Boolean) {
        val end = System.nanoTime() + 60_000_000_000
        while (!condition()) {
            assertTrue(System.nanoTime() < end, "Waited too long")
            Thread.sleep(10)
        }
    }

    @Test
    fun keepsWhatWasStoredBeforeACrash() {
        assertEquals(1, play("crash").finish())
        assertEquals("level 7", storage().loadString("hero"))
    }

    @Test
    fun keepsWhatWasStoredRightBeforeExiting() {
        assertEquals(0, play("exit").finish())
        assertEquals("level 7", storage().loadString("hero"))
    }

    @Test
    fun keepsWhatIsStoredWhileExiting() {
        assertEquals(0, play("storeWhileExiting").finish())
        assertEquals("level 7", storage().loadString("hero"))
    }

    @Test
    fun twoGamesThatExitTogetherKeepEachOthersValues() {
        val keys = listOf("first", "second")
        val games = keys.map { play("exitTogether", it) }
        waitUntil { keys.all { File(dir, "$it.ready").exists() } }
        File(dir, "go").createNewFile()
        games.forEachIndexed { i, game -> assertEquals(0, game.finish(keys[i])) }
        val stored = storage()
        keys.forEach { assertEquals("level 7", stored.loadString(it)) }
    }

    @Test
    fun twoRunningGamesKeepEachOthersValues() {
        val first = storage()
        first.store("shared", "old")
        first.flush()
        val second = storage()
        first.store("shared", "new")
        first.store("first", "1")
        first.flush()
        second.store("second", "2")
        second.flush()
        val stored = storage()
        assertEquals("new", stored.loadString("shared"))
        assertEquals("1", stored.loadString("first"))
        assertEquals("2", stored.loadString("second"))
    }

    @Test
    fun writesInTheBackground() {
        val storage = storage()
        storage.store("a", "1")
        storage.store("b", "2")
        waitUntil { file.exists() }
        val other = storage()
        assertEquals("1", other.loadString("a"))
        assertEquals("2", other.loadString("b"))
        assertEquals("1", storage.loadString("a"))
    }

    @Test
    fun writesOnlyWhatChanged() {
        val storage = storage()
        storage.flush()
        assertFalse(file.exists())
        storage.store("a", "1")
        storage.flush()
        assertTrue(file.delete())
        storage.store("a", "1")
        storage.flush()
        assertFalse(file.exists())
        storage.store("b", "2")
        storage.flush()
        assertEquals("1", storage().loadString("a"))
        assertEquals("2", storage().loadString("b"))
    }

    @Test
    fun renamesAFileThatCantBeRead() {
        val broken = """{"keyValues":[{"k":"hero","v":"lev"""
        file.writeText(broken)
        val storage = storage()
        assertNull(storage.loadString("hero"))
        storage.store("hero", "level 1")
        storage.flush()
        assertEquals("level 1", storage().loadString("hero"))
        assertEquals(broken, dir.listFiles().single { it.extension == "bak" }.readText())
    }

    @Test
    fun writesOnceAnotherProgramLetsGoOfTheFile() {
        val before = storage()
        before.store("a", "1")
        before.flush()
        RandomAccessFile(file, "rw").use { held ->
            held.channel.lock().use {
                storage().store("b", "2")
                Thread.sleep(1500)
            }
        }
        waitUntil { storage().loadString("b") == "2" }
        assertEquals("1", storage().loadString("a"))
    }

    @Test
    fun isNeverHalfWritten() {
        val storage = storage()
        storage.store("size", "0")
        storage.flush()
        val writers =
            List(4) { writer ->
                thread {
                    repeat(40) {
                        storage.store("$writer", "$it".repeat(50_000))
                        storage.flush()
                    }
                }
            }
        while (writers.any { it.isAlive }) {
            Thread.sleep(3)
            val text =
                try {
                    file.readText()
                } catch (_: IOException) {
                    continue
                }
            val stored = Json.parseToJsonElement(text).jsonObject
            assertTrue(stored.getValue("keyValues").jsonArray.isNotEmpty())
        }
        storage.flush()
        val stored = storage()
        repeat(4) { assertTrue(stored.loadString("$it") == "39".repeat(50_000)) }
        assertFalse(dir.list().any { it.endsWith(".tmp") })
    }

    @Test
    fun storesBytesInTheirOwnFile() {
        val storage = storage()
        assertNull(storage.load("save"))
        assertTrue(storage.store("save", byteArrayOf(1, 2, 3)))
        assertTrue(storage.store("save", byteArrayOf(4, 5)))
        assertContentEquals(byteArrayOf(4, 5), storage.load("save")?.toArray())
        assertFalse(storage.store("missing/save", byteArrayOf(1)))
        assertContentEquals(byteArrayOf(4, 5), File(dir, "save").readBytes())
    }
}
