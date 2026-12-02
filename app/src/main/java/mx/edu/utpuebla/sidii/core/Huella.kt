package mx.edu.utpuebla.sidii.core

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.serialization.Serializable
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Serializable
private data class CredencialHuella(val correo: String, val contrasena: String)

/**
 * Inicio de sesión con huella.
 * El correo y la contraseña se cifran con una llave del Android Keystore que solo se puede usar
 * después de confirmar la huella (setUserAuthenticationRequired). Si se registra una huella nueva
 * en el celular, Android invalida la llave y hay que volver a activarla.
 */
class HuellaStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("sidii_huella", Context.MODE_PRIVATE)

    /** El celular tiene sensor y al menos una huella registrada. */
    fun disponible(): Boolean =
        BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    val activa: Boolean get() = prefs.contains(CLAVE_DATOS) && disponible()

    /** Correo de la cuenta que tiene la huella activada (se muestra en la pantalla de inicio). */
    val correo: String? get() = prefs.getString(CLAVE_CORREO, null)

    private fun llave(crear: Boolean): SecretKey? {
        val almacen = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (almacen.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        if (!crear) return null
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
                }
            }
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(spec) }.generateKey()
    }

    private fun cifradorParaGuardar(): Cipher {
        val cifrador = Cipher.getInstance("AES/GCM/NoPadding")
        try {
            cifrador.init(Cipher.ENCRYPT_MODE, llave(crear = true))
        } catch (e: KeyPermanentlyInvalidatedException) {
            borrarLlave()
            cifrador.init(Cipher.ENCRYPT_MODE, llave(crear = true))
        }
        return cifrador
    }

    private fun cifradorParaLeer(): Cipher? {
        val iv = prefs.getString(CLAVE_IV, null) ?: return null
        val llave = llave(crear = false) ?: return null
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, llave, GCMParameterSpec(128, OfflineAuth.deBase64(iv))) }
        } catch (e: KeyPermanentlyInvalidatedException) {
            desactivar()
            null
        }
    }

    private fun preguntar(
        actividad: FragmentActivity, titulo: String, subtitulo: String, cifrador: Cipher,
        alTerminar: (Cipher) -> Unit, alFallar: (String?) -> Unit,
    ) {
        val prompt = BiometricPrompt(actividad, ContextCompat.getMainExecutor(actividad), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(resultado: BiometricPrompt.AuthenticationResult) {
                val autenticado = resultado.cryptoObject?.cipher ?: return alFallar("No se pudo usar la huella.")
                alTerminar(autenticado)
            }

            override fun onAuthenticationError(codigo: Int, mensaje: CharSequence) {
                val cancelado = codigo == BiometricPrompt.ERROR_NEGATIVE_BUTTON || codigo == BiometricPrompt.ERROR_USER_CANCELED || codigo == BiometricPrompt.ERROR_CANCELED
                alFallar(if (cancelado) null else mensaje.toString())
            }
        })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(titulo)
                .setSubtitle(subtitulo)
                .setNegativeButtonText("Cancelar")
                .setAllowedAuthenticators(BIOMETRIC_STRONG)
                .build(),
            BiometricPrompt.CryptoObject(cifrador),
        )
    }

    /** Pide la huella y guarda la credencial cifrada. `alTerminar(null)` = activada; con texto = error. */
    fun activar(actividad: FragmentActivity, correo: String, contrasena: String, alTerminar: (String?) -> Unit) {
        val cifrador = runCatching { cifradorParaGuardar() }.getOrElse { return alTerminar("Este celular no permite guardar la huella para SIDII.") }
        preguntar(actividad, "Activar inicio con huella", "Confirma tu huella para entrar a SIDII sin escribir la contraseña", cifrador,
            alTerminar = { autenticado ->
                runCatching {
                    val datos = autenticado.doFinal(json.encodeToString(CredencialHuella.serializer(), CredencialHuella(correo.trim(), contrasena)).toByteArray(Charsets.UTF_8))
                    prefs.edit()
                        .putString(CLAVE_IV, OfflineAuth.aBase64(autenticado.iv))
                        .putString(CLAVE_DATOS, OfflineAuth.aBase64(datos))
                        .putString(CLAVE_CORREO, OfflineAuth.normalizarCorreo(correo))
                        .apply()
                }.fold({ alTerminar(null) }, { alTerminar("No se pudo guardar la huella.") })
            },
            alFallar = { mensaje -> alTerminar(mensaje ?: "Se canceló la activación.") },
        )
    }

    /** Pide la huella y devuelve (correo, contraseña) para iniciar sesión. `alFallar(null)` = cancelado. */
    fun desbloquear(actividad: FragmentActivity, alTerminar: (String, String) -> Unit, alFallar: (String?) -> Unit) {
        val cifrador = cifradorParaLeer() ?: return alFallar("La huella ya no es válida (¿registraste una huella nueva?). Entra con tu contraseña para activarla de nuevo.")
        preguntar(actividad, "Entrar a SIDII", correo ?: "Usa tu huella", cifrador,
            alTerminar = { autenticado ->
                val credencial = runCatching {
                    val datos = autenticado.doFinal(OfflineAuth.deBase64(prefs.getString(CLAVE_DATOS, null)!!))
                    json.decodeFromString(CredencialHuella.serializer(), String(datos, Charsets.UTF_8))
                }.getOrNull()
                if (credencial == null) { desactivar(); alFallar("No se pudo leer la credencial. Entra con tu contraseña.") }
                else alTerminar(credencial.correo, credencial.contrasena)
            },
            alFallar = alFallar,
        )
    }

    private fun borrarLlave() {
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(ALIAS) }
    }

    fun desactivar() {
        prefs.edit().clear().apply()
        borrarLlave()
    }

    /** Se pregunta una sola vez por cuenta si quiere activarla. */
    fun yaSePregunto(correo: String) = prefs.getBoolean("preguntado_" + OfflineAuth.normalizarCorreo(correo), false)
    fun marcarPreguntado(correo: String) { prefs.edit().putBoolean("preguntado_" + OfflineAuth.normalizarCorreo(correo), true).apply() }

    private companion object {
        const val ALIAS = "sidii_huella"
        const val CLAVE_IV = "iv"
        const val CLAVE_DATOS = "datos"
        const val CLAVE_CORREO = "correo"
    }
}
