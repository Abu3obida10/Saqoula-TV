package com.saqoula.tv.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import java.util.Locale

/** ملف فيديو أو صوت اتلقى في المجلد اللي المستخدم اختاره. */
data class MediaFile(
    val uri: Uri,
    val name: String,
    val isVideo: Boolean,
    val sizeBytes: Long,
)

/**
 * مكتبة الوسائط — قراءة ملفات الفيديو والصوت من الفلاشة أو تخزين الجهاز.
 *
 * مفيش أي إذن تخزين (READ_EXTERNAL_STORAGE / READ_MEDIA_*): المستخدم بيختار المجلد
 * مرة واحدة من مستكشف ملفات النظام (ACTION_OPEN_DOCUMENT_TREE)، وإحنا بناخد
 * إذن مقروء بيفضل بعد ما التطبيق يتقفل (takePersistableUriPermission) وبنحفظ
 * رابطه في SharedPreferences — فمش بنسأله تاني كل مرة.
 *
 * القراءة كلها على خيط الخلفية عند المتصل، ومحدودة بـ400 ملف وعمق 3 مجلدات
 * عشان جهاز 1 جيجا ما يتعبش، وأي مجلد أو صف بايظ بيتخطى بدل ما يرمي استثناء.
 */
object MediaLibrary {

    private const val PREFS = "saqoula_media"
    private const val KEY_FOLDER = "folder_uri"
    private const val KEY_NAME = "folder_name"

    /** حد أقصى للملفات المعروضة — قايمة أطول من كده مش مفيدة على التلفزيون. */
    const val MAX_FILES = 400

    private const val MAX_DEPTH = 3

    private val videoExtensions = setOf(
        "mp4", "mkv", "webm", "avi", "m4v", "mov", "ts", "3gp", "flv", "wmv", "mpg", "mpeg",
    )

    private val audioExtensions = setOf(
        "mp3", "m4a", "aac", "flac", "wav", "ogg", "oga", "opus", "wma", "amr", "mid",
    )

    fun savedFolder(context: Context): Uri? {
        val raw = prefs(context).getString(KEY_FOLDER, null) ?: return null
        return runCatching { Uri.parse(raw) }.getOrNull()
    }

    fun savedName(context: Context): String? = prefs(context).getString(KEY_NAME, null)

    /**
     * بياخد الإذن الدائم على المجلد ويحفظه.
     * بيرجع false لو النظام مدّاش إذن دائم (نادر، بس بنقول للمستخدم يختار المجلد تاني).
     */
    fun remember(context: Context, tree: Uri): Boolean {
        val persisted = runCatching {
            context.contentResolver.takePersistableUriPermission(
                tree,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }.isSuccess
        prefs(context).edit()
            .putString(KEY_FOLDER, tree.toString())
            .putString(KEY_NAME, treeName(context, tree))
            .apply()
        return persisted
    }

    /** بيسيب الإذن الدائم ويمسح المجلد المحفوظ. */
    fun forget(context: Context) {
        savedFolder(context)?.let { uri ->
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
        prefs(context).edit().remove(KEY_FOLDER).remove(KEY_NAME).apply()
    }

    /** كل الفيديو والصوت جوه المجلد (والمجلدات اللي جواه لحد عمق 3). */
    fun scan(context: Context, tree: Uri): List<MediaFile> {
        val resolver = context.contentResolver
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        val files = mutableListOf<MediaFile>()
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.addLast(DocumentsContract.getTreeDocumentId(tree) to 0)

        while (queue.isNotEmpty() && files.size < MAX_FILES) {
            val current = queue.removeFirst()
            val parentId = current.first
            val depth = current.second
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
            val cursor = try {
                resolver.query(children, projection, null, null, null)
            } catch (error: Exception) {
                null
            }
            if (cursor == null) continue

            val batch = ArrayList<MediaEntry>()
            try {
                val idColumn = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameColumn = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeColumn = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeColumn = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                while (idColumn >= 0 && cursor.moveToNext()) {
                    batch.add(
                        MediaEntry(
                            id = cursor.getString(idColumn) ?: "",
                            name = if (nameColumn >= 0) cursor.getString(nameColumn) ?: "" else "",
                            mime = if (mimeColumn >= 0) cursor.getString(mimeColumn) ?: "" else "",
                            size = if (sizeColumn >= 0) cursor.getLong(sizeColumn) else 0L,
                        ),
                    )
                }
            } catch (error: Exception) {
                // صف بايظ في المجلد: بنكمل بالباقي بدل ما الشاشة تقع.
            } finally {
                runCatching { cursor.close() }
            }

            for (entry in batch) {
                if (files.size >= MAX_FILES) break
                if (entry.id.isBlank()) continue
                if (entry.mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    if (depth < MAX_DEPTH) queue.addLast(entry.id to depth + 1)
                    continue
                }
                val video = isVideo(entry.name, entry.mime)
                val audio = isAudio(entry.name, entry.mime)
                if (!video && !audio) continue
                files.add(
                    MediaFile(
                        uri = DocumentsContract.buildDocumentUriUsingTree(tree, entry.id),
                        name = entry.name.ifBlank { "ملف من غير اسم" },
                        isVideo = video,
                        sizeBytes = entry.size,
                    ),
                )
            }
        }

        return files.sortedWith(
            compareBy<MediaFile>(
                { if (it.isVideo) 0 else 1 },
                { it.name.lowercase(Locale.ROOT) },
            ),
        )
    }

    private data class MediaEntry(
        val id: String,
        val name: String,
        val mime: String,
        val size: Long,
    )

    private fun isVideo(name: String, mime: String): Boolean {
        if (mime.startsWith("video/")) return true
        return extensionOf(name) in videoExtensions
    }

    private fun isAudio(name: String, mime: String): Boolean {
        if (mime.startsWith("audio/")) return true
        return extensionOf(name) in audioExtensions
    }

    private fun extensionOf(name: String): String {
        val dot = name.lastIndexOf('.')
        if (dot < 0 || dot == name.length - 1) return ""
        return name.substring(dot + 1).lowercase(Locale.ROOT)
    }

    private fun treeName(context: Context, tree: Uri): String {
        val docUri = DocumentsContract.buildDocumentUriUsingTree(
            tree,
            DocumentsContract.getTreeDocumentId(tree),
        )
        val cursor = try {
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null,
            )
        } catch (error: Exception) {
            null
        } ?: return "المجلد المختار"
        return try {
            if (cursor.moveToFirst()) cursor.getString(0) ?: "المجلد المختار" else "المجلد المختار"
        } catch (error: Exception) {
            "المجلد المختار"
        } finally {
            runCatching { cursor.close() }
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
