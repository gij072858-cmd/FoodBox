package com.gij072858.foodbox.core.data.secret

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** 加密密钥来源；真机走 AndroidKeyStore，单测换成内存密钥 */
fun interface KeyProvider {
    fun key(): SecretKey
}

/** AES-256-GCM，密钥不出 AndroidKeyStore */
class AndroidKeyStoreKeyProvider(private val alias: String = ALIAS) : KeyProvider {
    override fun key(): SecretKey {
        val ks = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (ks.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    companion object {
        const val ALIAS = "foodbox.secrets"
        private const val PROVIDER = "AndroidKeyStore"
    }
}

/** 凭据键；物理隔离于数据库与备份 */
enum class SecretKeyName(val wire: String) {
    DeepSeekApiKey("deepseek-api-key"),
}

/**
 * 本地凭据存储。密文为 Base64(iv || ciphertext+tag)，存于独立的 secrets.preferences_pb，
 * 不进 Room，也被 manifest 的备份规则排除。
 */
class SecretStore(
    private val store: DataStore<Preferences>,
    private val keys: KeyProvider,
) {
    suspend fun get(name: SecretKeyName): String? {
        val sealed = store.data.first()[pref(name)] ?: return null
        return runCatching { open(sealed) }.getOrNull()
    }

    /** 规整后为空则删除 */
    suspend fun set(name: SecretKeyName, value: String) {
        val clean = normalize(name, value)
        if (clean.isEmpty()) {
            delete(name)
            return
        }
        val sealed = seal(clean)
        store.edit { it[pref(name)] = sealed }
    }

    suspend fun delete(name: SecretKeyName) {
        store.edit { it.remove(pref(name)) }
    }

    private fun pref(name: SecretKeyName) = stringPreferencesKey(name.wire)

    private fun seal(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, keys.key())
        val iv = cipher.iv
        val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv + body, Base64.NO_WRAP)
    }

    private fun open(sealed: String): String {
        val bytes = Base64.decode(sealed, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, keys.key(), GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
        return String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8)
    }

    companion object {
        const val FILE_NAME = "secrets"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128

        /** 与桌面端一致：先 trim */
        fun normalize(name: SecretKeyName, value: String): String = value.trim()
    }
}
