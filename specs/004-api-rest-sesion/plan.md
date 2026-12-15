# Plan 004 — Seguridad de la API REST con la misma sesión

Spec: `specs/004-api-rest-sesion/spec.md` (aprobada, 32 RF, 5 RNF, sin dudas abiertas). Modelo de formato: `specs/002-spring-security-web/plan.md`.

## Dependencias

**Ninguna nueva.** Se usa lo ya aprobado en la 002 (`spring-boot-starter-security`, `spring-boot-starter-security-test`) y el Jackson 3 que trae Boot (`tools.jackson.databind.ObjectMapper`, ya inyectado en los tests). `pom.xml` no se toca. Si una verificación Vn obligara a una dependencia, se para y se pide aprobación (constitución #1).

## Hallazgos de la lectura del código (cambian el plan respecto a lo que la spec da por supuesto)

1. **Un advice acotado no ve los errores "sin handler".** `@RestControllerAdvice` con selector (`annotations`/`basePackages`) solo se aplica cuando hay un controller identificado. El 405 y el 415 de ruta, y el 404 de ruta inexistente (`NoResourceFoundException`), ocurren *antes* de elegir controller (o con el manejador de recursos estáticos). Con un advice acotado esos tres terminarían en `sendError` -> `/error` de Boot, con otro formato y sin poder probarse con MockMvc. Hace falta una pieza aparte para ellos (decisión 4). Marcado como **V5**: si la verificación lo desmiente, esa pieza sobra.
2. **El token CSRF por defecto de Security 7 es "enmascarado" (`XorCsrfTokenRequestAttributeHandler`).** Cada petición muestra un valor distinto del mismo token. Decisión del usuario: **se mantiene** ese manejador (decisión 7, **V1**). RF-24 ya no pide un valor estable, solo que el valor entregado sea aceptado en la cabecera; la web no cambia.
3. **Borrar un cliente con órdenes hoy NO da 500: borra sus órdenes.** `Client.orders` tiene `cascade = ALL`, así que `delete(client)` elimina las órdenes (y sus pagos) en silencio. RF-31 pide 409 y no borrar nada: no se puede "capturar el error de la base", hay que comprobar antes (decisión 11). Para producto, tipo y caja sí hoy salta la clave foránea (500).
4. **Rol nulo hoy se vuelve CLIENT al iniciar sesión** (`ClientAuthenticationProvider.authorityOf`, decisión 3 de la 002). RF-13 pide lo contrario para la API (403). Hay que cambiar el provider para que una cuenta sin rol quede autenticada **sin autoridad** (decisión 3). La web no cambia: ninguna regla de la web exige `ROLE_CLIENT`.
5. **`InvalidProductDataException` se usa para dos cosas** ("Las imágenes deben ser archivos JPG o PNG." en `AdminProductService` y "No se pudo guardar la imagen." en `FileStorageService`), y la web (`AdminWebController`) imprime su mensaje. La API necesita textos distintos para cada una: se crean dos subclases con el mismo mensaje y la web sigue capturando la clase base (decisión 12).
6. **El carrito REST no tiene hoy ninguna petición "inválida" propia.** Solo `increment` y `decrement` con un id de producto; un id no numérico es un 400 de binding y un producto inexistente es 404 (RF-18). El texto "La petición del carrito no es válida." se usa para los 400 de binding bajo `/api/pasteleria/cart/**` (decisión 12). **Aprobado por el usuario.**
7. **No existe validación de datos de producto** (nombre, precio): "datos de producto inválidos" solo puede producirse hoy por fallo de binding del formulario multipart (por ejemplo un precio no numérico). No se agrega validación nueva (la spec manda). **Aprobado por el usuario.**
8. **`OrderService.createOrder` valida las líneas ANTES de buscar productos** y un test existente lo exige (`negativeQuantityIsRejected` con `verifyNoInteractions(productRepoMock)`). RF-21 pide 404 antes que 400: hay que invertir el orden y adaptar ese test (decisión 10).
9. **`ClientService.update` hoy valida y puede cambiar la contraseña** y varios tests lo fijan (`ClientServiceTest`, `ClientControllerIntTest`, `ClientWebIntTest.outputNeverContainsPasswordNorHash`). RF-28 lo invierte: esos tests se reescriben (decisión 9).
10. `NotFoundException extends NullPointerException`, y NPE **es** una `RuntimeException` (el comentario de `CLAUDE.md` "not RuntimeException" es impreciso). Se propone corregir esa frase en la tarea de documentación.

## APIs de Spring Security 7 / Spring Framework 7 / Boot 4.1 marcadas "A VERIFICAR"

El implementer no tiene Context7: **el coordinador verifica cada Vn con Context7 antes de lanzar la tarea y le pasa el resultado** (nombre exacto, paquete, firma). Nada de esto cambia el diseño salvo lo indicado en la última columna.

| # | A VERIFICAR | Tarea | Si no se cumple |
|---|---|---|---|
| V1 | Manejador de token CSRF: el valor por defecto en Security 7 es `XorCsrfTokenRequestAttributeHandler` (token enmascarado, valor distinto en cada lectura). **No se cambia.** Se verifica que el `CsrfToken` que llega al controller (parámetro `CsrfToken` / atributo `_csrf`) es el enmascarado de esa petición y que ese valor **sí** se acepta en la cabecera `X-CSRF-TOKEN` de una escritura posterior de la misma sesión; que dos lecturas pueden dar valores distintos y ambos se aceptan; y que `csrf()`, `csrf().asHeader()` y `csrf().useInvalidToken()` de `spring-security-test` siguen funcionando. | T5 | Si el valor del parámetro `CsrfToken` NO se acepta en la cabecera, se para y se consulta al usuario (la decisión 7 asumía que sí). |
| V2 | `CsrfToken` como parámetro de un `@RestController` (`CsrfTokenArgumentResolver`) o `@RequestAttribute("_csrf")`: devuelve el token vigente y, para un invitado sin sesión, **leerlo crea la sesión y manda `Set-Cookie`** (el token se guarda al generarse en `HttpSessionCsrfTokenRepository`). Que `getToken()` y `getHeaderName()` dan lo que RF-24 pide. | T5 | Inyectar `CsrfTokenRepository` y llamar `loadToken`/`generateToken`/`saveToken` a mano. |
| V3 | Cabeceras: `Cache-Control: no-store` explícito con `ResponseEntity...cacheControl(CacheControl.noStore())` convive con las cabeceras de caché por defecto de Security (no se duplica ni se pisa). **CORS desactivado por defecto** en Security 7 si no hay `CorsConfigurationSource`/`cors(...)`, y una petición con `Origin` ajeno recibe la respuesta sin `Access-Control-Allow-Origin`. | T5 | Ajustar el DSL de `headers`; si CORS estuviera activo, desactivarlo explícito. |
| V4 | `AuthenticationEntryPoint.commence` y `AccessDeniedHandler.handle` (firmas en Security 7); `defaultAuthenticationEntryPointFor` / `defaultAccessDeniedHandlerFor` con los handlers nuevos en lugar de `Http403ForbiddenEntryPoint` y `AccessDeniedHandlerImpl`; que `CsrfFilter` usa **el mismo** `AccessDeniedHandler` de `exceptionHandling` (hoy es así: la web muestra su página de CSRF) y entrega una subclase de `CsrfException`; que un `AccessDeniedException` de un invitado va al entry point (401) y no al handler. | T3 | Registrar el handler también en `csrf(...)`. |
| V5 | `@RestControllerAdvice(annotations = RestController.class)` (o `basePackages`): con selector **no** se aplica a excepciones sin handler (405/415 de ruta, `NoResourceFoundException`); cómo registrar un `HandlerExceptionResolver` propio (bean con `@Order` o `WebMvcConfigurer.extendHandlerExceptionResolvers`) para que corra **después** de `DefaultErrorAttributes` y **antes** del resolver por defecto; que un `@ExceptionHandler(Exception.class)` elige el handler más específico (el de `NotFoundException` gana a `NullPointerException`/`Exception`). | T1, T2 | Si el advice SÍ cubre esos casos, T2 se reduce a sus tests y no hay resolver. |
| V6 | Excepciones de Framework 7 que el mapper reconoce (clase, paquete, getters): `HttpRequestMethodNotSupportedException`, `HttpMediaTypeNotSupportedException`, `HttpMessageNotReadableException`, `MethodArgumentTypeMismatchException` (`getName()`, `getRequiredType()`), `MissingServletRequestParameterException`, `NoResourceFoundException`, `NoHandlerFoundException`, la interfaz `ErrorResponse` (`getStatusCode()`), y qué excepción lanza un `@ModelAttribute` con error de binding (`MethodArgumentNotValidException`/`BindException`/`HandlerMethodValidationException`) y `MaxUploadSizeExceededException`. | T1, T11 | Se ajustan los `instanceof` del mapper. |
| V7 | Jackson 3: escribir un objeto en el `HttpServletResponse` (`ObjectMapper.writeValue(...)`), `application/json` en UTF-8 (los textos llevan tildes); serializar DTO Lombok `@Data`. Un `ResponseEntity` de error con `contentType(APPLICATION_JSON)` explícito se escribe aunque el `Accept` sea `text/html`. | T1, T3 | Ajustar el escritor de errores. |
| V8 | `PathPatternRequestMatcher.matcher(HttpMethod, "/api/pasteleria/order/{id}")`: variables `{id}` y `*` en el patrón; que `HEAD` y `OPTIONS` **no** coinciden con una regla de `GET`/`POST` (por eso caen en "cerrado por defecto"). | T4 | Usar `/*` en lugar de `{id}`. |
| V9 | Spring Data: `existsBy` derivados con rutas anidadas (`existsByClientIdClient`, `existsByOrderDetails_Product_IdProduct`, `existsByProductBoxes_IdProductBox` en `OrderRepository`; `existsByProducts_IdProduct` en `ProductBoxRepository`; `existsByProductType_IdProductType` en `ProductRepository`). El contexto arranca y las consultas devuelven lo esperado en H2. | T10 | `@Query` con JPQL. |
| V10 | `UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of())` (sin autoridades) queda autenticado y `AuthenticationTrustResolver.isAuthenticated` da `true`; los matchers de `RouteAccess` lo tratan como autenticado sin rol. | T4 | Dar una autoridad marcadora `ROLE_NONE`. |

## Archivos y responsabilidades

Convención del proyecto: infraestructura en `config/`, funciones puras en `helpers/`, DTOs en `dto/`, excepciones en `exception/`. Sin paquetes nuevos.

### Nuevos

| Capa | Archivo | Responsabilidad | RF |
|---|---|---|---|
| dto | `dto/ApiErrorDTO.java` | Formato único de error: `status` (int), `error` (nombre estándar del estado), `message`, `path`. Nombres de campo **sin sufijo `DTO`** porque la spec los fija como contrato público (RNF-1). Lombok `@Builder @Data` como el resto. | RF-20 |
| dto | `dto/CsrfTokenDTO.java` | Respuesta de RF-24: solo `token` y `headerName` (misma razón de nombres). | RF-24, RNF-2 |
| helpers | `helpers/ApiErrorMapper.java` | **Función pura** `ApiErrorDTO map(Throwable, String path)`: decide estado y mensaje según el tipo de excepción y la ruta (cart, admin product). Es la única tabla excepción -> (estado, texto). La usan el advice, el resolver y los handlers de seguridad (constantes de mensajes). No loguea. | RF-18, RF-20, RF-28, RF-31, RF-32 |
| helpers | `helpers/ApiOwnership.java` | **Funciones puras** de identidad/propiedad: `canAccessClient`, `canSeeOrder`, `clientIdForNewOrder` (tabla de RF-8). Sin Spring. | RF-5..RF-8, RF-13, RF-16, RF-17 |
| exception | `exception/ForbiddenException.java` | `RuntimeException` para "403 por recurso o identidad ajena" lanzada desde los controllers REST. **No** se usa `AccessDeniedException` de Spring (decisión 2). | RF-8, RF-15, RF-16 |
| exception | `exception/HasDependenciesException.java` | `RuntimeException`: borrado bloqueado por datos asociados. | RF-31 |
| exception | `exception/InvalidImageTypeException.java`, `exception/ImageStorageException.java` | Subclases de `InvalidProductDataException` con el mismo mensaje de hoy (la web no cambia). | RF-32 |
| controller/rest | `controller/rest/RestExceptionAdvice.java` | `@RestControllerAdvice(annotations = RestController.class)` con **un** `@ExceptionHandler(Exception.class)`: llama a `ApiErrorMapper`, loguea solo el 500 (con traza, nunca en el cuerpo) y responde `ResponseEntity<ApiErrorDTO>` con `Content-Type: application/json`. | RF-18, RF-20, RF-32 |
| controller/rest | `controller/rest/CsrfRestController.java` | `GET /api/pasteleria/csrf` -> `CsrfTokenDTO`, `Cache-Control: no-store`. | RF-24 |
| config | `config/ApiErrorWriter.java` | `@Component` que escribe un `ApiErrorDTO` en el `HttpServletResponse` (estado, JSON, UTF-8) con el `ObjectMapper`. Lo usan el entry point, el handler de acceso denegado y el resolver (una sola forma de escribir JSON fuera de MVC). | RF-14, RF-15, RF-20, RF-23 |
| config | `config/ApiAuthenticationEntryPoint.java` | 401 JSON "Inicia sesión para continuar." para `/api/**`. Reemplaza a `Http403ForbiddenEntryPoint`. | RF-11, RF-14 |
| config | `config/ApiAccessDeniedHandler.java` | 403 JSON: `CsrfException` -> mensaje de RF-23; cualquier otro -> mensaje de RF-15. Reemplaza al `AccessDeniedHandlerImpl` desnudo de la API. | RF-15, RF-20, RF-23 |
| config | `config/ApiNoHandlerExceptionResolver.java` | `HandlerExceptionResolver` para `/api/**` **cuando no hay `HandlerMethod`**: 405, 415, 404 de ruta inexistente. Usa `ApiErrorMapper` + `ApiErrorWriter`. Solo si V5 confirma el hueco. | RF-19, RF-32 |
| test | `support/TestAuth` (agrega) | `noRole()`: principal con `roleDTO` nulo y **sin autoridades** (RF-13). `admin()`/`client()` no cambian (ids ficticios 1 y 2): para "queda a su nombre" se usa `asClient(guardado)`. | RNF-5 |

### Modificados

| Capa | Archivo | Cambio | RF |
|---|---|---|---|
| config | `config/SecurityConfig.java` | Para `/api/**`: `ApiAuthenticationEntryPoint` y `ApiAccessDeniedHandler` en lugar de `Http403ForbiddenEntryPoint` / `AccessDeniedHandlerImpl`. El manejador de token CSRF **no se toca** (queda el enmascarado por defecto, decisión 7). La cadena de la web no cambia. | RF-11, RF-14, RF-15, RF-23 |
| config | `config/RouteAccess.java` | Nuevo nivel `CLIENT_OR_ADMIN`; se borra la regla `any(PUBLIC, "/api/pasteleria/**")` y entra la matriz de la API (abajo), con listas exactas. `isGranted` para `CLIENT_OR_ADMIN` = autenticado **y** autoridad `ROLE_CLIENT` o `ROLE_ADMIN`. Javadoc: ya no dice "API abierta". | RF-1..RF-4, RF-12, RF-13, RF-19 |
| config | `config/CsrfRequiredMatcher.java` | Se borran la exención de la API (`API`, `API_PROTECTED`) y su comentario "spec 003". Queda: métodos seguros -> no; logout -> no; si no, `routeAccess.isGranted(...)`. | RF-22, RF-23, RF-21 |
| config | `config/ClientAuthenticationProvider.java` | Rol nulo -> autenticado **sin autoridades** (antes `ROLE_CLIENT`). Comentario actualizado. | RF-13 |
| controller/rest | `ClientRestController.java` | Inyecta `IClientService` (no la clase); se borran los dos `@ExceptionHandler` con `ProblemDetail`; `getAllClients` lanza `NotFoundException` si la lista está vacía (404 en el formato único); `getClient`/`updateClient` reciben `@AuthenticationPrincipal ClientDTO` y comprueban `ApiOwnership.canAccessClient`. | RF-5, RF-16, RF-20, RF-30 |
| controller/rest | `OrderRestController.java` | Inyecta `IOrderService`; `createOrder` fija el cliente con `ApiOwnership.clientIdForNewOrder`; `getOrderById` oculta la orden ajena con `NotFoundException`; `getOrdersByClient` comprueba `canAccessClient`. | RF-6, RF-7, RF-8, RF-17 |
| service | `ClientService.java` | `update`: PUT completo sin contraseña ni rol, 404 -> 400 -> 409. `deleteById`: 409 si el cliente tiene órdenes. | RF-28, RF-31 |
| service | `OrderService.java` | `createOrder`: cliente (404) -> productos (404) -> validación de líneas (400), con mensajes en español. `findByClientId`: 404 si el cliente no existe. | RF-29, RF-30 |
| service | `ProductService.java`, `ProductTypeService.java`, `ProductBoxService.java` | `deleteById`: 409 con comprobación previa. | RF-31 |
| service | `AdminProductService.java`, `FileStorageService.java` | Lanzan `InvalidImageTypeException` / `ImageStorageException`. | RF-32 |
| repository | `OrderRepository`, `ProductBoxRepository`, `ProductRepository` | Métodos `existsBy...` (V9). | RF-31 |
| helpers | `Validator.java` | `validateClientData(ClientDTO)` (campos obligatorios, sin contraseña); `validateClientRegistration` = `validateClientData` + `passwordError` (mismos textos y mismo orden de hoy). | RF-28 |

### Sin cambios (verificado leyendo el código)

`helpers/Mapper` (no hace falta una conversión nueva: `update` copia campos del DTO a la entidad, y `toClientDTO` ya deja `passwordDTO` en null), `CheckoutService`, `ICheckoutService`, `CheckoutWebController` y todos los controllers web, `CartService`, `CartRestController`, `AdminProductRestController`, `ProductRestController`, `ProductTypeRestController`, `ProductBoxRestController` (siguen inyectando la clase concreta: fuera de alcance salvo los dos que se tocan por otra razón), `ErrorWebController` (la web conserva su página), `LoginRedirectEntryPoint`, `AuthenticatedLoginRedirectFilter`, `static/js/cart.js` (ya manda el token desde la 002), `entity/*`, `ClientDTO`, `OrderRequestDTO`.

## Mapa RF -> componente

| RF | Componente | Tarea |
|---|---|---|
| RF-1, RF-2 | `RouteAccess` (filas 4 y 7) | T4 |
| RF-3, RF-4 | `RouteAccess` (filas 1, 8..13) + controllers (propiedad) | T4, T7 |
| RF-5, RF-6, RF-7 | `RouteAccess` (`CLIENT_OR_ADMIN`) + `ApiOwnership` + controllers | T4, T7 |
| RF-8 | `RouteAccess` (fila 6) + `ApiOwnership.clientIdForNewOrder` + `OrderRestController` | T4, T7 |
| RF-9, RF-10 | `ClientService.save` (ya fija CLIENT) y `update` (no toca el rol): solo tests y el PUT nuevo | T8 |
| RF-11 | `ApiAuthenticationEntryPoint` + `ApiErrorMapper` (carrito) + `RouteAccess` fila 1/2 | T3, T11 |
| RF-12, RF-13 | `RouteAccess` + provider sin autoridad para rol nulo | T4 |
| RF-14, RF-15 | `ApiAuthenticationEntryPoint`, `ApiAccessDeniedHandler` | T3 |
| RF-16, RF-17 | `ApiOwnership` + controllers + `ForbiddenException` / `NotFoundException` | T7 |
| RF-18 | `RestExceptionAdvice` + `ApiErrorMapper` (404) | T1, T9 |
| RF-19 | `ApiNoHandlerExceptionResolver` (404) + `RouteAccess` (401/403 por rol) + `CsrfRequiredMatcher` (403 CSRF antes) | T2, T4, T6 |
| RF-20 | `ApiErrorDTO` + advice + handlers de seguridad | T1, T3 |
| RF-21 | Estructura de la cadena (tabla "Quién responde cada rechazo") | T4, T6, T7, T9, T12 |
| RF-22, RF-23 | `CsrfRequiredMatcher` + `ApiAccessDeniedHandler` | T3, T6 |
| RF-24, RF-25 | `CsrfRestController` + manejador por defecto (enmascarado) + `RouteAccess` fila 3 | T5 |
| RF-26 | Misma cookie de sesión (sin cambios) | T12 (recorrido) |
| RF-27 | La web no se toca; tests existentes en verde en cada tarea | todas, T12 |
| RF-28 | `Validator.validateClientData` + `ClientService.update` | T8 |
| RF-29 | `OrderService.createOrder` | T9 |
| RF-30 | `OrderService.findByClientId` + `ClientRestController.getAllClients` | T1, T9 |
| RF-31 | `existsBy...` + servicios + `HasDependenciesException` | T10 |
| RF-32 | `ApiErrorMapper` + advice + resolver + subclases de imagen | T1, T2, T11 |
| RNF-1 | Textos en español neutro (revisión manual) | T12 |
| RNF-2 | `passwordDTO` null, cuerpos sin trazas ni clases, token DTO mínimo | T1, T5, T8 |
| RNF-3 | `ApiOwnership` (403 y 404 idénticos) | T7 |
| RNF-4 | Token fuera de URL y de logs (test con `OutputCaptureExtension` + manual) | T5, T12 |
| RNF-5 | Suite verde en cada tarea | todas |

## Matriz de rutas de la API (la que implementa `RouteAccess`)

La primera fila que coincide gana (van **antes** de las reglas de la web de la 002; la regla `any(PUBLIC, "/api/pasteleria/**")` desaparece). "Escritura" = POST, PUT, PATCH, DELETE. Todo lo que no figura cae en `AUTHENTICATED` (cerrado por defecto: 401 al invitado, 404 al autenticado). `HEAD` y `OPTIONS` no figuran en ninguna regla de `GET`/`POST`, así que caen ahí (RF-12). Las filas 1 y 2 son las de la 002 y siguen "todos los métodos".

| # | Ruta (bajo `/api/pasteleria`) | Métodos | Nivel | RF |
|---|---|---|---|---|
| 1 | `/admin/**` | todos | `ADMIN` | RF-11 |
| 2 | `/cart/**` | todos | `PUBLIC` | RF-11 |
| 3 | `/csrf` | GET y escrituras | `PUBLIC` (el CSRF solo se exige a las escrituras: esas dan 405, o 403 si falta el token) | RF-24 |
| 4 | `/product`, `/product/{id}`, `/product/type/{id}`, `/product/price`, `/productType`, `/productType/{id}`, `/productBox`, `/productBox/{id}`, `/productBox/type/{boxType}`, `/productBox/size/{boxSize}` | GET | `PUBLIC` | RF-1 |
| 5 | `/client/create` | POST | `PUBLIC` (siempre CLIENT) | RF-9 |
| 6 | `/order/create` | POST | `PUBLIC` (identidad en el controller) | RF-8 |
| 7 | `/product/**`, `/productType/**`, `/productBox/**` | escrituras | `ADMIN` | RF-2 |
| 8 | `/order` | GET | `ADMIN` | RF-3 |
| 9 | `/order/{id}`, `/order/client/{clientId}` | GET | `CLIENT_OR_ADMIN` (propiedad en el controller) | RF-3, RF-6, RF-7 |
| 10 | `/order/{id}`; `/order/{id}/state` | DELETE; PATCH | `ADMIN` | RF-3 |
| 11 | `/client` | GET | `ADMIN` | RF-4 |
| 12 | `/client/{id}` | GET, PUT | `CLIENT_OR_ADMIN` (propiedad en el controller) | RF-4, RF-5 |
| 13 | `/client/{id}` | DELETE | `ADMIN` | RF-4 |
| 14 | cualquier otra `/api/**` | todos | `AUTHENTICATED` (por defecto) | RF-12, RF-19 |

Notas:
- Las filas 4, 9 y 12 usan patrones exactos, no `/**`: una ruta de lectura nueva nace cerrada. Efecto aceptado: `GET /product/create` encaja con `{id}` y responde 400 "El identificador no es válido." (no es una ruta, es un id mal escrito).
- `CLIENT_OR_ADMIN` deja fuera al rol nulo (sin autoridad): 403 (RF-13). En el nivel `PUBLIC` pasa como invitado.
- `/api/pasteleria/email/**` (controller sin endpoints) queda en la fila 14.

## Funciones puras

Ninguna lleva "hoy": no hay reglas de fecha (la fecha de la orden la pone `OrderService` con `LocalDate.now()`, como hoy).

```java
// helpers/ApiErrorMapper
public static ApiErrorDTO map(Throwable e, String path)          // estado + mensaje + "error" estándar
public static final String UNAUTHORIZED, FORBIDDEN, CSRF, NOT_FOUND, CONFLICT_DEPENDENCIES,
        METHOD_NOT_ALLOWED, UNSUPPORTED_MEDIA, NOT_READABLE, BAD_ID, BAD_STATE, BAD_DATA,
        BAD_IMAGE_TYPE, IMAGE_NOT_SAVED, BAD_PRODUCT, BAD_CART, UNEXPECTED   // textos literales de la spec

// helpers/ApiOwnership   (who = principal, null = invitado; rol nulo cuenta como invitado)
public static boolean canAccessClient(ClientDTO who, Long clientId)
public static boolean canSeeOrder(ClientDTO who, OrderDTO order)
public static Long clientIdForNewOrder(ClientDTO who, Long requestedClientId)   // lanza ForbiddenException

// helpers/Validator (agrega)
public static List<String> validateClientData(ClientDTO dto)     // campos obligatorios, SIN contraseña

// config/RouteAccess (agrega)
enum Level { PUBLIC, AUTHENTICATED, CLIENT_OR_ADMIN, ADMIN }
```

## Algoritmos (pseudocódigo)

### Quién responde cada rechazo (orden de RF-21, estructural)

El orden de la spec **sale de la estructura**, no de ifs: cada paso es una etapa distinta que ya corre antes que la siguiente.

| Paso RF-21 | Etapa | Quién lo produce |
|---|---|---|
| 1. 401 | `AuthorizationFilter` (RouteAccess) | `ApiAuthenticationEntryPoint` |
| 2. 403 por rol (incl. rol nulo) | `AuthorizationFilter` | `ApiAccessDeniedHandler` (mensaje RF-15) |
| 3. 403 por CSRF | `CsrfFilter` | `ApiAccessDeniedHandler` (mensaje RF-23) |
| 4. 405 / 415 | MVC (sin handler, o conversor de `@RequestBody`) | `ApiNoHandlerExceptionResolver` / advice |
| 5. 400 no interpretable | MVC: conversión de `@PathVariable`/`@RequestParam`/`@RequestBody` **antes** de ejecutar el método del controller | advice |
| 6. 403 recurso o identidad ajena | **primera línea del método** del controller (`ApiOwnership`) | `ForbiddenException` -> advice |
| 7. 404 | servicio (`findById`, productos, cliente indicado) | `NotFoundException` -> advice |
| 8. 400 de datos y después 409 | servicio, **después** de encontrar el recurso | `Invalid*Exception` / `DuplicateEmailException` / `HasDependenciesException` -> advice |

Única excepción a "la estructura ordena sola": `CsrfFilter` corre **antes** que `AuthorizationFilter`, así que el orden 1, 2 -> 3 se logra porque `CsrfRequiredMatcher` pregunta antes a `RouteAccess` (como en la 002).

### Decidir si una petición exige token (`CsrfRequiredMatcher.matches`)

```
matches(request):
  si método es GET, HEAD, OPTIONS o TRACE                  -> false   // incluye GET /api/pasteleria/csrf (RF-24)
  si es POST /pasteleria/logout                            -> false   // RF-17 (002)
  si !routeAccess.isGranted(request, auth)                 -> false   // RF-21 pasos 1 y 2 ganan: que siga a la autorización
  si no                                                    -> true    // toda escritura de la API y de la web (RF-22)
```

Cambio respecto a la 002: se borra el tercer paso ("la API fuera de admin y carrito no exige token"). Una escritura pública (crear cliente, crear orden) de un invitado sí llega a `true` porque `isGranted` da `true` en rutas `PUBLIC`.

### Mapa excepción -> respuesta (`ApiErrorMapper.map`)

```
NotFoundException | NoResourceFoundException | NoHandlerFoundException  -> 404 NOT_FOUND
   // por tipo exacto: un NullPointerException genuino NO es NotFoundException (-> 500)
ForbiddenException                                                       -> 403 FORBIDDEN
InvalidClientDataException | InvalidOrderDataException                   -> 400 e.getMessage()   // ya en español
InvalidImageTypeException                                                -> 400 BAD_IMAGE_TYPE
ImageStorageException                                                    -> 400 IMAGE_NOT_SAVED
InvalidProductDataException (base)                                       -> 400 BAD_PRODUCT
DuplicateEmailException                                                  -> 409 e.getMessage()   // "Ya existe una cuenta con ese email"
HasDependenciesException                                                 -> 409 CONFLICT_DEPENDENCIES
HttpRequestMethodNotSupportedException                                   -> 405 METHOD_NOT_ALLOWED
HttpMediaTypeNotSupportedException                                       -> 415 UNSUPPORTED_MEDIA
HttpMessageNotReadableException                                          -> 400 NOT_READABLE
MethodArgumentTypeMismatchException:
     ruta bajo /api/pasteleria/cart/  -> 400 BAD_CART
     requiredType == Long             -> 400 BAD_ID
     requiredType == OrderState       -> 400 BAD_STATE
     otro (precio, BoxType, BoxSize)  -> 400 BAD_DATA
MissingServletRequestParameterException | otro error de binding:
     ruta bajo /api/pasteleria/cart/        -> 400 BAD_CART
     ruta bajo /api/pasteleria/admin/product -> 400 BAD_PRODUCT   // (solo el binding del formulario multipart)
     otro                                    -> 400 BAD_DATA
cualquier otro ErrorResponse (p. ej. 406, 413)                           -> su propio estado, BAD_DATA (no listado en la spec)
cualquier otra cosa                                                      -> 500 UNEXPECTED
error = HttpStatus.valueOf(status).getReasonPhrase()      // "Bad Request", "Conflict", ...
path  = request.getRequestURI() (sin query string)
```

### Identidad y propiedad (`ApiOwnership`)

```
rolDe(who) = who == null ? ninguno : who.roleDTO   // null -> ninguno (RF-8: rol nulo = invitado)

canAccessClient(who, clientId):
  ADMIN  -> true
  CLIENT -> who.idClientDTO == clientId            // no consulta la base: 403 sin revelar si existe (RF-16, RNF-3)
  otro   -> false                                  // (el rol nulo ni llega: lo corta RouteAccess)

canSeeOrder(who, order):
  ADMIN  -> true
  CLIENT -> order.clientDTO != null && order.clientDTO.id == who.id    // sin cliente = de nadie (RF-7)
  otro   -> false

clientIdForNewOrder(who, requested):                                    // tabla de RF-8
  ADMIN  : requested != null ? requested : who.id        // el cliente indicado se valida en OrderService (404)
  CLIENT : (requested == null || requested == who.id) ? who.id : lanzar ForbiddenException
  otro   : requested == null ? null : lanzar ForbiddenException   // invitado y rol nulo
```

Uso en los controllers (siempre antes de llamar al servicio, salvo la orden por id que necesita leerla):

```
GET/PUT client/{id}, GET order/client/{clientId}:
  si !canAccessClient(who, id) -> throw ForbiddenException        // 6.
  servicio(...)                                                    // 7. y 8.
GET order/{id}:
  order = orderService.findById(id)                                // 404 si no existe
  si !canSeeOrder(who, order) -> throw NotFoundException           // RF-17: igual que inexistente
POST order/create:
  request.clientIdDTO = clientIdForNewOrder(who, request.clientIdDTO)
  orderService.createOrder(request)                                // el servicio y el checkout web NO saben de roles
```

### Token CSRF de la API (RF-24, RF-25)

```
GET /api/pasteleria/csrf   (PUBLIC, sin CSRF por ser GET)
  token = CsrfToken (parámetro del controller; leerlo crea la sesión si es invitado y manda Set-Cookie)  // V2
  200  Cache-Control: no-store  { "token": token.getToken(), "headerName": token.getHeaderName() }
  // El valor es el enmascarado de esta lectura: dos lecturas pueden dar valores distintos y todos se aceptan (V1).

Cliente sin navegador:
  1. GET  /csrf                         -> t1 + cookie S1 (invitado)
  2. POST /pasteleria/login  X-CSRF-TOKEN: t1  (misma cookie)   -> 302; la sesión cambia de id (S2) y t1 deja de valer   // RF-25
  3. GET  /csrf                         -> t2 (token nuevo de la sesión S2)
  4. escritura  X-CSRF-TOKEN: t2
Invitado: pasos 1 y 4.
```

La rotación de RF-25 **no necesita código**: la hacen `CsrfAuthenticationStrategy` (login) y la invalidación de sesión (logout), igual que en la 002 (RF-20). El plan solo la prueba por la API.

### Crear orden (`OrderService.createOrder`: orden de los chequeos)

```
1. client = clientIdDTO != null ? clientRepository.findById(...) o 404 : null          // 7. (ADMIN con cliente inexistente)
2. por cada línea con productIdDTO != null: producto = findById o 404                  // 7. ANTES que cualquier 400
3. validar (400, en español): líneas vacías o nulas; línea sin producto; cantidad nula o < 1   // 8.
4. construir líneas con el precio de la fila del producto (igual que hoy), pago, guardar
```

Un pedido con "producto inexistente + cantidad 0" da 404 (RF-21); con líneas vacías y cliente inexistente, 404. Todo es una sola transacción (`@Transactional` de la clase): nada se crea si falla.

### Editar cliente (`ClientService.update`)

```
found = findById o 404                                       // 7.
errores = Validator.validateClientData(dto)                  // 8. campos obligatorios, sin contraseña
si hay errores -> InvalidClientDataException(join " ")       // no se toca ningún dato
otro = clientRepository.findByEmail(dto.email)
si otro presente y otro.id != id -> DuplicateEmailException("Ya existe una cuenta con ese email")   // 8. después del 400 (gana el 400)
copiar username, surname, email, city, address, phone        // NUNCA password ni role
guardar; devolver Mapper.toClientDTO(found)                  // passwordDTO null
```

### Borrado con datos asociados (`deleteById` de 4 servicios)

```
Cliente:   findById o 404; si orderRepository.existsByClientIdClient(id)                       -> HasDependenciesException
Producto:  existsById o 404; si orderRepository.existsByOrderDetails_Product_IdProduct(id)
                              || productBoxRepository.existsByProducts_IdProduct(id)            -> HasDependenciesException
Tipo:      findById o 404; si productRepository.existsByProductType_IdProductType(id)           -> HasDependenciesException
Caja:      findById o 404; si orderRepository.existsByProductBoxes_IdProductBox(id)             -> HasDependenciesException
si no: borrar como hoy
```

## Interfaz

Textos (literales de la spec, ya aprobados; los tres de orden fueron aprobados por el usuario):

| Dónde | Texto |
|---|---|
| 401 | `Inicia sesión para continuar.` |
| 403 por rol, identidad o recurso ajeno | `No tienes permiso para realizar esta acción.` |
| 403 por CSRF | `Tu sesión venció o la petición ya no es válida. Vuelve a intentarlo.` |
| 404 | `No se encontró el recurso pedido.` |
| 405 | `Método no permitido para esta ruta.` |
| 415 | `Tipo de contenido no soportado.` |
| 400 JSON mal formado | `La petición no tiene un formato válido.` |
| 400 id no numérico | `El identificador no es válido.` |
| 400 estado de orden | `El estado indicado no es válido.` |
| 400 otro dato (parámetro, tipo, tamaño) | `Algún dato de la petición no es válido.` |
| 400 imagen no JPG/PNG | `La imagen debe ser JPG o PNG.` |
| 400 imagen no guardada | `No se pudo guardar la imagen.` |
| 400 datos de producto | `Los datos del producto no son válidos.` |
| 400 carrito | `La petición del carrito no es válida.` |
| 409 email | `Ya existe una cuenta con ese email` (sin punto final, igual que hoy) |
| 409 borrado | `No se puede borrar porque tiene datos asociados.` |
| 500 | `Ocurrió un error inesperado. Inténtalo de nuevo más tarde.` |
| 400 orden sin líneas (aprobado) | `El pedido necesita al menos un producto.` |
| 400 línea sin producto (aprobado) | `Cada línea del pedido necesita un producto.` |
| 400 cantidad (aprobado) | `La cantidad de cada producto debe ser al menos 1.` |

Respuestas HTTP nuevas o cambiadas (todas con cuerpo `{status, error, message, path}` y `Content-Type: application/json`):

- Invitado en ruta protegida de la API (incluida `/admin`): 401, sin redirección. Antes: 403 vacío (admin) o paso libre (resto).
- `GET /api/pasteleria/csrf`: 200 `{token, headerName}`, `Cache-Control: no-store`, cookie de sesión si no había.
- `DELETE|POST|PUT|PATCH /api/pasteleria/csrf`: 403 CSRF sin token; 405 con token.
- `PUT /api/pasteleria/client/{id}`: cuerpo completo, la contraseña y el rol del pedido se ignoran.
- La web (302 al login, página 403, 405 de `GET /pasteleria/logout`) **no cambia**.

## Decisiones

1. **Permisos por rol de la API en `RouteAccess`, con un nivel nuevo `CLIENT_OR_ADMIN` y listas exactas.** Sigue siendo el único lugar (RF-12) y `CsrfRequiredMatcher` lo reutiliza, así el orden 401 -> 403 rol -> 403 CSRF sale solo. *Descartada:* `@PreAuthorize`/`@EnableMethodSecurity` (reparte los permisos entre la cadena y los controllers y deja una ruta nueva abierta si olvidas la anotación); `requestMatchers(...)` en `SecurityConfig` (duplica la matriz, como ya se descartó en la 002); `/api/pasteleria/**` público con excepciones (una ruta nueva nacería abierta).
2. **La propiedad (cliente u orden ajena, identidad al crear una orden) vive en el controller REST, decidida por una función pura (`ApiOwnership`), y se señala con `ForbiddenException`.** Tres razones: (a) RF-21 pone el 403 "ajeno" **después** del CSRF, del 405/415 y del 400 de interpretación, y justo ahí corre el cuerpo del método del controller (la conversión de `@PathVariable` y `@RequestBody` ya ocurrió); si estuviera en `RouteAccess`, el 403 saldría antes que el CSRF y `CsrfRequiredMatcher` dejaría pasar la petición sin pedir token; (b) comparar el id de la ruta con el de la sesión no necesita la base y evita revelar si el cliente existe (RF-16, RNF-3); (c) `OrderService.createOrder` y `CheckoutService` no se tocan en identidad, así el checkout web queda igual (RF-27, RF-29). *Descartada:* lanzar `AccessDeniedException` de Spring desde el controller: para un invitado `ExceptionTranslationFilter` lo convierte en 401 (RF-8 exige 403) y mezcla dos mecanismos; una regla dentro de `OrderService.createOrder` (el checkout web la heredaría); un servicio de autorización con `PermissionEvaluator` (pieza grande para tres comparaciones).
3. **Rol nulo = autenticado sin autoridades.** `ClientAuthenticationProvider` deja de darle `ROLE_CLIENT` (cambia el criterio 3 de la 002, solo en lo que toca a la API). Así `CLIENT_OR_ADMIN` lo rechaza con 403 (RF-13) y en `ApiOwnership` cuenta como invitado (RF-8). La web no cambia: ninguna de sus reglas exige `ROLE_CLIENT`. *Descartada:* mirar `principal.roleDTO` dentro de `RouteAccess` (acopla la cadena de seguridad a `ClientDTO`); dejar el rol nulo como CLIENT (contradice RF-13).
4. **Errores en el formato único con tres piezas que comparten un mapper puro.** `@RestControllerAdvice(annotations = RestController.class)` con **un** handler `Exception.class` para lo que ocurre dentro de un controller o al preparar sus argumentos; `ApiNoHandlerExceptionResolver` para 405/415/404 de ruta (V5); y los handlers de seguridad (decisión 6). Elegir por `annotations` y no `basePackages` cubre cualquier `@RestController` nuevo sin tocar el advice. Un solo handler + una tabla en `ApiErrorMapper` evita 15 métodos casi iguales y se prueba como función pura. *Descartada:* advice global sin selector (cambiaría las páginas de error de la web, RF-27); `ResponseEntityExceptionHandler`/`spring.mvc.problemdetails.enabled` (formato RFC 7807, no el de la spec, y global); un `ErrorController` propio sobre `/error` (el despacho de error no corre en MockMvc, no se puede probar, y mezcla web y API).
5. **`NotFoundException` (que extiende NPE) se reconoce solo por su clase.** El mapper pregunta `instanceof NotFoundException`; nunca hay `catch (NullPointerException)` ni `@ExceptionHandler(NullPointerException)`. Un NPE genuino cae en "cualquier otra cosa" -> 500 genérico, con la traza solo en el log. Un test usa una ruta de prueba que lanza `new NullPointerException()` y comprueba 500 y el mensaje fijo. *Descartada:* cambiar `NotFoundException` a `RuntimeException` (es lo correcto a largo plazo, pero toca la convención documentada, el comentario de `ProductWebController` y los `orElseThrow()` de la web; fuera de alcance, queda como deuda menor).
6. **401 y 403 de la cadena de seguridad: handlers propios que escriben el JSON** (`ApiAuthenticationEntryPoint`, `ApiAccessDeniedHandler`, `ApiErrorWriter`), registrados con `defaultAuthenticationEntryPointFor` / `defaultAccessDeniedHandlerFor` sobre `/api/**` (los mismos puntos de la 002 que hoy llevan `Http403ForbiddenEntryPoint` y `AccessDeniedHandlerImpl`). El de acceso denegado separa `CsrfException` (RF-23) de lo demás (RF-15). *Descartada:* `response.sendError(...)` + `/error` de Boot (otro formato, no probable en MockMvc, y el despacho de error vuelve a pasar por la cadena).
7. **CSRF: se mantiene el manejador por defecto (`XorCsrfTokenRequestAttributeHandler`, token enmascarado) para toda la cadena; no se agrega configuración.** El endpoint entrega el `CsrfToken` que Spring ya expone en la petición: su valor cambia en cada lectura, pero cualquier valor entregado es aceptado en la cabecera de la escritura siguiente de esa sesión, así que un script funciona igual (RF-24) y la web no cambia. Se mantiene el repositorio en sesión (decisión 5 de la 002). *Descartada:* manejador plano (`CsrfTokenRequestAttributeHandler`) para tener un valor estable: es un cambio de seguridad global (los formularios web pierden el enmascarado contra BREACH) para ganar poco, porque RF-24 no necesita un valor estable; tampoco el manejador híbrido de la guía SPA (más código y más superficie para equivocarse) ni `CookieCsrfTokenRepository` (cookie legible por JS, justo lo que la 002 evitó).
8. **Endpoint del token: `GET /api/pasteleria/csrf`** (bajo `/api/pasteleria/`, así entra en la misma matriz), en su propio controller; el token se pide como parámetro `CsrfToken` y la respuesta es un DTO con solo dos campos, con `Cache-Control: no-store` puesto explícito (no se depende de las cabeceras por defecto). Sin CORS: no se escribe ninguna configuración de CORS (V3). *Descartada:* un `Filter` que escriba el JSON (fuera de MVC, más difícil de probar); ponerlo en `/pasteleria/...` (no es API ni web de pantallas).
9. **PUT de cliente completo: `validateClientData` + comparación del email por id.** Se separa el `Validator` en dos funciones para no duplicar los textos de campos obligatorios (el registro sigue produciendo exactamente los mismos mensajes y el mismo orden). El 409 se decide *después* del 400 (RF-28, RF-21). Mandar el email propio no es 409 porque se compara el id del dueño del email. *Descartada:* reutilizar `validateClientRegistration` y borrar el error de contraseña de la lista (frágil: depende del texto); capturar `DataIntegrityViolationException` por la columna `unique` (no distingue el caso y llega tarde, tras el 400).
10. **Crear orden: invertir el orden dentro del servicio** (cliente y productos primero, validación de líneas después). Es lo mínimo que cumple "404 antes que 400". *Descartada:* validar en el controller antes de llamar al servicio (la regla debe valer también para el checkout web, constitución: la lógica vive en el servicio; y el 404 no se puede conocer fuera del servicio). Costo: se adapta `OrderServiceTest.negativeQuantityIsRejected`.
11. **Borrado: comprobar antes con `existsBy...`, no capturar `DataIntegrityViolationException`.** (a) Para el cliente la excepción nunca salta (cascade borra las órdenes: hallazgo 3); (b) la excepción llega al confirmar la transacción, fuera del método, y se parece a otras (email único); (c) un test con Mockito demuestra la regla sin base de datos. Costo: una carrera entre la comprobación y el borrado da un 500; aceptado. *Descartada:* quitar el `cascade = ALL` de `Client.orders` (cambia el modelo y el DDL, fuera de alcance). El borrado de producto desde el panel web (`AdminWebController`) también recibirá la nueva excepción: sigue sin manejarse, igual que hoy con la clave foránea (500); no se toca la web.
12. **Errores de imagen, producto y carrito: subclases y ruta.** `InvalidImageTypeException` y `ImageStorageException` extienden `InvalidProductDataException` con los mismos mensajes; la web captura la clase base y no cambia. El mapper decide por tipo (imagen) y por ruta (carrito y formulario de producto) en lugar de por texto. *Descartada:* comparar el `getMessage()` (frágil y mezcla idiomas). El 400 de "no se pudo guardar la imagen" es un fallo del servidor, pero la spec lo fija como 400.
13. **Estrategia anti-rojo: la suite queda en verde en cada tarea porque cada cambio que rompe tests existentes los adapta en la misma tarea** (ver "Orden de despliegue"). Primero lo que no cambia comportamiento (formato de error), luego el cierre por rol (que rompe los tests que usaban la API abierta), luego CSRF (el otro cambio que rompe en bloque, igual que en la 002), y al final propiedad y datos.

## Estrategia de tests (`./mvnw test`)

Estilos del proyecto: Mockito para servicios; `@SpringBootTest` + `@AutoConfigureMockMvc` + `@AutoConfigureTestDatabase` + `@ActiveProfiles("test")` para controllers y seguridad. JUnit puro para funciones puras. La respuesta se lee con `getContentAsString(StandardCharsets.UTF_8)` (hay tildes).

### Cómo se simula cada persona

| Persona | En MockMvc |
|---|---|
| Invitado | sin post-processor (con `MockHttpSession` si hay token o carrito) |
| CLIENT | `TestAuth.client()` (id ficticio 2) o `TestAuth.asClient(guardado)` con el id real |
| ADMIN | `TestAuth.admin()` (id ficticio 1); para "queda a su nombre" `TestAuth.asClient(guardado con role ADMIN)` |
| Rol nulo | `TestAuth.noRole()` (nuevo) |
| Escritura con token | `.with(csrf().asHeader())`; token inválido `.with(csrf().asHeader().useInvalidToken())` |
| Token **real** del endpoint | `GET /api/pasteleria/csrf` con una `MockHttpSession`, y se manda el valor en la cabecera `X-CSRF-TOKEN` con la misma sesión |
| Ruta de prueba | `@TestConfiguration` con `@RestController`: `GET /api/pasteleria/test-unlisted` (no listada, RF-12) y `GET /api/pasteleria/cart/test-boom` (lanza un NPE; cae en `cart/**` que es `PUBLIC` y sin CSRF para GET, así no hay que reescribir el test en cada tarea) |

### Tests nuevos y qué RF cubren

| Test | Estilo | Cubre |
|---|---|---|
| `helpers/ApiErrorMapperTest` | JUnit puro | RF-18, RF-20, RF-28, RF-31, RF-32: cada excepción de dominio -> estado + mensaje literal; `NotFoundException` -> 404 y `NullPointerException` -> 500; `error` = nombre estándar; rutas del carrito y del formulario de producto. Los casos de Spring MVC se prueban por integración. |
| `helpers/ApiOwnershipTest` | JUnit puro | RF-5..RF-8, RF-13, RF-16, RF-17: tabla completa (invitado, rol nulo, CLIENT propio/ajeno, ADMIN; cliente indicado ausente/propio/ajeno). |
| `controller/rest/ApiErrorFormatIntTest` | `@SpringBootTest` + MockMvc | RF-18, RF-19 (404), RF-20, RF-32: 404, 400 (JSON mal formado, id no numérico, estado inválido, precio no numérico, parámetro ausente, tipo y tamaño de caja inválidos), 405, 415, 500 con NPE; cada cuerpo con los cuatro campos, sin `trace`/clases/tablas, `path` sin query. |
| `controller/rest/ApiSecurityErrorsIntTest` | idem | RF-11, RF-14, RF-15, RF-23: 401 JSON sin redirección (también `/admin`), 403 por rol, 403 por CSRF con su texto, sin cerrar la sesión; la web sigue igual. |
| `controller/rest/ApiRolesIntTest` | idem | RF-1, RF-2, RF-3, RF-4, RF-12, RF-13, RF-19, RF-21 (1 y 2): filas representativas de la matriz para invitado, CLIENT, ADMIN y rol nulo; ruta no listada; `OPTIONS` y `HEAD` cerrados; el catálogo público. |
| `config/RouteAccessTest` (se amplía) | JUnit con `MockHttpServletRequest` | RF-1..RF-4, RF-12: `(método, ruta) -> nivel` de la matriz completa de la API y `isGranted` para invitado/CLIENT/ADMIN/rol nulo. |
| `controller/rest/CsrfTokenEndpointIntTest` | idem | RF-24, RF-25, RNF-2, RNF-4: invitado y CLIENT/ADMIN reciben solo `token` y `headerName`; sesión creada para el invitado; el test **lee el token del endpoint y lo usa en la cabecera de una escritura real** (aceptado); dos lecturas en la misma sesión **pueden** dar valores distintos y **ambas** sirven (no se afirma que sean iguales ni se exige que difieran); `no-store`; sin `Access-Control-Allow-Origin` (también con `Origin` ajeno); un token obtenido antes de login o de logout ya no sirve después; 405 con token; el token no aparece en el log. |
| `controller/rest/ApiCsrfIntTest` | idem | RF-21 (3), RF-22, RF-23, RF-19: escritura sin token, con token inválido, con token de otra sesión y con token sin cookie -> 403 CSRF también para el invitado en `client/create` y `order/create`; invitado en ruta protegida sin token -> 401; CLIENT al catálogo con y sin token -> 403 de rol; POST a ruta inexistente: sin token 403 CSRF, con token 404, invitado 401; lecturas nunca piden token. |
| `controller/rest/ApiOwnershipIntTest` | idem | RF-5..RF-8, RF-16, RF-17, RNF-3, RF-21 (5, 6, 7): `client/{id}` y `order/client/{id}` y `order/{id}` y `order/create` para cada persona; 403 idéntico para cliente ajeno existente e inexistente (mismo estado, mismo cuerpo salvo `path`); 404 idéntico para orden ajena, inexistente y de invitado; cada fila de RF-8; id no numérico o JSON mal formado ganan a lo ajeno (400); sin token gana el 403 CSRF. |
| `controller/rest/ClientUpdateIntTest` | idem | RF-9, RF-10, RF-28, RNF-2: la contraseña no cambia aunque venga (y no se valida), faltan campos -> 400 sin pisar nada, email de otra cuenta -> 409, email propio -> 200, ambos a la vez -> 400, rol ignorado (CLIENT sobre sí mismo y ADMIN), `passwordDTO` null en la respuesta; crear cliente enviando `roleDTO=ADMIN` (incluso con sesión) -> CLIENT. |
| `controller/rest/ApiOrderCreationIntTest` | idem | RF-29, RF-30, RF-18, RF-21 (7, 8): producto inexistente -> 404 y no se crea nada; líneas vacías, cantidad 0 o nula, línea sin producto -> 400 en español; producto inexistente **y** cantidad 0 -> 404; cliente inexistente de un ADMIN -> 404; órdenes de cliente inexistente -> 404 (ADMIN), cliente sin órdenes -> `[]`, lista general vacía -> `[]`, lista de clientes vacía -> 404 en el formato único. |
| `controller/rest/ApiDeleteConflictIntTest` | idem | RF-31: borrar cliente con órdenes (las órdenes siguen), producto en una línea de orden y en una caja, tipo con productos, caja en una orden -> 409 con el texto literal y nada borrado; los borrados sin dependencias siguen dando 204 (con token). |
| `controller/rest/ApiProductAndCartErrorsIntTest` | idem | RF-11, RF-32: admin sube un `.txt` -> 400 "La imagen debe ser JPG o PNG."; fallo de guardado (con `FileStorageService` simulado) -> 400; precio no numérico en el formulario -> 400 "Los datos del producto no son válidos."; id no numérico en `cart/...` -> 400 "La petición del carrito no es válida."; producto inexistente en el carrito -> 404; el carrito sigue funcionando igual. La web del panel conserva "Las imágenes deben ser archivos JPG o PNG." |
| `controller/rest/ApiMatrixIntTest` | idem | Criterio de finalización: por cada recurso (cliente, orden, producto, tipo, caja), invitado / CLIENT propio / CLIENT ajeno / ADMIN, con y sin token en las escrituras. |
| `controller/rest/ApiSessionFlowIntTest` | idem | RF-26, RF-27, RF-25: login real por el formulario y misma sesión en la API; recorrido del consumidor sin navegador (token -> login -> token nuevo -> escritura como ADMIN; sin token 403) y del invitado (token -> crear orden). |
| `service/ClientServiceTest`, `service/OrderServiceTest`, `ProductServiceTest`, tests de tipo y caja (Mockito) | Mockito | RF-28 (404 -> 400 -> 409, sin tocar contraseña ni rol), RF-29 (404 antes que 400), RF-30, RF-31 (comprobación previa y que no se llama a `delete`). Hoy no existen tests de `ProductTypeService` ni `ProductBoxService`: se crean dentro de T10. |
| `helpers/ValidatorTest` (se amplía) | JUnit puro | RF-28: `validateClientData` no pide contraseña; `validateClientRegistration` conserva textos y orden. |

### Tests existentes que se adaptan (y en qué tarea)

| Test | Qué cambia | Tarea |
|---|---|---|
| `controller/rest/ClientControllerIntTest` | `updateUnknownIdKeepsCurrentBehaviour...` pasa de `assertThatThrownBy` a 404 en el formato único. | T1 |
| `controller/web/RoutePermissionsIntTest.adminApiIsForbiddenForGuestAndClientAndOpenForAdmin` y `CsrfIntTest.guestAndClientOnTheAdminApiGetABare403WithoutToken` | El invitado recibe 401 JSON (antes 403 sin cuerpo); el CLIENT sigue en 403 pero con cuerpo JSON. | T3 |
| `controller/rest/ClientControllerIntTest`, `controller/web/ClientWebIntTest.outputNeverContainsPasswordNorHash` | Cada llamada autentica a quien corresponde: crear cliente y crear orden como invitado; leer, editar, listar órdenes como ADMIN (`TestAuth.admin()`). Todavía sin token (la exención de CSRF sigue hasta T6). | T4 |
| `config/RouteAccessTest` | Las filas de la API de la 002 (`GET,/api/pasteleria/order,PUBLIC`, `POST,/api/pasteleria/order/create,PUBLIC`) cambian a la matriz nueva. | T4 |
| `config/ClientAuthenticationProviderTest` | "Rol nulo -> CLIENT" pasa a "rol nulo -> autenticado sin autoridades". | T4 |
| `controller/rest/ClientControllerIntTest`, `ClientWebIntTest` (PUT), `CsrfIntTest.restApiOutsideAdminAndCartStaysExemptWithoutToken` | Toda escritura de la API manda `csrf().asHeader()`; el test de "la API sigue exenta" se invierte (ahora: invitado sin token a `client/create` -> 403 CSRF; con token -> 201). | T6 |
| `ClientControllerIntTest` (5 tests de `update...`) y `ClientServiceTest` (`updateKeepsTheHash...`, `updateRejectsWeakPassword...`, `updateRejectsPasswordOver72Bytes...`, `updateClient`) | Se reescriben al contrato de RF-28: la contraseña se ignora; la validez de la contraseña ya no es motivo de 400. | T8 |
| `OrderServiceTest.negativeQuantityIsRejected` (+ los demás de líneas) | Hay que stubbear el producto (ahora se busca antes de validar); se comprueba que no se guarda nada y que el mensaje está en español. | T9 |
| `CheckoutFlowIntTest`, `CheckoutServiceTest`, `CartApiCsrfIntTest`, `AdminApiCsrfIntTest`, `LoginIntTest`, `LogoutIntTest`, `CsrfIntTest` (formularios) | **No cambian**: se corren en cada tarea como prueba de RF-27. `AdminApiCsrfIntTest` y `CartApiCsrfIntTest` ya mandan `csrf().asHeader()`. | todas |

RNF-1 y RNF-4 se completan a mano (T12). El resto de los RNF tiene test automático.

## Riesgos

| Riesgo | Mitigación |
|---|---|
| Choque con la spec 003 (rama paralela): ambas pueden tocar `OrderService`, `OrderRestController`, `RouteAccess`, `SecurityConfig` (también `OrderRepository`, `MEMORY.md` y la constitución). | **Decidido por el usuario: los conflictos los resuelve quien mergee segundo.** Cambios chicos y localizados; la 003 solo lista órdenes, así que `findByClientId` con 404 para cliente inexistente no la afecta (consulta con el id de la sesión). No se toca la rama de la 003. |
| El advice acotado no cubre 405/415/404 de ruta (V5). | `ApiNoHandlerExceptionResolver` + tests T2; si V5 lo desmiente, se borra la pieza. |
| El valor del token de RF-24 cambia en cada lectura (enmascarado). | Decisión 7: RF-24 no pide valor estable; cualquier valor entregado se acepta en la cabecera; V1 lo verifica antes de T5. |
| Rol nulo y los tres textos de orden inválida: dudas del borrador. | Resueltas por el usuario: rol nulo = sin autoridades (decisión 3, como RF-13); textos de orden aprobados; sin validación nueva de producto (hallazgo 7). |
| T4 y T6 rompen muchos tests existentes a la vez. | Se adaptan en la misma tarea; los helpers de los tests (`update(...)`, `register(...)`) centralizan el cambio; si T4 pasa de 30 min, la tabla de `ApiRolesIntTest` pasa a T12. |
| Rol nulo sin autoridad cambia un criterio de la 002. | Decisión 3; test del provider; la web no depende de `ROLE_CLIENT`. |
| Una persona con sesión de un cliente borrado, o el principal desactualizado tras editar email o nombre. | Fuera de alcance por la spec. |
| El 409 de email revela qué emails tienen cuenta (RF-28). | Aceptado por la spec (ya pasaba con el registro). |
| Cada `GET /csrf` sin cookie crea una sesión y un invitado puede crear órdenes con token: sesiones y órdenes basura. | **Aceptado por el usuario** (spec, riesgos conocidos); se anota en `MEMORY.md` y en la deuda de la constitución (T12). Mitigación futura: límite de frecuencia. |
| Borrar un producto con dependencias desde el panel web sigue sin manejarse (500, como hoy). | No es de esta spec; anotado en `MEMORY.md`. |
| Carrera entre la comprobación de dependencias y el borrado. | Aceptado: da 500, no corrompe nada (la base conserva las claves foráneas). |
| `HEAD`/`OPTIONS` a rutas públicas dan 401 al invitado. | Es lo que pide RF-12 ("sin trato especial"). |
| El principal sigue sin ser `Serializable`. | Spec 005. |

## Orden de despliegue (cada paso compila y deja `./mvnw test` en verde)

1. **T1** Formato único de error y advice (404/400/409/500 con handler). No cambia permisos.
2. **T2** 405, 415 y 404 de ruta en JSON (resolver).
3. **T3** 401 y 403 en JSON desde la cadena de seguridad. Cambia 403 -> 401 para el invitado en `/admin`: se adaptan 2 tests.
4. **T4** Matriz de rutas de la API en `RouteAccess` + rol nulo. Cierra lo que estaba abierto: se adaptan los tests que usaban la API como invitado. CSRF todavía exento fuera de admin y carrito.
5. **T5** Endpoint del token (manejador por defecto, sin tocar CSRF de la cadena). Aditivo; la web y sus tests no cambian.
6. **T6** CSRF en toda escritura de la API (el otro cambio que rompe tests en bloque): se adaptan todos a la vez. La app sigue funcionando: `cart.js` ya manda el token y los formularios web lo llevan.
7. **T7** Propiedad e identidad de la orden (controllers + `ApiOwnership`).
8. **T8** PUT de cliente (RF-28).
9. **T9** Orden: 404 antes que 400, español, 404 de cliente inexistente.
10. **T10** Borrado con datos asociados.
11. **T11** Errores de imagen, producto y carrito.
12. **T12** Recorridos completos, matrices, documentación y pasos manuales.

La razón de dejar CSRF **después** de los permisos y **antes** de la propiedad: es el único cambio que obliga a tocar todos los tests de escritura de la API; si va antes que el cierre por rol hay que tocarlos dos veces, y si va al final cada tarea de datos nacería sin token y se reescribiría.

## Pasos manuales (sin código)

Al terminar T12, con `./mvnw -Dspring.profiles.active=dev spring-boot:run` (la base no cambia de esquema). Puerto por defecto 8080 salvo que `server.port` diga otro. En PowerShell usar `curl.exe` (no el alias de `Invoke-WebRequest`); `-c`/`-b` comparten el archivo de cookies `jar.txt`.

**Navegador (RF-27)**
- Web igual que antes: catálogo, carrito (`+`/`-` con el contador y el panel), checkout como invitado y como cuenta, panel de administración (crear y editar producto con imagen, cambiar estado de orden), cerrar sesión. Un CLIENT en el panel ve "No tienes permiso para acceder a esta página."
- Con la sesión de ADMIN abierta en el navegador, abrir `http://localhost:8080/api/pasteleria/client` (lista: JSON) y, con la de un CLIENT, `.../api/pasteleria/client` (403 JSON, no página).
- Sin sesión, abrir `.../api/pasteleria/order` y `.../api/pasteleria/admin/product`: 401 JSON, sin ir al login.

**Consumidor sin navegador (RF-24, RF-25, RF-22)** — como ADMIN (`pastelera@pasteleriapri.com` / `Pasteleria1!`)
1. `curl.exe -c jar.txt -b jar.txt http://localhost:8080/api/pasteleria/csrf` -> `{"token":"T1","headerName":"X-CSRF-TOKEN"}`.
2. `curl.exe -c jar.txt -b jar.txt -i -X POST http://localhost:8080/pasteleria/login -H "X-CSRF-TOKEN: T1" -d "emailDTO=pastelera@pasteleriapri.com&passwordDTO=Pasteleria1!"` -> 302; la cookie cambió.
3. Repetir el paso 1 -> un token `T2` de la sesión nueva (cualquier valor que devuelva es aceptado; `T1` ya no).
4. `curl.exe -c jar.txt -b jar.txt -i -X POST http://localhost:8080/api/pasteleria/admin/product -H "X-CSRF-TOKEN: T2" -F prodNameDTO=Prueba -F prodPriceDTO=10 -F prodDescriptionDTO=x` -> 201.
5. Lo mismo sin la cabecera -> 403 con "Tu sesión venció o la petición ya no es válida. Vuelve a intentarlo.". Con `T1` en lugar de `T2` -> 403.

**Invitado (RF-8, RF-24)**: pedir el token con un jar nuevo, y `POST /api/pasteleria/order/create` con `Content-Type: application/json`, el token en la cabecera y un cuerpo con un producto existente -> 201 con `clientDTO` nulo; sin cabecera -> 403; con un `clientIdDTO` -> 403 "No tienes permiso para realizar esta acción.".

**CORS (RF-24)**: desde una página servida en otro origen (por ejemplo `python -m http.server 9000` con un HTML que haga `fetch('http://localhost:8080/api/pasteleria/csrf')`), la consola del navegador debe mostrar el bloqueo de CORS y la respuesta no debe traer `Access-Control-Allow-Origin`.

**Registro y logs (RNF-4)**: buscar `T1`/`T2` en la salida del servidor: no deben aparecer. Revisar a ojo el español neutro de los mensajes nuevos (RNF-1).

**Para aprobación del usuario (T12)**: cambio de la "Deuda conocida" de `docs/constitution.md` (la API abierta pasa a resuelta; se conservan el riesgo de órdenes falsas sin sesión y el principal no `Serializable`), ajustes de `CLAUDE.md` (sección Security: la API exige sesión y CSRF, formato único de errores, `ApiOwnership`, `TestAuth.noRole()`, tests de API con `csrf().asHeader()`; corregir "not RuntimeException") y el estado de `MEMORY.md`.
