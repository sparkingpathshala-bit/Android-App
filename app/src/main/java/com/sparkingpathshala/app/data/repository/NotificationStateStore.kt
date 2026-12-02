package com.sparkingpathshala.app.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.sparkingpathshala.app.security.SecurityUtils
import com.sparkingpathshala.app.utils.DateUtils
import java.util.concurrent.ConcurrentHashMap

/**
 * Normalizes numeric remote IDs (e.g. Gson Double "42.0" -> "42") to match REST path parameters.
 */
internal fun normalizeNotificationId(rawId: Any?): String {
    val raw = rawId?.toString()?.trim().orEmpty()
    return if (raw.endsWith(".0")) raw.removeSuffix(".0") else raw
}

/**
 * Parses backend timestamp strings (ISO-8601 UTC/offset or SQLite/MySQL datetime) to epoch millis.
 */
internal fun parseNotificationTimestampMillis(createdAt: String?): Long? {
    if (createdAt.isNullOrBlank()) return null
    val trimmed = createdAt.trim()
    DateUtils.parseIsoStringToDate(trimmed)?.time?.let { return it }
    runCatching { java.time.Instant.parse(trimmed).toEpochMilli() }.getOrNull()?.let { return it }
    return runCatching { java.time.OffsetDateTime.parse(trimmed).toInstant().toEpochMilli() }.getOrNull()
}

/**
 * Persists per-user deleted, cleared, and read notification tombstones across app restarts so
 * polling or offline deletes never resurrect dismissed notifications.
 */
internal class NotificationStateStore(private val appContext: Context?) {

    data class Snapshot(
        val deletedIds: Set<String> = emptySet(),
        val readIds: Set<String> = emptySet(),
        val clearedBeforeMs: Long = 0L,
        val markedAllReadBeforeMs: Long = 0L
    )

    private data class MutableState(
        val deletedIds: LinkedHashSet<String> = LinkedHashSet(),
        val readIds: LinkedHashSet<String> = LinkedHashSet(),
        var clearedBeforeMs: Long = 0L,
        var markedAllReadBeforeMs: Long = 0L,
        var loadedFromPrefs: Boolean = false
    )

    private val lock = Any()
    private val statesByUser = ConcurrentHashMap<String, MutableState>()

    private fun prefs(): SharedPreferences? = runCatching {
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }.getOrNull()

    private fun keyPrefix(userId: String): String = SecurityUtils.opaquePrefsKeySuffix(userId)

    private fun ensureLoaded(userId: String): MutableState {
        val state = statesByUser.getOrPut(userId) { MutableState() }
        if (!state.loadedFromPrefs) {
            state.loadedFromPrefs = true
            val sp = prefs()
            if (sp != null) {
                val prefix = keyPrefix(userId)
                decodeIdList(sp.getString("${prefix}_deleted", null)).forEach { state.deletedIds.add(it) }
                decodeIdList(sp.getString("${prefix}_read", null)).forEach { state.readIds.add(it) }
                state.clearedBeforeMs = sp.getLong("${prefix}_cleared_ms", 0L)
                state.markedAllReadBeforeMs = sp.getLong("${prefix}_read_all_ms", 0L)
            }
        }
        return state
    }

    private fun persist(userId: String, state: MutableState) {
        val sp = prefs() ?: return
        val prefix = keyPrefix(userId)
        sp.edit {
            putString("${prefix}_deleted", encodeIdList(state.deletedIds))
            putString("${prefix}_read", encodeIdList(state.readIds))
            putLong("${prefix}_cleared_ms", state.clearedBeforeMs)
            putLong("${prefix}_read_all_ms", state.markedAllReadBeforeMs)
        }
    }

    fun snapshot(userId: String): Snapshot = synchronized(lock) {
        val state = ensureLoaded(userId)
        Snapshot(
            deletedIds = state.deletedIds.toSet(),
            readIds = state.readIds.toSet(),
            clearedBeforeMs = state.clearedBeforeMs,
            markedAllReadBeforeMs = state.markedAllReadBeforeMs
        )
    }

    fun recordRead(userId: String, id: String) = synchronized(lock) {
        val state = ensureLoaded(userId)
        addCapped(state.readIds, id)
        val norm = normalizeNotificationId(id)
        if (norm.isNotBlank()) addCapped(state.readIds, norm)
        persist(userId, state)
    }

    fun recordAllRead(userId: String, ids: Collection<String>, timestampMs: Long) = synchronized(lock) {
        val state = ensureLoaded(userId)
        ids.forEach { id ->
            addCapped(state.readIds, id)
            val norm = normalizeNotificationId(id)
            if (norm.isNotBlank()) addCapped(state.readIds, norm)
        }
        if (timestampMs > state.markedAllReadBeforeMs) {
            state.markedAllReadBeforeMs = timestampMs
        }
        persist(userId, state)
    }

    fun recordDeleted(userId: String, id: String) = synchronized(lock) {
        val state = ensureLoaded(userId)
        addCapped(state.deletedIds, id)
        val norm = normalizeNotificationId(id)
        if (norm.isNotBlank()) addCapped(state.deletedIds, norm)
        state.readIds.remove(id)
        state.readIds.remove(norm)
        persist(userId, state)
    }

    fun recordClearedAll(userId: String, ids: Collection<String>, timestampMs: Long) = synchronized(lock) {
        val state = ensureLoaded(userId)
        addCapped(state.deletedIds, WELCOME_NOTIFICATION_ID)
        ids.forEach { id ->
            addCapped(state.deletedIds, id)
            val norm = normalizeNotificationId(id)
            if (norm.isNotBlank()) addCapped(state.deletedIds, norm)
        }
        state.readIds.clear()
        if (timestampMs > state.clearedBeforeMs) {
            state.clearedBeforeMs = timestampMs
        }
        persist(userId, state)
    }

    fun isWelcomeSuppressed(userId: String): Boolean = synchronized(lock) {
        val state = ensureLoaded(userId)
        WELCOME_NOTIFICATION_ID in state.deletedIds || state.clearedBeforeMs > 0L
    }

    fun clearUser(userId: String) = synchronized(lock) {
        statesByUser.remove(userId)
        val sp = prefs() ?: return@synchronized
        val prefix = keyPrefix(userId)
        sp.edit {
            remove("${prefix}_deleted")
            remove("${prefix}_read")
            remove("${prefix}_cleared_ms")
            remove("${prefix}_read_all_ms")
        }
    }

    private fun addCapped(target: LinkedHashSet<String>, value: String) {
        if (value.isBlank()) return
        val clean = value.replace(SEPARATOR, "")
        target.remove(clean)
        target.add(clean)
        while (target.size > MAX_TRACKED_IDS) {
            val oldest = target.firstOrNull() ?: break
            target.remove(oldest)
        }
    }

    private fun encodeIdList(values: Collection<String>): String =
        values.joinToString(SEPARATOR)

    private fun decodeIdList(raw: String?): List<String> =
        if (raw.isNullOrEmpty()) emptyList() else raw.split(SEPARATOR).filter { it.isNotBlank() }

    companion object {
        private const val PREFS_NAME = "sparking_notif_state_prefs"
        private const val SEPARATOR = "\u001F"
        private const val MAX_TRACKED_IDS = 500
        const val WELCOME_NOTIFICATION_ID = "notif_welcome_active"
    }
}
