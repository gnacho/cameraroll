package app.cameraroll.sync

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UploaderTest {

    @get:Rule val tmp = TemporaryFolder()

    private val store = object : RemoteStore {
        val files = linkedMapOf<String, String>()
        val dirs = mutableSetOf<String>()
        /** Files another client writes between the check and the upload. */
        val late = mutableMapOf<String, String>()

        override fun mkdirs(path: String) { dirs += path }
        override fun sizeOf(path: String) = files[path]?.length?.toLong()
        override fun sameContent(path: String, file: File) = files[path] == file.readText()
        override fun uploadNew(path: String, file: File, mime: String): Boolean {
            late.remove(path)?.let { files[path] = it }
            check(path.substringBeforeLast('/') in dirs)
            return files.putIfAbsent(path, file.readText()) == null
        }
    }
    private val names = sequenceOf("F/a.jpg", "F/a (1).jpg", "F/a (2).jpg")
    private lateinit var photo: File

    @Before
    fun setUp() {
        photo = tmp.newFile().apply { writeText("one") }
    }

    private fun save(taken: Set<String> = emptySet()) = store.storePhoto(names, photo, "image/jpeg", taken)

    @Test
    fun `uses the plain name when it is free`() {
        assertEquals("F/a.jpg", save())
        assertEquals(mapOf("F/a.jpg" to "one"), store.files)
    }

    @Test
    fun `never replaces a different file`() {
        store.files["F/a.jpg"] = "two"
        store.files["F/a (1).jpg"] = "longer"
        assertEquals("F/a (2).jpg", save())
        assertEquals(mapOf("F/a.jpg" to "two", "F/a (1).jpg" to "longer", "F/a (2).jpg" to "one"), store.files)
    }

    @Test
    fun `tries the next name when someone else gets there first`() {
        store.late["F/a.jpg"] = "two"
        assertEquals("F/a (1).jpg", save())
        assertEquals("two", store.files["F/a.jpg"])
    }

    @Test
    fun `recognises a file that is already there`() {
        store.files["F/a.jpg"] = "one"
        assertEquals("F/a.jpg", save())
        assertEquals(1, store.files.size)
    }

    @Test
    fun `does not share the file of another photo`() {
        store.files["F/a.jpg"] = "one"
        assertEquals("F/a (1).jpg", save(taken = setOf("F/a.jpg")))
    }

    @Test
    fun `compares whole files`() {
        fun same(text: String) = text.byteInputStream().sameBytes(photo)
        assertEquals(listOf(true, false, false, false), listOf("one", "on", "onex", "two").map(::same))
    }
}
