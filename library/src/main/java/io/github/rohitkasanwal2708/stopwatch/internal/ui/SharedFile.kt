package io.github.rohitkasanwal2708.stopwatch.internal.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import io.github.rohitkasanwal2708.stopwatch.R
import io.github.rohitkasanwal2708.stopwatch.internal.HttpStopwatchFileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** An export that is ready to be handed to another app: what it holds and what kind of file it becomes. */
internal data class SharedFile(
    val extension: String,
    val text: String,
) {
    companion object {
        fun har(text: String) = SharedFile(extension = "har", text = text)

        fun csv(text: String) = SharedFile(extension = "csv", text = text)
    }
}

/** Writes the export to the stopwatch's cache folder and opens the system's share sheet with it. */
internal suspend fun Context.shareFile(file: SharedFile) {
    val name = "http-stopwatch-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + "." + file.extension
    val link = withContext(Dispatchers.IO) { HttpStopwatchFileProvider.write(this@shareFile, name, file.text) }
    if (link == null) {
        Toast.makeText(this, R.string.httpstopwatch_export_failed, Toast.LENGTH_SHORT).show()
        return
    }
    val send =
        Intent(Intent.ACTION_SEND)
            .setType(HttpStopwatchFileProvider.mimeTypeOf(name))
            .putExtra(Intent.EXTRA_STREAM, link)
            .putExtra(Intent.EXTRA_SUBJECT, name)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // The share sheet reads the permission from the clip, not from the extra.
    send.clipData = ClipData.newRawUri(name, link)
    try {
        startActivity(Intent.createChooser(send, null))
    } catch (ignored: ActivityNotFoundException) {
        Toast.makeText(this, R.string.httpstopwatch_export_failed, Toast.LENGTH_SHORT).show()
    }
}
