package mx.edu.utpuebla.sidii.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mx.edu.utpuebla.sidii.Contenedor
import mx.edu.utpuebla.sidii.core.ApiException
import mx.edu.utpuebla.sidii.core.Periodos
import mx.edu.utpuebla.sidii.core.PeriodosActivos
import mx.edu.utpuebla.sidii.core.Roles
import mx.edu.utpuebla.sidii.core.Sesion
import mx.edu.utpuebla.sidii.core.SinConexionException
import mx.edu.utpuebla.sidii.core.Usuario

private fun textoError(e: Exception) = when (e) {
    is ApiException -> e.message ?: "Ocurrió un error."
    is SinConexionException -> "Se necesita conexión para esta acción."
    else -> "Ocurrió un error inesperado."
}

@Composable
fun PantallaPerfil(contenedor: Contenedor, sesion: Sesion) {
    val alcance = rememberCoroutineScope()
    var mensaje by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var dialogo by remember { mutableStateOf<String?>(null) } // "contrasena" | "registrar"
    var periodos by remember { mutableStateOf<PeriodosActivos?>(null) }
    var usuarios by remember { mutableStateOf<List<Usuario>?>(null) }
    var recargaUsuarios by remember { mutableStateOf(0) }
    val cola by contenedor.repositorio.cola.pendientes.collectAsState()

    LaunchedEffect(Unit) { periodos = runCatching { contenedor.repositorio.periodos().datos }.getOrNull() }
    LaunchedEffect(recargaUsuarios) {
        if (sesion.esSuperAdmin) usuarios = runCatching { contenedor.repositorio.usuarios() }.getOrNull()
    }

    fun ejecutar(accion: suspend () -> String) {
        alcance.launch {
            mensaje = try { accion() to false } catch (e: Exception) { textoError(e) to true }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp)) {
        Text("Cuenta", style = MaterialTheme.typography.labelMedium)
        Text("Perfil", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("Nombre: ${sesion.nombre}")
        Text("Correo: ${sesion.correo}")
        Text("Rol: ${sesion.rol}")
        mensaje?.let { (texto, esError) -> Mensaje(texto, esError) }
        Row(Modifier.padding(vertical = 8.dp)) {
            OutlinedButton(onClick = { dialogo = "contrasena" }) { Text("Cambiar contraseña") }
            Spacer(Modifier.padding(4.dp))
            if (sesion.esAdmin) OutlinedButton(onClick = { dialogo = "registrar" }) { Text("Registrar usuario") }
        }

        // Inicio con huella
        val actividad = LocalContext.current as? FragmentActivity
        var huellaActiva by remember { mutableStateOf(contenedor.huella.activa) }
        if (contenedor.huella.disponible() && actividad != null) {
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Inicio con huella", fontWeight = FontWeight.SemiBold)
                    Text(if (huellaActiva) "Activado para ${contenedor.huella.correo}" else "Desactivado", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = huellaActiva, onCheckedChange = { activar ->
                    if (activar) dialogo = "huella" else { contenedor.huella.desactivar(); huellaActiva = false; mensaje = "Inicio con huella desactivado." to false }
                })
            }
        }
        if (dialogo == "huella" && actividad != null) {
            DialogoConfirmarClave(alCerrar = { dialogo = null }) { clave ->
                dialogo = null
                alcance.launch {
                    val correcta = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { contenedor.sesion.autenticarOffline(sesion.correo, clave) != null }
                    if (!correcta) {
                        mensaje = "La contraseña no es correcta." to true
                    } else {
                        contenedor.huella.activar(actividad, sesion.correo, clave) { error ->
                            huellaActiva = contenedor.huella.activa
                            mensaje = (error ?: "Inicio con huella activado.") to (error != null)
                        }
                    }
                }
            }
        }

        val pendientes = cola.count { it.propietario == sesion.correo.trim().lowercase() }
        if (pendientes > 0) {
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("Cambios sin sincronizar: $pendientes", fontWeight = FontWeight.SemiBold)
            cola.filter { it.propietario == sesion.correo.trim().lowercase() }.take(5).forEach { Text("• ${it.descripcion}", style = MaterialTheme.typography.bodySmall) }
            OutlinedButton(onClick = { contenedor.programarSincronizacion(); mensaje = "Se enviarán en cuanto haya conexión." to false }) { Text("Sincronizar ahora") }
        }

        if (sesion.esSuperAdmin) {
            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Text("Periodos", fontWeight = FontWeight.SemiBold)
            val actual = periodos
            Periodos.NOMBRES.forEachIndexed { i, nombre ->
                val vigente = i == (actual?.currentPeriod ?: Periodos.actual())
                val activo = vigente || (actual?.forcedPeriods?.contains(i) == true)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(nombre + if (vigente) " (vigente)" else "", modifier = Modifier.weight(1f))
                    Switch(checked = activo, enabled = !vigente && actual != null, onCheckedChange = { habilitar ->
                        ejecutar {
                            periodos = contenedor.repositorio.cambiarPeriodo(i, habilitar)
                            "Periodos actualizados."
                        }
                    })
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Text("Gestionar usuarios", fontWeight = FontWeight.SemiBold)
            val lista = usuarios
            if (lista == null) Text("Cargando usuarios…", style = MaterialTheme.typography.bodySmall)
            lista?.forEach { usuario ->
                Tarjeta {
                    Text(usuario.name, fontWeight = FontWeight.SemiBold)
                    Text("${usuario.email} · ${usuario.role}", style = MaterialTheme.typography.bodySmall)
                    if (usuario.role == Roles.SUPER_ADMIN) {
                        Text("No editable", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    } else {
                        Row {
                            val nuevoRol = if (usuario.role == Roles.USER) Roles.ADMIN else Roles.USER
                            TextButton(onClick = { ejecutar { contenedor.repositorio.cambiarRol(usuario.id, nuevoRol).also { recargaUsuarios++ } } }) {
                                Text("Convertir en $nuevoRol")
                            }
                            TextButton(onClick = { ejecutar { contenedor.repositorio.eliminarUsuario(usuario.id).also { recargaUsuarios++ } } }) {
                                Text("Eliminar", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        Button(onClick = {
            contenedor.detenerTrabajos()
            contenedor.repositorio.cerrarSesion()
        }, modifier = Modifier.fillMaxWidth()) { Text("Cerrar sesión") }
        Text(
            "Al cerrar sesión, este dispositivo deja de revisar tus alertas. Las capturas sin sincronizar se conservan.",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(top = 6.dp),
        )
    }

    when (dialogo) {
        "contrasena" -> DialogoContrasena(alCerrar = { dialogo = null }) { actual, nueva ->
            alcance.launch {
                try {
                    mensaje = contenedor.repositorio.cambiarContrasena(actual, nueva) to false
                    dialogo = null
                    contenedor.huella.desactivar() // la contraseña guardada para la huella ya no sirve
                    contenedor.detenerTrabajos()
                    contenedor.repositorio.cerrarSesion() // igual que la PWA: hay que volver a entrar
                } catch (e: Exception) {
                    mensaje = textoError(e) to true
                    dialogo = null
                }
            }
        }
        "registrar" -> DialogoRegistro(alCerrar = { dialogo = null }) { nombre, correo, contrasena ->
            alcance.launch {
                try {
                    contenedor.repositorio.registrarUsuario(nombre, correo, contrasena)
                    mensaje = "Usuario registrado correctamente." to false
                    recargaUsuarios++
                } catch (e: Exception) {
                    mensaje = textoError(e) to true
                }
                dialogo = null
            }
        }
    }
}

@Composable
private fun DialogoContrasena(alCerrar: () -> Unit, alConfirmar: (String, String) -> Unit) {
    var actual by remember { mutableStateOf("") }
    var nueva by remember { mutableStateOf("") }
    var confirmar by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text("Cambiar contraseña") },
        text = {
            Column {
                OutlinedTextField(actual, { actual = it }, label = { Text("Contraseña actual") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                OutlinedTextField(nueva, { nueva = it }, label = { Text("Nueva contraseña") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                OutlinedTextField(confirmar, { confirmar = it }, label = { Text("Confirmar nueva") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                Mensaje(error)
            }
        },
        confirmButton = {
            Button(onClick = {
                error = when {
                    actual.isBlank() || nueva.isBlank() -> "Completa todos los campos."
                    nueva.length < 8 -> "La contraseña debe tener al menos 8 caracteres."
                    nueva != confirmar -> "Las contraseñas nuevas no coinciden."
                    else -> null
                }
                if (error == null) alConfirmar(actual, nueva)
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}

@Composable
private fun DialogoConfirmarClave(alCerrar: () -> Unit, alConfirmar: (String) -> Unit) {
    var clave by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text("Activar inicio con huella") },
        text = {
            Column {
                Text("Escribe tu contraseña para confirmar que eres tú.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(clave, { clave = it }, label = { Text("Contraseña") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
            }
        },
        confirmButton = { Button(enabled = clave.isNotBlank(), onClick = { alConfirmar(clave) }) { Text("Continuar") } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}

@Composable
private fun DialogoRegistro(alCerrar: () -> Unit, alConfirmar: (String, String, String) -> Unit) {
    var nombre by remember { mutableStateOf("") }
    var correo by remember { mutableStateOf("") }
    var contrasena by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text("Registrar usuario") },
        text = {
            Column {
                OutlinedTextField(nombre, { nombre = it }, label = { Text("Nombre") }, singleLine = true)
                OutlinedTextField(correo, { correo = it }, label = { Text("Correo") }, singleLine = true)
                OutlinedTextField(contrasena, { contrasena = it }, label = { Text("Contraseña") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                Text("El usuario se crea con rol USER.", style = MaterialTheme.typography.labelSmall)
                Mensaje(error)
            }
        },
        confirmButton = {
            Button(onClick = {
                error = when {
                    nombre.isBlank() || correo.isBlank() -> "Escribe el nombre y el correo."
                    contrasena.length < 8 -> "La contraseña debe tener al menos 8 caracteres."
                    else -> null
                }
                if (error == null) alConfirmar(nombre, correo, contrasena)
            }) { Text("Registrar") }
        },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}
