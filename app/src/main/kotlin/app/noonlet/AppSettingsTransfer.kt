package app.noonlet

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import java.util.concurrent.Executors
import java.util.concurrent.Future

internal class AppSettingsTransfer(private val activity: Activity, private val imported: () -> Unit) {
    private var exportText: String? = null
    private var importText: String? = null
    private var importCounts: Pair<Int, Int>? = null
    private var pendingUri: String? = null
    private var operation = 0
    private var choosing = false
    private var resumed = false
    private var applying = false
    private var task: Future<*>? = null
    private var confirmation: AlertDialog? = null
    private val handler = Handler(Looper.getMainLooper())

    fun export() {
        if (choosing || task != null || exportText != null) return
        val contents = attempt { SettingsArchive.encode(SettingsArchive.capture(activity)) }
        exportText = contents.getOrNull()
        if (exportText == null) { toast(R.string.settings_file_error); return }
        launch(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "Noonlet-settings.json")
        }, EXPORT)
    }

    fun import() {
        if (choosing || task != null || importText != null) return
        launch(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/*", "application/octet-stream"))
        }, IMPORT)
    }

    private fun launch(intent: Intent, request: Int) {
        choosing = true
        operation = request
        try {
            activity.startActivityForResult(intent, request)
        } catch (_: ActivityNotFoundException) {
            failTransfer()
        } catch (_: SecurityException) {
            failTransfer()
        }
    }

    private fun failTransfer() {
        choosing = false
        pendingUri = null
        exportText = null
        operation = 0
        toast(R.string.settings_file_error)
    }

    fun result(request: Int, result: Int, data: Intent?): Boolean {
        if (request != IMPORT && request != EXPORT) return false
        choosing = false
        val uri = data?.data
        if (result != Activity.RESULT_OK || uri == null || uri.scheme != "content") {
            exportText = null
            operation = 0
            return true
        }
        operation = request
        pendingUri = uri.toString()
        processPending()
        return true
    }

    fun resume() {
        resumed = true
        processPending()
    }

    private fun processPending() {
        val uri = pendingUri
        if (uri != null && task == null && importText == null) {
            val resolver = activity.applicationContext.contentResolver
            val output = if (operation == EXPORT) exportText else null
            if (operation != IMPORT && output == null) {
                failTransfer()
                return
            }
            task = IO.submit {
                val loaded = attempt {
                    if (output != null) {
                        resolver.openOutputStream(Uri.parse(uri), "wt")!!.use { it.write(output.toByteArray(Charsets.UTF_8)) }
                        null
                    } else resolver.openInputStream(Uri.parse(uri))!!.use {
                        val contents = SettingsArchive.read(it)
                        ImportFile(SettingsArchive.encode(contents), counts(contents))
                    }
                }
                handler.post {
                    task = null
                    if (activity.isDestroyed) return@post
                    pendingUri = null
                    exportText = null
                    if (loaded.isFailure) toast(R.string.settings_file_error)
                    else if (output != null) toast(R.string.settings_exported)
                    else loaded.getOrNull()?.let {
                        importText = it.text
                        importCounts = it.counts
                        showConfirmation()
                    }
                }
            }
        }
        if (importText != null && importCounts == null && task == null) {
            val text = requireNotNull(importText)
            task = IO.submit {
                val loaded = attempt { counts(SettingsArchive.decode(text)) }
                handler.post {
                    task = null
                    if (activity.isDestroyed || importText != text) return@post
                    importCounts = loaded.getOrNull()
                    if (loaded.isFailure) { clearImport(); toast(R.string.settings_file_error) }
                    else showConfirmation()
                }
            }
        }
        showConfirmation()
    }

    fun pause() { resumed = false }

    private fun showConfirmation() {
        if (!resumed || confirmation?.isShowing == true || importText == null) return
        val counts = importCounts ?: return
        confirmation = AppDialogBuilder(activity)
            .setTitle(AppLocales.text(activity, R.string.import_settings))
            .setMessage(AppLocales.text(activity, R.string.import_settings_message, counts.first, counts.second))
            .setNegativeButton(AppLocales.text(activity, R.string.cancel)) { _, _ -> clearImport() }
            .setPositiveButton(AppLocales.text(activity, R.string.import_settings_confirm)) { _, _ ->
                val text = importText ?: return@setPositiveButton
                clearImport()
                val context = activity.applicationContext
                applying = true
                task = IO.submit {
                    val result = attempt {
                        SettingsArchive.restore(context, SettingsArchive.decode(text))
                        BaseWidgetProvider.updateAll(context, false)
                        BaseWidgetProvider.updateAll(context, true)
                        WeatherRefreshScheduler.reconcile(context)
                        AlarmRefreshScheduler.reconcile(context)
                        WeatherRefreshScheduler.refreshAfterImport(context).exceptionally { null }
                    }
                    handler.post {
                        task = null
                        applying = false
                        if (activity.isDestroyed) return@post
                        if (result.isSuccess) { imported(); toast(R.string.settings_imported) }
                        else toast(R.string.settings_file_error)
                    }
                }
            }.show().also { it.setOnCancelListener { clearImport() } }
    }

    private fun clearImport() {
        importText = null
        importCounts = null
    }

    private fun counts(contents: SettingsArchive.Contents) = contents.clock.widgets.size to contents.world.widgets.size

    private data class ImportFile(val text: String, val counts: Pair<Int, Int>)

    fun save(out: Bundle) {
        out.putString("transfer_export", exportText)
        out.putString("transfer_import", importText)
        importCounts?.let {
            out.putInt("transfer_clock_count", it.first)
            out.putInt("transfer_world_count", it.second)
        }
        out.putString("transfer_uri", pendingUri)
        out.putInt("transfer_operation", operation)
        out.putBoolean("transfer_choosing", choosing)
    }

    fun restore(state: Bundle?) {
        exportText = state?.getString("transfer_export")
        importText = state?.getString("transfer_import")
        importCounts = if (state?.containsKey("transfer_clock_count") == true && state.containsKey("transfer_world_count"))
            state.getInt("transfer_clock_count") to state.getInt("transfer_world_count") else null
        pendingUri = state?.getString("transfer_uri")
        operation = state?.getInt("transfer_operation") ?: 0
        choosing = state?.getBoolean("transfer_choosing") ?: false
    }

    fun close() {
        if (!applying && operation != EXPORT) task?.cancel(true)
        task = null
        handler.removeCallbacksAndMessages(null)
    }

    private fun toast(resource: Int) = Toast.makeText(activity, AppLocales.text(activity, resource), Toast.LENGTH_LONG).show()
    private fun <T> attempt(action: () -> T): Result<T> =
        try { Result.success(action()) } catch (error: Exception) { Result.failure(error) }

    companion object {
        internal const val IMPORT = 5350
        internal const val EXPORT = 5351
        private val IO = Executors.newSingleThreadExecutor { runnable -> Thread(runnable, "settings-transfer-io").apply { isDaemon = true } }
    }
}
