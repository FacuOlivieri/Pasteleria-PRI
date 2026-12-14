# MEMORY — Pasteleria-PRI

Estado del proyecto y decisiones. Lo actualiza el coordinador al terminar cada fase SDD.

## Etapa actual
- **SDD recién adoptado (2026-12-11).**
- **Spec 001 `specs/001-hashed-passwords/`** (contraseñas con BCrypt, primer paso hacia Spring Security): **implementada** (T1–T10) y validada RF por RF por el `reviewer` (APROBADO, 2026-12-11). Pendiente solo la verificación manual (ver "Pendiente").
- **Spec 003 `specs/003-listado-pedidos/`** (listado de pedidos del panel: más recientes primero y filtro por estado): `spec.md` **aprobada** (2026-12-14) `plan.md` **aprobado** (sin dependencias nuevas) y `tasks.md` **aprobado** (7 tareas, T1–T7; T7 es revisión manual del usuario; el usuario decidió no partir T3). **T1 a T6 hechas, falta solo T7 (revisión manual del usuario)**; los redirects de cambio de estado y notificar conservan el filtro (`AdminOrderStateFilterRedirectIntTest`, clase aparte por el `@MockitoBean`; suite 301 tests, 0 fallas). Detalle de T1 a T5: (2026-12-14: `OrderStateFilter`; `findNewestFirst` y `count`; listado ordenado con `<nav>` de filtro; mensajes de lista vacía y aviso de estado inexistente; el filtro viaja al detalle por "Ver", "Volver a pedidos" y un campo oculto en los dos formularios; `AdminOrderListIntTest`; suite 293 tests, 0 fallas). El `Sort` por `orderDate`/`idOrder` ya se verificó contra H2. Hallazgo: en Thymeleaf `@{...(state=${null})}` renderiza `?state=` vacío, no lo omite; se usa un ternario. T7 verificada por HTTP contra la app real (ver `tasks.md`); falta que el usuario mire en un navegador aspecto, teclado y Atrás/recargar. Nota para el merge: en esta rama el CSRF sigue desactivado (`SecurityConfig`, lo enciende una tarea posterior de la spec 002); los formularios nuevos usan `th:action`, que agrega el token solo. Próximo paso: validar RF por RF con `/sdd-validate`. `spec.md` redactado (2026-12-14) en el worktree `.claude/worktrees/spec-003-listado-pedidos`, rama `feature/spec-003-listado-pedidos`, con base en la rama de la spec 002. Decidido con el usuario (2026-12-14): el filtro se conserva en el recorrido listado → detalle → cambio de estado → "Volver a pedidos", y un estado inválido en el listado muestra un aviso. Pendiente: aprobación y 1 duda abierta (numeración vs. hoja de ruta); luego `plan.md` y `tasks.md`.
- Constitución: `docs/constitution.md` en **borrador**, pendiente de aprobación.
- Agentes SDD en `.claude/agents/` adaptados desde otro proyecto (coordinator, planner, implementer, reviewer). Todavía sin probar en un flujo real.

## Ya construido (sin spec previa)
- Catálogo de productos y tipos, carrito (con cantidades y subtotales) y registro/login de clientes.
- Checkout con orden y pago, y emails de confirmación a la pastelería y al destinatario.
- Panel de administración: productos con subida de imágenes, listado y detalle de órdenes.
- API REST paralela bajo `/api/pasteleria/...`.

## Estado de los tests
- Última corrida de `./mvnw test` (reviewer, 2026-12-11): 92 tests, 0 fallas.

## Decisiones
- Los tests de registro usan contraseñas válidas (ej. `Abcd1234!`) porque `Validator.validateClientRegistration` es obligatoria en `ClientService.save`.
- Un fallo de email se registra en el log y no deshace la orden.
- Las specs van en `specs/NNN-nombre/` y la constitución en `docs/constitution.md`; el viejo `/spec` con `constitution/` y `features/` del `CLAUDE.md` se descartó.
- Código y comentarios en inglés, textos de usuario final en español.
- Seguridad de a poco: la spec 001 solo agrega `spring-security-crypto` (dependencia aprobada). Filter chain, formLogin, CSRF, proteger la API y JWT van en specs futuras.
- Las contraseñas en claro de la base local no se migran: después de la spec 001 se recrea la base local completa.
- API de clientes: error de validación → 400 con los mensajes; email duplicado → 409.

## Pendiente
- Aprobar o ajustar `docs/constitution.md`.
- Primera spec: documentar el panel de administración de órdenes, que ya está construido, como spec retroactiva (propuesta).
- Spec 001, verificación manual hecha por el usuario (2026-12-12): base local recreada en XAMPP/MySQL, admin y clientes nuevos guardados con hash. El seeder no re-hashea un admin que ya existe en claro, así que una base vieja hay que recrearla.
- Hoja de ruta aprobada (2026-12-12), una spec por vez:
  0. Higiene de secretos por `/feature`: sacar `application-local.properties` de git (hoy versionado con la contraseña de la DB).
  1. 002: Spring Security web (`formLogin`, sesión, CSRF, roles; reemplaza `AdminInterceptor` y `loggedClient`).
  2. 003: autorización de la API REST con la misma sesión (sin JWT), 401/403 en JSON y 404 en update.
  3. 004: producción y escalado (Flyway, Spring Session JDBC, imágenes compartidas, perfil `prod` sin seeder).
  4. 005: arquitectura de pagos con un puerto `IPaymentGateway` y un gateway falso, estados de pago, idempotencia y la cadena `/api/webhooks/**`.
  5. 006: arquitectura de notificaciones con un puerto `INotificationSender`, eventos `@Async` y WhatsApp solo en el log.
  6. 007 y 008, lo último: conexión real con Mercado Pago y con WhatsApp, solo como adaptadores.
- JWT solo si aparece una app móvil. Plan completo en el plan de Claude de la sesión del 2026-12-12.
- Idea para una spec futura: separar `ClientDTO` en uno de entrada (`ClientRegistrationDTO`, con contraseña) y uno de salida (sin el campo). Hoy `passwordDTO` es a la vez entrada y salida y el Mapper lo deja en null al salir (spec 001, T6). Tocaría controllers, plantillas y tests.
- `email.properties` está en `.gitignore` y sin versionar (verificado 2026-12-11).
