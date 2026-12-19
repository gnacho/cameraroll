package app.cameraroll

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import app.cameraroll.data.CloudSettings
import app.cameraroll.data.PhotoRepository
import app.cameraroll.sync.SyncWorker
import app.cameraroll.update.ApkUpdateInstaller
import app.cameraroll.update.DataStoreUpdateStore
import app.cameraroll.update.GitHubReleases
import app.cameraroll.update.GitHubUpdateRepository
import app.cameraroll.update.UpdateInstaller
import app.cameraroll.update.UpdateRepository
import java.io.PrintWriter
import java.io.StringWriter
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

class CameraRollApp : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val repository: PhotoRepository by lazy { PhotoRepository(this) }

    // The updater talks to GitHub only: no credentials, no interceptors of the WebDAV sync.
    private val updateHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    val updateRepository: UpdateRepository by lazy {
        GitHubUpdateRepository(
            fetchReleases = {
                withContext(Dispatchers.IO) {
                    GitHubReleases.fetch(updateHttpClient, UPDATE_OWNER, UPDATE_REPO)
                }
            },
            store = DataStoreUpdateStore(this),
        )
    }

    val updateInstaller: UpdateInstaller by lazy {
        ApkUpdateInstaller(this, updateHttpClient)
    }

    override fun onCreate() {
        super.onCreate()
        installCrashHandler()
        appScope.launch {
            runCatching { repository.purgeExpiredTrash() }
            val config = runCatching { CloudSettings.get(this@CameraRollApp) }.getOrNull()
            if (config != null && config.isConfigured && config.autoUpload) {
                runCatching { SyncWorker.schedulePeriodic(this@CameraRollApp) }
            }
        }
    }

    /** Captura cualquier excepción no controlada y la deja legible en Ajustes. */
    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val sw = StringWriter()
                error.printStackTrace(PrintWriter(sw))
                val report = buildString {
                    appendLine(getString(R.string.crash_report_title))
                    appendLine(getString(R.string.crash_report_device, Build.VERSION.RELEASE, Build.VERSION.SDK_INT, Build.MODEL))
                    appendLine(getString(R.string.crash_report_thread, thread.name))
                    appendLine()
                    append(sw.toString())
                }
                getSharedPreferences("crash", Context.MODE_PRIVATE)
                    .edit()
                    .putString("last", report)
                    .apply()
            } catch (_: Exception) {
            }
            if (previous != null) previous.uncaughtException(thread, error)
            else android.os.Process.killProcess(android.os.Process.myPid())
        }
    }

    companion object {
        /** The repository the app's releases are published from. */
        private const val UPDATE_OWNER = "gnacho"
        private const val UPDATE_REPO = "cameraroll"

        fun lastCrash(context: Context): String? =
            context.getSharedPreferences("crash", Context.MODE_PRIVATE).getString("last", null)

        fun clearCrash(context: Context) {
            context.getSharedPreferences("crash", Context.MODE_PRIVATE)
                .edit().remove("last").apply()
        }

        fun copyCrash(context: Context): Boolean {
            val text = lastCrash(context) ?: return false
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("crash", text))
            return true
        }
    }
}
