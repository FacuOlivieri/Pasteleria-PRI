# MEMORY — Pasteleria-PRI

Estado del proyecto y decisiones. Lo actualiza el coordinador al terminar cada fase SDD.

## Etapa actual
- **SDD recién adoptado (2026-12-11).**
- **Spec 001 `specs/001-hashed-passwords/`** (contraseñas con BCrypt, primer paso hacia Spring Security): **implementada** (T1–T10) y validada RF por RF por el `reviewer` (APROBADO, 2026-12-11). Pendiente solo la verificación manual (ver "Pendiente").
- **Spec 002 `specs/002-spring-security-web/`** (Spring Security web, CSRF, roles, checkout de invitado): **implementada** (T1–T12, rama `feature/spec-002-spring-security-web`) y validada RF por RF por el `reviewer` (APROBADO, 2026-12-14). Verificado a mano por el usuario (2026-12-14): login contra MySQL con el perfil `local`, y crear y editar producto con imagen con CSRF activo (V17). Pendientes el resto de los pasos manuales de `plan.md` y el merge de la rama.
- **Spec 004 `specs/004-api-rest-sesion/`** (API REST con la misma sesión): **implementada** (T1–T12, rama `feature/spec-004-api-rest-sesion`), suite de 526 tests en verde; validada RF por RF por el `reviewer` (APROBADO en la 2.ª ronda, 2026-12-15; la 1.ª encontró y se corrigió HEAD abriendo rutas de ADMIN y una línea nula de pedido que daba 500). Pendientes los pasos manuales de `plan.md` y el merge.
- **Spec 003 `specs/003-listado-pedidos/`** (listado de pedidos del panel: más recientes primero y filtro por estado que se conserva al abrir un pedido): `spec.md`, `plan.md` y `tasks.md` **aprobados** (2026-12-14); **T1–T6 hechas** (rama `feature/spec-003-listado-pedidos`, worktree `.claude/worktrees/spec-003-listado-pedidos`). T7 verificada por HTTP contra la app real (ver `tasks.md`); falta que el usuario mire en un navegador aspecto, teclado y Atrás/recargar. `main` integrada en la rama (2026-12-15, suite de 572 tests en verde; hizo falta que un test del listado ignorara el token CSRF al comparar dos respuestas). Corrida real repetida con CSRF activo (2026-12-15): todo pasa (ver `tasks.md`). Spec **implementada** y validada RF por RF por el `reviewer` (APROBADO, 2026-12-15, 572 tests en verde; RF-1 a RF-16 y RNF-3 pasan; RF-4, RF-8, RNF-1 y RNF-2 solo probados por HTML). Hallazgos menores sin arreglar: falta un test de integración de `?state=a&state=b` (hoy da "inválido" sin 500) y el detalle de un id inexistente lanza `NoSuchElementException` como antes de la spec. T7 confirmada por el usuario en el navegador (2026-12-15, todo bien). Pendiente solo el merge a `main`. Hallazgo: en Thymeleaf `@{...(state=${null})}` renderiza `?state=` vacío y no lo omite; se usa un ternario.
- **Spec 005 `specs/005-cupones/`** (cupones de descuento: porcentaje, fijo y porcentaje con tope; límite total y por cliente; solo clientes con sesión; total nunca ≤ $0; un solo pedido gana el último uso, RF-43): `spec.md` **aprobada** (2026-12-15, RF-1 a RF-46) y `plan.md` **aprobado** (2026-12-15). Una sola spec en dos bloques: A panel (tareas 1-6) y B checkout y pedido (tareas 7-12), con suite, reviewer y commit al cerrar cada uno. Concurrencia: `UPDATE` condicional atómico (usos < límite, activo, no vencido) en la misma transacción que el pedido, más un contador por cliente con bloqueo pesimista. A VERIFICAR en H2: espera de los bloqueos y `PESSIMISTIC_READ`. Próximo paso: `tasks.md`.
- Constitución: `docs/constitution.md` en **borrador**, pendiente de aprobación.
- Agentes SDD en `.claude/agents/` adaptados desde otro proyecto (coordinator, planner, implementer, reviewer). Todavía sin probar en un flujo real.

## Ya construido (sin spec previa)
- Catálogo de productos y tipos, carrito (con cantidades y subtotales) y registro/login de clientes.
- Checkout con orden y pago, y emails de confirmación a la pastelería y al destinatario.
- Panel de administración: productos con subida de imágenes, listado y detalle de órdenes.
- API REST paralela bajo `/api/pasteleria/...`.

## Estado de los tests
- Última corrida de `./mvnw test` (coordinador, 2026-12-15): 526 tests, 0 fallas. En la rama de la spec 003, con `main` integrada (2026-12-15): 572 tests, 0 fallas.

## Decisiones
- Los tests de registro usan contraseñas válidas (ej. `Abcd1234!`) porque `Validator.validateClientRegistration` es obligatoria en `ClientService.save`.
- Un fallo de email se registra en el log y no deshace la orden.
- Las specs van en `specs/NNN-nombre/` y la constitución en `docs/constitution.md`; el viejo `/spec` con `constitution/` y `features/` del `CLAUDE.md` se descartó.
- Código y comentarios en inglés, textos de usuario final en español.
- Seguridad de a poco: la spec 001 solo agrega `spring-security-crypto` (dependencia aprobada). Filter chain, formLogin, CSRF, proteger la API y JWT van en specs futuras.
- Las contraseñas en claro de la base local no se migran: después de la spec 001 se recrea la base local completa.
- API de clientes: error de validación → 400 con los mensajes; email duplicado → 409.
- Spec 002: el principal es `ClientDTO` (`@AuthenticationPrincipal`); permisos en un solo lugar (`RouteAccess`, cerrado por defecto); CSRF activo solo en formularios web, API de admin y API del carrito; sesión de 2 h, HttpOnly y SameSite=Lax; el checkout admite invitados; consola H2 solo en `dev`; logout exento de CSRF.
- Spec 004: API con la misma sesión, CSRF en toda escritura, 401/403/404/409 en JSON único, propiedad con `ApiOwnership`, el PUT de cliente ignora contraseña y rol, borrar con dependencias da 409. Los invitados pueden crear órdenes (riesgo aceptado en la constitución).

## Pendiente
- Aprobar o ajustar `docs/constitution.md`.
- Primera spec: documentar el panel de administración de órdenes, que ya está construido, como spec retroactiva (propuesta).
- Spec 001, verificación manual hecha por el usuario (2026-12-12): base local recreada en XAMPP/MySQL, admin y clientes nuevos guardados con hash. El seeder no re-hashea un admin que ya existe en claro, así que una base vieja hay que recrearla.
- Hoja de ruta aprobada (2026-12-12), una spec por vez:
  0. Higiene de secretos por `/feature`: sacar `application-local.properties` de git (hoy versionado con la contraseña de la DB).
  1. 002: Spring Security web: **hecha** (2026-12-14), falta merge y pasos manuales.
  - 003: listado de pedidos (rama y worktree `feature/spec-003-listado-pedidos`, iniciativa aparte del usuario; renumeración del 2026-12-14).
  2. 004: autorización de la API REST con la misma sesión (sin JWT), 401/403 en JSON y 404 en update (rama `feature/spec-004-api-rest-sesion`).
  - 005: cupones (iniciativa del usuario; renumeración del 2026-12-15, lo que sigue corre un lugar).
  3. 006: producción y escalado (Flyway, Spring Session JDBC, imágenes compartidas, perfil `prod` sin seeder).
  4. 007: arquitectura de pagos con un puerto `IPaymentGateway` y un gateway falso, estados de pago, idempotencia y la cadena `/api/webhooks/**`.
  5. 008: arquitectura de notificaciones con un puerto `INotificationSender`, eventos `@Async` y WhatsApp solo en el log.
  6. 009 y 010, lo último: conexión real con Mercado Pago y con WhatsApp, solo como adaptadores.
- JWT solo si aparece una app móvil. Plan completo en el plan de Claude de la sesión del 2026-12-12.
- Idea para una spec futura: separar `ClientDTO` en uno de entrada (`ClientRegistrationDTO`, con contraseña) y uno de salida (sin el campo). Hoy `passwordDTO` es a la vez entrada y salida y el Mapper lo deja en null al salir (spec 001, T6). Tocaría controllers, plantillas y tests.
- La API REST ya exige sesión, rol y CSRF (spec 004), pero no desplegar antes de cerrar la validación y los pasos manuales de la 004. `ClientDTO` no es `Serializable` (riesgo para Spring Session en la 006). Borrar un producto con dependencias desde el panel web sigue en 500.
- `email.properties` está en `.gitignore` y sin versionar (verificado 2026-12-11).

## Cambios a realizar
- Devolver el uso de un cupón cuando se cancele un pedido. Hoy no existe el estado cancelado; va cuando exista la cancelación (spec 005, Fuera de alcance).
- Migrar los montos de `Double` a `BigDecimal`: afecta precios, subtotales, pagos y cupones. Mientras siga el `Double`, el plan de la 005 define el redondeo del descuento (2 decimales, mitad hacia arriba, RF-35).
