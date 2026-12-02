package mx.edu.utpuebla.sidii

import android.content.Intent
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import mx.edu.utpuebla.sidii.ui.AppSidii
import mx.edu.utpuebla.sidii.ui.Destino
import mx.edu.utpuebla.sidii.ui.TemaSidii

class MainActivity : FragmentActivity() {
    /** Pantalla que pidió abrir una notificación (alertas o gestión de datos). */
    private val destino = mutableStateOf<Destino?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        leerDestino(intent)
        setContent {
            TemaSidii {
                AppSidii(contenedor = contenedor, destino = destino.value, alConsumirDestino = { destino.value = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        leerDestino(intent)
    }

    private fun leerDestino(intent: Intent?) {
        val vista = intent?.getStringExtra(EXTRA_DESTINO) ?: return
        destino.value = Destino(vista, intent.getStringExtra(EXTRA_ALERTA))
    }

    companion object {
        const val EXTRA_DESTINO = "destino"
        const val EXTRA_ALERTA = "alertaId"
    }
}
