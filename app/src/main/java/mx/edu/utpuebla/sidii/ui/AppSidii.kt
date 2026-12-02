package mx.edu.utpuebla.sidii.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mx.edu.utpuebla.sidii.Contenedor
import mx.edu.utpuebla.sidii.core.ApiException
import mx.edu.utpuebla.sidii.core.DestinoAyuda
import mx.edu.utpuebla.sidii.core.Sesion
import mx.edu.utpuebla.sidii.core.SinConexionException
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity

/** Destino pedido desde una notificación: "alertas" o "edicion". */
data class Destino(val vista: String, val alertaId: String?)

enum class Seccion(val titulo: String, val icono: String, val enBarra: Boolean = true) {
    CAPTURA("Cargar", "＋"),
    GESTION("Gestión", "☰"),
    GRAFICAS("Gráficas", "▥"),
    ALERTAS("Alertas", "🔔"),
    PERFIL("Perfil", "👤"),
    EVIDENCIAS("Evidencias", "📄", enBarra = false), // se abre desde la barra superior
}

private fun DestinoAyuda.aSeccion() = when (this) {
    DestinoAyuda.PERFIL -> Seccion.PERFIL
    DestinoAyuda.CAPTURA -> Seccion.CAPTURA
    DestinoAyuda.GESTION -> Seccion.GESTION
    DestinoAyuda.GRAFICAS -> Seccion.GRAFICAS
    DestinoAyuda.EVIDENCIAS -> Seccion.EVIDENCIAS
    DestinoAyuda.ALERTAS -> Seccion.ALERTAS
}

@Composable
fun AppSidii(contenedor: Contenedor, destino: Destino?, alConsumirDestino: () -> Unit) {
    val sesion by contenedor.sesion.sesion.collectAsState()
    val actual = sesion
    if (actual == null) {
        PantallaLogin(contenedor)
    } else {
        PantallaPrincipal(contenedor, actual, destino, alConsumirDestino)
    }
}

@Composable
fun PantallaLogin(contenedor: Contenedor) {
    val alcance = rememberCoroutineScope()
    var existeSuperAdmin by remember { mutableStateOf<Boolean?>(null) }
    var modoCrear by rememberSaveable { mutableStateOf(false) }
    var nombre by rememberSaveable { mutableStateOf("") }
    var correo by rememberSaveable { mutableStateOf("") }
    var contrasena by rememberSaveable { mutableStateOf("") }
    var verContrasena by remember { mutableStateOf(false) }
    var cargando by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        existeSuperAdmin = try { contenedor.repositorio.existeSuperAdmin() } catch (e: Exception) { true }
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())) {
            Column(Modifier.widthIn(max = 420.dp).padding(24.dp)) {
                Text("SIDII", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text("Sistema Integral de Información Institucional", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(24.dp))
                Text(if (modoCrear) "Crear SUPER ADMIN" else "Iniciar sesión", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                if (modoCrear) {
                    Text("La base de datos está vacía: esta cuenta será la administradora principal.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(nombre, { nombre = it }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(correo, { correo = it }, label = { Text("Correo electrónico") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    contrasena, { contrasena = it }, label = { Text("Contraseña") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = if (verContrasena) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = { TextButton(onClick = { verContrasena = !verContrasena }) { Text(if (verContrasena) "Ocultar" else "Mostrar") } },
                )
                Mensaje(error)
                Spacer(Modifier.height(12.dp))
                Button(
                    enabled = !cargando,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    onClick = {
                        error = null
                        if (correo.isBlank() || contrasena.isBlank() || (modoCrear && nombre.isBlank())) {
                            error = "Completa todos los campos."
                            return@Button
                        }
                        if (modoCrear && contrasena.length < 8) {
                            error = "La contraseña debe tener al menos 8 caracteres."
                            return@Button
                        }
                        cargando = true
                        alcance.launch {
                            try {
                                // Al guardarse la sesión, el Contenedor programa alertas y sincronización.
                                contenedor.pendienteHuella = correo.trim() to contrasena
                                if (modoCrear) contenedor.repositorio.crearSuperAdmin(nombre, correo, contrasena)
                                else contenedor.repositorio.iniciarSesion(correo, contrasena)
                            } catch (e: ApiException) {
                                contenedor.pendienteHuella = null
                                error = e.message
                            } catch (e: SinConexionException) {
                                contenedor.pendienteHuella = null
                                error = "Sin conexión con el servidor."
                            } finally {
                                cargando = false
                            }
                        }
                    },
                ) {
                    if (cargando) CircularProgressIndicator(Modifier.height(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                    else Text(if (modoCrear) "Crear cuenta" else "Ingresar")
                }
                val actividad = LocalContext.current as? FragmentActivity
                if (!modoCrear && actividad != null && contenedor.huella.activa) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        enabled = !cargando,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        onClick = {
                            error = null
                            contenedor.huella.desbloquear(actividad, alTerminar = { c, clave ->
                                cargando = true
                                alcance.launch {
                                    try {
                                        contenedor.repositorio.iniciarSesion(c, clave)
                                    } catch (e: ApiException) {
                                        // La contraseña guardada ya no sirve (por ejemplo, se cambió desde otro dispositivo).
                                        val vencida = e.status in 400..401
                                        if (vencida) contenedor.huella.desactivar()
                                        error = e.message + if (vencida) " Entra con tu contraseña para volver a activar la huella." else ""
                                    } catch (e: SinConexionException) {
                                        error = "Sin conexión con el servidor."
                                    } finally {
                                        cargando = false
                                    }
                                }
                            }, alFallar = { mensaje -> if (mensaje != null) error = mensaje })
                        },
                    ) { Text("Entrar con huella") }
                    contenedor.huella.correo?.let { Text("Cuenta: $it", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp)) }
                }
                if (existeSuperAdmin == false) {
                    TextButton(onClick = { modoCrear = !modoCrear; error = null }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (modoCrear) "Ya tengo cuenta" else "Crear SUPER ADMIN")
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("Servidor: ${mx.edu.utpuebla.sidii.BuildConfig.API_BASE_URL}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaPrincipal(contenedor: Contenedor, sesion: Sesion, destino: Destino?, alConsumirDestino: () -> Unit) {
    var seccion by rememberSaveable { mutableStateOf(Seccion.CAPTURA) }
    var alertaResaltada by remember { mutableStateOf<String?>(null) }
    var pendientesAlertas by remember { mutableIntStateOf(0) }
    var hayCriticas by remember { mutableStateOf(false) }
    var ayudaAbierta by rememberSaveable { mutableStateOf(false) }
    val colaPendiente by contenedor.repositorio.cola.pendientes.collectAsState()
    val misPendientes = colaPendiente.count { it.propietario == sesion.correo.trim().lowercase() }

    val actividad = LocalContext.current as? FragmentActivity
    var ofrecerHuella by remember { mutableStateOf<Pair<String, String>?>(null) }
    var avisoHuella by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        val pendiente = contenedor.pendienteHuella
        contenedor.pendienteHuella = null
        if (pendiente != null && actividad != null && contenedor.huella.disponible() && !contenedor.huella.activa &&
            !contenedor.huella.yaSePregunto(pendiente.first)
        ) {
            ofrecerHuella = pendiente
        }
    }

    LaunchedEffect(destino) {
        if (destino != null) {
            seccion = if (destino.vista == "edicion") Seccion.GESTION else Seccion.ALERTAS
            alertaResaltada = destino.alertaId
            alConsumirDestino()
        }
    }

    // Contador de alertas sin leer: cada 60 s mientras la app está abierta.
    LaunchedEffect(sesion.token) {
        while (true) {
            try {
                val resumen = contenedor.repositorio.resumenAlertas()
                pendientesAlertas = resumen.total
                hayCriticas = (resumen.porSeveridad["critica"] ?: 0) > 0
            } catch (_: Exception) { }
            delay(60_000)
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("SIDII · ${seccion.titulo}", fontWeight = FontWeight.SemiBold) },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                actions = {
                    TextButton(onClick = { seccion = Seccion.EVIDENCIAS }) {
                        Text("📄 PDF", color = MaterialTheme.colorScheme.onPrimary)
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                Seccion.entries.filter { it.enBarra }.forEach { item ->
                    NavigationBarItem(
                        selected = seccion == item,
                        onClick = { seccion = item },
                        label = { Text(item.titulo) },
                        icon = {
                            if (item == Seccion.ALERTAS && pendientesAlertas > 0) {
                                BadgedBox(badge = {
                                    Badge(containerColor = if (hayCriticas) Color(0xFFC62828) else Color(0xFF71717A), contentColor = Color.White) {
                                        Text(if (pendientesAlertas > 99) "99+" else "$pendientesAlertas")
                                    }
                                }) { Text(item.icono) }
                            } else {
                                Text(item.icono)
                            }
                        },
                    )
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { ayudaAbierta = true }, text = { Text("Ayuda") }, icon = { Text("?") })
        },
    ) { relleno ->
        Column(Modifier.padding(relleno).fillMaxSize(), verticalArrangement = Arrangement.Top) {
            if (sesion.sinConexion || misPendientes > 0) {
                Surface(color = Color(0xFFFFF4D6), contentColor = Color(0xFF7A4F00), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        buildString {
                            if (sesion.sinConexion) append("Sesión sin conexión. ")
                            if (misPendientes > 0) append("$misPendientes cambio(s) pendiente(s) de sincronizar.")
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            when (seccion) {
                Seccion.CAPTURA -> PantallaCaptura(contenedor)
                Seccion.GESTION -> PantallaGestion(contenedor, sesion)
                Seccion.GRAFICAS -> PantallaGraficas(contenedor)
                Seccion.ALERTAS -> PantallaAlertas(contenedor, alertaResaltada, alCambiarContador = { total, criticas ->
                    pendientesAlertas = total; hayCriticas = criticas
                })
                Seccion.PERFIL -> PantallaPerfil(contenedor, sesion)
                Seccion.EVIDENCIAS -> PantallaEvidencias(contenedor, sesion)
            }
        }
    }
    ofrecerHuella?.let { (correo, clave) ->
        AlertDialog(
            onDismissRequest = { contenedor.huella.marcarPreguntado(correo); ofrecerHuella = null },
            title = { Text("¿Activar inicio con huella?") },
            text = { Text("La próxima vez podrás entrar a SIDII con tu huella, sin escribir la contraseña. Se guarda cifrada en este celular y solo se usa después de confirmar tu huella.") },
            confirmButton = {
                Button(onClick = {
                    contenedor.huella.marcarPreguntado(correo)
                    ofrecerHuella = null
                    actividad?.let { contenedor.huella.activar(it, correo, clave) { error -> avisoHuella = error ?: "Inicio con huella activado." } }
                }) { Text("Activar") }
            },
            dismissButton = { TextButton(onClick = { contenedor.huella.marcarPreguntado(correo); ofrecerHuella = null }) { Text("Ahora no") } },
        )
    }
    avisoHuella?.let { texto ->
        AlertDialog(onDismissRequest = { avisoHuella = null }, text = { Text(texto) }, confirmButton = { TextButton(onClick = { avisoHuella = null }) { Text("Aceptar") } })
    }
    if (ayudaAbierta) {
        PantallaAyuda(
            sesion.correo,
            preguntarIA = { pregunta, previos -> contenedor.repositorio.preguntarIA(pregunta, previos) },
            alIr = { destino -> seccion = destino.aSeccion(); ayudaAbierta = false },
            alCerrar = { ayudaAbierta = false },
        )
    }
}
