package com.sonara.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Cloud-drive upload queue types (r19, modeled on md3's
 * CloudUploadProvider): the queue itself lives in AuraViewModel so it
 * keeps running while the user leaves the cloud-drive page; tasks are
 * in-memory only and reset with the process, like md3's.
 */
enum class CloudUploadStatus { WAITING, UPLOADING, SUCCESS, FAILED }

/** One uploadable audio source handed to the queue by an entry point. */
data class CloudUploadItem(
    val uri: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val ext: String,
)

/** File extension for upload purposes: the display name's suffix, mp3 as the fallback (md3's rule). */
fun cloudUploadExt(fileName: String, uri: String = ""): String {
    val fromName = fileName.substringAfterLast('.', "").lowercase()
    if (fromName.isNotBlank() && fromName.length <= 5) return fromName
    val fromUri = uri.substringBefore('?').substringAfterLast('.', "").lowercase()
    if (fromUri.isNotBlank() && fromUri.length <= 5) return fromUri
    return "mp3"
}

fun Song.toCloudUploadItem(): CloudUploadItem = CloudUploadItem(
    uri = uri,
    title = title,
    artist = artist,
    durationMs = duration,
    ext = cloudUploadExt(fileName, uri),
)

/** One queued upload; the uri doubles as the dedupe id (md3 keys tasks by file path). */
class CloudUploadTask(item: CloudUploadItem) {
    val id: String = item.uri
    val uri: String = item.uri
    val title: String = item.title.ifBlank { "未知歌曲" }
    val artist: String = item.artist.ifBlank { "未知歌手" }
    val ext: String = item.ext
    val durationMs: Long = item.durationMs

    var status by mutableStateOf(CloudUploadStatus.WAITING)
    var uploaded by mutableLongStateOf(0L)
    var total by mutableLongStateOf(0L)
    /** The server is running its KMR library match for this file. */
    var matching by mutableStateOf(false)
    /** The upload matched an official-library song (server matchInfo). */
    var matched by mutableStateOf(false)
    /** Instant upload: the file already existed server-side. */
    var instant by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    /** Retries already spent on the server's upload_busy rejection. */
    var busyAttempts: Int = 0

    /** 0..1 progress, or null while the byte total is still unknown. */
    val progress: Float?
        get() = when {
            status == CloudUploadStatus.SUCCESS -> 1f
            total <= 0L -> null
            else -> (uploaded.coerceIn(0L, total).toFloat() / total.toFloat()).coerceIn(0f, 1f)
        }

    fun resetForRetry() {
        status = CloudUploadStatus.WAITING
        error = null
        uploaded = 0L
        total = 0L
        busyAttempts = 0
        matching = false
    }
}
