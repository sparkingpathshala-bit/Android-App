package com.sparkingpathshala.app.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.graphics.scale
import com.sparkingpathshala.app.security.SecurityUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.ResponseBody
import okio.BufferedSink
import okio.buffer
import okio.sink
import okio.source
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.Reader
import java.io.StringReader
import java.util.Base64

/**
 * Common file resolution, streaming I/O, and multipart upload utilities.
 * Designed to avoid loading full attachments or downloads into JVM heap on budget devices.
 */
object FileUtils {

    const val MAX_FILE_SIZE_MB: Float = 20.0f
    private val JSON_FILEDATA_KEY_REGEX = Regex("\"(?:fileData|file_data|imageData|image_data|data)\"\\s*:\\s*\"")
    private val BASE64_CHAR_REGEX = Regex("^[A-Za-z0-9+/=_-]+$")
    private val KNOWN_BASE64_PREFIXES = listOf("JVBERi", "/9j/", "iVBORw0", "R0lGOD", "UklGR", "UEsDB", "0M8R4KGx")
    private val RELATIVE_PATH_PREFIXES = listOf("/api/", "api/", "/uploads/", "uploads/", "/files/", "files/", "/homework/", "homework/", "/media/", "media/", "/static/", "static/")

    data class SniffedAttachment(
        val fileType: String,
        val extension: String,
        val isInvalidPayload: Boolean = false,
        val magicMatched: Boolean = true
    )

    fun getUriFileName(context: Context, uri: Uri): String {
        var name = "attachment"
        try {
            val cursor = context.contentResolver.query(uri, null, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val index = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index != -1) {
                        name = it.getString(index) ?: name
                    }
                }
            }
        } catch (_: Exception) {}
        return name
    }

    fun getFileSizeBytes(context: Context, uri: Uri): Long {
        try {
            val cursor = context.contentResolver.query(uri, null, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val index = it.getColumnIndex(OpenableColumns.SIZE)
                    if (index != -1 && !it.isNull(index)) {
                        return it.getLong(index)
                    }
                }
            }
        } catch (_: Exception) {}
        return -1L
    }

    fun getFileSizeMB(context: Context, uri: Uri): Float {
        val bytes = getFileSizeBytes(context, uri)
        return if (bytes > 0L) bytes.toFloat() / (1024f * 1024f) else 0f
    }

    /**
     * Streams a download [ResponseBody] directly to [targetFile] without allocating large heap buffers.
     * Supports raw binary streams via Okio zero-copy buffering and falls back cleanly to chunked
     * streaming JSON-Base64 decoding when legacy servers return a JSON envelope.
     */
    fun writeStreamOrJsonBase64ToFile(
        body: ResponseBody,
        contentType: String?,
        targetFile: File
    ) {
        targetFile.parentFile?.mkdirs()
        val source = body.source()
        val isExplicitJson = contentType?.contains("json", ignoreCase = true) == true
        val looksLikeJson = if (isExplicitJson) {
            true
        } else {
            // Peek up to 32 bytes for a leading JSON object brace without consuming the stream
            val peekSource = source.peek()
            var firstNonWs: Int
            do {
                firstNonWs = if (peekSource.exhausted()) -1 else peekSource.readByte().toInt() and 0xFF
            } while (firstNonWs in listOf(' '.code, '\n'.code, '\r'.code, '\t'.code))
            firstNonWs == '{'.code
        }

        if (!looksLikeJson) {
            source.use { src ->
                targetFile.sink().buffer().use { sink ->
                    sink.writeAll(src)
                }
            }
            return
        }

        body.charStream().use { reader ->
            streamBase64FieldFromJsonReader(reader, targetFile)
        }
    }

    /**
     * Decodes a Base64 data URL (e.g. `data:application/pdf;base64,...`) directly into [targetFile]
     * in 8 KB character chunks so a large Base64 string never duplicates into a full ByteArray in heap.
     */
    fun streamBase64DataUrlToFile(dataUrl: String, targetFile: File) {
        targetFile.parentFile?.mkdirs()
        val commaIdx = dataUrl.indexOf(',')
        val reader = StringReader(dataUrl)
        if (commaIdx >= 0) {
            var remaining = commaIdx + 1L
            while (remaining > 0L) {
                val skipped = reader.skip(remaining)
                if (skipped <= 0L) break
                remaining -= skipped
            }
        }
        decodeBase64StreamToFile(reader, stopOnJsonQuote = false, targetFile = targetFile)
    }

    /**
     * Decodes a raw Base64 (or Base64Url) payload without a `data:` prefix directly into [targetFile].
     */
    fun decodeRawBase64ToFile(rawBase64: String, targetFile: File) {
        targetFile.parentFile?.mkdirs()
        decodeBase64StreamToFile(StringReader(rawBase64), stopOnJsonQuote = false, targetFile = targetFile)
    }

    fun looksLikeBase64Payload(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.startsWith("data:", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("file://", ignoreCase = true)
        ) {
            return false
        }
        val compact = trimmed.filterNot { it.isWhitespace() }
        if (compact.length < 8 || compact.contains('.') || compact.contains(':')) {
            return false
        }
        if (KNOWN_BASE64_PREFIXES.any { compact.startsWith(it) } && BASE64_CHAR_REGEX.matches(compact)) {
            return true
        }
        if (RELATIVE_PATH_PREFIXES.any { trimmed.startsWith(it, ignoreCase = true) } || trimmed.startsWith("/")) {
            return false
        }
        if (!BASE64_CHAR_REGEX.matches(compact) || compact.length < 16) {
            return false
        }
        return try {
            val probeLen = minOf(compact.length - (compact.length % 4), 64)
            if (probeLen < 4) return false
            val normalizedProbe = compact.substring(0, probeLen).replace('-', '+').replace('_', '/')
            Base64.getDecoder().decode(normalizedProbe)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun inferHomeworkFileType(
        attachmentName: String?,
        rawPayload: String?,
        explicitType: String? = null
    ): String {
        val trimmedPayload = rawPayload?.trim().orEmpty()
        if (trimmedPayload.startsWith("data:", ignoreCase = true)) {
            val header = trimmedPayload.substringBefore(',').lowercase(java.util.Locale.US)
            when {
                header.contains("application/pdf") -> return "PDF"
                header.contains("image/") -> return "IMAGE"
                header.contains("wordprocessingml") || header.contains("msword") -> return "DOCX"
                header.contains("text/plain") -> return "TEXT"
            }
            val body = trimmedPayload.substringAfter(',', "").trimStart()
            inferTypeFromBase64Prefix(body, attachmentName)?.let { return it }
        } else if (trimmedPayload.isNotBlank() && looksLikeBase64Payload(trimmedPayload)) {
            val compact = trimmedPayload.filterNot { it.isWhitespace() }
            inferTypeFromBase64Prefix(compact, attachmentName)?.let { return it }
        }

        val nameOrPath = (attachmentName ?: trimmedPayload.substringBefore('?').substringBefore('#'))
            .trim()
            .lowercase(java.util.Locale.US)
        when {
            nameOrPath.endsWith(".pdf") -> return "PDF"
            nameOrPath.endsWith(".jpg") || nameOrPath.endsWith(".jpeg") ||
                nameOrPath.endsWith(".png") || nameOrPath.endsWith(".webp") ||
                nameOrPath.endsWith(".gif") || nameOrPath.endsWith(".bmp") -> return "IMAGE"
            nameOrPath.endsWith(".docx") || nameOrPath.endsWith(".doc") -> return "DOCX"
            nameOrPath.endsWith(".txt") -> return "TEXT"
        }

        val normalizedExplicit = explicitType?.trim()?.uppercase(java.util.Locale.US).orEmpty()
        if (normalizedExplicit in setOf("PDF", "IMAGE", "DOCX", "TEXT")) {
            return normalizedExplicit
        }
        if (trimmedPayload.isEmpty() && attachmentName.isNullOrBlank()) {
            return "TEXT"
        }
        return "PDF"
    }

    private fun inferTypeFromBase64Prefix(base64: String, attachmentName: String?): String? = when {
        base64.startsWith("JVBERi") -> "PDF"
        base64.startsWith("/9j/") || base64.startsWith("iVBORw0") ||
            base64.startsWith("R0lGOD") || base64.startsWith("UklGR") -> "IMAGE"
        base64.startsWith("0M8R4KGx") -> "DOCX"
        base64.startsWith("UEsDB") -> {
            if (attachmentName?.endsWith(".docx", ignoreCase = true) == true ||
                attachmentName?.endsWith(".doc", ignoreCase = true) == true
            ) "DOCX" else null
        }
        else -> null
    }

    fun sniffAttachmentFile(
        file: File,
        expectedFileType: String,
        preferredName: String? = null
    ): SniffedAttachment? {
        if (!file.exists() || file.length() <= 0L) return null
        val header = ByteArray(1024)
        val read = try {
            file.inputStream().use { it.read(header) }
        } catch (_: Exception) {
            return null
        }
        if (read <= 0) return null

        val bytes = header.copyOf(read)
        // Skip optional UTF-8 BOM + ASCII whitespace when checking text signatures
        var idx = 0
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            idx = 3
        }
        while (idx < bytes.size && bytes[idx].toInt().toChar().isWhitespace()) {
            idx++
        }

        val asciiHead = String(bytes, idx, bytes.size - idx, Charsets.ISO_8859_1)
        val asciiHeadLower = asciiHead.lowercase(java.util.Locale.US)
        if (asciiHeadLower.startsWith("<!doctype") || asciiHeadLower.startsWith("<html")) {
            return SniffedAttachment("HTML", "html", isInvalidPayload = true)
        }
        if (asciiHead.startsWith("{") && expectedFileType.uppercase(java.util.Locale.US) != "TEXT") {
            return SniffedAttachment("JSON", "json", isInvalidPayload = true)
        }
        if (asciiHead.contains("%PDF-")) {
            return SniffedAttachment("PDF", "pdf")
        }
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte() &&
            bytes[4] == 0x0D.toByte() && bytes[5] == 0x0A.toByte() &&
            bytes[6] == 0x1A.toByte() && bytes[7] == 0x0A.toByte()
        ) {
            return SniffedAttachment("IMAGE", "png")
        }
        if (bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
        ) {
            return SniffedAttachment("IMAGE", "jpg")
        }
        if (asciiHead.startsWith("GIF87a") || asciiHead.startsWith("GIF89a")) {
            return SniffedAttachment("IMAGE", "gif")
        }
        if (bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        ) {
            return SniffedAttachment("IMAGE", "webp")
        }
        if (bytes.size >= 2 && bytes[0] == 'B'.code.toByte() && bytes[1] == 'M'.code.toByte()) {
            return SniffedAttachment("IMAGE", "bmp")
        }
        if (bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() &&
            bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()
        ) {
            val isDoc = expectedFileType.equals("DOCX", ignoreCase = true) ||
                preferredName?.endsWith(".docx", ignoreCase = true) == true
            return SniffedAttachment(if (isDoc) "DOCX" else expectedFileType.uppercase(java.util.Locale.US), "docx")
        }
        if (bytes.size >= 4 &&
            bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte() &&
            bytes[2] == 0x11.toByte() && bytes[3] == 0xE0.toByte()
        ) {
            return SniffedAttachment("DOCX", "doc")
        }

        val fallbackType = expectedFileType.trim().uppercase(java.util.Locale.US).ifBlank { "TEXT" }
        val fallbackExt = when (fallbackType) {
            "PDF" -> "pdf"
            "IMAGE", "JPG", "PNG", "JPEG" -> "jpg"
            "DOCX", "DOC" -> "docx"
            else -> "txt"
        }
        return SniffedAttachment(fallbackType, fallbackExt, isInvalidPayload = false, magicMatched = false)
    }

    fun isValidAttachmentFile(file: File, expectedFileType: String): Boolean {
        if (!file.exists() || file.length() <= 0L) return false
        val normalizedExpected = expectedFileType.trim().uppercase(java.util.Locale.US)
        val ext = file.extension.lowercase(java.util.Locale.US)
        val sniffed = sniffAttachmentFile(file, normalizedExpected, file.name) ?: return false
        if (sniffed.isInvalidPayload) return false
        return when {
            ext == "pdf" || normalizedExpected == "PDF" ->
                sniffed.magicMatched && sniffed.fileType == "PDF"
            ext in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp") || normalizedExpected == "IMAGE" ->
                sniffed.magicMatched && sniffed.fileType == "IMAGE"
            ext in setOf("docx", "doc") || normalizedExpected in setOf("DOCX", "DOC") ->
                sniffed.magicMatched && sniffed.fileType == "DOCX"
            else -> true
        }
    }

    private fun streamBase64FieldFromJsonReader(rawReader: Reader, targetFile: File) {
        val reader = rawReader as? BufferedReader ?: BufferedReader(rawReader, 8192)
        val headerBuf = StringBuilder()
        val charBuf = CharArray(1024)
        var foundStart = false

        while (!foundStart) {
            val read = reader.read(charBuf)
            if (read == -1) break
            headerBuf.appendRange(charBuf, 0, read)
            val match = JSON_FILEDATA_KEY_REGEX.find(headerBuf)
            if (match != null) {
                val afterKey = headerBuf.substring(match.range.last + 1)
                val prefixReader = StringReader(afterKey)
                val combined = SequenceReader(prefixReader, reader)
                skipDataUrlPrefixIfPresent(combined, targetFile)
                foundStart = true
            } else if (headerBuf.length > 4096) {
                // Keep only tail overlap in case key spans buffer boundary
                headerBuf.delete(0, headerBuf.length - 64)
            }
        }

        if (!foundStart) {
            throw IOException("Missing downloadable file payload in response")
        }
    }

    private fun skipDataUrlPrefixIfPresent(reader: Reader, targetFile: File) {
        val probe = StringBuilder()
        val one = CharArray(1)
        var hasDataPrefix = false
        while (probe.length < 128) {
            val n = reader.read(one)
            if (n <= 0) break
            val ch = one[0]
            if (ch == '"') {
                FileOutputStream(targetFile).use {}
                return
            }
            if (ch == ',') {
                hasDataPrefix = probe.startsWith("data:")
                break
            }
            probe.append(ch)
        }
        val activeReader = if (hasDataPrefix) {
            reader
        } else {
            SequenceReader(StringReader(probe.toString()), reader)
        }
        decodeBase64StreamToFile(activeReader, stopOnJsonQuote = true, targetFile = targetFile)
    }

    private fun decodeBase64StreamToFile(
        reader: Reader,
        stopOnJsonQuote: Boolean,
        targetFile: File
    ) {
        val decoder = Base64.getDecoder()
        val quad = CharArray(4)
        var quadLen = 0
        val outChunk = ByteArray(4096)
        var outIdx = 0
        val charBuf = CharArray(8192)
        var escaped = false

        FileOutputStream(targetFile).use { fos ->
            loop@ while (true) {
                val n = reader.read(charBuf)
                if (n <= 0) break
                for (i in 0 until n) {
                    val c = charBuf[i]
                    if (stopOnJsonQuote) {
                        if (escaped) {
                            escaped = false
                            if (c == '/' || c == '\\') {
                                // Only '\/' is base64-relevant; keep '/' below
                                if (c == '\\') continue
                            } else {
                                continue
                            }
                        } else if (c == '\\') {
                            escaped = true
                            continue
                        } else if (c == '"') {
                            break@loop
                        }
                    }
                    if (c.isWhitespace()) continue
                    val normalized = when (c) {
                        '-' -> '+'
                        '_' -> '/'
                        else -> c
                    }
                    quad[quadLen++] = normalized
                    if (quadLen == 4) {
                        val blockBytes = try {
                            decoder.decode(String(quad, 0, 4))
                        } catch (e: IllegalArgumentException) {
                            throw IOException("Invalid Base64 stream block", e)
                        }
                        if (outIdx + blockBytes.size > outChunk.size) {
                            fos.write(outChunk, 0, outIdx)
                            outIdx = 0
                        }
                        System.arraycopy(blockBytes, 0, outChunk, outIdx, blockBytes.size)
                        outIdx += blockBytes.size
                        quadLen = 0
                    }
                }
            }
            if (quadLen > 0) {
                val padded = buildString(4) {
                    appendRange(quad, 0, quadLen)
                    while (length < 4) append('=')
                }
                val tailBytes = try {
                    decoder.decode(padded)
                } catch (e: IllegalArgumentException) {
                    throw IOException("Invalid Base64 stream tail", e)
                }
                if (outIdx + tailBytes.size > outChunk.size) {
                    fos.write(outChunk, 0, outIdx)
                    outIdx = 0
                }
                System.arraycopy(tailBytes, 0, outChunk, outIdx, tailBytes.size)
                outIdx += tailBytes.size
            }
            if (outIdx > 0) {
                fos.write(outChunk, 0, outIdx)
            }
        }
    }

    private class SequenceReader(
        private var first: Reader?,
        private var second: Reader?
    ) : Reader() {
        override fun read(cbuf: CharArray, off: Int, len: Int): Int {
            val f = first
            if (f != null) {
                val r = f.read(cbuf, off, len)
                if (r != -1) return r
                first = null
            }
            val s = second ?: return -1
            val r = s.read(cbuf, off, len)
            if (r == -1) second = null
            return r
        }

        override fun close() {
            first?.close()
            second?.close()
        }
    }

    /**
     * Builds a streaming [MultipartBody.Part] directly from a content [Uri] using Okio,
     * keeping heap allocations flat even for 20 MB study material PDFs.
     */
    fun createStreamingMultipartPart(
        context: Context,
        partName: String,
        uri: Uri,
        fallbackFileName: String = "attachment"
    ): Result<MultipartBody.Part> {
        val sizeMb = getFileSizeMB(context, uri)
        if (sizeMb > MAX_FILE_SIZE_MB) {
            return Result.failure(
                IllegalArgumentException(
                    "Selected file (%.1f MB) exceeds the maximum limit of %.0f MB."
                        .format(java.util.Locale.US, sizeMb, MAX_FILE_SIZE_MB)
                )
            )
        }
        val rawName = getUriFileName(context, uri).ifBlank { fallbackFileName }
        val safeFileName = SecurityUtils.sanitizeFileName(rawName)
        val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
        val declaredLen = getFileSizeBytes(context, uri)
        val appContext = context.applicationContext ?: context

        val streamingBody = object : RequestBody() {
            override fun contentType(): MediaType? = mime.toMediaTypeOrNull()
            override fun contentLength(): Long = declaredLen
            override fun writeTo(sink: BufferedSink) {
                val input = appContext.contentResolver.openInputStream(uri)
                    ?: throw IOException("Unable to open file stream for upload")
                input.source().use { src ->
                    sink.writeAll(src)
                }
            }
        }
        return Result.success(MultipartBody.Part.createFormData(partName, safeFileName, streamingBody))
    }

    fun createFileMultipartPart(
        partName: String,
        fileName: String,
        file: File,
        mimeType: String = "image/jpeg"
    ): MultipartBody.Part {
        val safeFileName = SecurityUtils.sanitizeFileName(fileName)
        val body = file.asRequestBody(mimeType.toMediaTypeOrNull())
        return MultipartBody.Part.createFormData(partName, safeFileName, body)
    }

    private fun copyUriToStagingFile(
        context: Context,
        uri: Uri,
        outDir: File,
        safeName: String
    ): File? {
        val outFile = File(outDir, "${System.currentTimeMillis()}_$safeName")
        val copied = context.contentResolver.openInputStream(uri)?.use { input ->
            input.source().use { src ->
                outFile.sink().buffer().use { sink -> sink.writeAll(src) }
            }
            true
        } ?: false
        return if (copied) outFile else null
    }

    /**
     * Subsamples and compresses an image [Uri] directly to a temporary cache [File] using `RGB_565`
     * without retaining Base64 strings in JVM heap. Non-image files are streamed directly via Okio.
     */
    suspend fun compressImageUriToTempFile(
        context: Context,
        uri: Uri,
        maxDim: Int = 1024,
        quality: Int = 80
    ): Result<Pair<String, File>> = withContext(Dispatchers.IO) {
        try {
            val sizeMb = getFileSizeMB(context, uri)
            if (sizeMb > MAX_FILE_SIZE_MB) {
                return@withContext Result.failure(
                    IllegalArgumentException("Selected file exceeds %.0f MB limit.".format(java.util.Locale.US, MAX_FILE_SIZE_MB))
                )
            }

            val rawName = getUriFileName(context, uri)
            val safeName = SecurityUtils.sanitizeFileName(rawName)
            val outDir = File(context.cacheDir, "upload_staging").apply { mkdirs() }
            val mime = context.contentResolver.getType(uri)?.lowercase(java.util.Locale.US).orEmpty()

            if (mime.isNotBlank() && !mime.startsWith("image/")) {
                val outFile = copyUriToStagingFile(context, uri, outDir, safeName)
                    ?: return@withContext Result.failure(IOException("Unable to open file stream"))
                return@withContext Result.success(safeName to outFile)
            }

            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val openedBoundsStream = context.contentResolver.openInputStream(uri)?.use { stream ->
                // inJustDecodeBounds = true always returns null on Android; return true to confirm stream opened
                BitmapFactory.decodeStream(stream, null, options)
                true
            } ?: false
            if (!openedBoundsStream) {
                return@withContext Result.failure(IOException("Unable to open image stream"))
            }

            if (options.outWidth <= 0 || options.outHeight <= 0) {
                val outFile = copyUriToStagingFile(context, uri, outDir, safeName)
                    ?: return@withContext Result.failure(IOException("Unable to open file stream"))
                return@withContext Result.success(safeName to outFile)
            }

            options.inSampleSize = calculateInSampleSize(options, maxDim, maxDim)
            options.inJustDecodeBounds = false
            options.inPreferredConfig = Bitmap.Config.RGB_565

            val sampledBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }
            if (sampledBitmap == null) {
                val outFile = copyUriToStagingFile(context, uri, outDir, safeName)
                    ?: return@withContext Result.failure(IOException("Unable to open file stream"))
                return@withContext Result.success(safeName to outFile)
            }

            val currentWidth = sampledBitmap.width
            val currentHeight = sampledBitmap.height
            val scale = if (currentWidth > maxDim || currentHeight > maxDim) {
                maxDim.toFloat() / maxOf(currentWidth, currentHeight)
            } else {
                1.0f
            }

            val finalBitmap = if (scale < 1.0f) {
                val scaled = sampledBitmap.scale(
                    (currentWidth * scale).toInt().coerceAtLeast(1),
                    (currentHeight * scale).toInt().coerceAtLeast(1),
                    true
                )
                if (scaled != sampledBitmap) {
                    sampledBitmap.recycle()
                }
                scaled
            } else {
                sampledBitmap
            }

            val jpegName = if (safeName.endsWith(".jpg", true) || safeName.endsWith(".jpeg", true)) {
                safeName
            } else {
                "${safeName.substringBeforeLast('.')}.jpg"
            }
            val outFile = File(outDir, "${System.currentTimeMillis()}_$jpegName")
            FileOutputStream(outFile).use { fos ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, quality, fos)
            }
            finalBitmap.recycle()

            Result.success(jpegName to outFile)
        } catch (_: OutOfMemoryError) {
            Result.failure(Exception("File is too large to process in device memory. Please select a smaller file."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
        val (height: Int, width: Int) = options.outHeight to options.outWidth
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight: Int = height / 2
            val halfWidth: Int = width / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}
