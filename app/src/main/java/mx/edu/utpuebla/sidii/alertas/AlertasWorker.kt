package mx.edu.utpuebla.sidii.alertas

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import mx.edu.utpuebla.sidii.contenedor
import mx.edu.utpuebla.sidii.core.ApiException
import mx.edu.utpuebla.sidii.core.SinConexionException

/**
 * Revisa alertas nuevas en segundo plano y las muestra como notificación con botones.
 * No requiere cambios en el backend: usa la misma API que la bandeja de la PWA.
 * Cada alerta se notifica una sola vez por versión (`actualizada`), así un recordatorio vuelve a sonar.
 */
class AlertasWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val contenedor = applicationContext.contenedor
        val sesion = contenedor.sesion.actual ?: return Result.success()
        val registro = applicationContext.getSharedPreferences("sidii_alertas_notificadas_${sesion.correo.lowercase()}", Context.MODE_PRIVATE)
        return try {
            val alertas = contenedor.repositorio.alertas(todas = true).let { if (it.desdeCache) return Result.retry() else it.datos }
            val editor = registro.edit()
            alertas
                .filter { !it.leida && (it.activa || it.estado == "informativa") }
                .filter { registro.getString(it.id, null) != it.actualizada }
                .take(MAXIMO_POR_REVISION)
                .forEach { alerta ->
                    Notificaciones.mostrarAlerta(applicationContext, alerta)
                    editor.putString(alerta.id, alerta.actualizada)
                }
            editor.apply()
            Result.success()
        } catch (sinRed: SinConexionException) {
            Result.retry()
        } catch (error: ApiException) {
            Result.success() // 401: la sesión venció; se revisará al volver a entrar
        }
    }

    private companion object { const val MAXIMO_POR_REVISION = 5 }
}
