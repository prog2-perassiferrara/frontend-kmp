# PLAN: Inicio, conservación y cierre de sesión

**Referencias:** [SPEC](SPEC.md), [CU-02](../../use-cases/CU-02-iniciar-sesion.md), [CU-03](../../use-cases/CU-03-cerrar-sesion.md), issues #5 y #6.
**Estado:** Implementado y verificado el 2026-11-08. Simplificado el 2026-12-07: estado de sesión como `State` de Compose, sin `Mutex`, `epoch`, control al volver a primer plano ni bloqueo por limpieza fallida.
**Alcance:** login, restauración cifrada, vigencia, logout y rechazo 401. No incluye registro, navegación final ni operaciones de negocio.

## Decisiones

- `SessionManager` es la única fuente de sesión: guarda el token y su vencimiento, lo entrega para cada pedido (`token()`) y cierra la sesión si venció o el backend responde 401 (`expire()`). Publica el estado como `State` de Compose, igual que los ViewModels.
- Todo lo que usa la sesión corre en el hilo principal (`viewModelScope` y `Dispatchers.Main`), por lo que no hace falta un `Mutex`: las corrutinas se turnan en las suspensiones, no corren en paralelo.
- Al cerrar sesión, `App` llama a `reset()` en los ViewModels, que cancela sus operaciones en curso; así una respuesta de la sesión cerrada no publica datos.
- Si `store.clear()` falla, la sesión se retira igual y el login informa `STORAGE_UNAVAILABLE`.
- `JwtExpiry` lee solo `exp`; firma y permisos pertenecen a los backends. El cliente evita enviar un token que ya sabe vencido.
- `KtorAuthApi` aísla `POST /api/authenticate` y mapea 400/401 por estado y `code`; `AuthenticatedApiClient` inyecta el bearer y solo trata el 401 de una API propia como cierre de sesión.
- Las API públicas y protegidas comparten el modelo de error HTTP. Cada operación conserva la interpretación de su estado, código y respuesta exitosa. Login y registro envían JSON sin bearer.
- `AndroidEncryptedSessionStore` usa AES-GCM con clave en Android Keystore, `AtomicFile` y `noBackupFilesDir`; no guarda la contraseña ni usa `SharedPreferences`.
- La UI mantiene `LoginScreen`/`AuthenticatedScreen` con `Content()`, `SessionViewModel` y estado de Compose. No se agrega navegación ni `BottomBar`.
  - **Actualización al cierre (2026-11-09):** el área autenticada incorporó Navigation Compose con `MainScreen`, `AppDestination` y `AppBottomBar`; login y registro permanecen fuera.

## Archivos principales

| Ruta | Responsabilidad |
| --- | --- |
| `shared/src/commonMain/.../session/SessionManager.kt` | Token, vencimiento, estado publicado y limpieza. |
| `shared/src/commonMain/.../session/SessionState.kt`, `SessionError.kt`, `JwtExpiry.kt` | Estado público, errores presentables y lectura de `exp`. |
| `shared/src/commonMain/.../session/data/AuthApi.kt`, `KtorAuthApi.kt`, `SessionStore.kt` | Contrato HTTP, implementación Ktor y almacenamiento. |
| `shared/src/androidMain/.../session/data/AndroidEncryptedSessionStore.kt` | Cifrado y persistencia Android. |
| `shared/src/commonMain/.../network/AuthenticatedApiClient.kt` | Bearer y cierre de sesión ante 401. |
| `shared/src/commonMain/.../ui/session/` | ViewModel, estado, login y área autenticada transitoria. |
| `shared/src/androidMain/.../config/AppContainer.kt` | Cableado por proceso. |

## Validación ejecutada (2026-11-08)

- `./gradlew :shared:testAndroidHostTest` — BUILD SUCCESSFUL. 30 pruebas, 0 fallos: 13 de `SessionManager`, 7 de `AuthenticatedApiClient`, 5 de `KtorAuthApi` y 5 de `SessionViewModel`.
- `./gradlew :shared:connectedAndroidDeviceTest` — BUILD SUCCESSFUL. 3 pruebas del almacenamiento cifrado en el AVD Pixel_10_Pro, Android 17: lectura desde otra instancia con IV nuevo, ciphertext alterado y clave eliminada.
- `./gradlew :androidApp:assembleDebug`, `:androidApp:installDebug` y `:androidApp:lintDebug` — BUILD SUCCESSFUL, sin errores de lint.
- Emulador con Catálogo en `localhost:8080` y Turnos en `localhost:8081`: login real con un usuario ficticio, restauración tras force-stop, logout, reinicio posterior sin sesión y operación offline (restauración y logout). El archivo `no_backup/user-session.bin` (643 bytes) no contenía `eyJ` en claro.
- 401: token válido → 200 en `/api/reservations`; firma alterada → 401 `AUTHENTICATION_REQUIRED`. Una sonda temporal con `AuthenticatedApiClient` contra Turnos produjo `SESSION_REQUIRED` y limpió la sesión; la sonda se eliminó.

## Límites y pendientes

- El 401 no es alcanzable desde la UI actual porque no hay una pantalla protegida; se comprobó con el backend real y una sonda temporal, ya eliminada.
- La navegación posterior al login, la consulta inicial del proceso pendiente y las operaciones de negocio pertenecen a otros CU.
- No se crearon reservas ni holds ni se modificaron datos ajenos. La verificación usó solo un usuario ficticio.
- No se probó hardware físico ni otra plataforma; la evidencia Android es del AVD Pixel_10_Pro (Android 17).
