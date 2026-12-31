package com.sparkingpathshala.app.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Debug
import java.io.File

object SecurityUtils {

    /**
     * Checks release build integrity (debugger / manifest debuggable tampering) without fragile
     * client-side root path heuristics. Server-critical flows use [PlayIntegrityManager].
     */
    fun detectSecurityThreats(context: Context): Boolean {
        if (!isAppDebuggable(context)) {
            if (isDebuggerConnected() || isReleaseBuildRunningInDebugMode(context)) {
                return true
            }
        }
        return false
    }

    /**
     * Checks if a debugger is active or connected to the process.
     */
    fun isDebuggerConnected(): Boolean {
        return Debug.isDebuggerConnected() || Debug.waitingForDebugger()
    }

    /**
     * Checks if the app's manifest has the debuggable flag enabled.
     */
    fun isAppDebuggable(context: Context): Boolean {
        return try {
            (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Prevents release builds from being run if they have been tampered with to enable debugging.
     */
    fun isReleaseBuildRunningInDebugMode(context: Context): Boolean {
        // If it's a release build according to gradle, it should NOT have FLAG_DEBUGGABLE.
        // If someone decompiled the APK, added android:debuggable="true" in AndroidManifest.xml,
        // and recompiled it, this check will flag the threat.
        return !com.sparkingpathshala.app.BuildConfig.DEBUG && isAppDebuggable(context)
    }

    // Client-side root binary / Build.TAGS heuristics removed in favor of server-verified Play Integrity API.

    private const val ALGORITHM = "AES"
    private const val GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val HW_KEY_ALIAS = "sparking_hw_auth_key"
    private const val GCM_IV_LENGTH = 12
    private const val GCM_TAG_LENGTH = 128

    @Volatile
    private var ephemeralJvmTestKey: javax.crypto.SecretKey? = null

    private fun isAndroidKeyStoreAvailable(): Boolean {
        return try {
            val ks = java.security.KeyStore.getInstance(KEYSTORE_PROVIDER)
            ks.load(null)
            true
        } catch (t: Throwable) {
            false
        }
    }

    private fun isJvmUnitTestRuntime(): Boolean {
        val vmName = System.getProperty("java.vm.name") ?: ""
        val runtimeName = System.getProperty("java.runtime.name") ?: ""
        return !vmName.contains("Dalvik", ignoreCase = true) &&
            !runtimeName.contains("Android", ignoreCase = true) &&
            !isAndroidKeyStoreAvailable()
    }

    @Synchronized
    private fun getOrCreateEphemeralJvmTestKey(): javax.crypto.SecretKey {
        ephemeralJvmTestKey?.let { return it }
        val keyGen = javax.crypto.KeyGenerator.getInstance(ALGORITHM)
        keyGen.init(256, java.security.SecureRandom())
        return keyGen.generateKey().also { ephemeralJvmTestKey = it }
    }

    private fun generateHardwareKey(keySize: Int): javax.crypto.SecretKey {
        val keyGenerator = javax.crypto.KeyGenerator.getInstance(
            android.security.keystore.KeyProperties.KEY_ALGORITHM_AES,
            KEYSTORE_PROVIDER
        )
        val spec = android.security.keystore.KeyGenParameterSpec.Builder(
            HW_KEY_ALIAS,
            android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or android.security.keystore.KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(keySize)
            .setRandomizedEncryptionRequired(true)
            .build()

        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    @Synchronized
    private fun getOrCreateHardwareKey(forceRegenerate: Boolean = false): javax.crypto.SecretKey {
        val keyStore = java.security.KeyStore.getInstance(KEYSTORE_PROVIDER)
        keyStore.load(null)
        if (forceRegenerate) {
            runCatching { keyStore.deleteEntry(HW_KEY_ALIAS) }
        } else if (keyStore.containsAlias(HW_KEY_ALIAS)) {
            val existingKey = try {
                (keyStore.getKey(HW_KEY_ALIAS, null) as? javax.crypto.SecretKey)
                    ?: (keyStore.getEntry(HW_KEY_ALIAS, null) as? java.security.KeyStore.SecretKeyEntry)?.secretKey
            } catch (_: Exception) {
                null
            }
            if (existingKey != null) {
                return existingKey
            }
            // Corrupt or invalidated entry — delete cleanly before regenerating
            runCatching { keyStore.deleteEntry(HW_KEY_ALIAS) }
        }

        return try {
            generateHardwareKey(256)
        } catch (e: Exception) {
            if (e is java.security.GeneralSecurityException || e is java.security.ProviderException) {
                runCatching { keyStore.deleteEntry(HW_KEY_ALIAS) }
                generateHardwareKey(128)
            } else {
                throw e
            }
        }
    }

    private fun resolveAesGcmKey(): javax.crypto.SecretKey {
        if (isAndroidKeyStoreAvailable()) {
            return getOrCreateHardwareKey()
        }
        if (isJvmUnitTestRuntime()) {
            return getOrCreateEphemeralJvmTestKey()
        }
        throw SecurityException("AndroidKeyStore unavailable; refusing insecure software/static fallback.")
    }

    private fun safeBase64Encode(bytes: ByteArray): String {
        return try {
            android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP).trim()
        } catch (t: Throwable) {
            java.util.Base64.getEncoder().encodeToString(bytes).trim()
        }
    }

    fun safeBase64Decode(str: String): ByteArray {
        return try {
            android.util.Base64.decode(str, android.util.Base64.DEFAULT)
        } catch (t: Throwable) {
            java.util.Base64.getMimeDecoder().decode(str.trim())
        }
    }

    private fun encryptWithKey(data: String, key: javax.crypto.SecretKey): String {
        // AndroidKeyStore enforces setRandomizedEncryptionRequired(true) and forbids caller-supplied IVs
        // in ENCRYPT_MODE, generating a hardware-random 12-byte IV accessible via cipher.iv.
        val cipher = javax.crypto.Cipher.getInstance(GCM_TRANSFORMATION)
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, key)
        val encryptedBytes = cipher.doFinal(data.toByteArray(Charsets.UTF_8))
        val iv = cipher.iv
        require(iv != null && iv.size == GCM_IV_LENGTH) {
            "Unexpected GCM IV length from cipher: ${iv?.size ?: -1}"
        }
        return "v3:" + safeBase64Encode(iv + encryptedBytes)
    }

    /**
     * Encrypts plaintext strictly using Hardware Keystore AES-GCM (v3:) with a random 12-byte IV.
     * Self-heals stale/invalidated AndroidKeyStore entries once before failing closed with SecurityException
     * (no CBC, ECB, or plaintext fallbacks).
     */
    fun encrypt(data: String): String {
        return try {
            encryptWithKey(data, resolveAesGcmKey())
        } catch (e: Exception) {
            if (isAndroidKeyStoreAvailable() &&
                (e is java.security.GeneralSecurityException || e is java.security.ProviderException)
            ) {
                encryptWithKey(data, getOrCreateHardwareKey(forceRegenerate = true))
            } else {
                throw e
            }
        }
    }

    /**
     * Decrypts v3: Hardware Keystore AES-256-GCM ciphertexts only.
     * Rejects legacy v2:/ECB/plaintext tokens by returning "" so callers force clean re-authentication.
     */
    fun decrypt(encryptedData: String): String {
        if (encryptedData.isBlank() || !encryptedData.startsWith("v3:")) return ""
        return try {
            val clean = encryptedData.substringAfter("v3:")
            val combined = safeBase64Decode(clean)
            if (combined.size <= GCM_IV_LENGTH) return ""
            val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
            val cipherBytes = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
            val spec = javax.crypto.spec.GCMParameterSpec(GCM_TAG_LENGTH, iv)

            val cipher = javax.crypto.Cipher.getInstance(GCM_TRANSFORMATION)
            cipher.init(javax.crypto.Cipher.DECRYPT_MODE, resolveAesGcmKey(), spec)
            val decrypted = cipher.doFinal(cipherBytes)
            String(decrypted, Charsets.UTF_8)
        } catch (t: Throwable) {
            if (com.sparkingpathshala.app.BuildConfig.DEBUG) {
                try {
                    android.util.Log.w("SecurityUtils", "Token decrypt failed: ${t.javaClass.simpleName}")
                } catch (_: Throwable) {}
            }
            ""
        }
    }

    // --- Input Sanitization & Data Validation ---

    /**
     * Strips dangerous script tags, trims excess whitespace, and restricts input length.
     */
    fun sanitizeInput(input: String?, maxLength: Int = 1000): String {
        if (input.isNullOrBlank()) return ""
        var cleaned = input.trim()
        if (cleaned.length > maxLength) {
            cleaned = cleaned.substring(0, maxLength)
        }
        // Remove potentially harmful HTML/Script tags, null characters and normalize spaces
        cleaned = cleaned.replace("<script[^>]*>(.*?)</script>".toRegex(RegexOption.IGNORE_CASE), "")
            .replace("<[^>]*>".toRegex(), "")
            .replace("\u0000", "")
            .replace("&amp;".toRegex(), "&")
            .replace("&lt;".toRegex(), "<")
            .replace("&gt;".toRegex(), ">")
            .replace("\\s+".toRegex(), " ")
        return cleaned.trim()
    }

    /**
     * Normalizes and validates email addresses.
     */
    fun sanitizeEmail(email: String?): String {
        if (email.isNullOrBlank()) return ""
        return email.trim().lowercase(java.util.Locale.US)
    }

    /**
     * Normalizes 10-digit Indian mobile numbers.
     */
    fun sanitizeMobile(mobile: String?): String {
        if (mobile.isNullOrBlank()) return ""
        // Keep only digits, remove country code prefix +91 or 0 if present
        val digits = mobile.filter { it.isDigit() }
        return when {
            digits.length == 12 && digits.startsWith("91") -> digits.substring(2)
            digits.length == 11 && digits.startsWith("0") -> digits.substring(1)
            digits.length == 10 -> digits
            else -> digits.takeLast(10)
        }
    }

    /**
     * Sanitizes file names to prevent directory traversal attacks.
     */
    fun sanitizeFileName(fileName: String?): String {
        if (fileName.isNullOrBlank()) return "file_${System.currentTimeMillis()}"
        val cleanName = File(fileName).name
        return cleanName.replace("[^a-zA-Z0-9._-]".toRegex(), "_")
    }

    /**
     * Escapes a CSV cell according to RFC 4180 and neutralizes spreadsheet formula injection
     * (cells starting with `=`, `+`, `-`, `@`, tab, or CR are prefixed with `'`).
     */
    fun escapeCsvCell(raw: String?): String {
        val value = raw.orEmpty()
        val formulaSafe = if (value.isNotEmpty() && value[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            "'$value"
        } else {
            value
        }
        val escaped = formulaSafe.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    // --- Standard Indian Timezone (Asia/Kolkata) Formatters ---

    val IST_TIMEZONE: java.util.TimeZone = java.util.TimeZone.getTimeZone("Asia/Kolkata")

    fun formatIndianDate(timestamp: Long, pattern: String = "dd MMM yyyy, hh:mm a"): String {
        val sdf = java.text.SimpleDateFormat(pattern, java.util.Locale.forLanguageTag("en-IN"))
        sdf.timeZone = IST_TIMEZONE
        return sdf.format(java.util.Date(timestamp))
    }

    fun formatIndianShortDate(timestamp: Long): String {
        val sdf = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.forLanguageTag("en-IN"))
        sdf.timeZone = IST_TIMEZONE
        return sdf.format(java.util.Date(timestamp))
    }

    // Legacy EncryptedSharedPreferences helper removed in favor of SecurePreferencesStore (DataStore + Tink).

    /**
     * Checks if active network has internet capability.
     */
    fun isNetworkAvailable(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return false
            val activeNetwork = cm.activeNetwork ?: return false
            val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
            capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (e: Exception) {
            false
        }
    }

    private val JWT_REGEX = Regex("""eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+""")
    private val BEARER_REGEX = Regex("""(?i)\bBearer\s+[A-Za-z0-9._\-+/=]+""")
    private val EMAIL_REGEX = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val IPV4_REGEX = Regex("""\b(?:\d{1,3}\.){3}\d{1,3}\b""")
    private val HOST_REGEX = Regex("""(?i)\b[a-z0-9.-]*sparkingpathshala\.in\b""")
    private val URL_REGEX = Regex("""(?i)https?://\S+""")
    private val UNSAFE_ERROR_TOKENS = listOf(
        "sparkingpathshala.in", "http://", "https://", "sqlite", "select ", "insert ",
        "update ", "delete ", "exception", "throwable", "java.", "kotlin.", "javax.",
        "android.", "okhttp", "retrofit", "gson", "ssl", "certificate", "x509",
        "com.sparkingpathshala", "\tat ", "stacktrace", "localhost", "127.0.0.1"
    )

    /**
     * Produces a non-PII SHA-256 hex prefix for SharedPreferences keys so raw user IDs/emails
     * are never persisted in plaintext preference key names.
     */
    fun opaquePrefsKeySuffix(identifier: String?): String {
        val raw = identifier?.trim().orEmpty().ifBlank { "guest" }
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    /**
     * Redacts JWTs, Bearer tokens, emails, IPv4 addresses, URLs, and internal hostnames from diagnostics.
     */
    fun redactSensitiveText(text: String?): String {
        if (text.isNullOrBlank()) return ""
        return text
            .replace(BEARER_REGEX, "Bearer [REDACTED]")
            .replace(JWT_REGEX, "[REDACTED_TOKEN]")
            .replace(EMAIL_REGEX, "[REDACTED_EMAIL]")
            .replace(IPV4_REGEX, "[REDACTED_IP]")
            .replace(URL_REGEX, "[REDACTED_URL]")
            .replace(HOST_REGEX, "[REDACTED_HOST]")
    }

    /**
     * Verifies a backend-provided error message is safe for direct display in user UI.
     */
    fun isSafeUserErrorMessage(msg: String?): Boolean {
        if (msg.isNullOrBlank()) return false
        val trimmed = msg.trim()
        if (trimmed.length > 200) return false
        if (IPV4_REGEX.containsMatchIn(trimmed) || URL_REGEX.containsMatchIn(trimmed)) return false
        val lower = trimmed.lowercase(java.util.Locale.US)
        return UNSAFE_ERROR_TOKENS.none { lower.contains(it) }
    }

    /**
     * Extracts a sanitized message from an HTTP error response body if safe, otherwise returns [fallback].
     */
    fun extractSafeHttpErrorMessage(e: retrofit2.HttpException, fallback: String): String {
        return try {
            val errorBody = e.response()?.errorBody()?.string()
            if (errorBody.isNullOrBlank()) return fallback
            val obj = com.google.gson.JsonParser.parseString(errorBody).asJsonObject
            val candidate = when {
                obj.has("error") && !obj.get("error").isJsonNull -> obj.get("error").asString
                obj.has("message") && !obj.get("message").isJsonNull -> obj.get("message").asString
                else -> ""
            }
            if (isSafeUserErrorMessage(candidate)) candidate.trim() else fallback
        } catch (_: Exception) {
            fallback
        }
    }

    /**
     * Masks arbitrary throwables so raw stack traces, SQL errors, SSL details, or internal hosts
     * never leak to UI surfaces.
     */
    fun maskErrorMessage(e: Throwable, fallback: String): String {
        val msg = e.localizedMessage ?: e.message ?: ""
        return when {
            e is java.net.UnknownHostException ||
                msg.contains("Unable to resolve host", ignoreCase = true) ||
                msg.contains("No address associated with hostname", ignoreCase = true) -> {
                "You are currently offline. Displaying saved local materials."
            }
            e is java.net.SocketTimeoutException ||
                e is java.io.InterruptedIOException ||
                msg.contains("timeout", ignoreCase = true) -> {
                "Connection timed out. Please check your network and retry."
            }
            e is javax.net.ssl.SSLException ||
                e is java.security.cert.CertificateException -> {
                "Secure connection could not be verified. Please check your device date/network and retry."
            }
            e is java.net.ConnectException ||
                e is java.net.NoRouteToHostException -> {
                "Unable to reach server. Please check your internet connection and retry."
            }
            e is java.io.IOException -> {
                "Network communication error. Please check your connection and retry."
            }
            e is java.security.GeneralSecurityException ||
                e is java.security.ProviderException ||
                e is SecurityException -> {
                "Unable to access device security keystore. Please retry or reinstall the app."
            }
            e is com.google.gson.JsonParseException -> {
                "Unexpected server response format. Please retry or update the app."
            }
            e is retrofit2.HttpException -> {
                when (e.code()) {
                    401 -> "Session expired. Please log in again."
                    403 -> extractSafeHttpErrorMessage(e, "You do not have permission to perform this action.")
                    404 -> "Requested content was not found."
                    429 -> "Too many requests. Please wait a moment and try again."
                    in 400..499 -> extractSafeHttpErrorMessage(e, fallback)
                    else -> fallback
                }
            }
            else -> fallback
        }
    }
}
