package io.stargaze.explorer.data.photo

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Journal photos live as files in app-private storage (files/journal_photos). The journal row
 * stores only the file name. Values written by earlier builds ("sim_nebula" and other keys of
 * stock pictures) are not photos and resolve to nothing.
 */
object JournalPhotoStore {

    private const val TAG = "JournalPhotoStore"
    private const val DIR_NAME = "journal_photos"
    private val FILE_NAME = Regex("^[A-Za-z0-9_-]{1,80}\\.jpg$")

    fun directory(filesDir: File): File = File(filesDir, DIR_NAME)

    /** True when [value] has the shape of a photo file name this store created. */
    fun isStoredPhotoName(value: String?): Boolean = value != null && FILE_NAME.matches(value)

    /** The photo file for a journal row's photoUri value, or null when there is no usable photo. */
    fun resolve(filesDir: File, value: String?): File? {
        if (!isStoredPhotoName(value)) return null
        val file = File(directory(filesDir), value!!)
        return file.takeIf { it.isFile && it.length() > 0 }
    }

    /** A new, not yet existing photo file (the directory is created). */
    fun newFile(filesDir: File): File {
        val dir = directory(filesDir)
        dir.mkdirs()
        return File(dir, "${UUID.randomUUID()}.jpg")
    }

    /** Deletes the photo behind [value]. Ignores values that are not stored photos. */
    fun delete(filesDir: File, value: String?) {
        if (!isStoredPhotoName(value)) return
        val file = File(directory(filesDir), value!!)
        if (file.exists() && !file.delete()) Log.w(TAG, "Could not delete journal photo")
    }

    /** content:// Uri the camera app can write a capture into. */
    fun captureUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    /**
     * Copies a picture the user picked into app storage.
     * @return the stored file name, or null when the picture could not be read
     */
    suspend fun importFromUri(context: Context, source: Uri): String? = withContext(Dispatchers.IO) {
        val target = newFile(context.filesDir)
        try {
            val copied = context.contentResolver.openInputStream(source)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            if (copied == null || copied <= 0L) {
                target.delete()
                null
            } else {
                target.name
            }
        } catch (e: CancellationException) {
            target.delete()
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not import picked photo", e)
            target.delete()
            null
        }
    }
}
