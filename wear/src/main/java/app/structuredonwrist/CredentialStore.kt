package app.structuredonwrist

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal data class Grant(
    val clientId: String,
    val issuer: String,
    val access: String = "",
    val refresh: String = "",
    val expiresAt: Long = 0,
    val supportsWatchBrowser: Boolean = false
) {
    override fun toString() = "Grant(redacted)"
}

internal class CredentialStore(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "structured-grant"))
    private val alias = "structured-oauth-aes"
    private val keyStore get() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    fun load(): Grant? {
        val bytes = try { file.readFully() } catch (_: FileNotFoundException) { return null }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val key = keyStore.getKey(alias, null) as? SecretKey ?: return null
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        val data = JSONObject(cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString())
        return Grant(data.getString("client"), data.getString("issuer"), data.optString("access"),
            data.optString("refresh"), data.optLong("expiresAt"), data.optBoolean("watchBrowser"))
    }

    fun save(grant: Grant) {
        val key = keyStore.getKey(alias, null) as? SecretKey ?: KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore"
        ).apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build())
        }.generateKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        check(cipher.iv.size == 12)
        val payload = JSONObject().put("client", grant.clientId).put("issuer", grant.issuer)
            .put("access", grant.access).put("refresh", grant.refresh).put("expiresAt", grant.expiresAt)
            .put("watchBrowser", grant.supportsWatchBrowser)
        val encrypted = cipher.iv + cipher.doFinal(payload.toString().encodeToByteArray())
        val stream = file.startWrite()
        try {
            stream.write(encrypted)
            file.finishWrite(stream)
        } catch (error: Exception) {
            file.failWrite(stream)
            throw error
        }
    }

    fun clear() {
        keyStore.deleteEntry(alias)
        file.delete()
    }
}
