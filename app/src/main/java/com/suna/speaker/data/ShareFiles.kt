package com.suna.speaker.data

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

/** Lets the app the user picks under "Share" read the one exported file. Nothing else can be reached through it. */
class ShareFiles : ContentProvider() {
    override fun onCreate() = true
    override fun getType(u: Uri) = if (u.path.orEmpty().endsWith(".pdf")) "application/pdf" else "text/csv"

    override fun openFile(u: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException()
        return ParcelFileDescriptor.open(file(u), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(u: Uri, cols: Array<String>?, s: String?, args: Array<String>?, sort: String?): Cursor {
        val f = file(u); val c = cols ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(c, 1).apply {
            addRow(c.map { when (it) { OpenableColumns.DISPLAY_NAME -> f.name; OpenableColumns.SIZE -> f.length(); else -> null } })
        }
    }

    // Only the name is used, so a made-up path can't leave the folder.
    private fun file(u: Uri) = File(folder(context!!), File(u.lastPathSegment.orEmpty()).name).also { if (!it.isFile) throw FileNotFoundException() }

    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
    override fun delete(u: Uri, s: String?, a: Array<String>?) = 0

    companion object {
        private fun folder(c: Context) = File(c.cacheDir, "share")
        /** An empty file to fill. The one shared before is removed, so copies don't pile up. */
        fun create(c: Context, name: String): File = folder(c).let { it.deleteRecursively(); it.mkdirs(); File(it, name) }
        fun uri(c: Context, f: File): Uri = Uri.Builder().scheme("content").authority(c.packageName + ".share").appendPath(f.name).build()
    }
}
