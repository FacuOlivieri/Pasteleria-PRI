# MEMORY — Pasteleria-PRI

Estado del proyecto y decisiones. Lo actualiza el coordinador al terminar cada fase SDD.

## Etapa actual
- **SDD recién adoptado (2026-12-11).**
- **Spec 001 `specs/001-hashed-passwords/`** (contraseñas con BCrypt, primer paso hacia Spring Security): spec, plan y 10 tareas **aprobados** el 2026-12-11. Fase: implementación, empezando por T1.
- Constitución: `docs/constitution.md` en **borrador**, pendiente de aprobación.
- Agentes SDD en `.claude/agents/` adaptados desde otro proyecto (coordinator, planner, implementer, reviewer). Todavía sin probar en un flujo real.

## Ya construido (sin spec previa)
- Catálogo de productos y tipos, carrito (con cantidades y subtotales) y registro/login de clientes.
- Checkout con orden y pago, y emails de confirmación a la pastelería y al destinatario.
- Panel de administración: productos con subida de imágenes, listado y detalle de órdenes.
- API REST paralela bajo `/api/pasteleria/...`.

## Estado de los tests
- Última corrida de `./mvnw test`: 35 tests, 0 fallas.
- El arreglo de `ClientServiceTest` y `ClientControllerIntTest` (datos que cumplan la validación de registro) puede estar sin commitear: revisar `git status`.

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
- Contraseñas en texto plano: en curso con la spec 001.
- `email.properties` está en `.gitignore` y sin versionar (verificado 2026-12-11).
