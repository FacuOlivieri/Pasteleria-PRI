# Plan 002 — Seguridad de la web: inicio de sesión real, CSRF y roles

Spec: `specs/002-spring-security-web/spec.md` (aprobada, 31 RF, 5 RNF, sin dudas abiertas).

## Dependencias a aprobar (REQUIEREN APROBACIÓN, constitución #1)

Sin esta aprobación no arranca ninguna tarea. Las dos van sin `<version>`: las gestiona el BOM de `spring-boot-starter-parent` 4.1.0.

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-security</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-security-test</artifactId>
    <scope>test</scope>
</dependency>
```

| Dependencia | Por qué |
|---|---|
| `spring-boot-starter-security` (compile) | Trae la cadena de filtros, `formLogin`, logout, renovación de sesión, CSRF y autorización por ruta. Es el "marco de seguridad" que la spec 001 dejó pendiente. Hoy solo está `spring-security-crypto` (solo el `PasswordEncoder`, sin filtros). El starter incluye `spring-security-crypto` de forma transitiva; el `<dependency>` explícito de la 001 puede quedarse tal cual (no se toca) o quitarse como limpieza: lo decide el usuario. |
| `spring-boot-starter-security-test` (test) | Starter oficial de Boot 4 para testear Spring Security (verificado en la documentación de Boot 4): trae `spring-security-test` (`csrf()`, `authentication(...)`, `csrf().useInvalidToken()`) y la autoconfiguración que engancha la seguridad a MockMvc. Sin esto los tests tendrían que fabricar tokens y sesiones a mano. |

- **Descartada:** escribir a mano el filtro de sesión, el token CSRF y el manejo de roles. Es código de seguridad propio y sin auditar; justo lo que la spec quiere dejar de tener (el `AdminInterceptor` actual).
- **Descartada:** `thymeleaf-extras-springsecurity` (`sec:authorize`). `GlobalWebModelAdvice` ya entrega `loggedClient` e `isAdmin` a las vistas; no hace falta otra dependencia.
- **Descartada para esta spec:** Spring Session (compartir sesión entre servidores): spec 004.
- **Resuelto (2026-12-13):** el usuario aprobó `spring-boot-starter-security` y `spring-boot-starter-security-test` (test). El `spring-security-crypto` explícito de la 001 se deja tal cual. No se usa `spring-security-test` suelto.

## APIs de Spring Security 7 / Boot 4.1 marcadas "A VERIFICAR en la tarea"

No tuve acceso a las herramientas de Context7 en esta fase, así que ninguna de estas firmas está confirmada. Cada tarea que las usa empieza consultando la documentación (o compilando) antes de escribir código. Nada de esto cambia el diseño; cambia, como mucho, un nombre de método.

| # | A VERIFICAR | Tarea |
|---|---|---|
| V1 | Artefacto de test: RESUELTO, es `spring-boot-starter-security-test`. Falta confirmar al compilar que `@AutoConfigureMockMvc` (paquete `org.springframework.boot.webmvc.test.autoconfigure`) engancha la cadena de filtros de seguridad en MockMvc (existe `SecurityMockMvcAutoConfiguration` en `org.springframework.boot.security.test.autoconfigure.webmvc`). | T1 |
| V2 | `SecurityFilterChain` como `@Bean` con `HttpSecurity` y DSL con lambdas; si `@EnableWebSecurity` hace falta explícito con Boot 4. | T1 |
| V3 | Matchers por ruta y método: `PathPatternRequestMatcher.withDefaults().matcher(HttpMethod, patrón)` (Security 7) o `requestMatchers(HttpMethod, String...)`. Que `/foo/**` también coincide con `/foo`. | T5 |
| V4 | `AuthorizationManager`: nombre del método a implementar (`check` o `authorize`) y tipo de retorno (`AuthorizationDecision` o `AuthorizationResult`), para `anyRequest().access((authSupplier, ctx) -> ...)`. | T5 |
| V5 | Que el `AuthenticationProvider` expuesto como bean evita el usuario en memoria con contraseña generada (`UserDetailsServiceAutoConfiguration` se retira y desaparece la línea "Using generated security password" del log). | T2 |
| V6 | DSL de `formLogin`: `loginPage`, `loginProcessingUrl`, `usernameParameter("emailDTO")`, `passwordParameter("passwordDTO")`, `successHandler`, `failureHandler`. | T3 |
| V7 | Estrategia de sesión: que el valor por defecto es `changeSessionId` (sesión de contenedor, conserva los atributos y por tanto el `@SessionScope`) y el DSL exacto para declararla explícita (`sessionManagement(s -> s.sessionFixation(...))`). | T3 |
| V8 | `SessionFlashMapManager.saveOutputFlashMap(...)` usado desde un filtro (fuera del `DispatcherServlet`): que el mensaje llega a la página siguiente, y que `MvcResult.getFlashMap()` queda vacío en esas respuestas (los tests lo leen con un segundo GET en la misma sesión). | T3 |
| V9 | DSL de `logout`: `logoutRequestMatcher` solo POST, `invalidateHttpSession(true)`, `logoutSuccessHandler`; que un GET a la ruta no la intercepta y llega a MVC. | T4 |
| V10 | `exceptionHandling`: `authenticationEntryPoint`, `defaultAuthenticationEntryPointFor(entryPoint, matcher)`, `accessDeniedHandler`, `RequestMatcherDelegatingAccessDeniedHandler`, `AccessDeniedHandlerImpl.setErrorPage(...)` (hace `forward` y fija 403) y el atributo `WebAttributes.ACCESS_DENIED_403`. | T5, T6 |
| V11 | `@AuthenticationPrincipal ClientDTO` en controllers y en métodos `@ModelAttribute` de `@ControllerAdvice`: devuelve `null` si el principal es el anónimo (`String`). | T7 |
| V12 | `requestCache(...)`: poner `NullRequestCache` (no guardar la petición pedida) y confirmar si la versión 7 agrega el parámetro `?continue` a las redirecciones. | T1 |
| V13 | `AuthenticationTrustResolver` / forma de reconocer "autenticado de verdad" (no `AnonymousAuthenticationToken`). | T5 |
| V14 | `csrf(...)`: `requireCsrfProtectionMatcher(RequestMatcher)`; que el token por defecto sigue en sesión (`HttpSessionCsrfTokenRepository`); que al iniciar y cerrar sesión se descarta (`CsrfAuthenticationStrategy`, `CsrfLogoutHandler`); que `${_csrf.token}` / `${_csrf.headerName}` están como atributo de la petición en Thymeleaf y que `th:action` agrega solo el hidden en los POST. | T10 |
| V15 | `SecurityMockMvcRequestPostProcessors`: `authentication(...)`, `csrf()`, `csrf().asHeader()`, `csrf().useInvalidToken()`. | T5, T10 |
| V16 | Consola H2 con el módulo `spring-boot-h2console` de Boot 4: ruta por defecto `/h2-console` (`spring.h2.console.path`), `securityMatcher("/h2-console/**")`, `headers(h -> h.frameOptions(f -> f.sameOrigin()))`. | T9 |
| V17 | `_csrf` dentro de un formulario `multipart/form-data` (formulario de producto del panel): el `CsrfFilter` lee `request.getParameter("_csrf")` antes del `DispatcherServlet`; en Tomcat real hay que comprobar que parsea el multipart ahí. MockMvc no lo demuestra. | T10 y verificación manual |

## Archivos y responsabilidades

Convención del proyecto: clases de infraestructura en `config/`, funciones puras en `helpers/`. Sin paquete nuevo.

### Nuevos

| Capa | Archivo | Responsabilidad | RF |
|---|---|---|---|
| config | `config/SecurityConfig.java` | `@Configuration` con el `SecurityFilterChain` de la web. Solo cablea: regla de acceso, formLogin, logout, CSRF, sesión, manejo de errores y filtros. Métodos privados chicos por bloque (SOLID). | RF-1..RF-8, RF-11, RF-14, RF-16..RF-21, RF-27, RF-28, RF-31 |
| config | `config/RouteAccess.java` | **El único lugar donde se decide quién entra a qué.** Lista ordenada de reglas (matcher -> `PUBLIC` / `AUTHENTICATED` / `ADMIN`) con "cualquier otra" = `AUTHENTICATED`. Expone `levelFor(request)`, `isGranted(request, authentication)` y se adapta a `AuthorizationManager` para `authorizeHttpRequests`. | RF-1..RF-4, RF-6, RF-8..RF-10, RF-28, RF-31 |
| config | `config/CsrfRequiredMatcher.java` | `RequestMatcher` que decide si una petición debe llevar token. Usa `RouteAccess` para que un rechazo por permisos gane al de CSRF (RF-6, RF-8). | RF-6, RF-8, RF-17, RF-18, RF-21, RF-27, RF-28 |
| config | `config/ClientAuthenticationProvider.java` | `AuthenticationProvider` (bean): valida email y contraseña con `IClientService.login` (conserva las guardas de la 001: null, más de 72 bytes, mayúsculas) y devuelve un `UsernamePasswordAuthenticationToken` cuyo principal es el `ClientDTO` sin contraseña y cuya autoridad es `ROLE_<rol>`. Cualquier fallo, en blanco o excedido -> `BadCredentialsException` (mismo resultado en todos los casos). | RF-11, RF-12, RF-13 |
| config | `config/LoginSuccessHandler.java` | Tras autenticar: redirige a `LoginOrigin.targetOrHome(request.getParameter("origin"))`. | RF-7, RF-25 |
| config | `config/LoginFailureHandler.java` | Redirige a `/pasteleria/login` con flash `loginError` = "El email o la contraseña no son correctos." y `loginFormDTO` con solo el email (nunca la contraseña). Conserva `origin` si es válido. | RF-12, RF-13 |
| config | `config/AppLogoutSuccessHandler.java` | Redirige a `/pasteleria`. Agrega el flash `pageMessage` = "Cerraste sesión." solo si había una persona autenticada. | RF-16, RF-17 |
| config | `config/LoginRedirectEntryPoint.java` | `AuthenticationEntryPoint` para rutas de la web: redirige a `/pasteleria/login` con flash `loginNotice` = "Inicia sesión para continuar." y, si la petición era de lectura y la ruta es un origen válido, con `?origin=`. | RF-6 |
| config | `config/AuthenticatedLoginRedirectFilter.java` | Filtro previo a `CsrfFilter`: si ya hay una persona autenticada y la ruta es `/pasteleria/login` (GET o POST), responde con redirect a `/pasteleria` sin procesar nada. | RF-14 |
| config | `config/SecurityFlash.java` | Utilidad estática: guarda atributos flash con `SessionFlashMapManager` y redirige. La usan el entry point, el fallo de login y el logout (un solo mecanismo en lugar de tres copias). | RF-6, RF-12, RF-16 |
| config | `config/DevH2ConsoleSecurityConfig.java` | `@Profile("dev")`. Segunda cadena, `@Order(1)`, solo para `/h2-console/**`: permite todo, sin CSRF, con `frameOptions.sameOrigin()`. | RF-5 |
| helpers | `helpers/LoginOrigin.java` | Función pura: `Optional<String> sanitize(String raw)` y `String targetOrHome(String raw)`. Implementa "ruta interna válida" de la spec. | RF-7, RF-25 |
| controller/web | `controller/web/ErrorWebController.java` | `GET /pasteleria/error/forbidden` -> vista `error/forbidden`, con `@ResponseStatus(FORBIDDEN)`. Elige el mensaje según la excepción guardada por Security (`CsrfException` o permisos). Se agrega a `GlobalWebModelAdvice`. | RF-8, RF-21 |
| template | `templates/error/forbidden.html` | Página 403 con layout. Dos textos exactos (ver Interfaz) y enlace a la página de inicio. | RF-8, RF-21 |
| test | `src/test/.../support/TestAuth.java` | Helper de tests: `TestAuth.admin()`, `TestAuth.client()`, `TestAuth.asClient(Client)` -> `RequestPostProcessor` que arma el `Authentication` con un `ClientDTO` de principal y `ROLE_ADMIN` / `ROLE_CLIENT`. | RNF-5 |

### Modificados

| Capa | Archivo | Cambio | RF |
|---|---|---|---|
| config | `pom.xml` | Las dos dependencias de arriba. | — |
| config | `application.properties` | `server.servlet.session.timeout=2h`, `server.servlet.session.cookie.http-only=true`, `server.servlet.session.cookie.same-site=lax`. Los demás perfiles heredan; el timeout se cambia con la propiedad estándar (o variable de entorno) sin tocar código. | RF-30, RNF-1 |
| controller/web | `LoginWebController.java` | Queda solo `GET /pasteleria/login` (calcula `origin` válido para el hidden). Se van `POST /login` (lo hace el filtro) y el cuerpo de logout. `POST /pasteleria/logout` queda como declaración de la ruta sin lógica (ver decisión 7). Deja de usar `IClientService`. | RF-7, RF-11, RF-17 |
| controller/web | `HomeWebController.java` | `home(Model, @AuthenticationPrincipal ClientDTO)`: si el principal es ADMIN -> `redirect:/pasteleria/admin`. Deja de usar `IClientService`. | RF-2, RF-7 |
| controller/web | `GlobalWebModelAdvice.java` | `loggedClient` e `isAdmin` salen del principal (`@AuthenticationPrincipal`), no de `IClientService`. Se agrega `ErrorWebController` a `assignableTypes`. Se actualiza el javadoc ("`AdminInterceptor` guarda..." ya no existe). | RF-15 |
| controller/web | `CheckoutWebController.java` | `form` y `place` reciben `@AuthenticationPrincipal ClientDTO client` (puede ser `null`) y se lo pasan al servicio. | RF-22, RF-23 |
| controller/web | `AdminWebController.java` | Solo el javadoc: ya no menciona `AdminInterceptor`, sino la regla de `RouteAccess`. Sin cambios de comportamiento. | RF-9 |
| service | `ICheckoutService.java`, `CheckoutService.java` | `prefillForm(ClientDTO client)` y `placeOrder(CheckoutFormDTO form, ClientDTO client)`. Se quita el `@Autowired IClientService`. `client == null` = invitado: orden sin cliente, igual que hoy. | RF-22, RF-23, RF-24 |
| service | `IClientService.java`, `ClientService.java` | Se quitan `recordLogin`, `getLoggedClient`, `logout`, el campo `loggedClient` y `@SessionScope` (ver tabla de usos más abajo). Se conservan el resto, y `login` (lo usa el provider). | RF-11, RF-16 |
| template | `fragments/layout.html` (`head`) | Dos `<meta>`: `_csrf` y `_csrf_header` (solo si `_csrf != null`) para que `cart.js` los lea. Comentarios que nombran `AdminInterceptor` -> la regla de rutas. | RF-19 |
| template | `client/login.html` | `<input type="hidden" name="origin" th:if="${origin != null}" th:value="${origin}">`. El resto igual (los `th:action` ya llevan el token). | RF-7, RF-25 |
| template | `checkout/form.html` | El enlace "Iniciá sesión" pasa a `@{/pasteleria/login(origin='/pasteleria/checkout')}`. | RF-25 |
| static | `static/js/cart.js` | Lee el token de los `<meta>` y lo manda en el header de `fetch`; si `!response.ok`, no toca el carrito y muestra el aviso de RF-29. Se borra el comentario "No CSRF token is sent". | RF-19, RF-29 |
| static | `static/css/base.css` | Variante `.page-alert--error` (hoy existe `.page-alert--ok` y `.form-alert--error`). | RF-29 |

### Eliminados

| Archivo | Por qué |
|---|---|
| `config/AdminInterceptor.java` | Lo reemplaza `RouteAccess`. Era el único chequeo de rol aparte (criterio de finalización: permisos en un solo lugar). |
| `config/WebMvcConfig.java` | Solo registraba el interceptor. No tiene otra función. |

### Sin cambios (verificado leyendo el código)

`entity/Client`, `entity/ClientRole`, `repository/ClientRepository`, `helpers/Mapper` (`toClientDTO` ya no copia contraseña, el principal sale limpio por la 001), `CartService` (sigue `@SessionScope`), `CartRestController`, `AdminProductRestController`, `ClientRestController`, `UploadWebConfig`, `PasswordEncoderConfig`, `DevDataSeeder`, `Validator`.

## Mapa RF -> componente

| RF | Componente | Tarea |
|---|---|---|
| RF-1, RF-2 | `RouteAccess` (nivel `PUBLIC`) + `HomeWebController` (ADMIN al panel) | T5, T7 |
| RF-3, RF-4 | `RouteAccess` (`ADMIN`; "cualquier otra" = `AUTHENTICATED`) | T5 |
| RF-5 | `DevH2ConsoleSecurityConfig` (solo dev) + `RouteAccess` ("otra" en el resto de perfiles) | T9 |
| RF-6 | `LoginRedirectEntryPoint` + `CsrfRequiredMatcher` (permisos antes que CSRF) | T5, T10 |
| RF-7, RF-25 | `LoginOrigin`, `LoginSuccessHandler`, hidden `origin`, enlace del checkout | T2, T3, T8 |
| RF-8 | `ErrorWebController` + `error/forbidden.html` + `RouteAccess` | T6 |
| RF-9 | `RouteAccess` (ADMIN) sin tocar `AdminWebController` | T5 |
| RF-10 | `RouteAccess` + error 404 habitual | T5, T6 |
| RF-11, RF-12, RF-13 | `ClientAuthenticationProvider`, `LoginFailureHandler`, formLogin | T2, T3 |
| RF-14 | `AuthenticatedLoginRedirectFilter` | T8 |
| RF-15 | `GlobalWebModelAdvice` desde el principal | T7 |
| RF-16, RF-17 | `AppLogoutSuccessHandler`, logout de Security, ruta `POST` declarada (405 en GET) | T4 |
| RF-18, RF-19 | CSRF activo + `CsrfRequiredMatcher`, `th:action` (hidden automático), `<meta>` + `cart.js` | T10, T11 |
| RF-20 | Token en sesión + rotación en login/logout | T10 |
| RF-21 | `ErrorWebController` (mensaje de CSRF) + `CsrfRequiredMatcher` | T6, T10 |
| RF-22, RF-23, RF-24 | `CheckoutService(client)` + `CheckoutWebController` + permisos públicos del checkout | T7, T12 |
| RF-26 | Estrategia de sesión que conserva atributos (`changeSessionId`) | T3, T12 |
| RF-27 | `CsrfRequiredMatcher` (exenta `/api/pasteleria/**` salvo admin y carrito) + `RouteAccess` (`PUBLIC`) | T5, T10 |
| RF-28 | `RouteAccess` (admin API = ADMIN, 403 para el resto) + CSRF en la API de admin y del carrito | T5, T6, T10, T11 |
| RF-29 | `cart.js` + `.page-alert--error` | T11 |
| RF-30 | `server.servlet.session.timeout=2h` + test que simula el vencimiento | T1, T9 |
| RF-31 | `RouteAccess` (cerrado por defecto) + ruta de prueba no listada | T5 |
| RNF-1 | propiedades de cookie | T1 |
| RNF-2 | HttpSession (token fuera de URL) + test de URL/redirecciones/log | T10 |
| RNF-3 | BCrypt sin cambios; medición manual | T12 |
| RNF-4 | Textos nuevos en español neutro (revisión manual) | T12 |
| RNF-5 | Suite verde en cada tarea | todas |

## Matriz de rutas (la que implementa `RouteAccess`)

La primera fila que coincide gana. "Nivel" lo decide `RouteAccess`; "CSRF" lo decide `CsrfRequiredMatcher` solo para métodos que modifican datos (POST, PUT, PATCH, DELETE) y solo si el nivel le da acceso a la persona (si no, gana RF-6 o RF-8).

| # | Ruta | Métodos | Nivel | CSRF | RF |
|---|---|---|---|---|---|
| 1 | `/pasteleria/admin/**` | todos | `ADMIN` | sí | RF-3, RF-9, RF-18 |
| 2 | `/api/pasteleria/admin/**` | todos | `ADMIN` (guest y CLIENT reciben 403, no redirect) | sí | RF-28 |
| 3 | `/api/pasteleria/cart/**` | todos | `PUBLIC` | sí | RF-1, RF-28 |
| 4 | `/api/pasteleria/**` (el resto) | todos | `PUBLIC` | **no** (temporal, hasta la spec 003) | RF-27 |
| 5 | `/`, `/pasteleria` | GET | `PUBLIC` | — | RF-1 |
| 6 | `/pasteleria/contact` | POST | `PUBLIC` | sí | RF-1, RF-18 |
| 7 | `/pasteleria/product`, `/pasteleria/product/**` | GET | `PUBLIC` | — | RF-1 |
| 8 | `/pasteleria/cart`, `/pasteleria/cart/**` | todos | `PUBLIC` | sí | RF-1, RF-18 |
| 9 | `/pasteleria/checkout`, `/pasteleria/checkout/**` | todos | `PUBLIC` | sí | RF-1, RF-24 |
| 10 | `/pasteleria/client/new` | GET | `PUBLIC` | — | RF-1 |
| 11 | `/pasteleria/client` | POST | `PUBLIC` | sí | RF-1, RF-18 |
| 12 | `/pasteleria/login` | GET, POST | `PUBLIC`; si ya hay sesión, redirect a `/pasteleria` antes de CSRF | sí (salvo autenticado) | RF-1, RF-14 |
| 13 | `/pasteleria/logout` | todos (GET termina en 405 en MVC) | `PUBLIC` | **no** | RF-17 |
| 14 | `/css/**`, `/js/**`, `/images/**`, `/uploads/**`, `/error`, `/favicon.ico` | todos | `PUBLIC` | — | RF-1 |
| 15 | `/h2-console/**` | todos | solo perfil `dev`: cadena propia, abierta y sin CSRF. Otros perfiles: cae en la fila 16 | no (solo dev) | RF-5 |
| 16 | **cualquier otra** (incluye `/pasteleria/`, `/pasteleria/error/forbidden` accedida directo, rutas nuevas y las que no existen) | todos | `AUTHENTICATED` | sí | RF-4, RF-31 |

Notas:
- Las filas 5 a 11 son **listas exactas**, no `/pasteleria/**`: el `/**` general es justo lo que dejaría abiertas las rutas nuevas.
- `/pasteleria/error/forbidden` es PÚBLICA en `RouteAccess` (corregido en T6): `authorizeHttpRequests` también se aplica a los dispatch FORWARD, así que, si exigiera sesión, un invitado con un 403 de CSRF iría al login en vez de ver el mensaje.
- Respuesta cuando no se cumple el nivel: un invitado en la API de admin (fila 2) recibe 403; en cualquier otra ruta de la web, redirect al login con mensaje (RF-6). Un autenticado sin rol recibe 403 con la página de RF-8 (en la API de admin, 403 sin página).

## Funciones puras

Ninguna lleva "hoy": no hay reglas de fecha (el vencimiento de sesión lo hace el contenedor).

```java
// helpers/LoginOrigin
static final String HOME     = "/pasteleria";
static final String CHECKOUT = "/pasteleria/checkout";
public static Optional<String> sanitize(String raw)   // ruta interna válida o vacío
public static String targetOrHome(String raw)         // sanitize(raw).orElse(HOME)

// config/RouteAccess
enum Level { PUBLIC, AUTHENTICATED, ADMIN }
Level levelFor(HttpServletRequest request)
boolean isGranted(HttpServletRequest request, Authentication authentication)
```

## Algoritmos (pseudocódigo)

### Validar el destino del login (`LoginOrigin.sanitize`)

La spec define "ruta interna válida". Se valida **el string completo** y se rechaza por exceso: ante la duda, no se recuerda y se va al inicio (RF-7).

```
sanitize(raw):
  si raw == null                                      -> vacío
  si !raw.startsWith("/pasteleria/")                  -> vacío   // cubre "https://", "//otro", "/api/...", "pasteleria/x"
  si raw contiene '\\'                                -> vacío
  si raw contiene '%'                                 -> vacío   // cualquier codificación (%2f, %5c, %0a, %2e%2e) puede esconder lo prohibido
  si raw contiene ';'                                 -> vacío   // parámetros de ruta (";jsessionid")
  si algún char < 0x20 o == 0x7F                      -> vacío   // incluye \r \n \t
  si raw contiene "//"                                -> vacío   // "/pasteleria//x" y variantes
  si algún segmento (split por '/') es "." o ".."     -> vacío
  si esLoginOLogout(raw)                              -> vacío   // raw == "/pasteleria/login" o empieza con "/pasteleria/login/"; idem "/pasteleria/logout"
  si no                                               -> Optional.of(raw)

targetOrHome(raw) = sanitize(raw).orElse("/pasteleria")
```

- Solo se guarda **la ruta, sin query string**: así no hay nada codificado que validar y el origen no puede arrastrar parámetros.
- `/pasteleria/` (con barra final) es "válido" y termina en `/pasteleria/`, que hoy responde 404 de MVC; es un caso límite sin importancia (la persona ya está autenticada).
- Tras autenticarse el origen es siempre un `redirect` (GET): una escritura nunca se reenvía ni se ejecuta (RF-6).

### Decidir el nivel de una ruta (`RouteAccess`)

```
levelFor(request):
  path = request.getRequestURI() sin el contextPath
  para cada regla en ORDEN (tabla de arriba):
     si regla.coincide(método, path) -> return regla.nivel
  return AUTHENTICATED                                  // default cerrado (RF-4, RF-31)

isGranted(request, auth):
  nivel = levelFor(request)
  PUBLIC        -> true
  AUTHENTICATED -> estaAutenticado(auth)              // no null, isAuthenticated, y no AnonymousAuthenticationToken
  ADMIN         -> estaAutenticado(auth) && tiene autoridad "ROLE_ADMIN"
```

Es la **única** implementación de permisos: `authorizeHttpRequests(a -> a.anyRequest().access((authSupplier, ctx) -> decision(isGranted(ctx.getRequest(), authSupplier.get()))))` y `CsrfRequiredMatcher` la reutilizan.

### Cadena de filtros, en el orden en que importa

```
SecurityContextHolderFilter           (carga el contexto de la sesión)
AuthenticatedLoginRedirectFilter      (antes de Csrf: autenticado + /pasteleria/login -> redirect /pasteleria; RF-14)
CsrfFilter                            (exige token solo donde CsrfRequiredMatcher lo pide)
LogoutFilter                          (POST /pasteleria/logout, exento de CSRF; RF-16, RF-17)
UsernamePasswordAuthenticationFilter  (POST /pasteleria/login; renueva la sesión; RF-11)
AnonymousAuthenticationFilter
ExceptionTranslationFilter            (entry point o acceso denegado)
AuthorizationFilter                   (RouteAccess)
```

### Decidir si una petición exige token (`CsrfRequiredMatcher.matches`)

```
matches(request):
  si método es GET, HEAD, OPTIONS o TRACE                    -> false
  si es POST /pasteleria/logout                              -> false   // RF-17
  si path empieza con /api/pasteleria/ y no es admin/** ni cart/**   -> false   // RF-27 (se borra en la spec 003)
  si !routeAccess.isGranted(request, SecurityContext.auth)   -> false   // RF-6 y RF-8 ganan: que la petición siga a la autorización
  si no                                                      -> true    // RF-18, RF-21, RF-28
```

Por qué hace falta el cuarto paso: `CsrfFilter` va **antes** de `AuthorizationFilter`. Sin él, un invitado que envía un POST sin token a una ruta protegida recibiría el 403 de CSRF en lugar de la redirección al login, y un CLIENT que envía una acción al panel recibiría el error de CSRF en lugar del acceso denegado. La spec pide lo contrario (RF-6, RF-8).

### Flujo de login (sesión, carrito y origen)

```
GET /pasteleria/login[?origin=X]
  LoginWebController: origin = LoginOrigin.sanitize(X).orElse(null)
  vista client/login con hidden "origin" solo si origin != null          // RF-25: el checkout lo manda por enlace

POST /pasteleria/login  (emailDTO, passwordDTO, origin)
  CsrfFilter: token válido  (si ya hay sesión autenticada, el filtro previo ya respondió: RF-14)
  UsernamePasswordAuthenticationFilter -> ClientAuthenticationProvider:
      si email o contraseña en blanco                  -> BadCredentials          // RF-13
      IClientService.login(email, raw)                 -> vacío => BadCredentials // RF-12; incluye >72 bytes (guarda de la 001)
      éxito -> token(principal=ClientDTO sin contraseña, autoridad ROLE_<rol>)
  éxito:
      estrategia de sesión: changeSessionId (la sesión es la misma, el id es otro; conserva el carrito) // RF-11, RF-26
      CsrfAuthenticationStrategy: descarta el token anterior                                         // RF-20
      LoginSuccessHandler: redirect a LoginOrigin.targetOrHome(origin)                                 // RF-7
  fallo:
      LoginFailureHandler: flash loginError + loginFormDTO(email); redirect /pasteleria/login[?origin=<válido>]
```

Un ADMIN sin origen cae en `/pasteleria` y `HomeWebController` lo lleva al panel (RF-2, RF-7): no hay regla nueva en el handler.

### Entry point (invitado en ruta protegida; RF-6)

```
commence(request, response, ex):
  esLectura = método GET o HEAD
  origen = esLectura ? LoginOrigin.sanitize(path de la petición) : vacío
  SecurityFlash.redirect("/pasteleria/login" + (origen ? "?origin=" + urlEncode(origen) : ""),
                         flash{ loginNotice: "Inicia sesión para continuar." })
// para /api/pasteleria/admin/**: Http403ForbiddenEntryPoint (403, sin redirect; RF-28)
```

### Cierre de sesión (RF-16, RF-17)

```
POST /pasteleria/logout   (sin token, sin sesión o con sesión vencida: igual funciona)
  LogoutFilter: invalida la sesión entera (el carrito es un bean de sesión: se pierde) y limpia el contexto
  AppLogoutSuccessHandler:
     eraAutenticada = authentication != null && no anónima
     si eraAutenticada -> flash pageMessage = "Cerraste sesión."
     redirect /pasteleria
GET /pasteleria/logout -> no coincide con el matcher POST -> llega a MVC -> 405 (ruta declarada solo para POST)
```

### Cliente actual para una compra

```
CheckoutWebController.form / place (@AuthenticationPrincipal ClientDTO client)   // null = invitado
  -> checkoutService.prefillForm(client) / placeOrder(form, client)
CheckoutService.placeOrder: clientIdDTO = client != null ? client.getIdClientDTO() : null   // igual que hoy
```

## Cómo se obtiene el cliente actual (sin `loggedClient`)

- **Fuente única:** el `SecurityContext`. El principal es el `ClientDTO` que devolvió `IClientService.login` (ya sin contraseña por `Mapper.toClientDTO`, spec 001 RF-17; con `ordersDTO` en `null`).
- **Controllers:** `@AuthenticationPrincipal ClientDTO client`. Para un invitado el principal es el anónimo (`String`) y el resolver devuelve `null` (A VERIFICAR V11).
- **Servicios:** nunca leen `SecurityContextHolder`. Reciben el `ClientDTO` por parámetro (queda testeable con Mockito y sin acoplar el servicio a la web).
- **Vistas:** `GlobalWebModelAdvice` sigue publicando `loggedClient` e `isAdmin` con los mismos nombres, así que `layout.html`, `checkout/form.html` y `admin/dashboard.html` no cambian por este motivo.
- **`isAdmin` en la vista** se calcula desde el rol del mismo principal. Decide qué se **muestra**, nunca qué se **permite**: eso es solo `RouteAccess`. Se deja dicho en el javadoc.
- **`HomeWebController`** conserva "ADMIN va al panel" (RF-2). No es un permiso: es una redirección de cortesía; si falla, el panel igual exige ADMIN.

## `ClientService`: qué se elimina y qué se conserva

Usos encontrados con `rg` en `src/`:

| Método / campo | Usos | Qué pasa |
|---|---|---|
| `getLoggedClient()` | `AdminInterceptor:35` (se elimina el archivo), `GlobalWebModelAdvice:51,65`, `HomeWebController:39`, `CheckoutService:43,69` | **Se elimina.** Los tres consumidores pasan a recibir el principal (T7). |
| `recordLogin(ClientDTO)` | `LoginWebController:58` | **Se elimina.** El principal lo arma `ClientAuthenticationProvider`. Durante T3 a T6 queda un puente de una línea en `LoginSuccessHandler` (ver "Orden de despliegue"). |
| `logout()` | `LoginWebController:69` | **Se elimina.** Invalidar la sesión lo hace el filtro de logout. |
| campo `loggedClient` y `@SessionScope` | solo dentro de `ClientService` | **Se eliminan.** El servicio pasa a ser singleton; no guardaba nada más por sesión. `ClientRestController` lo inyecta como clase concreta: sin el proxy de sesión funciona igual. |
| `login(email, raw)` | hoy `LoginWebController`; desde T2 `ClientAuthenticationProvider` | **Se conserva** sin cambios (sus tests de la 001 siguen siendo los de las guardas). Se actualiza solo su javadoc. |
| `save`, `emailExists`, `findById`, `findAll`, `deleteById`, `update` | registro web, API REST | Se conservan sin cambios. |

Tests que referencian el servicio: `ClientServiceTest` no usa `recordLogin`, `getLoggedClient` ni `logout` (verificado), así que no cambia. `CheckoutServiceTest` tiene un `@Mock IClientService` sin stubs sobre esos métodos: se quita el mock y se pasa el cliente por parámetro.

## Interfaz

Textos exactos (los que ve la persona y los que verifican los tests):

| Dónde | Texto |
|---|---|
| Invitado en ruta protegida (flash `loginNotice` en el login) | `Inicia sesión para continuar.` |
| Credenciales mal, vacías o excedidas (flash `loginError`) | `El email o la contraseña no son correctos.` (mismo texto de la 001) |
| Acceso denegado, 403 por rol | `No tienes permiso para acceder a esta página.` |
| 403 por CSRF (web) | `Tu sesión venció o el formulario ya no es válido. Vuelve a intentarlo.` + enlace a `/pasteleria` ("Volver al inicio") |
| Cierre de sesión (flash `pageMessage`) | `Cerraste sesión.` |
| Aviso del carrito (JS) | `No se pudo actualizar el carrito. Recarga la página e inténtalo de nuevo.` |

Respuestas HTTP:

- `POST /pasteleria/login` ok: 302 a `origin` válido o `/pasteleria`. Fallo: 302 a `/pasteleria/login` (con `?origin=` si era válido).
- `POST /pasteleria/logout`: 302 a `/pasteleria`. `GET`: 405.
- Invitado en ruta protegida de la web: 302 a `/pasteleria/login`. En `/api/pasteleria/admin/**`: 403.
- CLIENT en `/pasteleria/admin/**`: 403 con la página `error/forbidden`. En `/api/pasteleria/admin/**`: 403 sin página.
- Escritura sin token válido en ruta accesible: web -> 403 con la página `error/forbidden` (texto de CSRF); API del carrito o de admin -> 403 sin cuerpo útil.
- `cart.js` llama a `/api/pasteleria/cart/items/{id}/increment|decrement` con el header del token y trata cualquier respuesta no `ok` como error visible.

## Decisiones

1. **Sesión + `formLogin` de Spring Security sobre la página de login actual, sin JWT** (decidido por el usuario). *Descartada:* mantener el login a mano en el controller y solo agregar CSRF: no renueva la sesión ni invalida al salir, que es el objetivo central.
2. **`ClientAuthenticationProvider` propio que reutiliza `IClientService.login`**, en lugar de un `UserDetailsService` + `DaoAuthenticationProvider`. Así se conservan sin reescribir las guardas de la 001 (null, más de 72 bytes, el mismo `matches`) y sus tests. *Descartada:* `UserDetailsService`: obligaría a cargar un `UserDetails` con el hash en la sesión y a duplicar la guarda de 72 bytes, y `DaoAuthenticationProvider` llamaría a `matches` con una contraseña de 73 bytes antes de que nadie la filtre. Costo asumido: el `DaoAuthenticationProvider` mitiga la diferencia de tiempo entre "email inexistente" y "contraseña errónea" y este no; ya era así hoy y la spec solo pide mensajes idénticos (queda como riesgo conocido, no se cubre).
3. **El principal es el `ClientDTO` sin contraseña**, en lugar de una clase `UserDetails` nueva. Menos código y los mismos nombres de campo que ya usan las vistas. *Descartada:* una clase `AuthenticatedClient`; solo se justificaría si hiciera falta serializar la sesión (ver riesgos: spec 004). Un rol `null` (cuentas viejas) se trata como CLIENT.
4. **Reglas de permisos en una sola clase (`RouteAccess`) con listas exactas y "otra" = autenticado**, usada por la autorización y por el matcher de CSRF. *Descartada:* `requestMatchers(...).permitAll()` en el DSL más un `csrf.ignoringRequestMatchers(...)` aparte: duplica las rutas en dos sitios (los dos se desalinearían) y no permite que RF-6/RF-8 ganen a RF-21. *Descartada:* `/pasteleria/**` público con excepciones: una ruta nueva nacería abierta.
5. **CSRF con el token en la sesión (`HttpSessionCsrfTokenRepository` por defecto)**. Cumple RF-20 sin código: el login rota el token y el logout lo borra junto con la sesión. *Descartada:* repositorio de cookie (`CookieCsrfTokenRepository`): la cookie tendría que ser legible por JS (sin HttpOnly), mientras que con la sesión el token solo viaja en el HTML y en un `<meta>`.
6. **El origen del login viaja en un parámetro `origin` validado, no en la petición guardada de Spring** (`HttpSessionRequestCache`). La caché de Spring guarda la URL completa con query, sobrevive entre visitas (un origen viejo del checkout se aplicaría a un login posterior, contra "inició sesión desde cualquier otra página -> inicio") y, según la versión, agrega `?continue`. Con el parámetro el origen es explícito, caduca solo (vive en el formulario) y se valida con una función pura que cubre exactamente la definición de la spec. Se configura `NullRequestCache`. *Descartada:* guardar el origen en la sesión.
7. **Logout 405 para GET con la ruta `POST /pasteleria/logout` declarada en MVC sin lógica.** El `LogoutFilter` intercepta todo POST antes de MVC; el método del controller no se ejecuta nunca, pero declara la ruta para que un GET reciba el 405 estándar con `Allow: POST`. Se comenta. *Descartada:* un `@GetMapping` que lance `ResponseStatusException(405)` (código explícito pero respuesta no estándar) y desactivar el logout de Security y hacerlo en el controller (reimplementa la invalidación y el borrado del token).
8. **Mensajes por flash (`SecurityFlash`)** para login fallido, entry point y logout, en lugar de `?error` en la URL. Es el mecanismo que la web ya usa (`loginError`, `loginNotice`, `pageMessage`) y conserva el email sin reescribir. *Descartada:* `?error`: sin email prellenado y con un estado en la URL.
9. **Página 403 propia (`ErrorWebController` + `error/forbidden`)** a la que el `AccessDeniedHandlerImpl` hace `forward`; el mismo controller elige el texto según sea `CsrfException` o falta de rol. *Descartada:* la página `error/403.html` de Boot: no distingue los dos mensajes y no pasaría por `GlobalWebModelAdvice` (cabecera mal armada).
10. **Puente temporal** `clientService.recordLogin(...)` en `LoginSuccessHandler` durante T3 a T6, para que cada commit funcione. Se borra en T7. *Descartada:* hacer login, logout, permisos y consumidores en una sola tarea: más de 60 minutos y un commit imposible de revisar.
11. **`CartWebController.safeReturnUrl` no se toca**: es otra validación (redirección tras agregar al carrito) y no está en la spec. Queda anotada la duplicación con `LoginOrigin` como deuda menor.
12. **Vencimiento en el contenedor** (`server.servlet.session.timeout`), sin código propio. *Descartada:* un filtro de inactividad propio.

## Estrategia de tests (`./mvnw test`)

Estilos del proyecto: Mockito para servicios; `@SpringBootTest` + `@AutoConfigureMockMvc` + `@AutoConfigureTestDatabase` + `@ActiveProfiles("test")` para controllers y seguridad.

### Cómo se simula cada persona

| Persona | En MockMvc |
|---|---|
| Invitado | sin post-processor, o con `MockHttpSession` anónima si hay carrito |
| CLIENT | `.with(TestAuth.client())` (principal `ClientDTO` con `roleDTO=CLIENT`, autoridad `ROLE_CLIENT`) |
| ADMIN | `.with(TestAuth.admin())` |
| Login real (renovación de sesión, carrito, origen) | `POST /pasteleria/login` con `.with(csrf())` sobre un `MockHttpSession`, y se compara `session.getId()` antes y después |
| Sesión vencida | `session.invalidate()` y se reutiliza la `MockHttpSession` (MockMvc no aplica el timeout del contenedor; el valor real se verifica por propiedad y a mano) |
| Escritura con token | `.with(csrf())` (formularios) o `.with(csrf().asHeader())` (API) |
| Token inválido | `.with(csrf().useInvalidToken())` |

`TestAuth` usa `ClientDTO` como principal porque los controllers lo piden con `@AuthenticationPrincipal ClientDTO`: el `user(...)` estándar de Security usa un `User` y `@AuthenticationPrincipal ClientDTO` valdría `null`. Para tests de checkout con cuenta, `TestAuth.asClient(Client guardado)` usa el id real.

### Tests nuevos y qué RF cubren

| Test | Estilo | Cubre |
|---|---|---|
| `helpers/LoginOriginTest` | JUnit puro | RF-7: válidos (`/pasteleria/checkout`, `/pasteleria/admin/order/5`), inválidos (`//otro`, `https://x`, `/pasteleria/login`, `/pasteleria/logout`, `\`, `%2f%2f`, `%5c`, `%0a`, salto de línea, `..`, `;`, `null`, vacío, `/api/...`), `targetOrHome`. |
| `config/ClientAuthenticationProviderTest` | Mockito (`@Mock IClientService`) | RF-11, RF-12, RF-13: ok con rol ADMIN y CLIENT (autoridad y principal sin contraseña), rol `null` -> CLIENT, `login` vacío -> `BadCredentials`, email o contraseña en blanco -> `BadCredentials` sin llamar al servicio, contraseña de 73 bytes. |
| `config/RouteAccessTest` | JUnit con `MockHttpServletRequest` | RF-1..RF-4, RF-31: tabla `(método, ruta) -> nivel` de la matriz completa, incluida `/pasteleria/` (barra final), `/pasteleria/x` (no listada), `/h2-console`, `/api/pasteleria/order`, y `isGranted` para invitado/CLIENT/ADMIN. |
| `config/SessionPropertiesTest` | `@SpringBootTest` | RF-30, RNF-1: timeout 2h, `http-only=true`, `same-site=lax` leídos de la configuración real. |
| `controller/web/LoginIntTest` | `@SpringBootTest` + MockMvc + H2 | RF-11 (id de sesión distinto), RF-26 (carrito intacto tras login), RF-12/RF-13 (mismo texto; blanco, contraseña de 73 bytes sin error), RF-7 (origen válido/ inválido), RF-14 (autenticado abre o envía el login: redirect sin cambiar de cuenta, con y sin token). |
| `controller/web/LogoutIntTest` | idem | RF-16 (sesión inválida, carrito perdido, `Cerraste sesión.`), RF-17 (sin token, sin sesión, sesión vencida: termina en inicio sin mensaje; GET -> 405 y no cierra). |
| `controller/web/RoutePermissionsIntTest` | idem | RF-1/RF-2 (rutas públicas para invitado, CLIENT y ADMIN), RF-3, RF-4, RF-6 (login con mensaje y `origin`; escritura no se recuerda), RF-8, RF-9, RF-10, RF-28 (403 en API de admin), RF-31 (ruta de prueba no listada, definida en un `@TestConfiguration` de test). |
| `controller/web/CsrfIntTest` | idem | RF-18 (formularios y rutas que se rechazan sin token), RF-19 (cada página con formulario trae `_csrf` y el `<meta>`), RF-20 (token previo al login o logout deja de servir), RF-21 (403 con el texto de CSRF y sin perder datos), prioridad RF-6/RF-8 sobre RF-21, RF-17/RF-14 exentos, RF-27 (API abierta sin token), RNF-2 (token no está en ninguna URL ni redirección; con `OutputCaptureExtension`, tampoco en el log). |
| `controller/rest/AdminApiCsrfIntTest`, `CartApiCsrfIntTest` | idem | RF-28 (alta/cambio/baja con y sin token, como ADMIN, CLIENT e invitado), RF-29 (el carrito rechazado con 403 no cambia). |
| `controller/web/CheckoutFlowIntTest` | idem + `@MockitoBean IEmailService` | RF-22 (invitado: orden sin cliente), RF-23 (CLIENT y ADMIN: orden con su cuenta y formulario prellenado), RF-24 (recorrido completo como invitado sin pasar por el login), RF-25 (el enlace del checkout trae `origin`), cuenta existente que compra sin iniciar sesión -> orden de invitado. |
| `config/H2ConsoleDevIntTest` | `@SpringBootTest` + MockMvc con `@ActiveProfiles("dev")` | RF-5: sin sesión ni token la ruta no redirige al login (MockMvc no tiene el servlet de la consola: el resultado es el 404 de MVC, no 302); en el perfil `test` la misma ruta redirige al login (en `RoutePermissionsIntTest`). |
| `controller/web/SessionExpiryIntTest` | idem | RF-30: tras invalidar la sesión, lectura pública funciona como invitado, ruta protegida va al login, escritura pública se rechaza por token, logout funciona, carrito vacío. |
| `controller/web/GlobalWebModelAdviceIntTest` (o dentro de `RoutePermissionsIntTest`) | idem | RF-15: la cabecera muestra "Hola, <nombre>" y, para ADMIN, el menú del panel. |
| `service/CheckoutServiceTest` (se adapta) | Mockito | RF-22, RF-23: `placeOrder(form, null)` -> `clientIdDTO` null; `placeOrder(form, client)` -> id del cliente; `prefillForm(null)` vacío; `prefillForm(client)` precargado. |

### Tests existentes que se adaptan

| Test | Qué cambia | Tarea |
|---|---|---|
| `controller/web/ClientWebIntTest` | `register(...)` y `login(...)` pasan a `.with(csrf())`. Los tres tests de login con error ya no leen el flash de `MvcResult` (V8): comprueban el redirect y hacen un segundo `GET /pasteleria/login` en la misma sesión con `model().attribute("loginError", ...)`. `correctLoginRedirectsToHome` se mantiene (302 a `/pasteleria`). `outputNeverContainsPasswordNorHash` conserva la API de clientes (sin CSRF por RF-27) y agrega `csrf()` a los logins. | T3, T10 |
| `controller/rest/ClientControllerIntTest` | **No cambia**: es la API fuera de admin y carrito (RF-27: abierta, sin token). Funciona como prueba de que RF-27 se cumple. Hay que correrla en cada tarea. | T5, T10 |
| `PasteleriaApplicationTests` (sin `@ActiveProfiles`) | No cambia el código. Es la prueba de que el contexto levanta con la cadena de seguridad en un perfil sin `dev` (no existe la cadena de H2). Se corre en T1 y en T9. | T1, T9 |
| `config/PasswordEncoderConfigTest` | No cambia. Comprueba que el bean sigue disponible con Security en el contexto. | T1 |
| `config/DevDataSeederTest` | No cambia (Mockito puro, sin contexto). | — |
| `service/CheckoutServiceTest` | Se quita `@Mock IClientService` y se pasa el cliente por parámetro (ver arriba). | T7 |
| `service/ClientServiceTest`, `helpers/*Test`, `OrderServiceTest`, `ProductServiceTest`, `AdminProductServiceTest` | No cambian. | — |

No hay hoy ningún test del panel de administración ni del checkout web: todos los de RF-3, RF-9 y RF-22..RF-25 son nuevos.

RNF-3 se mide a mano (el costo sigue siendo el de BCrypt costo 10 de la 001). RNF-4 y RNF-1 (la cookie en el navegador) son revisión manual; RNF-1 también tiene el test de propiedades.

## Riesgos

| Riesgo | Mitigación |
|---|---|
| `CsrfFilter` va antes de la autorización y rompería RF-6 y RF-8. | `CsrfRequiredMatcher` consulta `RouteAccess`. Test con invitado y con CLIENT, con y sin token. |
| El carrito (`@SessionScope`) se pierde al renovar la sesión. | Estrategia `changeSessionId` (misma sesión, otro id). Test: carrito con 3 productos antes y después del login (T3) y desde el checkout (T12). Si V7 resultara distinta, se declara explícita. |
| `_csrf` no llega en el formulario `multipart/form-data` de producto con Tomcat real (MockMvc no lo prueba). | V17 + paso manual obligatorio: crear y editar un producto con imagen en el navegador. Fallback sin romper RNF-2: parsear el multipart antes de Spring Security (`MultipartFilter`); **no** poner el token en la URL. |
| El principal `ClientDTO` en la sesión no es `Serializable`. Con sesión en memoria no importa; con Spring Session (spec 004) sí. | Anotado para la 004: hacerlo `Serializable` o usar un principal propio. No se hace ahora (fuera de alcance). |
| Una ruta nueva legítima que se olvida de listar queda cerrada (redirige al login). | Es el comportamiento pedido (RF-31). `RouteAccessTest` es la lista de verdad; falla a la vista en el primer clic. |
| APIs de Security 7 / Boot 4.1 sin confirmar (V1..V17). | Cada tarea verifica antes de escribir; los nombres que cambien se corrigen sin tocar el diseño. |
| El puente `recordLogin` queda olvidado. | T7 lo borra y su "Hecho cuando" incluye que `rg "recordLogin\|getLoggedClient\|logout\(\)" src/main` no devuelve nada fuera de comentarios. |
| La página 403 y los errores del contenedor (`/error`) no pasan por `GlobalWebModelAdvice` (cabecera de invitado aun estando autenticado). | `ErrorWebController` sí está en `assignableTypes`. El 404 habitual de Boot queda como hoy (fuera de alcance tocarlo). |
| Un usuario con la sesión abierta conserva el rol que tenía al entrar (cambio de rol o de cuenta no se refleja). | Aceptado por la spec (Fuera de alcance). |
| Diferencia de tiempo entre email inexistente y contraseña errónea. | Heredado de la 001. Fuera de alcance; anotado. |
| Reinicios de `spring-boot-devtools` cierran las sesiones locales. | Es molestia de desarrollo, no de la spec; se avisa en la verificación manual. |

## Orden de despliegue (cada paso compila y deja `./mvnw test` en verde)

1. **T1** Dependencias + cadena **permisiva** (todo permitido, CSRF apagado, `NullRequestCache`) + propiedades de sesión. Nada cambia para el usuario; `AdminInterceptor` sigue protegiendo el panel.
2. **T2** Piezas puras (`LoginOrigin`, `ClientAuthenticationProvider`) sin cablear.
3. **T3** El login pasa a Security, con un puente de una línea (`recordLogin`) para que `AdminInterceptor`, la cabecera y el checkout sigan viendo al cliente.
4. **T4** El logout pasa a Security (invalida la sesión; el servicio de sesión desaparece con ella, sin puente).
5. **T5** Entra `RouteAccess` + entry point; se borran `AdminInterceptor` y `WebMvcConfig`. CSRF sigue apagado (los tests existentes que escriben no necesitan token todavía).
6. **T6** Páginas de acceso denegado y errores.
7. **T7** Los consumidores pasan al principal; se borra el puente y los tres métodos del servicio.
8. **T8** Origen del login, enlace del checkout y redirección para quien ya inició sesión (RF-14).
9. **T9** Consola H2 solo en `dev` y vencimiento de sesión.
10. **T10** Se enciende CSRF y, en la misma tarea, todos los tests existentes que escriben pasan a llevar `csrf()`; no queda ningún commit con CSRF encendido y tests rojos.
11. **T11** Carrito: `cart.js` manda el token y muestra el aviso.
12. **T12** Recorridos completos, cierre de deuda y revisión manual.

La razón de dejar CSRF para el final de los permisos: es el único cambio que rompe tests existentes en bloque; lo demás se agrega sin tocarlos.

## Pasos manuales (sin código)

Al terminar T12 y con `./mvnw -Dspring.profiles.active=dev spring-boot:run` (no hace falta recrear la base: no cambia el esquema):

- Invitado: catálogo, carrito (agregar, sumar y restar con los botones, quitar, vaciar), checkout y compra sin cuenta.
- Cliente: iniciar sesión desde el enlace del checkout, volver ahí con el carrito, comprar, cerrar sesión (ver "Cerraste sesión." y carrito vacío).
- ADMIN (`pastelera@pasteleriapri.com` / `Pasteleria1!`): entrar al panel; **crear y editar un producto con imagen** (V17); cambiar el estado de una orden; un CLIENT ve "No tienes permiso para acceder a esta página.".
- Herramientas del navegador: el identificador de sesión cambia al iniciar sesión y deja de servir al cerrar; la cookie es HttpOnly y SameSite=Lax (RNF-1).
- Un formulario con el token borrado muestra el texto de RF-21; el botón de sumar con la sesión vencida muestra el aviso de RF-29.
- `/h2-console` abre en `dev` y redirige al login con `-Dspring.profiles.active=local`.
- Medir que iniciar sesión tarda menos de 1 segundo (RNF-3), revisar el español neutro de los textos nuevos (RNF-4) y buscar el token en el log (RNF-2).
- Propuestas para aprobar del usuario: la nueva "Deuda conocida" de `docs/constitution.md`, el cambio de `CLAUDE.md` (ya no existe `loggedClient` ni `AdminInterceptor`) y el estado de `MEMORY.md`.
