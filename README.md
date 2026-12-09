# fixgo-dispatch-matchmaking-service

Microservicio de despacho de FixGo (catálogo 05). Ofrece las urgencias a los profesionales cercanos y avisa cuando nadie las acepta.

- **Requisitos que cubre este MVP:** RF3.5 (ofertas por cercanía en tandas) y RF3.6 (urgencia sin respuesta).
- **Pendiente:** posición en vivo, ruta y tiempo de llegada con Firebase y Google Maps (RF4.10–RF4.12), y la geocodificación inversa (RF2.9).
- **Puerto:** 8087. **Base de datos:** `fixgo_dispatch` (MySQL 8, puerto local 3308).
- **Stack:** Java 17, Spring Boot 4, JPA en modo `validate`, Flyway, OAuth2 Resource Server (JWT de Firebase), springdoc.

## Cómo funciona

1. `work-order-service` registra la urgencia con `POST /api/v1/matchings`. El servicio responde **202** de inmediato (RNF-12).
2. Un temporizador revisa cada 5 s los plazos guardados en la base (RNF-29) y envía la **tanda siguiente**:
   - hasta 5 profesionales verificados y disponibles, de `provider-service`;
   - del más cercano al más lejano, en línea recta y a 15 km como máximo;
   - solo lecturas de GPS con precisión de 15 m o mejor (RNF-08);
   - cada tanda dura 60 s, y a cada profesional se le ofrece la urgencia una sola vez.
3. **El primero que acepta** queda asignado: se llama a `work-order-service` y la oferta se les retira a los demás. Si dos aceptan al mismo tiempo, el bloqueo de fila los atiende en orden y el segundo recibe **409**.
4. Si todos descartan, la tanda siguiente sale sin esperar los 60 s.
5. **RF3.6:** sin aceptación en 10 min, o sin ningún candidato, se avisa a `work-order-service`. La oferta sigue abierta 60 min más y después se cierra.
6. Si la urgencia se cancela o se convierte en programada, `work-order-service` llama a `withdraw`. La llamada es idempotente.

Los valores (5, 60 s, 15 km, 10 min, 60 min) se cambian con variables de entorno: `DISPATCH_BATCH_SIZE`, `DISPATCH_BATCH_DURATION`, `DISPATCH_MAX_DISTANCE_KM`, `DISPATCH_UNANSWERED_AFTER` y `DISPATCH_KEEP_OPEN_AFTER_WARNING`.

## Endpoints

Todas las respuestas usan el envoltorio `ApiResponse` (`success`, `data`, `error`, `meta`). Swagger está en `/swagger-ui.html`.

| Método | Ruta | Rol | Qué hace |
|---|---|---|---|
| POST | `/api/v1/matchings` | SERVICE | Empareja una urgencia. Responde 202, o 200 si ya existía. |
| GET | `/api/v1/matchings/{requestId}` | SERVICE, ADMIN | Muestra el estado del emparejamiento. |
| POST | `/api/v1/matchings/{requestId}/withdraw` | SERVICE | Retira las ofertas abiertas. Responde 204. |
| GET | `/api/v1/offers/mine` | PROVIDER | Lista las ofertas abiertas del profesional, con `batchExpiresAt` para la cuenta regresiva. |
| POST | `/api/v1/offers/{offerId}/accept` | PROVIDER | Acepta la oferta. Responde 409 si alguien ganó antes. |
| POST | `/api/v1/offers/{offerId}/reject` | PROVIDER | Descarta la oferta. |

**Estados del emparejamiento:**
- `SEARCHING`: buscando profesional.
- `ASSIGNED`: un profesional aceptó.
- `UNANSWERED`: se avisó al cliente y la oferta sigue abierta.
- `EXPIRED`: se cerró sin profesional.
- `WITHDRAWN`: la urgencia se canceló o se convirtió.

**Estados de la oferta:** `OFFERED`, `ACCEPTED`, `REJECTED` y `WITHDRAWN`. Son identificadores propuestos (Q-017).

## Reglas garantizadas por la base de datos (BD-05)

- Un solo emparejamiento por urgencia: `UNIQUE (request_id)`.
- Una oferta por profesional y urgencia: `UNIQUE (request_id, provider_id)`.
- Nunca dos ofertas aceptadas para la misma urgencia: la columna generada `accepted_request_id` tiene un `UNIQUE`.
- Solo un emparejamiento `ASSIGNED` tiene profesional asignado: `CHECK`.

## Auditoría (RF7.1, BD-06)

`audit_log` tiene la misma estructura que en los demás servicios y solo admite inserciones.
- **Emparejamientos:** se registra cuando empieza, se retira, se avisa sin respuesta y se cierra (`MATCHING_STARTED`, `MATCHING_WITHDRAWN`, `URGENCY_UNANSWERED`, `MATCHING_EXPIRED`).
- **Tandas y ofertas:** cada tanda enviada (`BATCH_SENT`) y cada oferta aceptada o rechazada (`OFFER_ACCEPTED`, `OFFER_REJECTED`).
- **Seguimiento:** cuándo empieza y cuándo termina (`TRACKING_STARTED`, `TRACKING_ENDED`).
- **Lo que hace el temporizador** queda con rol `SERVICE` y sin usuario.
- **Consulta:** `GET /api/v1/audit?from=&to=&userId=&action=&module=&limit=`, solo para `ADMIN` y `SERVICE` (`auth-service` combina las de todos los servicios). Cada registro indica `service: "dispatch-matchmaking"`.

## Posición en vivo y seguimiento (RF4.10 a RF4.12)

| Método | Ruta | Quién | Para qué |
|---|---|---|---|
| `PUT` | `/api/v1/positions/me` | PROVIDER | Publica su posición `{latitude, longitude, accuracyMeters}` cada 5 s; reemplaza la anterior |
| `DELETE` | `/api/v1/positions/me` | PROVIDER | Deja de publicar; la posición se borra |
| `POST` | `/api/v1/trackings` | SERVICE | work-order-service avisa que la solicitud va en camino |
| `POST` | `/api/v1/trackings/{requestId}/end` | SERVICE | La solicitud dejó de ir en camino |
| `GET` | `/api/v1/trackings/{requestId}` | El cliente de la solicitud (solo mientras va en camino), el profesional asignado y el administrador | Posición, distancia y llegada |

- **Sin historial:** solo se guarda la última posición de cada profesional (RNF-19).
- **Desactualizada:** la respuesta marca `stale` si la última lectura tiene más de 30 s (IU-11).
- **Aproximada:** marca `approximate` si la lectura tiene más de 15 m de error (RNF-08).
- **Distancia y llegada:** sin ruta de Google Maps, `routeSource` es `STRAIGHT_LINE` y `etaSeconds` va en `null`. Es la alternativa de RNF-14. `FakeRouteClient` se reemplaza por el cliente de Maps sin tocar el servicio.
- **Firebase:** la posición está en MySQL mientras se integra Firebase Realtime Database (BD-07), con las mismas reglas.

## Conexión con work-order-service

`WorkOrderRestClient` llama a `fixgo-request-service`:

| Cuándo | Llamada | Respuesta de request-service |
|---|---|---|
| El primer profesional acepta (RF3.5) | `PATCH /api/v1/requests/{id}/status` con `{"status":"ACCEPTED","providerId":…}` | 409 o 404 (la urgencia ya no espera): el profesional recibe `409 REQUEST_NOT_AVAILABLE` y no queda asignado |
| Nadie aceptó o no hubo candidatos (RF3.6) | `POST /api/v1/requests/{id}/unanswered` | 409 o 404: el aviso ya no aplica y no se reintenta |

Cualquier otro error, o no responder en 2 s, cuenta como dependencia no disponible (RNF-12):
- **Al aceptar:** no se guarda nada y el profesional puede volver a intentar.
- **Al avisar:** el temporizador reintenta en la siguiente pasada.

| Variable | Para qué | Si falta |
|---|---|---|
| `WORK_ORDER_BASE_URL` | Dirección de request-service, por ejemplo `http://request-service:8084` | Se usa `FakeWorkOrderClient`, que solo escribe en el log |
| `SERVICE_TOKEN` | JWT con rol `SERVICE` que se envía como `Authorization: Bearer` (provisional, Q-016) | Las llamadas van sin token |
| `CLIENTS_TIMEOUT` | Tiempo máximo por llamada | `2s` |

## Clientes simulados (temporales)

`provider-service` y `notification-service` todavía no tienen API. Mientras tanto se usan implementaciones `Fake*` que solo escriben en el log:
- `FakeProviderDirectory` devuelve 8 profesionales de ejemplo alrededor del centro de Neiva. Uno tiene una lectura imprecisa y otro está a unos 19 km, para comprobar los filtros.

Cada simulación se reemplaza con un cliente REST que implemente la misma interfaz de `clients/`, sin tocar los servicios.

## Ejecutar en local

```bash
cp .env.example .env        # completa las contraseñas
docker compose up --build   # MySQL en el puerto 3308 y el servicio en el 8087
```

Comprueba que el servicio está arriba con `http://localhost:8087/actuator/health`.

## Pruebas

```bash
./mvnw verify   # pruebas unitarias, integración contra MySQL 8 real (Testcontainers) y cobertura con JaCoCo
```

JaCoCo exige al menos un 80 % de líneas cubiertas en todo el servicio y un 90 % en `services`, `policies` y `models`.
