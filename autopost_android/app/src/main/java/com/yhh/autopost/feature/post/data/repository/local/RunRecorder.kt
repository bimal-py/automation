package com.yhh.autopost.feature.post.data.repository.local

import android.content.Context
import android.os.Process
import com.yhh.autopost.core.accessibility.data.driver.UiDriver
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The run folder: log.txt, results.jsonl, and for each important moment a
 * screenshot (.png) + a list of everything on screen (.txt).
 *
 * Lives in Android/data/com.yhh.autopost/files/runs/<time>/ so you can copy it
 * to the Mac with:  adb pull /sdcard/Android/data/com.yhh.autopost/files/runs
 *
 * The newest [KEEP_RUNS] run folders are kept: they are the History tab
 * (each has a run.json written by HistoryStore). Older ones are deleted.
 */
@Singleton
class RunRecorder @Inject constructor(@ApplicationContext private val context: Context) {

    private val root: File get() = File(context.getExternalFilesDir(null) ?: context.filesDir, "runs")
    private val clock = SimpleDateFormat("HH:mm:ss", Locale.US)

    @Volatile var dir: File? = null
        private set

    fun start(): File {
        // Make room: keep the newest KEEP_RUNS - 1 old runs, plus this new one.
        root.listFiles()?.filter { it.isDirectory }?.sortedByDescending { it.name }
            ?.drop(KEEP_RUNS - 1)?.forEach { it.deleteRecursively() }
        val name = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        return File(root, name).also {
            it.mkdirs()
            dir = it
        }
    }

    @Synchronized
    fun log(line: String) {
        val d = dir ?: return
        runCatching { File(d, "log.txt").appendText("[${clock.format(Date())}] $line\n") }
    }

    @Synchronized
    fun appendResult(jsonLine: String) {
        val d = dir ?: return
        runCatching { File(d, "results.jsonl").appendText(jsonLine + "\n") }
    }

    /** Screenshot + screen dump named [name]. Returns (png or null, txt or null). */
    suspend fun saveDebug(driver: UiDriver?, name: String): Pair<String?, String?> {
        val d = dir ?: return null to null
        val png = File(d, "$name.png")
        val txt = File(d, "$name.txt")
        val shot = driver?.let { runCatching { it.screenshot(png) }.getOrDefault(false) } ?: false
        val dumped = driver?.let { drv ->
            runCatching { withContext(Dispatchers.IO) { txt.writeText(drv.dump()) } }.isSuccess
        } ?: false
        if (!shot) log("(screenshot $name.png could not be taken)")
        return (if (shot) png.absolutePath else null) to (if (dumped) txt.absolutePath else null)
    }

    /** Our own app's recent Android log (crashes, warnings), if there is any. */
    suspend fun saveLogcat(name: String = "logcat") = withContext(Dispatchers.IO) {
        val d = dir ?: return@withContext null
        runCatching {
            val proc = ProcessBuilder("logcat", "-d", "-t", "800", "--pid", Process.myPid().toString())
                .redirectErrorStream(true)
                .start()
            val text = proc.inputStream.bufferedReader().use { it.readText() }
            proc.waitFor()
            if (text.isBlank()) return@runCatching null
            File(d, "$name.txt").apply { writeText(text) }.absolutePath
        }.getOrNull()
    }

    private companion object {
        /** How many runs the History tab keeps (each has its screenshots, a few MB). */
        const val KEEP_RUNS = 30
    }
}
