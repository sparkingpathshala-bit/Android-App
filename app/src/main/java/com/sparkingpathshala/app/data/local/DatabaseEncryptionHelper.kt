package com.sparkingpathshala.app.data.local

import android.content.Context
import androidx.core.content.edit
import com.sparkingpathshala.app.security.SecurePreferencesStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File
import java.io.FileInputStream

/**
 * Manages SQLCipher library loading, key retrieval from [SecurePreferencesStore],
 * seamless one-time migration of legacy plaintext SQLite files to encrypted SQLCipher format,
 * and coordinated recovery when Tink keysets or encrypted DB files become unreadable.
 */
object DatabaseEncryptionHelper {

    private val SQLITE_PLAINTEXT_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

    @Volatile
    private var libraryLoaded = false

    fun ensureSqlCipherLoaded() {
        if (!libraryLoaded) {
            synchronized(this) {
                if (!libraryLoaded) {
                    System.loadLibrary("sqlcipher")
                    libraryLoaded = true
                }
            }
        }
    }

    internal fun isPlaintextSqliteHeader(headerBytes: ByteArray): Boolean {
        if (headerBytes.size < SQLITE_PLAINTEXT_HEADER.size) return false
        for (i in SQLITE_PLAINTEXT_HEADER.indices) {
            if (headerBytes[i] != SQLITE_PLAINTEXT_HEADER[i]) return false
        }
        return true
    }

    fun isPlaintextSqliteFile(file: File): Boolean {
        if (!file.exists() || file.length() < SQLITE_PLAINTEXT_HEADER.size) return false
        return try {
            val header = ByteArray(SQLITE_PLAINTEXT_HEADER.size)
            FileInputStream(file).use { input ->
                val read = input.read(header)
                read == SQLITE_PLAINTEXT_HEADER.size && isPlaintextSqliteHeader(header)
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun canDecryptSqlCipherDatabase(dbFile: File, passphrase: ByteArray): Boolean {
        var db: SQLiteDatabase? = null
        return try {
            db = SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                passphrase,
                null,
                SQLiteDatabase.OPEN_READWRITE,
                null
            )
            db.rawQuery("SELECT count(*) FROM sqlite_master", null).use { cursor ->
                cursor.moveToFirst()
            }
            true
        } catch (_: Throwable) {
            false
        } finally {
            try {
                db?.close()
            } catch (_: Exception) {}
        }
    }

    /**
     * Ensures [dbFile] is either migrated from plaintext or recovered cleanly if the Tink
     * keyset reset / SQLCipher decryption fails, clearing stale HTTP caches and session flags.
     */
    internal fun recoverOrPrepareDatabaseFile(
        context: Context,
        dbFile: File,
        passphrase: ByteArray,
        keyWasRegenerated: Boolean,
        canDecryptDb: (File, ByteArray) -> Boolean = ::canDecryptSqlCipherDatabase,
        migratePlaintext: (File, ByteArray) -> Unit = ::migratePlaintextDatabaseToSqlCipher
    ): Boolean {
        var recovered = false
        if (dbFile.exists()) {
            if (isPlaintextSqliteFile(dbFile)) {
                migratePlaintext(dbFile, passphrase)
            } else if (keyWasRegenerated || !canDecryptDb(dbFile, passphrase)) {
                // Tink keyset reset or passphrase mismatch: purge unreadable encrypted DB + caches.
                performCorruptedDatabaseRecovery(context, dbFile)
                recovered = true
            }
        } else if (keyWasRegenerated) {
            clearCachesAndSessionState(context)
            recovered = true
        }
        SecurePreferencesStore.clearRecoveryPending(context)
        return recovered
    }

    private fun performCorruptedDatabaseRecovery(context: Context, dbFile: File) {
        deleteDatabaseFiles(dbFile)
        clearCachesAndSessionState(context)
    }

    private fun clearCachesAndSessionState(context: Context) {
        try {
            val httpCacheDir = File(context.cacheDir, "http_cache")
            if (httpCacheDir.exists()) {
                httpCacheDir.deleteRecursively()
            }
        } catch (_: Exception) {}
        try {
            context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                .edit { putBoolean("is_logged_in", false) }
        } catch (_: Exception) {}
    }

    fun createOpenHelperFactory(context: Context, dbName: String): SupportOpenHelperFactory {
        ensureSqlCipherLoaded()
        val appContext = context.applicationContext ?: context
        val (passphrase, keyWasRegenerated) = runBlocking(Dispatchers.IO) {
            SecurePreferencesStore.getInstance(appContext).getOrCreateDatabasePassphrase()
        }

        val dbFile = appContext.getDatabasePath(dbName)
        recoverOrPrepareDatabaseFile(
            context = appContext,
            dbFile = dbFile,
            passphrase = passphrase,
            keyWasRegenerated = keyWasRegenerated
        )
        return SupportOpenHelperFactory(passphrase)
    }

    private fun migratePlaintextDatabaseToSqlCipher(dbFile: File, passphrase: ByteArray) {
        val tempEncrypted = File(dbFile.parentFile, "${dbFile.name}.sqlcipher_tmp")
        if (tempEncrypted.exists()) tempEncrypted.delete()

        val hexKey = passphrase.joinToString("") { "%02x".format(it) }
        var plainDb: SQLiteDatabase? = null
        try {
            plainDb = SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                ByteArray(0),
                null,
                SQLiteDatabase.OPEN_READWRITE,
                null
            )
            // Flush plaintext WAL before exporting
            plainDb.rawQuery("PRAGMA journal_mode=DELETE", null).use { it.moveToFirst() }
            if (!tempEncrypted.exists()) {
                tempEncrypted.createNewFile()
            }
            val escapedPath = tempEncrypted.absolutePath.replace("'", "''")
            plainDb.execSQL("ATTACH DATABASE '$escapedPath' AS encrypted KEY \"x'$hexKey'\"")
            plainDb.rawQuery("SELECT sqlcipher_export('encrypted')", null).use { it.moveToFirst() }
            plainDb.execSQL("DETACH DATABASE encrypted")
            plainDb.close()
            plainDb = null

            deleteDatabaseFiles(dbFile)
            if (!tempEncrypted.renameTo(dbFile)) {
                tempEncrypted.copyTo(dbFile, overwrite = true)
                tempEncrypted.delete()
            }
        } catch (t: Throwable) {
            try { plainDb?.close() } catch (_: Exception) {}
            if (tempEncrypted.exists()) tempEncrypted.delete()
            throw t
        }
    }

    private fun deleteDatabaseFiles(dbFile: File) {
        val suffixes = listOf("", "-wal", "-shm", "-journal")
        for (suffix in suffixes) {
            val f = File("${dbFile.absolutePath}$suffix")
            if (f.exists()) f.delete()
        }
    }
}
