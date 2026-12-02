package mx.edu.utpuebla.sidii

import android.app.Application
import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import mx.edu.utpuebla.sidii.alertas.AlertasWorker
import mx.edu.utpuebla.sidii.alertas.Notificaciones
import mx.edu.utpuebla.sidii.core.ApiClient
import mx.edu.utpuebla.sidii.core.CacheLocal
import mx.edu.utpuebla.sidii.core.ColaOffline
import mx.edu.utpuebla.sidii.core.Repositorio
import mx.edu.utpuebla.sidii.core.SesionStore
import mx.edu.utpuebla.sidii.sync.SyncWorker
import java.util.concurrent.TimeUnit

/** Dependencias de la app (inyección manual, sin frameworks). */
class Contenedor(private val context: Context) {
    val sesion = SesionStore(context)
    val api = ApiClient(BuildConfig.API_BASE_URL, token = { sesion.actual?.token }, alVencerSesion = { sesion.cerrar() })
    val huella = mx.edu.utpuebla.sidii.core.HuellaStore(context)
    /** Correo y contraseña del último inicio con contraseña, solo en memoria, para ofrecer activar la huella. */
    var pendienteHuella: Pair<String, String>? = null
    val repositorio = Repositorio(api, sesion, CacheLocal(context), ColaOffline(context), programarSincronizacion = ::programarSincronizacion)

    private val conRed = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    init {
        // Los trabajos en segundo plano siguen a la sesión (no a una pantalla): al entrar se programan
        // la revisión de alertas y la sincronización; al salir se detienen.
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
            sesion.sesion.map { it?.token }.distinctUntilChanged().collect { token ->
                if (token != null) {
                    programarRevisionDeAlertas()
                    programarSincronizacion()
                } else {
                    detenerTrabajos()
                }
            }
        }
    }

    /** Envía la cola sin conexión en cuanto haya red. */
    fun programarSincronizacion() {
        WorkManager.getInstance(context).enqueueUniqueWork(
            "sidii-sincronizacion", ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(conRed)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build(),
        )
    }

    /** Revisa alertas nuevas cada 15 minutos (mínimo de Android) y una vez de inmediato. */
    fun programarRevisionDeAlertas() {
        val trabajo = WorkManager.getInstance(context)
        trabajo.enqueueUniquePeriodicWork(
            "sidii-alertas-periodicas", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<AlertasWorker>(15, TimeUnit.MINUTES).setConstraints(conRed).build(),
        )
        revisarAlertasAhora()
    }

    fun revisarAlertasAhora() {
        WorkManager.getInstance(context).enqueueUniqueWork(
            "sidii-alertas-ahora", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<AlertasWorker>().setConstraints(conRed).build(),
        )
    }

    fun detenerTrabajos() {
        WorkManager.getInstance(context).cancelUniqueWork("sidii-alertas-periodicas")
        WorkManager.getInstance(context).cancelUniqueWork("sidii-alertas-ahora")
    }
}

class SidiiApp : Application() {
    lateinit var contenedor: Contenedor
        private set

    override fun onCreate() {
        super.onCreate()
        contenedor = Contenedor(this)
        Notificaciones.crearCanales(this)
    }
}

val Context.contenedor: Contenedor get() = (applicationContext as SidiiApp).contenedor
