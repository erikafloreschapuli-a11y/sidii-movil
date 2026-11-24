package mx.edu.utpuebla.sidii.core

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

/**
 * Inicio de sesión sin conexión: mismo esquema que la PWA (auth.js).
 * Se guarda un verificador PBKDF2-HMAC-SHA256 (210 000 iteraciones) en lugar de la contraseña.
 */
object OfflineAuth {
    const val ITERACIONES = 210_000
    private const val BITS = 256

    fun normalizarCorreo(correo: String) = correo.trim().lowercase()

    fun nuevaSal(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }

    fun verificador(contrasena: String, sal: ByteArray, iteraciones: Int = ITERACIONES): ByteArray {
        val spec = PBEKeySpec(contrasena.toCharArray(), sal, iteraciones, BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /** Comparación en tiempo constante. */
    fun coincide(a: ByteArray, b: ByteArray) = MessageDigest.isEqual(a, b)

    fun aBase64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    fun deBase64(texto: String): ByteArray = Base64.getDecoder().decode(texto)
}

/** Cifra textos con una llave AES-GCM que vive en el Android Keystore (nunca sale del dispositivo). */
class CifradorKeystore(private val alias: String) {
    private fun llave(): SecretKey {
        val almacen = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (almacen.getKey(alias, null) as? SecretKey)?.let { return it }
        val generador = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generador.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generador.generateKey()
    }

    fun cifrar(texto: String): String {
        val cifrador = Cipher.getInstance("AES/GCM/NoPadding")
        cifrador.init(Cipher.ENCRYPT_MODE, llave())
        val datos = cifrador.doFinal(texto.toByteArray(Charsets.UTF_8))
        return OfflineAuth.aBase64(cifrador.iv) + ":" + OfflineAuth.aBase64(datos)
    }

    fun descifrar(texto: String?): String? {
        if (texto.isNullOrBlank()) return null
        return runCatching {
            val (iv, datos) = texto.split(":", limit = 2)
            val cifrador = Cipher.getInstance("AES/GCM/NoPadding")
            cifrador.init(Cipher.DECRYPT_MODE, llave(), GCMParameterSpec(128, OfflineAuth.deBase64(iv)))
            String(cifrador.doFinal(OfflineAuth.deBase64(datos)), Charsets.UTF_8)
        }.getOrNull()
    }
}
