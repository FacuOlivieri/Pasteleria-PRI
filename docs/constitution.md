# Constitución — Pasteleria-PRI

Estado: **borrador, pendiente de aprobación**. Cada regla sale de cómo ya está construido el proyecto; las que son propuestas nuevas están marcadas.

## Propósito

E-commerce de una pastelería: catálogo, carrito, checkout con envío de emails y un panel de administración, con interfaz web (Thymeleaf) y API REST sobre los mismos servicios.

## Principios innegociables

1. **Dependencias solo con aprobación.** Nada se agrega al `pom.xml` sin que el usuario lo apruebe. *(Ya está en `CLAUDE.md`.)*
2. **Capas respetadas.** `controller` -&gt; `service` (interfaz `IXxxService` + `XxxService`) -&gt; `repository` -&gt; `entity`. Los controllers nunca tocan un repositorio. La lógica de negocio vive en el servicio.
3. **Las entidades JPA no cruzan el controller.** Todo lo que sale o entra es un `*DTO`, y la conversión entidad &lt;-&gt; DTO está solo en `helpers/Mapper`.
4. **Dos controllers, un servicio.** `controller/rest/` devuelve JSON bajo `/api/pasteleria/...`; `controller/web/` devuelve vistas bajo `/pasteleria/...` y sigue `THYMELEAF-CONVENTIONS.md`. Ambos usan los mismos servicios.
5. **Tests primero (TDD estricto).** Cada tarea empieza con un test en rojo. La suite completa (`./mvnw test`) tiene que estar en verde antes de dar algo por terminado. Servicios con Mockito; controllers con `@SpringBootTest` + MockMvc + H2.
6. **Entrada del usuario nunca se confía.** Todo dato que llega del navegador se valida donde entra (por ejemplo `Validator`, o `safeReturnUrl` contra open redirect). El registro público siempre crea un `CLIENT`; un `ADMIN` solo se crea a propósito.
7. **Un fallo de email no deshace una orden.** Si la orden ya se guardó, un error de correo se registra en el log y no se le devuelve al cliente.
8. **SOLID.** Métodos chicos y con una sola responsabilidad.
9. **La spec manda.** Si algo no está en la spec, no se implementa; si falta una decisión, se pregunta.
10. **Idioma.** Código y comentarios en inglés; textos que ve el usuario final en español. 

## Deuda conocida (no es una regla, es un recordatorio)

- Las contraseñas de los clientes se guardan con hash BCrypt (`PasswordEncoder`) y se verifican con `matches`. Resuelta.
- Marco de seguridad resuelto (specs 002 y 004): Spring Security con `formLogin`, sesión renovada al iniciar sesión, roles CLIENT/ADMIN, rutas cerradas por defecto (`RouteAccess`, web y API) y CSRF en toda escritura de la web y de la API. La API REST usa la misma sesión que la web (sin JWT), con errores 401/403/404/409 en un formato JSON único y propiedad de clientes y órdenes (`ApiOwnership`). Pendientes:
  - La cuenta de administrador de desarrollo con contraseña conocida y el seeder (`DevDataSeeder`) no deben llegar a producción (spec 005).
  - El principal `ClientDTO` no es `Serializable`: riesgo para Spring Session en la spec 005.
  - Un cliente puede recuperar una contraseña olvidada desde la web (spec 010). La API sigue sin permitir cambiarla (el PUT la ignora a propósito), no hay cambio desde un perfil con sesión iniciada y las cuentas ADMIN se cambian a mano en la base.
  - Recuperación de contraseña: no hay límite por IP (el tope por hora acota los correos) y en producción hay que definir `APP_BASE_URL` con `https://`. Falta una spec de límite de frecuencia antes de publicar.
  - Borrar un producto con datos asociados desde el panel web da una página de error 500 (la API da 409). Falta un mensaje en el panel.
  - Las rutas malformadas que rechaza el firewall de Spring Security antes de la cadena (`//api/...`, `;jsessionid` en la ruta, `..%2f`) responden 400 con el JSON estándar de Spring Boot (sin `message`) o con la página HTML de Tomcat, no con el formato único de errores de la API (verificado en la spec 004 contra un servidor real, 2026-12-15). Sin impacto de seguridad. Pendiente en una spec futura si se quiere uniformar.
- Riesgo aceptado (spec 004): la API REST permite crear órdenes sin sesión (invitados), con CSRF pero sin límite de frecuencia. Alguien puede llenar la base de órdenes falsas. Pendiente en una spec futura: limitar por frecuencia (rate limiting), y revisar el endpoint si empieza a verse abuso en producción.
- `email.properties` guarda credenciales de correo dentro de `src/main/resources`. Está en `.gitignore` y no está versionado: tiene que seguir así.

## Cómo se cambia este documento

Una regla nueva o modificada se aprueba primero con el usuario y después se actualiza este archivo y `MEMORY.md`.