package com.arley.finanzas.mail

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Correo + contraseña de aplicación de Gmail, cifrados con una llave AES-GCM del Android Keystore
 * (alias `finanzas_mail`) y guardados en su propio SharedPreferences `mail_secure`.
 * No van en el DataStore de Prefs, ni en el respaldo JSON, ni en el backup automático de Android.
 * La contraseña nunca se escribe en logs, avisos ni mensajes de error.
 */
class MailCredentials(ctx: Context) {
    private val sp: SharedPreferences = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    data class Creds(val email: String, val password: String)

    /** Guarda el correo (en minúsculas) y la contraseña sin espacios. */
    fun save(email: String, password: String) {
        val pass = password.filter { !it.isWhitespace() }
        sp.edit()
            .putString(K_EMAIL, encrypt(email.trim().lowercase()))
            .putString(K_PASS, encrypt(pass))
            .apply()
    }

    fun email(): String? = sp.getString(K_EMAIL, null)?.let { decrypt(it) }

    fun get(): Creds? {
        val e = email() ?: return null
        val p = sp.getString(K_PASS, null)?.let { decrypt(it) } ?: return null
        return Creds(e, p)
    }

    fun has(): Boolean = sp.contains(K_EMAIL) && sp.contains(K_PASS)

    /** Borra todo y también la llave del Keystore. */
    fun clear() {
        sp.edit().clear().apply()
        runCatching {
            val ks = KeyStore.getInstance(PROVIDER).apply { load(null) }
            if (ks.containsAlias(ALIAS)) ks.deleteEntry(ALIAS)
        }
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        val c = Cipher.getInstance(TRANSFORM)
        c.init(Cipher.ENCRYPT_MODE, key())
        val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP)
    }

    private fun decrypt(blob: String): String? = try {
        val (iv, ct) = blob.split(":", limit = 2)
        val c = Cipher.getInstance(TRANSFORM)
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        String(c.doFinal(Base64.decode(ct, Base64.NO_WRAP)), Charsets.UTF_8)
    } catch (_: Exception) {
        null
    }

    companion object {
        private const val FILE = "mail_secure"
        private const val ALIAS = "finanzas_mail"
        private const val PROVIDER = "AndroidKeyStore"
        private const val TRANSFORM = "AES/GCM/NoPadding"
        private const val K_EMAIL = "email_enc"
        private const val K_PASS = "pass_enc"
    }
}
