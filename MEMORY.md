# MEMORY — Pasteleria-PRI

Estado del proyecto y decisiones. Lo actualiza el coordinador al terminar cada fase SDD.

## Etapa actual
- **SDD recién adoptado (2026-12-11).**
- **Spec 001 `specs/001-hashed-passwords/`** (contraseñas con BCrypt, primer paso hacia Spring Security): **implementada** (T1–T10) y validada RF por RF por el `reviewer` (APROBADO, 2026-12-11). Pendiente solo la verificación manual (ver "Pendiente").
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
- Spec 001, verificación manual pendiente: recrear TODA la base local, arrancar con perfil `local`, entrar como admin (`pastelera@pasteleriapri.com`) y comprobar que el formulario de registro vuelve con la contraseña vacía tras un error. El seeder no re-hashea un admin que ya existe en claro.
- Specs futuras sobre seguridad: Spring Security completo, proteger la API REST, 404 al actualizar un id inexistente (hoy 500), que el admin de desarrollo no llegue a producción.
- Idea para una spec futura: separar `ClientDTO` en uno de entrada (`ClientRegistrationDTO`, con contraseña) y uno de salida (sin el campo). Hoy `passwordDTO` es a la vez entrada y salida y el Mapper lo deja en null al salir (spec 001, T6). Tocaría controllers, plantillas y tests.
- `email.properties` está en `.gitignore` y sin versionar (verificado 2026-12-11).
