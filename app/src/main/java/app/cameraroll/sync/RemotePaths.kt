package app.cameraroll.sync

import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Rutas de la nube. La forma canónica, la que se guarda en `ncPath`, es relativa a la raíz de
 * ficheros del usuario y sin barra inicial: `Fotos/2026/01/a.jpg`.
 *
 * Las versiones anteriores guardaban `<carpeta base>/<ruta real>`, siempre con barra inicial, así
 * que la barra basta para distinguirlas.
 */
object RemotePaths {

    fun join(vararg parts: String): String =
        parts.map { it.trim('/') }.filter { it.isNotEmpty() }.joinToString("/")

    /** Nombres a probar para una foto: `a.jpg`, `a (1).jpg`, `a (2).jpg`... */
    fun candidates(basePath: String, filename: String, takenAt: Long): Sequence<String> {
        val cal = Calendar.getInstance().apply { timeInMillis = takenAt }
        val month = String.format(Locale.US, "%02d", cal.get(Calendar.MONTH) + 1)
        val dir = join(basePath, cal.get(Calendar.YEAR).toString(), month)
        val name = filename.replace(Regex("[/\\\\]"), "_")
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        return generateSequence(0) { it + 1 }.map { n ->
            join(dir, if (n == 0) name else "${name.substring(0, dot)} ($n)${name.substring(dot)}")
        }
    }

    /** Ruta canónica de una guardada, o null si es antigua y de otra carpeta base. */
    fun canonical(stored: String, basePath: String): String? {
        if (!stored.startsWith("/")) return stored
        val prefix = basePath.trimEnd('/') + "/"
        return stored.takeIf { it.startsWith(prefix) }?.removePrefix(prefix)?.trim('/')?.ifEmpty { null }
    }

    /** Ruta canónica de un `href` de la respuesta PROPFIND, sea absoluto o solo la ruta. */
    fun fromHref(href: String, root: String): String =
        urlPath(href).removePrefix(urlPath(root).trimEnd('/')).trim('/')

    private fun urlPath(url: String): String {
        val path = if ("://" in url) "/" + url.substringAfter("://").substringAfter('/', "") else url
        // URLDecoder es para formularios: ahí un `+` es un espacio, en una ruta no.
        return runCatching { URLDecoder.decode(path.replace("+", "%2B"), "UTF-8") }.getOrDefault(path)
    }

    /** Fecha de `getlastmodified`, o null si falta o no se entiende. */
    fun parseLastModified(raw: String): Long? = runCatching {
        SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).parse(raw)?.time
    }.getOrNull()
}
