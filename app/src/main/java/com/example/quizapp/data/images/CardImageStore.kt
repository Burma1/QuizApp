package com.example.quizapp.data.images

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Хранилище картинок карточек.
 *
 * Все файлы лежат в ОДНОЙ папке `filesDir/card_images/`. В данных карточки (в «конфиге» — JSON модулей
 * и в резервной копии) хранится только относительный путь вида `card_images/<uuid>.jpg`, поэтому он
 * не зависит от устройства и переживает перенос базы на другой телефон.
 *
 * Имена файлов строго ограничены (см. [isValidPath]) — выйти за пределы папки по пути из JSON нельзя.
 */
class CardImageStore(private val context: Context) {

    companion object {
        const val DIR_NAME = "card_images"

        /** Картинки уменьшаются до этой стороны: хватает для экрана телефона и держит бэкап компактным. */
        const val MAX_DIMENSION = 1280
        private const val JPEG_QUALITY = 85

        /** Свежие файлы не считаются «осиротевшими»: за это время их могут успеть привязать к карточке. */
        const val ORPHAN_MIN_AGE_MS = 24L * 60L * 60L * 1000L

        private val FILE_NAME_REGEX = Regex("^[A-Za-z0-9_-]{1,80}\\.(jpg|png)$")

        fun dir(context: Context): File {
            val d = File(context.filesDir, DIR_NAME)
            if (!d.exists()) d.mkdirs()
            return d
        }

        /** true, если [path] выглядит как `card_images/<имя>.jpg|png` без вложенных папок и «..». */
        fun isValidPath(path: String?): Boolean {
            if (path.isNullOrBlank()) return false
            val prefix = "$DIR_NAME/"
            if (!path.startsWith(prefix)) return false
            return FILE_NAME_REGEX.matches(path.removePrefix(prefix))
        }

        /** Файл по относительному пути из данных карточки; null — путь некорректен. Наличие файла не проверяется. */
        fun resolve(context: Context, path: String?): File? {
            if (!isValidPath(path)) return null
            return File(context.filesDir, path!!)
        }

        /** Файл по пути, только если он реально существует (иначе карточка показывается как текстовая). */
        fun resolveExisting(context: Context, path: String?): File? =
            resolve(context, path)?.takeIf { it.isFile && it.length() > 0 }

        private fun computeSampleSize(width: Int, height: Int): Int {
            var sample = 1
            while (width / sample > MAX_DIMENSION * 2 || height / sample > MAX_DIMENSION * 2) {
                sample *= 2
            }
            return sample
        }

        private fun looksLikeImage(bytes: ByteArray): Boolean {
            if (bytes.size < 8) return false
            val jpeg = bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
            val png = bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
            return jpeg || png
        }
    }

    private val imagesDir: File
        get() = dir(context)

    /** Сохраняет картинку из выбранного пользователем Uri (галерея). Возвращает относительный путь или null. */
    fun saveFromUri(uri: Uri): String? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight)
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null

            storeBitmap(rotate(decoded, readExifRotation(uri)))
        } catch (_: Exception) {
            null
        }
    }

    /** Сохраняет картинку из байтов (фото из чата, результат генерации). Возвращает относительный путь или null. */
    fun saveBytes(bytes: ByteArray): String? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight)
            }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
            storeBitmap(decoded)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Сохраняет уже готовую картинку (JPEG/PNG из экспорта модуля) как есть, под новым именем, без перекодирования.
     * Возвращает относительный путь или null, если байты не похожи на картинку.
     */
    fun saveRaw(bytes: ByteArray): String? {
        if (!looksLikeImage(bytes)) return null
        val isPng = bytes[0] == 0x89.toByte()
        val name = UUID.randomUUID().toString() + if (isPng) ".png" else ".jpg"
        return try {
            File(imagesDir, name).writeBytes(bytes)
            "$DIR_NAME/$name"
        } catch (_: Exception) {
            null
        }
    }

    fun saveBase64(base64: String): String? {
        val bytes = try {
            Base64.decode(base64, Base64.DEFAULT)
        } catch (_: IllegalArgumentException) {
            return null
        }
        return saveBytes(bytes)
    }

    private fun storeBitmap(source: Bitmap): String? {
        var bitmap = source
        if (bitmap.width > MAX_DIMENSION || bitmap.height > MAX_DIMENSION) {
            val ratio = minOf(MAX_DIMENSION.toFloat() / bitmap.width, MAX_DIMENSION.toFloat() / bitmap.height)
            val w = (bitmap.width * ratio).toInt().coerceAtLeast(1)
            val h = (bitmap.height * ratio).toInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(bitmap, w, h, true)
            if (scaled != bitmap) bitmap.recycle()
            bitmap = scaled
        }
        val usePng = bitmap.hasAlpha()
        val out = ByteArrayOutputStream()
        val ok = if (usePng) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } else {
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        }
        bitmap.recycle()
        if (!ok || out.size() == 0) return null

        val name = UUID.randomUUID().toString() + if (usePng) ".png" else ".jpg"
        File(imagesDir, name).writeBytes(out.toByteArray())
        return "$DIR_NAME/$name"
    }

    private fun rotate(decoded: Bitmap, degrees: Float): Bitmap {
        if (degrees == 0f) return decoded
        val m = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
        if (rotated != decoded) decoded.recycle()
        return rotated
    }

    private fun readExifRotation(uri: Uri): Float {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (_: Exception) {
            0f
        }
    }

    fun file(path: String?): File? = resolveExisting(context, path)

    fun exists(path: String?): Boolean = file(path) != null

    fun readBytes(path: String?): ByteArray? {
        val f = file(path) ?: return null
        return try {
            f.readBytes()
        } catch (_: Exception) {
            null
        }
    }

    /** Все валидные пути картинок, лежащие сейчас в папке. */
    fun listPaths(): List<String> =
        imagesDir.listFiles()
            ?.filter { it.isFile && FILE_NAME_REGEX.matches(it.name) }
            ?.map { "$DIR_NAME/${it.name}" }
            .orEmpty()

    fun delete(path: String?) {
        val f = resolve(context, path) ?: return
        try {
            f.delete()
        } catch (_: Exception) {
        }
    }

    /**
     * Записывает файл из резервной копии под тем же именем, чтобы пути в карточках остались верными.
     * Существующий файл не трогаем: имя — UUID, поэтому содержимое то же самое.
     * @return true, если файл на месте после вызова
     */
    fun restore(path: String, bytes: ByteArray): Boolean {
        if (!isValidPath(path) || !looksLikeImage(bytes)) return false
        val target = resolve(context, path) ?: return false
        return try {
            if (!target.isFile || target.length() == 0L) {
                imagesDir // гарантирует создание папки
                FileOutputStream(target).use { it.write(bytes) }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Удаляет файлы, на которые не ссылается ни одна карточка. Файлы моложе [minAgeMs] не трогаем:
     * они могут быть только что выбраны в редакторе или сгенерированы агентом и ещё не привязаны.
     */
    fun deleteOrphans(referenced: Set<String>, minAgeMs: Long = ORPHAN_MIN_AGE_MS, now: Long = System.currentTimeMillis()): Int {
        var removed = 0
        val files = imagesDir.listFiles() ?: return 0
        for (f in files) {
            if (!f.isFile || !FILE_NAME_REGEX.matches(f.name)) continue
            val rel = "$DIR_NAME/${f.name}"
            if (rel in referenced) continue
            if (now - f.lastModified() < minAgeMs) continue
            if (f.delete()) removed++
        }
        return removed
    }
}
