package mx.edu.utpuebla.sidii.alertas

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import mx.edu.utpuebla.sidii.MainActivity
import mx.edu.utpuebla.sidii.R
import mx.edu.utpuebla.sidii.core.Alerta

/** Canales y construcción de notificaciones de SIDII. */
object Notificaciones {
    const val CANAL_CRITICAS = "alertas_criticas"
    const val CANAL_ALERTAS = "alertas"
    const val CANAL_SISTEMA = "sistema"
    private const val ID_SISTEMA = 9001

    fun crearCanales(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val gestor = context.getSystemService(NotificationManager::class.java)
        gestor.createNotificationChannels(listOf(
            NotificationChannel(CANAL_CRITICAS, "Alertas críticas", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Semáforo rojo y solicitudes de prórroga"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 200, 100, 200, 100, 200)
            },
            NotificationChannel(CANAL_ALERTAS, "Alertas", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Semáforo, periodos, usuarios y avisos de Rectoría"
            },
            NotificationChannel(CANAL_SISTEMA, "Sistema", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Sincronización y pruebas"
            },
        ))
    }

    fun permitidas(context: Context): Boolean {
        val permiso = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return permiso && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun idDe(alertaId: String) = alertaId.hashCode()

    private fun abrirApp(context: Context, destino: String, alertaId: String?, codigo: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_DESTINO, destino)
            alertaId?.let { putExtra(MainActivity.EXTRA_ALERTA, it) }
        }
        return PendingIntent.getActivity(context, codigo, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** Notificación de una alerta con sus botones (máximo 2), igual que en la PWA. */
    fun mostrarAlerta(context: Context, alerta: Alerta) {
        if (!permitidas(context)) return
        val id = idDe(alerta.id)
        val canal = if (alerta.severidad == "critica" || alerta.tipo == "PRORROGA_SOLICITADA") CANAL_CRITICAS else CANAL_ALERTAS
        val constructor = NotificationCompat.Builder(context, canal)
            .setSmallIcon(R.drawable.ic_notificacion)
            .setContentTitle(alerta.titulo)
            .setContentText(alerta.mensaje)
            .setStyle(NotificationCompat.BigTextStyle().bigText(alerta.mensaje))
            .setColor(colorSeveridad(alerta.severidad))
            .setPriority(if (canal == CANAL_CRITICAS) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setOngoing(false)
            .setContentIntent(abrirApp(context, "alertas", alerta.id, id))

        alerta.acciones.take(2).forEachIndexed { indice, accion ->
            val pendiente = if (accion.modo == "servidor") {
                val intent = Intent(context, AccionAlertaReceiver::class.java).apply {
                    action = AccionAlertaReceiver.ACCION
                    putExtra(AccionAlertaReceiver.EXTRA_ALERTA, alerta.id)
                    putExtra(AccionAlertaReceiver.EXTRA_ACCION, accion.id)
                    putExtra(AccionAlertaReceiver.EXTRA_TITULO, alerta.titulo)
                }
                PendingIntent.getBroadcast(context, id * 10 + indice, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            } else {
                val vista = accion.vista?.takeIf { it != "alertas" } ?: "alertas"
                abrirApp(context, vista, alerta.id, id * 10 + indice)
            }
            constructor.addAction(0, accion.titulo, pendiente)
        }
        enviar(context, id, constructor)
    }

    /** Reemplaza la notificación de una alerta por el resultado de la acción. */
    fun mostrarResultado(context: Context, alertaId: String, titulo: String, mensaje: String) {
        if (!permitidas(context)) return
        val id = idDe(alertaId)
        enviar(context, id, NotificationCompat.Builder(context, CANAL_ALERTAS)
            .setSmallIcon(R.drawable.ic_notificacion)
            .setContentTitle(titulo)
            .setContentText(mensaje)
            .setStyle(NotificationCompat.BigTextStyle().bigText(mensaje))
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(abrirApp(context, "alertas", alertaId, id)))
    }

    fun mostrarSistema(context: Context, titulo: String, mensaje: String) {
        if (!permitidas(context)) return
        enviar(context, ID_SISTEMA, NotificationCompat.Builder(context, CANAL_SISTEMA)
            .setSmallIcon(R.drawable.ic_notificacion)
            .setContentTitle(titulo)
            .setContentText(mensaje)
            .setAutoCancel(true)
            .setContentIntent(abrirApp(context, "alertas", null, ID_SISTEMA)))
    }

    private fun enviar(context: Context, id: Int, constructor: NotificationCompat.Builder) {
        try {
            NotificationManagerCompat.from(context).notify(id, constructor.build())
        } catch (sinPermiso: SecurityException) {
            // El usuario retiró el permiso de notificaciones: no hay nada que mostrar.
        }
    }

    private fun colorSeveridad(severidad: String): Int = when (severidad) {
        "critica" -> 0xFFC62828.toInt()
        "alta" -> 0xFFEF6C00.toInt()
        "media" -> 0xFF1565C0.toInt()
        else -> 0xFF71717A.toInt()
    }
}
