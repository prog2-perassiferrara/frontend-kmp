# PLAN: Iniciar una reserva

**SPEC de referencia:** [SPEC.md](SPEC.md) (implementada y verificada con pruebas; prueba de integración real el 2026-11-09).
**CU e issue:** [CU-06](../../use-cases/CU-06-iniciar-reserva.md); issue #9.
**Estado:** Implementado y verificado el 2026-11-08; simplificado el 2026-11-08; prueba real el 2026-11-09.
**Alcance:** envío idempotente del inicio, interpretación de rechazos e incertidumbre y presentación del proceso; sin teléfono ni cancelación.

## Contexto técnico verificado

| Componente o contrato | Ruta verificada | Uso previsto |
| --- | --- | --- |
| `ReservationController.start` | `backend-turnos/.../reservation/infrastructure/web/controller` | `POST /api/reservation-processes`; `202` nuevo, `200` repetición propia. |
| `StartReservationUseCaseImpl` | `.../application/usecases` | `requestId` idempotente, un pendiente por usuario, replay sin repetir efectos, cierre incierto con `processId`. |
| `ReservationProblemHandler` | `.../infrastructure/web` | `code`, `processId` y `recheckAt`; `400/409/503/500` sin cuerpos internos. |
| `ReservationProcessResponse` | `.../web/dto` | `processId`, selección, `state`, `expiresAt`, `reasonCode`, `requiredField`, `canSubmitPhone`. |
| `AuthenticatedApiClient` | `shared/.../network` | Bearer de usuario, descarte de respuestas tardías y cierre ante `401`. Se agrega `post`. |
| `AvailabilityUiState` | `shared/.../ui/availability` | Profesional, fecha y horario marcado que alimentan el inicio. |

**Contrato de inicio:** cuerpo `{requestId, professionalId, date, startTime}`; el `requestId` es el UUID local y coincide con el `processId`. `ACTIVE_RESERVATION_PROCESS`, `SLOT_NOT_AVAILABLE`, `HOLD_EXPIRED`, `CONFIRMATION_REJECTED`, `HOLD_CREATION_UNCERTAIN` y `CONFIRMATION_UNCERTAIN` pueden incluir `processId`. Un `503` no afirma rollback.

## Solución

1. `AuthenticatedApiClient.post` replica las garantías del `get`: bearer, `ApiResponse` sin cuerpo imprimible y `401` que cierra la sesión. Un fallo de transporte se traduce en `SessionException(UNAVAILABLE)`.
2. `ReservationsApi`/`KtorReservationsApi` encapsulan inicio, consulta y pendiente. `start` devuelve directamente el `ReservationProcess`; KMP no crea holds ni reproduce la máquina de estados de Turnos.
3. `ReservationException` clasifica en `REJECTED`, `NOT_FOUND` o `UNCERTAIN` y conserva un mensaje presentable y el `processId` opcional. El mapeo de `code` queda en el cliente HTTP, que conoce el contrato.
4. `ReservationUiState` conserva el pedido completo de inicio mientras se envía o si queda incierto. Disponibilidad muestra progreso, errores y el botón de reintento.
5. `ReservationViewModel.start` genera el UUID una vez. `retryStart` reenvía el mismo POST y deja a Turnos reconocer el intento.
6. Un conflicto con otro pendiente remite a Cuenta.
7. `ProcessScreen` presenta el proceso que Turnos devolvió. El teléfono y su seguimiento pertenecen a CU-07 y CU-08.

**Navegación**. `MainScreen` abre Reserva tras recibir el proceso y solo si Disponibilidad sigue siendo el destino actual. «Volver» y Atrás usan el destino anterior.

**Invalidación:** cada operación cancela el job anterior; `reset()` cancela el job y descarta el estado. Las pruebas cubren una respuesta tardía tras `reset` y una respuesta de una operación anterior. No se mantiene un token adicional.

**Concurrencia de UI**. El ViewModel bloquea otro inicio mientras espera una respuesta o conserva un intento incierto. Turnos decide si existe otro pendiente, si el horario sigue disponible y si el inicio ya se registró con la misma clave. Una vista anterior del proceso no bloquea otro inicio.

## Componentes afectados

| Componente o ruta | Acción | Responsabilidad | Requisito |
| --- | --- | --- | --- |
| `network/AuthenticatedApiClient.kt` | Modificar | `post` autenticado con las garantías existentes. | RF-01 |
| `reservation/ReservationFailure.kt` | Crear | Clasificación del fallo y excepción presentable. | RF-05–RF-08 |
| `reservation/data/ReservationsApi.kt` | Crear | Modelos del proceso y contratos de inicio, consulta y pendiente. | RF-01, RF-03, RF-04 |
| `reservation/data/KtorReservationsApi.kt` | Crear | HTTP, cuerpo, estados y lectura de `code`/`processId`. | RF-01–RF-08 |
| `ui/reservation/ReservationUiState.kt` | Crear | Proceso, estado del inicio, selección, mensaje y banner. | RF-02–RF-09 |
| `ui/reservation/ReservationViewModel.kt` | Crear | Inicio, verificación, reintento, descubrimiento y descarte. | RF-02–RF-09 |
| `ui/reservation/ProcessScreen.kt` | Crear | Presentación del proceso y acciones permitidas. | RF-03, RF-05–RF-10 |
| `ui/availability/AvailabilityScreen.kt` | Modificar | Acción “Solicitar reserva” y aviso de bloqueo. | RF-01, RF-02 |
| `App.kt`, `MainActivity.kt`, `AppContainer.kt` | Modificar | Visibilidad del proceso, banner y cableado. | RF-09 |

## Datos y contratos

- **Entrada:** `requestId` UUID, `professionalId` positivo, `date` ISO y `startTime` `HH:mm[:ss]`; el horario proviene de la lista de CU-05.
- **Salida:** proceso con `processId`, selección, `state`, `expiresAt`, `reasonCode`, `requiredField`, `canSubmitPhone` y nombres históricos opcionales.
- **Persistencia:** ninguna. El `requestId` y el proceso viven en el ViewModel; reabrir el proceso Android se resuelve con `GET /api/reservations`.
- **Errores leídos por HTTP y `code`**, nunca por `detail`.

## Estado, operaciones y errores

- `start` crea el pedido y `retryStart` reutiliza el pedido incierto. Un rechazo conocido libera el inicio.
- `refresh` consulta únicamente procesos que Turnos ya informó.
- Un fallo de `refresh` conserva el último proceso y muestra el mensaje.
- Una respuesta tardía se descarta porque `reset()`/una operación nueva cancela el job anterior.
- `dismiss` descarta la vista de un proceso final y conserva el intento incierto si lo hay.

## Dependencias y configuración

No se agregan dependencias ni configuración. Se reutilizan Ktor, kotlinx.serialization, Compose Material 1, `TURNOS_BASE_URL` y el cliente autenticado.

## Estrategia de validación

| Criterio | Método | Evidencia |
| --- | --- | --- |
| CA-01 | `KtorReservationsApiTest` | Método, ruta, bearer y cuerpo exactos. |
| CA-02 | `ReservationViewModelTest` | Dos `start` durante el envío producen una sola llamada. |
| CA-03 | `KtorReservationsApiTest`, `ReservationViewModelTest` | `202/200` y fases presentadas sin confirmación implícita. |
| CA-04 | `KtorReservationsApiTest`, `ReservationViewModelTest` | `requestId` igual al `processId`; reintento con la misma clave. |
| CA-05 | `KtorReservationsApiTest`, `ReservationViewModelTest` | `400/409` mapeados y sin segundo POST. |
| CA-06 | `ReservationViewModelTest` | Otro pendiente se remite a Cuenta sin leerlo automáticamente. |
| CA-07 | `KtorReservationsApiTest`, `ReservationViewModelTest` | `503`, `5xx` y transporte producen `UNCERTAIN`. |
| CA-08 | `ReservationViewModelTest` | Mismo cuerpo y UUID al reintentar. El ViewModel pide abrir Reserva después de recibir el proceso. |
| CA-09 | `ReservationViewModelTest`; emulador | Salir conserva el pendiente. El regreso entre destinos se comprueba en Android. |
| CA-10 | `ReservationViewModelTest`; emulador | `requiredField`/`canSubmitPhone` solo se anuncian. |

**Comandos:** `./gradlew :shared:testAndroidHostTest`, `./gradlew :androidApp:assembleDebug :androidApp:lintDebug`, `./gradlew :androidApp:installDebug`.

**Limitaciones previstas:** la prueba real del 2026-11-09 creó un proceso con hold y fase `WAITING_FOR_PHONE`, sin confirmar. No se capturó el código HTTP del `POST`; no se envió teléfono ni se canceló. Los rechazos y la incertidumbre se cubren con pruebas de contrato y proveedores ficticios.

## Orden de implementación

1. `post`, contrato HTTP, modelos y errores con pruebas.
2. ViewModel de inicio, verificación, reintento y descubrimiento con pruebas.
3. Pantalla, botón de disponibilidad, banner y cableado.
4. Pruebas, build, lint y recorrido de solo lectura.

## Riesgos y decisiones pendientes

- **Riesgo**. Un `503` no acredita si se registró el inicio. El reintento manual puede iniciar la reserva si el primer POST no llegó a registrarse. Mantiene el mismo UUID y el mismo cuerpo.
- **Decisiones pendientes:** ninguna de comportamiento. El envío de teléfono y la cancelación pertenecen a CU-07 y CU-10.
