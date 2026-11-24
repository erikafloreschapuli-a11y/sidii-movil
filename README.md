# SIDII para Android (Kotlin)

Aplicación nativa de **SIDII** (Sistema Integral de Información Institucional, UTP) en Kotlin con Jetpack Compose.

- Usa su **propio backend**: el repositorio `sidii-backend` (Kotlin + Ktor + MongoDB), con su propia base de datos.
- Sigue la especificación `ESPECIFICACION_SIDII_KOTLIN.md`.

## Qué incluye

| Función | Estado |
|---|---|
| Inicio de sesión, con inicio sin conexión (PBKDF2, igual que la PWA) | ✅ |
| Crear SUPER ADMIN cuando la base está vacía | ✅ |
| Cargar datos con **semáforo en vivo** por periodo (solo periodos habilitados) | ✅ |
| Gestión de datos: filtro por nivel del semáforo, editar y eliminar | ✅ |
| Gráficas: programado contra realizado, resumen del semáforo e indicadores que requieren atención | ✅ |
| **Alertas** con notificaciones y **botones de acción** (por ejemplo, Aprobar prórroga) que se ejecutan sin abrir la app | ✅ |
| Bandeja de alertas: pendientes e historial, acciones y comentarios | ✅ |
| Perfil: cambiar contraseña, registrar usuarios, gestionar roles y habilitar periodos | ✅ |
| **Sin conexión:** consulta de datos guardados y cola de capturas, ediciones y eliminaciones que se envía sola al reconectar | ✅ |
| Evidencias en PDF y preauditorías | ⏳ Siguiente fase |
| Asistente de ayuda | ⏳ Siguiente fase |
| Push instantáneo con FCM | ⏳ Opcional: requiere Firebase y una ruta nueva en `sidii-backend` |

**Cómo llegan las alertas sin FCM:** un trabajo de WorkManager revisa `GET /api/alertas` cada 15 minutos (el mínimo que permite Android) y al abrir la app. Muestra las alertas nuevas con sus botones. Al tocar un botón, `AccionAlertaReceiver` llama a `POST /api/alertas/{id}/accion` con la sesión guardada; si no hay red, reintenta solo.

## Requisitos

- Android Studio (probado con la versión 2025.3, JDK 21 incluido).
- Android SDK 37 (`compileSdk`). La app funciona desde **Android 8.0** (`minSdk 26`).
- El backend `sidii-backend` corriendo: en tu computadora con `./gradlew run` (puerto 8080), o publicado en Render.

## Cómo correrlo

1. **Abre** la carpeta `SIDII` en Android Studio y espera a que termine la sincronización de Gradle.
2. **Elige el backend** en `gradle.properties`:
   ```properties
   # Emulador con sidii-backend en tu computadora (./gradlew run)
   sidiiApiDebug=http://10.0.2.2:8080/api
   # Versión release: tu backend publicado
   sidiiApiRelease=https://TU-SERVICIO.onrender.com/api
   ```
   - `10.0.2.2` es la dirección de tu computadora vista desde el emulador.
   - En un celular conectado por USB, usa `adb reverse tcp:8080 tcp:8080` y `sidiiApiDebug=http://localhost:8080/api`.
3. **Ejecuta** la app con ▶ (configuración `app`).

Desde la terminal:

```bash
./gradlew testDebugUnitTest
```

```bash
./gradlew assembleDebug
```

```bash
./gradlew assembleDebug -PsidiiApiDebug=http://10.0.2.2:5099/api
```

El APK queda en `app/build/outputs/apk/debug/app-debug.apk`.

## Estructura

```
app/src/main/java/mx/edu/utpuebla/sidii/
├── SidiiApp.kt            Contenedor de dependencias; programa alertas y sincronización según la sesión
├── MainActivity.kt        Entrada; abre Alertas o Gestión cuando se toca una notificación
├── core/
│   ├── Modelos.kt         Modelos de la API (kotlinx.serialization) y catálogo de tipos y subtipos
│   ├── Semaforo.kt        Mismo cálculo que backend/utils/semaforo.js
│   ├── Periodos.kt        Cuatrimestres en la zona horaria de México
│   ├── Seguridad.kt       PBKDF2 (login sin conexión) y cifrado con Android Keystore
│   ├── Sesion.kt          Sesión cifrada y credencial sin conexión
│   ├── ApiClient.kt       OkHttp; errores { msg } y cierre de sesión con 401
│   ├── AlmacenLocal.kt    Caché por usuario y cola sin conexión
│   └── Repositorio.kt     Todas las llamadas a la API, con caché y cola
├── alertas/               Notificaciones, revisión periódica y botones de acción
├── sync/SyncWorker.kt     Envía la cola sin conexión al reconectar
└── ui/                    Pantallas en Compose: login, captura, gestión, gráficas, alertas y perfil
```

## Pruebas

- **Pruebas unitarias** (`app/src/test`), con los **mismos casos que las pruebas del backend**, para que la app y el servidor siempre coincidan:
  - semáforo (niveles y límites exactos, incluido 110 %);
  - periodos (zona horaria de México y cambio de año);
  - verificador PBKDF2;
  - validación del formulario.
- **Prueba en emulador** (Pixel 9 Pro Fold, Android 16), contra `sidii-backend`:
  - inicio de sesión;
  - semáforo en Gestión;
  - llegada de 4 alertas con sus botones;
  - **"Aprobar prórroga" desde la notificación con la app en segundo plano**, confirmado en el servidor.
