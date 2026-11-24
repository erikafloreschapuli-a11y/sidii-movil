package mx.edu.utpuebla.sidii.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import mx.edu.utpuebla.sidii.alertas.Notificaciones
import mx.edu.utpuebla.sidii.contenedor
import mx.edu.utpuebla.sidii.core.ApiException
import mx.edu.utpuebla.sidii.core.SinConexionException

/** Envía al servidor las capturas, ediciones y eliminaciones hechas sin conexión. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val contenedor = applicationContext.contenedor
        if (contenedor.sesion.actual == null) return Result.success()
        return try {
            val enviadas = contenedor.repositorio.sincronizar()
            if (enviadas > 0) {
                Notificaciones.mostrarSistema(applicationContext, "Conexión restablecida", "$enviadas cambio(s) sincronizado(s).")
            }
            Result.success()
        } catch (sinRed: SinConexionException) {
            Result.retry()
        } catch (error: ApiException) {
            if (error.status == 401) {
                Notificaciones.mostrarSistema(applicationContext, "Cambios sin sincronizar", "Inicia sesión con internet para enviar tus capturas pendientes.")
                Result.failure()
            } else {
                Result.retry()
            }
        }
    }
}
