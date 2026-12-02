package com.sparkingpathshala.app.security

import android.content.Context
import androidx.core.content.edit
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import kotlinx.coroutines.flow.first
import java.io.File
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Replaces deprecated EncryptedSharedPreferences with Jetpack DataStore + Google Tink AEAD.
 *
 * All values stored under DataStore are AEAD-encrypted with associated data equal to the key name,
 * preventing key-swapping. On Keystore/AEAD corruption (e.g. OEM OS upgrades), corrupted ciphertexts
 * and keysets are deterministically wiped and regenerated—never silently falling back to plaintext—
 * and database recovery is signaled to [com.sparkingpathshala.app.data.local.DatabaseEncryptionHelper].
 */
class SecurePreferencesStore internal constructor(
    private val dataStoreFileProvider: () -> File,
    private val aeadProvider: () -> Aead,
    private val onKeysetCorrupted: (() -> Unit)? = null,
    private val hasRecoveryPendingMarker: (() -> Boolean)? = null,
    private val clearRecoveryPendingMarker: (() -> Unit)? = null
) {

    @Volatile
    private var dataStoreInstance: DataStore<Preferences>? = null

    @Volatile
    private var aeadInstance: Aead? = null

    private val keysetResetFlag = AtomicBoolean(false)

    private fun getOrCreateDataStore(): DataStore<Preferences> {
        return dataStoreInstance ?: synchronized(this) {
            dataStoreInstance ?: PreferenceDataStoreFactory.create(
                corruptionHandler = ReplaceFileCorruptionHandler { _: CorruptionException ->
                    keysetResetFlag.set(true)
                    onKeysetCorrupted?.invoke()
                    emptyPreferences()
                },
                produceFile = dataStoreFileProvider
            ).also { dataStoreInstance = it }
        }
    }

    private fun getOrCreateAead(): Aead {
        return aeadInstance ?: synchronized(this) {
            aeadInstance ?: aeadProvider().also { aeadInstance = it }
        }
    }

    private suspend fun resetCorruptedStore() {
        synchronized(this) {
            aeadInstance = null
            keysetResetFlag.set(true)
            onKeysetCorrupted?.invoke()
        }
        try {
            getOrCreateDataStore().edit { it.clear() }
        } catch (_: Exception) {}
    }

    internal fun invalidateAeadForTesting() {
        synchronized(this) {
            aeadInstance = null
        }
    }

    suspend fun putString(key: String, value: String) {
        val prefKey = stringPreferencesKey(key)
        val encryptedB64 = try {
            val cipher = getOrCreateAead().encrypt(
                value.toByteArray(Charsets.UTF_8),
                key.toByteArray(Charsets.UTF_8)
            )
            Base64.getEncoder().encodeToString(cipher)
        } catch (_: GeneralSecurityException) {
            resetCorruptedStore()
            val cipher = getOrCreateAead().encrypt(
                value.toByteArray(Charsets.UTF_8),
                key.toByteArray(Charsets.UTF_8)
            )
            Base64.getEncoder().encodeToString(cipher)
        }
        getOrCreateDataStore().edit { prefs ->
            prefs[prefKey] = encryptedB64
        }
    }

    suspend fun getString(key: String): String? {
        val prefKey = stringPreferencesKey(key)
        val stored = getOrCreateDataStore().data.first()[prefKey] ?: return null
        return try {
            val cipherBytes = Base64.getDecoder().decode(stored)
            val plainBytes = getOrCreateAead().decrypt(
                cipherBytes,
                key.toByteArray(Charsets.UTF_8)
            )
            String(plainBytes, Charsets.UTF_8)
        } catch (_: Exception) {
            // Deterministic recovery: wipe corrupted keyset/datastore so app cleanly re-initializes
            resetCorruptedStore()
            null
        }
    }

    suspend fun putInt(key: String, value: Int) {
        putString(key, value.toString())
    }

    suspend fun getInt(key: String, defaultValue: Int): Int {
        return getString(key)?.toIntOrNull() ?: defaultValue
    }

    /**
     * Retrieves the 256-bit SQLCipher passphrase or generates and persists a new one via Tink AEAD.
     * Returns Pair(passphraseBytes, regeneratedDueToLoss).
     */
    suspend fun getOrCreateDatabasePassphrase(): Pair<ByteArray, Boolean> {
        val existing = getString(KEY_DB_PASSPHRASE)
        if (!existing.isNullOrBlank()) {
            return try {
                val decoded = Base64.getDecoder().decode(existing)
                keysetResetFlag.set(false)
                clearRecoveryPendingMarker?.invoke()
                decoded to false
            } catch (_: Exception) {
                resetCorruptedStore()
                keysetResetFlag.set(false)
                generateAndStorePassphrase() to true
            }
        }
        val wasResetDueToCorruption = keysetResetFlag.getAndSet(false) ||
            (hasRecoveryPendingMarker?.invoke() == true)
        return generateAndStorePassphrase() to wasResetDueToCorruption
    }

    private suspend fun generateAndStorePassphrase(): ByteArray {
        val keyBytes = ByteArray(32)
        SecureRandom().nextBytes(keyBytes)
        val encoded = Base64.getEncoder().encodeToString(keyBytes)
        putString(KEY_DB_PASSPHRASE, encoded)
        return keyBytes
    }

    companion object {
        private const val DATASTORE_FILE_NAME = "sparking_secure_prefs"
        private const val KEYSET_NAME = "sparking_tink_keyset"
        private const val KEYSET_PREF_FILE = "sparking_tink_keyset_prefs"
        private const val RECOVERY_PREF_FILE = "sparking_recovery_prefs"
        private const val KEY_RECOVERY_PENDING = "db_recovery_pending"
        private const val MASTER_KEY_URI = "android-keystore://sparking_tink_master_key"
        private const val MASTER_KEY_ALIAS = "sparking_tink_master_key"
        private const val KEY_DB_PASSPHRASE = "db_sqlcipher_passphrase_v1"

        @Volatile
        private var INSTANCE: SecurePreferencesStore? = null

        fun getInstance(context: Context): SecurePreferencesStore {
            val appContext = context.applicationContext ?: context
            return INSTANCE ?: synchronized(this) {
                lateinit var created: SecurePreferencesStore
                created = SecurePreferencesStore(
                    dataStoreFileProvider = { appContext.preferencesDataStoreFile(DATASTORE_FILE_NAME) },
                    aeadProvider = {
                        buildAndroidTinkAead(appContext) {
                            created.keysetResetFlag.set(true)
                        }
                    },
                    onKeysetCorrupted = { wipeAndroidKeysetAndMarkRecovery(appContext) },
                    hasRecoveryPendingMarker = { isRecoveryPending(appContext) },
                    clearRecoveryPendingMarker = { clearRecoveryPending(appContext) }
                )
                INSTANCE = created
                created
            }
        }

        internal fun isRecoveryPending(context: Context): Boolean {
            return try {
                context.getSharedPreferences(RECOVERY_PREF_FILE, Context.MODE_PRIVATE)
                    .getBoolean(KEY_RECOVERY_PENDING, false)
            } catch (_: Exception) {
                false
            }
        }

        internal fun markRecoveryPending(context: Context) {
            try {
                context.getSharedPreferences(RECOVERY_PREF_FILE, Context.MODE_PRIVATE)
                    .edit { putBoolean(KEY_RECOVERY_PENDING, true) }
            } catch (_: Exception) {}
        }

        internal fun clearRecoveryPending(context: Context) {
            try {
                context.getSharedPreferences(RECOVERY_PREF_FILE, Context.MODE_PRIVATE)
                    .edit { putBoolean(KEY_RECOVERY_PENDING, false) }
            } catch (_: Exception) {}
        }

        private fun buildAndroidTinkAead(context: Context, onReset: () -> Unit): Aead {
            AeadConfig.register()
            return try {
                buildKeysetManager(context).keysetHandle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
            } catch (_: Exception) {
                onReset()
                wipeAndroidKeysetAndMarkRecovery(context)
                buildKeysetManager(context).keysetHandle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
            }
        }

        private fun buildKeysetManager(context: Context): AndroidKeysetManager {
            return AndroidKeysetManager.Builder()
                .withSharedPref(context, KEYSET_NAME, KEYSET_PREF_FILE)
                .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
                .withMasterKeyUri(MASTER_KEY_URI)
                .build()
        }

        private fun wipeAndroidKeysetAndMarkRecovery(context: Context) {
            markRecoveryPending(context)
            try {
                context.deleteSharedPreferences(KEYSET_PREF_FILE)
            } catch (_: Exception) {}
            try {
                val ks = KeyStore.getInstance("AndroidKeyStore")
                ks.load(null)
                if (ks.containsAlias(MASTER_KEY_ALIAS)) {
                    ks.deleteEntry(MASTER_KEY_ALIAS)
                }
            } catch (_: Exception) {}
            try {
                val dsFile = context.preferencesDataStoreFile(DATASTORE_FILE_NAME)
                if (dsFile.exists()) dsFile.delete()
            } catch (_: Exception) {}
            // Delete legacy EncryptedSharedPreferences XML if present
            try {
                val legacyXml = File(context.applicationInfo.dataDir, "shared_prefs/app_secure_prefs.xml")
                if (legacyXml.exists()) legacyXml.delete()
            } catch (_: Exception) {}
        }

        /**
         * Cleans up deprecated EncryptedSharedPreferences artifacts so plaintext/legacy keys do not linger.
         */
        fun deleteLegacyEncryptedPrefsIfPresent(context: Context) {
            try {
                val legacyPrefs = File(context.applicationInfo.dataDir, "shared_prefs/app_secure_prefs.xml")
                if (legacyPrefs.exists()) {
                    legacyPrefs.delete()
                }
            } catch (_: Exception) {}
        }
    }
}
