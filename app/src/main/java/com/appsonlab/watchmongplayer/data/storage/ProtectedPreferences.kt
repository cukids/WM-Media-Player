package com.appsonlab.watchmongplayer.data.storage

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal object PlayerCredentialKey {
    private const val alias = "watchmong_credentials_1"
    @Synchronized fun get(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
            generateKey()
        }
    }
}

internal class PrivateFields(private val key: () -> SecretKey) : DataMigration<Preferences> {
    private val fields = listOf("network_sources_json", "playback_moments_json", "os_jwt", "os_user", "wm_email", "wm_token").associate {
        stringPreferencesKey(it) to stringPreferencesKey("sealed_v1_" + it)
    }

    override suspend fun shouldMigrate(currentData: Preferences) = fields.keys.any { currentData.contains(it) }
    override suspend fun migrate(currentData: Preferences): Preferences = store(currentData, currentData)
    override suspend fun cleanUp() = Unit

    private fun cipher(name: String, text: String, encrypt: Boolean): String {
        try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            if (encrypt) {
                c.init(Cipher.ENCRYPT_MODE, key())
                c.updateAAD(name.toByteArray(Charsets.UTF_8))
                return Base64.getEncoder().encodeToString(c.iv + c.doFinal(text.toByteArray(Charsets.UTF_8)))
            }
            val bytes = Base64.getDecoder().decode(text)
            if (bytes.size < 28) throw IOException("저장된 인증정보 형식 오류")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
            c.updateAAD(name.toByteArray(Charsets.UTF_8))
            return String(c.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8)
        } catch (e: GeneralSecurityException) {
            throw IOException("기기의 인증정보 보호 키를 사용할 수 없습니다.", e)
        }
    }

    fun read(disk: Preferences): Preferences {
        val result = disk.toMutablePreferences()
        fields.forEach { (plain, sealed) ->
            disk[sealed]?.let { encoded ->
                runCatching { cipher(plain.name, encoded, false) }
                    .onSuccess { result[plain] = it }
            }
            result.remove(sealed)
        }
        return result.toPreferences()
    }

    fun store(updated: Preferences, previousDisk: Preferences, previousPlain: Preferences? = null): Preferences {
        val result = updated.toMutablePreferences()
        fields.forEach { (plain, sealed) ->
            val value = updated[plain]
            result.remove(plain)
            if (value == null) result.remove(sealed)
            else result[sealed] = previousDisk[sealed]?.takeIf { previousPlain?.get(plain) == value }
                ?: cipher(plain.name, value, true)
        }
        return result.toPreferences()
    }
}

internal val playerPrivateFields = PrivateFields(PlayerCredentialKey::get)

internal class ProtectedPreferences(private val disk: DataStore<Preferences>, private val fields: PrivateFields) : DataStore<Preferences> {
    override val data: Flow<Preferences> = disk.data.map(fields::read)
    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
        val stored = disk.updateData { old ->
            val plain = fields.read(old)
            fields.store(transform(plain), old, plain)
        }
        return fields.read(stored)
    }
}
