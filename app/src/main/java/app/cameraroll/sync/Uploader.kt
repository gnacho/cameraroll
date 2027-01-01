package app.cameraroll.sync

import java.io.File
import java.io.InputStream

/** Lo que la subida necesita del servidor. */
interface RemoteStore {
    fun mkdirs(path: String)

    /** Tamaño del fichero remoto, -1 si el servidor no lo dice, o null si no existe. */
    fun sizeOf(path: String): Long?
    fun sameContent(path: String, file: File): Boolean

    /** Sube sin sobrescribir nunca: false si ya había un fichero en esa ruta. */
    fun uploadNew(path: String, file: File, mime: String): Boolean
}

/**
 * Sube [file] a la primera ruta libre y la devuelve. Si en una de ellas ya está el mismo fichero
 * (una subida que no llegó a anotarse), se da por subido. Las rutas de [taken] son de otras fotos.
 */
fun RemoteStore.storePhoto(candidates: Sequence<String>, file: File, mime: String, taken: Set<String>): String {
    mkdirs(candidates.first().substringBeforeLast('/', ""))
    for (path in candidates) {
        if (path in taken) continue
        val size = sizeOf(path)
        if (size == null) {
            if (uploadNew(path, file, mime)) return path
        } else if (size == file.length() && sameContent(path, file)) {
            return path
        }
    }
    error("unreachable")
}

fun InputStream.sameBytes(file: File): Boolean {
    val mine = buffered()
    file.inputStream().buffered().use { other ->
        while (true) {
            val byte = mine.read()
            if (byte != other.read()) return false
            if (byte == -1) return true
        }
    }
}
