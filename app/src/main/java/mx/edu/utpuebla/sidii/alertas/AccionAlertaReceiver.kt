package mx.edu.utpuebla.sidii.alertas

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import mx.edu.utpuebla.sidii.contenedor
import mx.edu.utpuebla.sidii.core.ApiException
import mx.edu.utpuebla.sidii.core.SinConexionException
import java.util.concurrent.TimeUnit

/**
 * Recibe el toque de un botón de la notificación (por ejemplo, "Aprobar prórroga")
 * y lo ejecuta en segundo plano, sin abrir la app.
 */
class AccionAlertaReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACCION) return
        val alertaId = intent.getStringExtra(EXTRA_ALERTA) ?: return
        val accion = intent.getStringExtra(EXTRA_ACCION) ?: return
        Notificaciones.mostrarResultado(context, alertaId, "SIDII", "Enviando tu respuesta…")
        WorkManager.getInstance(context).enqueueUniqueWork(
            "sidii-accion-$alertaId", ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<AccionAlertaWorker>()
                .setInputData(workDataOf(EXTRA_ALERTA to alertaId, EXTRA_ACCION to accion))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build(),
        )
    }

    companion object {
        const val ACCION = "mx.edu.utpuebla.sidii.ACCION_ALERTA"
        const val EXTRA_ALERTA = "alertaId"
        const val EXTRA_ACCION = "accion"
        const val EXTRA_TITULO = "titulo"
    }
}

class AccionAlertaWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val alertaId = inputData.getString(AccionAlertaReceiver.EXTRA_ALERTA) ?: return Result.failure()
        val accion = inputData.getString(AccionAlertaReceiver.EXTRA_ACCION) ?: return Result.failure()
        val contenedor = applicationContext.contenedor
        if (contenedor.sesion.actual == null) {
            Notificaciones.mostrarResultado(applicationContext, alertaId, "SIDII", "Inicia sesión para responder esta alerta.")
            return Result.failure()
        }
        return try {
            val mensaje = contenedor.repositorio.accionAlerta(alertaId, accion)
            Notificaciones.mostrarResultado(applicationContext, alertaId, "SIDII ✓", mensaje)
            Result.success()
        } catch (sinRed: SinConexionException) {
            if (runAttemptCount == 0) {
                Notificaciones.mostrarResultado(applicationContext, alertaId, "SIDII · sin conexión", "Tu respuesta se enviará en cuanto haya conexión.")
            }
            Result.retry()
        } catch (error: ApiException) {
            // 409: ya fue atendida por otra persona o la acción ya no está disponible.
            Notificaciones.mostrarResultado(applicationContext, alertaId, "SIDII", error.message ?: "No se pudo completar la acción.")
            if (error.status >= 500) Result.retry() else Result.success()
        }
    }
}
