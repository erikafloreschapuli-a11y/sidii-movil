package mx.edu.utpuebla.sidii.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

@Serializable
data class Sesion(
    val token: String,
    val rol: String,
    val nombre: String,
    val correo: String,
    val sinConexion: Boolean = false,
) {
    val esAdmin get() = Roles.esAdmin(rol)
    val esSuperAdmin get() = rol == Roles.SUPER_ADMIN
}

@Serializable
private data class CredencialOffline(
    val correo: String,
    val sal: String,
    val verificador: String,
    val iteraciones: Int,
    val sesion: Sesion,
)

/**
 * Guarda la sesión cifrada con el Android Keystore.
 * Al cerrar sesión se borra el token, pero se conserva la credencial offline del último usuario,
 * igual que la PWA (permite volver a entrar sin internet).
 */
class SesionStore(context: Context) {
    private val prefs = context.getSharedPreferences("sidii_sesion", Context.MODE_PRIVATE)
    private val cifrador = CifradorKeystore("sidii_sesion")

    private val _sesion = MutableStateFlow(leer())
    val sesion: StateFlow<Sesion?> = _sesion

    val actual: Sesion? get() = _sesion.value

    private fun leer(): Sesion? = cifrador.descifrar(prefs.getString(CLAVE_SESION, null))
        ?.let { runCatching { json.decodeFromString(Sesion.serializer(), it) }.getOrNull() }

    fun guardar(sesion: Sesion) {
        prefs.edit().putString(CLAVE_SESION, cifrador.cifrar(json.encodeToString(Sesion.serializer(), sesion))).apply()
        _sesion.value = sesion
    }

    fun cerrar() {
        prefs.edit().remove(CLAVE_SESION).apply()
        _sesion.value = null
    }

    /** Se llama después de un inicio de sesión en línea exitoso (en un hilo de fondo: PBKDF2 tarda ~0.5 s). */
    fun recordarParaOffline(correo: String, contrasena: String, sesion: Sesion) {
        val sal = OfflineAuth.nuevaSal()
        val credencial = CredencialOffline(
            correo = OfflineAuth.normalizarCorreo(correo),
            sal = OfflineAuth.aBase64(sal),
            verificador = OfflineAuth.aBase64(OfflineAuth.verificador(contrasena, sal)),
            iteraciones = OfflineAuth.ITERACIONES,
            sesion = sesion.copy(sinConexion = false),
        )
        prefs.edit().putString(CLAVE_OFFLINE, cifrador.cifrar(json.encodeToString(CredencialOffline.serializer(), credencial))).apply()
    }

    /** Devuelve la sesión guardada si el correo y la contraseña coinciden con el último inicio en línea. */
    fun autenticarOffline(correo: String, contrasena: String): Sesion? {
        val credencial = cifrador.descifrar(prefs.getString(CLAVE_OFFLINE, null))
            ?.let { runCatching { json.decodeFromString(CredencialOffline.serializer(), it) }.getOrNull() }
            ?: return null
        if (credencial.correo != OfflineAuth.normalizarCorreo(correo)) return null
        val calculado = OfflineAuth.verificador(contrasena, OfflineAuth.deBase64(credencial.sal), credencial.iteraciones)
        return if (OfflineAuth.coincide(calculado, OfflineAuth.deBase64(credencial.verificador))) credencial.sesion.copy(sinConexion = true) else null
    }

    private companion object {
        const val CLAVE_SESION = "sesion"
        const val CLAVE_OFFLINE = "credencial_offline"
    }
}
