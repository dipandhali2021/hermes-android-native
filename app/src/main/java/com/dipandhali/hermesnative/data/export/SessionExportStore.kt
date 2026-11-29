package com.dipandhali.hermesnative.data.export

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Writes an exported transcript into the cache and returns a shareable URI.
 *
 * The cache is right: an export is a hand-off to another app, not a document
 * the user manages here, and the FileProvider already covers `exports/`.
 */
@Singleton
class SessionExportStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    /** Writes [bytes] under a name derived from [title] and returns its URI. */
    fun writeHtml(title: String, bytes: ByteArray): Uri {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        // One file per title; a re-export overwrites rather than accumulating.
        val file = File(dir, "${exportFileName(title)}.html")
        file.writeBytes(bytes)
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
    }
}

/**
 * A filesystem-safe stem for an export file: letters, digits, dash, underscore;
 * everything else collapses to a dash. Blank titles become "transcript".
 */
fun exportFileName(title: String): String {
    val cleaned = title.trim()
        .replace(Regex("[^A-Za-z0-9._-]+"), "-")
        .trim('-', '.')
        .take(80)
    return cleaned.ifBlank { "transcript" }
}
