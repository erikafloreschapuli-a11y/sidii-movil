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
| Push instantáneo con FCM | ⏳ Opcional: requiere Firebase y una ruta nueva en `sidii-backend` |
| **Evidencias en PDF** (botón 📄 PDF): membrete, metas con semáforo, firmas, PDFs adjuntos, vista previa, compartir y guardar; borrador guardado | ✅ |
| **Exportar gráficas** a PDF | ✅ |
| **Asistente de ayuda con IA** (Groq a través del backend); sin internet responde por palabras clave | ✅ |
| **Preauditoría con IA** del PDF de evidencias: hallazgos por gravedad con citas verificadas, recomendaciones y limitaciones (no valida firmas) | ✅ |
| **Inicio con huella**: se ofrece al entrar con contraseña; la credencial se cifra con una llave del Keystore que exige la huella (BiometricPrompt) | ✅ |
| **Firma dibujada** en Evidencias: temporal, se usa solo para el PDF de esa sesión | ✅ |

**Cómo llegan las alertas sin FCM:** un trabajo de WorkManager revisa `GET /api/alertas` cada 15 minutos (el mínimo que permite Android) y al abrir la app. Muestra las alertas nuevas con sus botones. Al tocar un botón, `AccionAlertaReceiver` llama a `POST /api/alertas/{id}/accion` con la sesión guardada; si no hay red, reintenta solo.

## Requisitos

- Android Studio (probado con la versión 2025.3, JDK 21 incluido).
- Android SDK 37 (`compileSdk`). La app funciona desde **Android 8.0** (`minSdk 26`).
- Internet: por defecto la app usa el backend publicado en Render (`https://sidii-backend.onrender.com/api`). No hace falta correr nada más.

## Cómo correrlo

1. **Descarga el proyecto** en Android Studio: **File → New → Project from Version Control**, pega `https://github.com/erikafloreschapuli-a11y/sidii-movil.git` y da clic en **Clone**.
2. **Espera** a que termine la sincronización de Gradle (la primera vez descarga dependencias).
3. **Ejecuta** la app con ▶ (configuración `app`) en un emulador o en un celular conectado. Usa el backend de Render.
   - Si el backend estuvo inactivo, el primer inicio de sesión puede tardar unos 50 segundos.
   - Las cuentas las crea un administrador desde **Perfil → Registrar usuario**.

**Opcional: usar un backend en tu computadora** (repositorio `sidii-backend` con `./gradlew run`). Cambia `sidiiApiDebug` en `gradle.properties`:
- Emulador: `http://10.0.2.2:8080/api` (`10.0.2.2` es tu computadora vista desde el emulador).
- Celular por USB: `adb reverse tcp:8080 tcp:8080` y `http://localhost:8080/api`.

Desde la terminal:

```bash
./gradlew testDebugUnitTest
```

```bash
./gradlew assembleDebug
```

```bash
./gradlew assembleDebug -PsidiiApiDebug=http://10.0.2.2:8080/api
```

El APK queda en `app/build/outputs/apk/debug/app-debug.apk`.

## APK firmado para instalar en celulares (sin Play Store)

La versión release se firma con tu llave y se optimiza con R8 (reglas en `app/proguard-rules.pro`).

1. **Llave de firma:** guárdala fuera del proyecto (por ejemplo `Documentos\SIDII-firma\sidii-upload.jks`) y haz una copia de respaldo; sin ella no podrás publicar actualizaciones.
2. **`keystore.properties`** en la raíz del proyecto (está en `.gitignore`, nunca se sube):

   ```properties
   storeFile=C:/ruta/a/sidii-upload.jks
   storePassword=...
   keyAlias=sidii
   keyPassword=...
   ```

3. **URL del backend:** en `gradle.properties`, pon `sidiiApiRelease=https://TU-SERVICIO.onrender.com/api` (siempre HTTPS).
4. **Compilar:**

   ```bash
   ./gradlew assembleRelease
   ```

   El APK queda en `app/build/outputs/apk/release/app-release.apk`.
5. **Distribuirlo:** súbelo a *Releases* de GitHub (o compártelo por Drive). En el celular, ábrelo y permite "instalar apps desconocidas" para el navegador o el gestor de archivos.

Para probar la versión release contra un backend local (solo pruebas, nunca para distribuir):

```bash
./gradlew assembleRelease -PsidiiApiRelease=http://10.0.2.2:8080/api -PsidiiReleasePermiteHttp=true
```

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
