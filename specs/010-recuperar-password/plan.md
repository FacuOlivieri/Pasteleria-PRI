# Plan 010 — Recuperar contraseña olvidada

Estado: aprobado

Spec: `spec.md` (aprobada el 2026-12-16). No agrega dependencias.

## Antes de implementar

`EmailConfig` exige `src/main/resources/email.properties` (ignorado por git). Se copió el 2026-12-16 y la suite pasa: 572 tests, 0 fallas. Falta comprobar que esas credenciales envían correos de verdad (prueba manual).

## Archivos y responsabilidades

Rutas relativas a `src/main/java/com/pasteleriaPri/Pasteleria/` salvo indicación.

| Archivo | Cambio | RF |
|---|---|---|
| `entity/Client` | 4 columnas que admiten null: `resetTokenHash`, `resetExpiresAt`, `resetRequestedAt`, `credentialsVersion`; y `@DynamicUpdate` | 6, 7, 12, 16 |
| `repository/ClientRepository` | `issueResetToken`, `consumeResetToken` (un `UPDATE` condicional cada uno), `findByResetTokenHash`, `findCredentialsVersion` | 6, 7, 11, 12, 15, 16 |
| `helpers/ResetTokens` (nuevo) | Generar el secreto y calcular su hash | RNF-2, RNF-3 |
| `helpers/Validator` | `isValidEmail` | 3 |
| `helpers/HourlyCap` (nuevo) | Contador por hora con `tryAcquire(now)` y `release()` | 21 |
| `service/IPasswordResetService`, `PasswordResetService` (nuevos) | Pedir, comprobar y usar el enlace | 4–8, 11–15, 18, 19, 21 |
| `service/IEmailService`, `EmailService` | Correo con el enlace y correo de aviso | 4, 18 |
| `config/EmailConfig` | Timeouts de SMTP (conexión 5 s, lectura y escritura 10 s), para que un servidor de correo colgado no deje la pantalla cargando | 19 |
| `service/ClientService` | `update`: si cambia el email, borra el enlace pendiente; `@Transactional`, para que `@DynamicUpdate` proteja la contraseña aunque se desactive `open-in-view`; método para leer la versión de credenciales | 16, 20 |
| `dto/ClientDTO`, `helpers/Mapper` | `credentialsVersionDTO` con `@JsonIgnore`, solo entidad → DTO | 16 |
| `controller/web/PasswordResetWebController` (nuevo) | Las 4 rutas | 2, 3, 9, 11, 17 |
| `controller/web/LoginWebController` | Aviso de éxito con `?passwordChanged` | 17 |
| `config/CredentialsVersionFilter` (nuevo), `SecurityConfig` | Cerrar sesiones viejas | 16 |
| `config/RouteAccess` | GET y POST de las dos rutas nuevas, públicas | 1–3, 9 |
| `config/AsyncConfig` (nuevo) | `@EnableAsync` | RNF-5 |
| `resources/templates/client/forgot-password.html`, `reset-password.html` (nuevos) | Formularios | 2, 3, 9, 11, 13, 14 |
| `resources/templates/client/login.html` | Enlace «¿Olvidaste tu contraseña?» | 1 |
| `resources/templates/email/password-reset.html`, `password-changed.html` (nuevos) | Correos | 4, 18, RNF-7 |
| `resources/application.properties` | `app.base-url=http://localhost:8080`, `app.password-reset.max-emails-per-hour=10` | 21, RNF-4 |

## Interfaz

| Método y ruta | Entrada | Resultado |
|---|---|---|
| `GET /pasteleria/password/forgot` | — | Formulario de email |
| `POST /pasteleria/password/forgot` | `emailDTO` | Email mal formado: el formulario con error. Si no: redirige al GET con el mensaje neutro |
| `GET /pasteleria/password/reset` | `token` (opcional) | Formulario de contraseña nueva, o «enlace no válido». Responde con `Referrer-Policy: no-referrer` |
| `POST /pasteleria/password/reset` | `token`, `passwordDTO`, `confirmPasswordDTO` | Éxito: si había una sesión iniciada la cierra, y redirige a `/pasteleria/login?passwordChanged`. Contraseña inválida: el formulario con error. Enlace inválido: «enlace no válido» |

```java
public interface IPasswordResetService {
    void requestReset(String email);                                        // @Async
    boolean isLinkValid(String token);
    boolean resetPassword(String token, String password, String confirm);   // false = invalid link
}                                                                           // bad password -> InvalidClientDataException
```

## Funciones puras

- `ResetTokens.newToken()`: 32 bytes de `SecureRandom` en Base64 para URL (no es pura por el azar, pero no depende de nada externo).
- `ResetTokens.hash(token)`: SHA-256 en hexadecimal.
- `Validator.isValidEmail(email)`: algo, `@`, algo, sin espacios. No es más estricto que el registro a propósito.

La fecha actual entra como parámetro en las consultas (`now`), así los límites de 2 y 30 minutos se prueban sin esperar.

## Algoritmo

```
requestReset(email):                        # corre en otro hilo
    client = findByEmail(email) ; si no hay -> fin
    si client.rol != CLIENT -> fin
    si no cap.tryAcquire(now) -> log de aviso, fin      # antes del UPDATE: no pisa el enlace anterior
    token = newToken()
    filas = UPDATE client SET hash=hash(token), vence=now+30m, pedido=now
            WHERE id=client.id AND rol=CLIENT AND (pedido IS NULL OR pedido <= now-2m)
    si filas == 0 -> cap.release(), fin     # pidió hace poco: no gasta cupo
    enviar(client.email, baseUrl + "/pasteleria/password/reset?token=" + token)
    si falla -> log (sin el token)

isLinkValid(token):
    token no vacío Y existe un cliente CLIENT con hash(token) Y vence > now

resetPassword(token, pass, confirm):
    si no isLinkValid(token) -> false
    validar pass (Validator.passwordError) y que pass == confirm   # no toca el enlace
    client = findByResetTokenHash(hash(token))
    filas = UPDATE client SET password=encode(pass), hash=NULL, vence=NULL,
                              credentialsVersion = coalesce(credentialsVersion,0)+1
            WHERE id=client.id AND hash=hash(token) AND vence > now AND rol=CLIENT
    si filas == 0 -> false                  # otro pedido simultáneo ganó
    enviar aviso a client.email ; si falla -> log
    true

CredentialsVersionFilter (en cada pedido, salvo /css, /js, /images, /uploads y /favicon.ico):
    si el usuario es un ClientDTO:
        actual = findCredentialsVersion(id)          # vacío si la cuenta no existe
        si actual existe Y actual != (version del DTO o 0):
            invalidar la sesión y limpiar el contexto
    seguir la cadena                                  # queda como invitado
```

El filtro va justo después de `SecurityContextHolderFilter`, antes de los filtros de login y de CSRF.

**Regla de seguridad:** el correo se manda siempre al email **guardado** en la cuenta, nunca al que escribió la persona. La base puede considerar iguales dos textos distintos (mayúsculas, acentos), y mandar al texto escrito permitiría robar la cuenta.

## Decisiones

| Decisión | Por qué | Descartado |
|---|---|---|
| 4 columnas en `Client` | La spec permite un solo enlace vivo por cuenta: pedir otro lo pisa (RF-7) y borrar la cuenta lo borra (RF-20), sin código extra | Tabla `password_reset_token`: solo hace falta con historial o varios enlaces |
| `UPDATE` condicional | La base comprueba y escribe en un solo paso: dos pedidos a la vez no pueden ganar los dos (RF-6, RF-15) | Leer, comprobar en Java y guardar: deja una ventana entre lectura y escritura |
| `@DynamicUpdate` en `Client` | Hoy guardar el perfil reescribe todas las columnas; a la vez que un cambio de clave podría restaurar la vieja | Bloqueos de fila |
| SHA-256 para el secreto | El secreto es azar de 256 bits, no se puede adivinar; y hay que poder buscarlo por su hash | BCrypt: genera un hash distinto cada vez, no sirve para buscar |
| `requestReset` entero con `@Async` | La respuesta tarda lo mismo exista o no la cuenta (RNF-5) | Hacer asíncrono solo el envío: la escritura en la base seguiría delatando algo |
| Número de versión de credenciales + filtro | Dos piezas, funciona con varios servidores (spec 005). Cuesta una consulta por clave primaria por página o llamada a la API con sesión; los archivos estáticos se excluyen porque son públicos | `SessionRegistry`: vive en la memoria de un servidor, necesita `HttpSessionEventPublisher` y depende de `equals`/`hashCode` del `ClientDTO` |
| `app.base-url` configurable | El dominio no sale del encabezado `Host`, que el atacante controla (RNF-4). En producción se define con `APP_BASE_URL` | Armar la URL desde el pedido |
| Contador en memoria para el tope | Simple y sin consultas. Cuenta por hora de reloj (decidido con el usuario el 2026-12-16). Se reinicia con la app y cuenta por servidor: revisar en la spec 005 si hay más de uno | Contar en la base por `resetRequestedAt`: cada cuenta contaría una sola vez aunque pida varios |
| Cerrar la sesión del navegador al cambiar la clave, solo si había una iniciada | Así siempre se llega al login con el aviso (RF-17), y un invitado no pierde el carrito, que vive en la sesión | Dejarla: con otra cuenta abierta, el login redirige al inicio y el aviso se pierde |

La base local (`ddl-auto=update`) crea las columnas sola. Producción todavía no tiene configuración de base (spec 005).

## Estrategia de tests

TDD con `./mvnw test`. Todos los tests nuevos de integración reemplazan `IEmailService` o `JavaMailSender` por un mock (no mandan correos) y los que dependen del envío usan un ejecutor síncrono (`support/SyncAsyncConfig`, un `AsyncConfigurer`).

| Test | Tipo | Cubre |
|---|---|---|
| `ResetTokensTest`, `ValidatorTest`, `HourlyCapTest` | unitario | RF-3, RF-21, RNF-3 |
| `PasswordResetServiceTest` | Mockito | RF-4, 5, 7, 8, 13, 14, 18, 19, 21; RNF-1, 2, 4 |
| `ClientRepositoryResetTest` | H2 | RF-6, 11, 12, 15 (el segundo uso devuelve 0), 20 (rol) |
| `ClientServiceTest` | Mockito | RF-20 (cambio de email) |
| `EmailServiceTest` | mock del servidor de correo | RF-4, 18 (sin contraseña) |
| `PasswordResetWebControllerIntTest` | MockMvc | RF-1, 2, 3, 9, 10, 11, 17; RNF-6 |
| `CredentialsVersionFilterIntTest` | login real en MockMvc | RF-16 (web y API); los estáticos no consultan la base |
| `RouteAccessTest` | unitario | las 4 rutas públicas |

Sin test automático: RNF-5 (se cumple por diseño) y RNF-7 (revisión manual). Manual: el recorrido completo con un correo real.

## Riesgos

- En una sesión recién cerrada por el filtro, el primer envío de un formulario público (carrito, contacto) falla por CSRF y funciona al recargar.
- No hay límite por IP: el tope por hora acota los correos, pero la cola de pedidos en segundo plano no tiene tope. Va en una spec aparte, antes de publicar.
- Si la app se detiene con un correo en cola, se pierde; la persona pide otro a los 2 minutos.
