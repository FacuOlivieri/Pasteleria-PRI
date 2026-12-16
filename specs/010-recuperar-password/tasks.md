# Tareas 010 — Recuperar contraseña olvidada

Estado: aprobado (2026-12-16)

Spec: `spec.md` · Plan: `plan.md`. Una tarea por vez, con los tests primero (en rojo). En todas, «hecho» incluye la suite completa en verde con `./mvnw test`.

[x] **T1. Columnas nuevas en el cliente y versión de credenciales en el DTO.** RF-6, RF-7, RF-12, RF-16
  - `Client` con las 4 columnas y `@DynamicUpdate`; `ClientDTO.credentialsVersionDTO` y `Mapper`.
  - Hecho cuando: `MapperTest` prueba que la versión va de entidad a DTO y no al revés, y que no aparece en el JSON de la API.

[x] **T2. Consultas del enlace en `ClientRepository`.** RF-6, RF-7, RF-11, RF-12, RF-15, RF-20
  - Hecho cuando: `ClientRepositoryResetTest` (H2) prueba los límites exactos de 2 y 30 minutos, que un enlace nuevo reemplaza al anterior, que el segundo uso devuelve 0 filas, que un ADMIN o una cuenta sin rol nunca coinciden y que cambiar la clave sube la versión.

[x] **T3. Piezas auxiliares: `ResetTokens`, `HourlyCap` y `Validator.isValidEmail`.** RF-3, RF-21, RNF-2, RNF-3
  - Hecho cuando: los tests unitarios prueban que dos secretos son distintos y el hash es estable; que el tope corta en el límite, se libera con `release()` y se renueva a la hora; y que se rechazan emails vacíos o sin formato.

[x] **T4. Correos de enlace y de aviso.** RF-4, RF-18, RNF-7
  - Dos métodos en `IEmailService`/`EmailService` y sus plantillas.
  - Hecho cuando: `EmailServiceTest` prueba destinatario, asunto y enlace, y que el aviso no incluye la contraseña.

[x] **T5. Servicio: pedir el enlace.** RF-4, RF-5, RF-6, RF-7, RF-8, RF-21, RNF-4, RNF-5
  - `PasswordResetService.requestReset`, `AsyncConfig` y las dos propiedades nuevas.
  - Hecho cuando: `PasswordResetServiceTest` prueba que se envía al email guardado; que no se envía a desconocidos, ADMIN, sin rol, con menos de 2 minutos ni con el tope alcanzado; que un pedido repetido no gasta cupo; y que un fallo de correo queda en el log sin el secreto.

[x] **T6. Servicio: comprobar y usar el enlace.** RF-11, RF-13, RF-14, RF-15, RF-18, RF-19, RF-20, RNF-1
  - `isLinkValid`, `resetPassword`, y en `ClientService.update` borrar el enlace si cambia el email y agregar `@Transactional`.
  - Hecho cuando: los tests prueban que una clave inválida o distinta no gasta el enlace, que la nueva se guarda con hash, que el cambio se mantiene aunque falle el aviso y que editar el perfil sin cambiar el email conserva el enlace.

[x] **T7. Web: pedir el enlace.** RF-1, RF-2, RF-3, RNF-6
  - Rutas `GET` y `POST /pasteleria/password/forgot`, su plantilla, el acceso en el login y las reglas en `RouteAccess`.
  - Hecho cuando: los tests prueban la misma respuesta con cuenta y sin ella, el error con un email inválido y el rechazo sin token CSRF.

[x] **T8. Web: elegir la contraseña nueva.** RF-9, RF-10, RF-11, RF-13, RF-14, RF-17, RNF-6
  - Rutas `GET` y `POST /pasteleria/password/reset`, su plantilla, el aviso en el login y las reglas en `RouteAccess`.
  - Hecho cuando: los tests prueban que abrir el enlace dos veces no lo gasta, que los enlaces inválidos dan un único mensaje, que tras el cambio se entra con la clave nueva y no con la vieja, que una sesión iniciada se cierra y que un invitado conserva el carrito.

[x] **T9. Cerrar las sesiones abiertas de la cuenta.** RF-16
  - `CredentialsVersionFilter` y su lugar en `SecurityConfig`.
  - Hecho cuando: con dos sesiones reales abiertas, cambiar la clave deja a ambas como invitado en la web y con 401 en la API; las sesiones de otras cuentas siguen abiertas; y un pedido de CSS no consulta la base.

[x] **T10. Prueba real y cierre.** Todos
  - Resultado (2026-12-16): el usuario probó a mano con MySQL y correo real, todo bien salvo que no probó el email en mayúsculas ni el doble envío con sesión iniciada (sin verificar).
  - Hecho cuando: el recorrido manual de la spec funciona con un correo real en el perfil `local` (MySQL), el `reviewer` valida RF por RF, y `CLAUDE.md`, `docs/constitution.md` y `MEMORY.md` quedan al día, con `APP_BASE_URL` anotada como requisito de producción.
