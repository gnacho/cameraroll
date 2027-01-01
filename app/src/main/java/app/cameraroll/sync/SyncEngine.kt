package app.cameraroll.sync

import android.content.Context
import app.cameraroll.R
import app.cameraroll.data.CloudConfig
import app.cameraroll.data.CloudSettings
import app.cameraroll.data.PhotoRepository
import app.cameraroll.data.db.PhotoEntity
import app.cameraroll.webdav.DavClient
import app.cameraroll.webdav.DavEntry
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class SyncResult(
    val pushed: Int = 0,
    val pulled: Int = 0,
    val errors: List<String> = emptyList(),
) {
    fun summary(context: Context): String =
        context.getString(R.string.sync_short_summary, pushed, pulled) +
            if (errors.isNotEmpty()) context.getString(R.string.sync_errors, errors.size) else ""
}

/**
 * Sincronización bidireccional con Nextcloud/OpenCloud:
 *  - PUSH: fotos locales aún no presentes en la nube → PUT a basePath.
 *  - PULL: ficheros imagen/vídeo de basePath (recursivo) no presentes en la
 *    biblioteca → se descargan e importan.
 *
 * Nunca hay dos a la vez en el proceso: la manual y la periódica descargarían lo mismo.
 */
class SyncEngine(private val context: Context) {

    private val repo = PhotoRepository(context)

    suspend fun sync(): SyncResult = withContext(Dispatchers.IO) { mutex.withLock { syncLocked() } }

    private suspend fun syncLocked(): SyncResult {
        val config = CloudSettings.get(context)
        if (!config.isConfigured) return SyncResult()

        val dav = DavClient(config, context)
        dav.mkdirs(config.basePath)
        val dao = repo.db.photoDao()
        adoptOldPaths()

        var pushed = 0
        var pulled = 0
        val errors = mutableListOf<String>()

        // PUSH
        val known = dao.syncedPaths().toMutableSet()
        for (photo in dao.pendingCloudUpload(200)) {
            try {
                val candidates = RemotePaths.candidates(config.basePath, photo.filename, photo.takenAt)
                val remote = dav.storePhoto(candidates, File(photo.localPath), photo.mime, known)
                dao.setNcPath(photo.id, remote)
                known += remote
                pushed++
            } catch (e: Exception) {
                errors.add("↑ ${photo.filename}: ${e.message}")
            }
        }

        // PULL
        try {
            val entries = dav.listDeep(config.basePath).filter { e ->
                !e.isDir && isMedia(e.contentType, e.path) && e.path !in known
            }
            for (entry in entries.take(200)) {
                try {
                    pulled += importRemote(dav, entry)
                } catch (e: Exception) {
                    errors.add("↓ ${entry.path}: ${e.message}")
                }
            }
        } catch (e: Exception) {
            errors.add("Listado remoto: ${e.message}")
        }

        val result = SyncResult(pushed, pulled, errors)
        CloudSettings.recordSync(context, result.summary(context))
        return result
    }

    /**
     * Pasa las rutas guardadas por versiones anteriores a la forma canónica, sin mover nada en el
     * servidor. Depende de la carpeta base con la que se guardaron, así que va antes de cambiarla.
     */
    suspend fun adoptOldPaths() = withContext(Dispatchers.IO) {
        val config = CloudSettings.get(context)
        val dao = repo.db.photoDao()
        val old = dao.withOldPath().groupBy { RemotePaths.canonical(it.ncPath.orEmpty(), config.basePath) }
        for ((path, photos) in old) {
            if (path == null) continue
            // Antes dos fotos con el mismo nombre y mes se pisaban en la nube: el fichero es de la
            // que coincide con él y las demás vuelven a estar pendientes.
            val first = File(photos.first().localPath)
            val owners = if (photos.all { sameContent(first, File(it.localPath)) }) {
                photos
            } else {
                val dav = DavClient(config, context)
                listOfNotNull(photos.firstOrNull { p -> runCatching { dav.sameContent(path, File(p.localPath)) }.getOrDefault(false) })
            }
            for (photo in photos) dao.setNcPath(photo.id, path.takeIf { photo in owners })
        }
    }

    private fun sameContent(a: File, b: File): Boolean =
        a == b || (a.length() == b.length() && a.isFile && b.isFile && a.inputStream().use { it.sameBytes(b) })

    private fun isMedia(contentType: String, path: String): Boolean {
        if (contentType.startsWith("image/") || contentType.startsWith("video/")) return true
        val ext = path.substringAfterLast('.', "").lowercase(Locale.US)
        return ext in setOf(
            "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif",
            "mp4", "mov", "webm", "mkv", "m4v", "3gp",
        )
    }

    private suspend fun importRemote(dav: DavClient, entry: DavEntry): Int {
        val base = entry.path.substringAfterLast('/')
        val stamp = "${System.currentTimeMillis()}-${(1000..9999).random()}"
        val dest = File(repo.photosDir, "$stamp-${base.replace(Regex("[/\\\\]"), "_")}")
        try {
            dav.download(entry.path, dest)
        } catch (e: Exception) {
            dest.delete()
            throw e
        }

        val mime = destMime(dest.name)
        val isVideo = mime.startsWith("video/")
        val takenAt = (if (isVideo) null else repo.exifTakenAt(dest))
            ?: RemotePaths.parseLastModified(entry.lastModified)
            ?: System.currentTimeMillis()
        val entity = PhotoEntity(
            filename = base,
            mime = mime,
            isVideo = isVideo,
            size = dest.length(),
            takenAt = takenAt,
            localPath = dest.absolutePath,
            ncPath = entry.path,
        )
        val id = repo.db.photoDao().insert(entity)
        if (!isVideo) {
            repo.decodeThumb(dest.absolutePath)?.let { bmp ->
                repo.saveThumb(bmp, "t$id")?.let { repo.db.photoDao().setThumb(id, it) }
            }
        }
        return 1
    }

    private fun destMime(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        return when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "bmp" -> "image/bmp"
            "heic", "heif" -> "image/heif"
            "avif" -> "image/avif"
            "mp4", "m4v" -> "video/mp4"
            "mov" -> "video/quicktime"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "3gp" -> "video/3gpp"
            else -> "application/octet-stream"
        }
    }

    /** Borra en la nube si la foto estaba sincronizada (mejor esfuerzo). */
    suspend fun deleteRemoteIfSynced(ncPath: String?) = withContext(Dispatchers.IO) {
        if (ncPath == null) return@withContext
        val config = CloudSettings.get(context)
        if (!config.isConfigured) return@withContext
        val path = RemotePaths.canonical(ncPath, config.basePath) ?: return@withContext
        // Otra foto de la biblioteca puede depender del mismo fichero.
        if (path in repo.db.photoDao().syncedPaths().map { RemotePaths.canonical(it, config.basePath) }) return@withContext
        try {
            DavClient(config, context).delete(path)
        } catch (_: Exception) {
        }
    }

    suspend fun testConnection(config: CloudConfig): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val dav = DavClient(config, context)
            dav.ping()
            dav.mkdirs(config.basePath)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private companion object {
        val mutex = Mutex()
    }
}
