package com.example.provider

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.data.mapper.EntityMappers
import com.example.domain.model.ProviderAuthType
import com.example.domain.model.ProviderCredentialSummary
import com.example.domain.model.ProviderCredentials
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString

/**
 * Stores per-provider authorization credentials locally using Android Keystore AES-256-GCM.
 * Credentials are never persisted in Room JSON configs, never included in cloud backups,
 * and never exposed in plain text through UI summary flows.
 */
interface ProviderCredentialStore {
  fun getCredentials(pluginId: String): ProviderCredentials?
  fun getAuthHeaders(pluginId: String): Map<String, String>
  fun saveCredentials(pluginId: String, credentials: ProviderCredentials)
  fun clearCredentials(pluginId: String)
  fun observeSummary(pluginId: String): Flow<ProviderCredentialSummary>
  fun observeAllSummaries(): Flow<Map<String, ProviderCredentialSummary>>
}

class InMemoryProviderCredentialStore : ProviderCredentialStore {
  private val map = ConcurrentHashMap<String, ProviderCredentials>()
  private val summaries = MutableStateFlow<Map<String, ProviderCredentialSummary>>(emptyMap())

  override fun getCredentials(pluginId: String): ProviderCredentials? = map[pluginId]

  override fun getAuthHeaders(pluginId: String): Map<String, String> =
    map[pluginId]?.toHttpHeaders().orEmpty()

  override fun saveCredentials(pluginId: String, credentials: ProviderCredentials) {
    if (credentials.authType == ProviderAuthType.NONE || !credentials.hasSecret) {
      clearCredentials(pluginId)
      return
    }
    map[pluginId] = credentials
    publishSummaries()
  }

  override fun clearCredentials(pluginId: String) {
    map.remove(pluginId)
    publishSummaries()
  }

  override fun observeSummary(pluginId: String): Flow<ProviderCredentialSummary> =
    summaries.map { it[pluginId] ?: ProviderCredentialSummary(pluginId = pluginId) }

  override fun observeAllSummaries(): Flow<Map<String, ProviderCredentialSummary>> =
    summaries.asStateFlow()

  private fun publishSummaries() {
    summaries.value =
      map.mapValues { (id, cred) ->
        ProviderCredentialSummary(
          pluginId = id,
          authType = cred.authType,
          headerName = cred.headerName,
          usernameHint = if (cred.authType == ProviderAuthType.BASIC_AUTH) cred.username else "",
          hasSecret = cred.hasSecret,
        )
      }
  }
}

@Singleton
class AndroidKeystoreProviderCredentialStore @Inject constructor(
  @ApplicationContext private val context: Context,
) : ProviderCredentialStore {

  private val prefs: SharedPreferences =
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  // Session fallback used only if AndroidKeyStore is unavailable (e.g. local JVM Robolectric).
  private val volatileFallback = ConcurrentHashMap<String, ProviderCredentials>()
  private val summariesFlow = MutableStateFlow(loadSummariesLocked())

  override fun getCredentials(pluginId: String): ProviderCredentials? {
    volatileFallback[pluginId]?.let { return it }
    val encoded = prefs.getString(keyFor(pluginId), null) ?: return null
    val decrypted = decryptFromStorage(encoded) ?: return null
    return runCatching {
      EntityMappers.json.decodeFromString<ProviderCredentials>(decrypted)
    }.getOrNull()
  }

  override fun getAuthHeaders(pluginId: String): Map<String, String> =
    getCredentials(pluginId)?.toHttpHeaders().orEmpty()

  override fun saveCredentials(pluginId: String, credentials: ProviderCredentials) {
    if (credentials.authType == ProviderAuthType.NONE || !credentials.hasSecret) {
      clearCredentials(pluginId)
      return
    }
    val json = EntityMappers.json.encodeToString(credentials)
    val encrypted = encryptForStorage(json)
    if (encrypted != null) {
      volatileFallback.remove(pluginId)
      prefs.edit()
        .putString(keyFor(pluginId), encrypted)
        .putString(metaKeyFor(pluginId), encodeMeta(pluginId, credentials))
        .apply()
    } else {
      // Never write plaintext secrets to SharedPreferences if Keystore is unavailable
      volatileFallback[pluginId] = credentials
      prefs.edit().remove(keyFor(pluginId)).remove(metaKeyFor(pluginId)).apply()
    }
    summariesFlow.value = loadSummariesLocked()
  }

  override fun clearCredentials(pluginId: String) {
    volatileFallback.remove(pluginId)
    prefs.edit()
      .remove(keyFor(pluginId))
      .remove(metaKeyFor(pluginId))
      .apply()
    summariesFlow.value = loadSummariesLocked()
  }

  override fun observeSummary(pluginId: String): Flow<ProviderCredentialSummary> =
    summariesFlow.map { it[pluginId] ?: ProviderCredentialSummary(pluginId = pluginId) }

  override fun observeAllSummaries(): Flow<Map<String, ProviderCredentialSummary>> =
    summariesFlow.asStateFlow()

  private fun loadSummariesLocked(): Map<String, ProviderCredentialSummary> {
    val result = mutableMapOf<String, ProviderCredentialSummary>()
    prefs.all.forEach { (key, value) ->
      if (key.startsWith(META_PREFIX) && value is String) {
        val pluginId = key.removePrefix(META_PREFIX)
        val decoded = decodeMeta(pluginId, value)
        if (decoded != null) {
          result[pluginId] = decoded
        }
      }
    }
    volatileFallback.forEach { (id, cred) ->
      result[id] =
        ProviderCredentialSummary(
          pluginId = id,
          authType = cred.authType,
          headerName = cred.headerName,
          usernameHint = if (cred.authType == ProviderAuthType.BASIC_AUTH) cred.username else "",
          hasSecret = cred.hasSecret,
        )
    }
    return result
  }

  private fun encodeMeta(pluginId: String, credentials: ProviderCredentials): String =
    listOf(
      credentials.authType.name,
      credentials.headerName.replace("|", ""),
      if (credentials.authType == ProviderAuthType.BASIC_AUTH) credentials.username.replace("|", "") else "",
      credentials.hasSecret.toString(),
    ).joinToString("|")

  private fun decodeMeta(pluginId: String, raw: String): ProviderCredentialSummary? {
    val parts = raw.split("|")
    if (parts.size < 4) return null
    val authType =
      runCatching { ProviderAuthType.valueOf(parts[0]) }.getOrDefault(ProviderAuthType.NONE)
    return ProviderCredentialSummary(
      pluginId = pluginId,
      authType = authType,
      headerName = parts[1].ifBlank { ProviderCredentials.DEFAULT_API_KEY_HEADER },
      usernameHint = parts[2],
      hasSecret = parts[3].toBooleanStrictOrNull() == true,
    )
  }

  private fun getOrCreateKey(): SecretKey? =
    runCatching {
      val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
      val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
      if (existing != null) return@runCatching existing

      val keyGenerator =
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
      val spec =
        KeyGenParameterSpec.Builder(
          KEY_ALIAS,
          KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
          .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
          .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
          .setKeySize(256)
          .build()
      keyGenerator.init(spec)
      keyGenerator.generateKey()
    }.getOrNull()

  private fun encryptForStorage(plainText: String): String? =
    runCatching {
      val key = getOrCreateKey() ?: return@runCatching null
      val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
      cipher.init(Cipher.ENCRYPT_MODE, key)
      val iv = cipher.iv
      val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
      val combined = ByteArray(1 + iv.size + cipherBytes.size)
      combined[0] = iv.size.toByte()
      System.arraycopy(iv, 0, combined, 1, iv.size)
      System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
      Base64.encodeToString(combined, Base64.NO_WRAP)
    }.getOrNull()

  private fun decryptFromStorage(encoded: String): String? =
    runCatching {
      val key = getOrCreateKey() ?: return@runCatching null
      val combined = Base64.decode(encoded, Base64.NO_WRAP)
      if (combined.size < 2) return@runCatching null
      val ivLen = combined[0].toInt() and 0xFF
      if (combined.size <= 1 + ivLen) return@runCatching null
      val iv = combined.copyOfRange(1, 1 + ivLen)
      val cipherBytes = combined.copyOfRange(1 + ivLen, combined.size)
      val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
      String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }.getOrNull()

  private fun keyFor(pluginId: String): String = "$DATA_PREFIX$pluginId"
  private fun metaKeyFor(pluginId: String): String = "$META_PREFIX$pluginId"

  companion object {
    const val PREFS_NAME = "stremo_provider_credentials"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "stremo_provider_cred_key_v1"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val DATA_PREFIX = "enc_"
    private const val META_PREFIX = "meta_"
  }
}
