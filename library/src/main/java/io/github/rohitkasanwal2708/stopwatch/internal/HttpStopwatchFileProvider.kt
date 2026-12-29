package io.github.rohitkasanwal2708.stopwatch.internal

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/**
 * Lets the app that the tester shares an export with read that one file. It serves only files in
 * the stopwatch's own cache folder, read-only, and only to an app that was handed the link. It does
 * nothing when the app starts; a file is written only when the tester taps a share option.
 */
internal class HttpStopwatchFileProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String? = fileOf(uri)?.let { mimeTypeOf(it.name) }

    override fun openFile(
        uri: Uri,
        mode: String,
    ): ParcelFileDescriptor {
        val file = fileOf(uri)?.takeIf { mode == "r" } ?: throw FileNotFoundException(uri.toString())
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    /** The name and the size, which is what a mail or chat app asks before it attaches a file. */
    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        val file = fileOf(uri) ?: return null
        val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(columns, 1).apply {
            addRow(
                columns.map { column ->
                    when (column) {
                        OpenableColumns.DISPLAY_NAME -> file.name
                        OpenableColumns.SIZE -> file.length()
                        else -> null
                    }
                },
            )
        }
    }

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri? = null

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    /** Only a plain file name is accepted, so a link can never reach outside the export folder. */
    private fun fileOf(uri: Uri): File? {
        val name = uri.pathSegments.singleOrNull()?.takeIf { isExportName(it) } ?: return null
        return context?.let { File(exportFolder(it), name) }?.takeIf { it.isFile }
    }

    companion object {
        private const val FOLDER = "httpstopwatch"
        private const val AUTHORITY_SUFFIX = ".httpstopwatch-files"

        /**
         * Writes [text] as the only file of the export folder and returns the link to share. An
         * earlier export is deleted first, so the folder never holds more than one. Call it off
         * the main thread. Null when the file could not be written.
         */
        fun write(
            context: Context,
            name: String,
            text: String,
        ): Uri? {
            if (!isExportName(name)) return null
            val folder = exportFolder(context)
            return try {
                folder.mkdirs()
                folder.listFiles()?.forEach { it.delete() }
                File(folder, name).writeText(text)
                Uri.Builder().scheme("content").authority(context.packageName + AUTHORITY_SUFFIX).appendPath(name).build()
            } catch (ignored: IOException) {
                null
            }
        }

        fun mimeTypeOf(name: String): String =
            when (name.substringAfterLast('.', "")) {
                "har", "json" -> "application/json"
                "csv" -> "text/csv"
                else -> "application/octet-stream"
            }

        internal fun isExportName(name: String): Boolean = EXPORT_NAME.matches(name)

        private fun exportFolder(context: Context) = File(context.cacheDir, FOLDER)

        private val EXPORT_NAME = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,80}")
    }
}
