package app.cameraroll.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemotePathsTest {

    private val root = "https://cloud.example.org/remote.php/dav/files/user"

    @Test
    fun `uploads go below the base folder`() {
        val june = 1_750_000_000_000
        assertEquals(
            listOf("Fotos/2025/06/a.jpg", "Fotos/2025/06/a (1).jpg", "Fotos/2025/06/a (2).jpg"),
            RemotePaths.candidates("/Fotos/", "a.jpg", june).take(3).toList(),
        )
        assertEquals("2025/06/a", RemotePaths.candidates("/", "a", june).first())
        assertEquals("2025/06/.a (1)", RemotePaths.candidates("", ".a", june).elementAt(1))
        assertEquals("F/2025/06/x_y.jpg", RemotePaths.candidates("F", "x/y.jpg", june).first())
    }

    @Test
    fun `paths stored by earlier versions point at the real file`() {
        // Uploaded: the file went to the root. Downloaded: it was already below the base folder.
        assertEquals("2026/01/a.jpg", RemotePaths.canonical("/Fotos/2026/01/a.jpg", "/Fotos"))
        assertEquals("Fotos/a.jpg", RemotePaths.canonical("/Fotos/Fotos/a.jpg", "/Fotos/"))
        assertEquals("2026/01/a.jpg", RemotePaths.canonical("/2026/01/a.jpg", "/"))
    }

    @Test
    fun `paths already converted stay as they are`() {
        assertEquals("Fotos/2026/01/a.jpg", RemotePaths.canonical("Fotos/2026/01/a.jpg", "/Fotos"))
    }

    @Test
    fun `an old path from another base folder is not guessed`() {
        assertNull(RemotePaths.canonical("/Old/2026/01/a.jpg", "/Fotos"))
        assertNull(RemotePaths.canonical("/Fotos2/a.jpg", "/Fotos"))
    }

    @Test
    fun `names with percent and plus signs are decoded once`() {
        val dir = "/remote.php/dav/files/user/Fotos"
        assertEquals("Fotos/50% off.jpg", RemotePaths.fromHref("$dir/50%25%20off.jpg", root))
        assertEquals("Fotos/a%20b.jpg", RemotePaths.fromHref("$dir/a%2520b.jpg", root))
        assertEquals("Fotos/a+b.jpg", RemotePaths.fromHref("$dir/a+b.jpg", root))
        assertEquals("Fotos/niño.jpg", RemotePaths.fromHref("https://cloud.example.org$dir/ni%C3%B1o.jpg", root))
        assertEquals("Fotos/100%.jpg", RemotePaths.fromHref("$dir/100%.jpg", root))
    }

    @Test
    fun `reads the modification date of the server`() {
        assertEquals(784111777000, RemotePaths.parseLastModified("Sun, 06 Nov 1994 08:49:37 GMT"))
        assertNull(RemotePaths.parseLastModified(""))
    }
}
