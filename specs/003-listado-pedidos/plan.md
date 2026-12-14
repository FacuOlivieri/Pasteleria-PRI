# Plan 003 — Listado de pedidos: orden por fecha y filtro por estado
Estado: aprobado

Spec: `specs/003-listado-pedidos/spec.md` (aprobada, 16 RF, 3 RNF).

## Dependencias

Ninguna. Todo sale de lo que ya está en el `pom.xml` (Spring Data `Sort`, Thymeleaf, Spring MVC, Mockito, MockMvc).

## Lo que el código dice hoy (verificado leyendo `src/`)

- `Order.orderDate` es `LocalDate`: **solo fecha, sin hora** (`OrderService.createNewOrder` hace `LocalDate.now()`). Todos los pedidos del mismo día empatan por fecha, así que dentro de un día el orden lo decide el desempate por número (RF-2) y no es un caso raro sino el caso normal. El caso límite de la spec dice "misma fecha y hora"; con este campo es "misma fecha". No cambia ninguna regla.
- La propiedad del número de pedido en la entidad se llama `idOrder` (no `id`), y la del estado `orderState`. Esos son los nombres que usa Spring Data.
- `IOrderService.findAll()` tiene tres llamadores: `OrderRestController` (`GET` de todos los pedidos; inyecta la clase concreta `OrderService`), `AdminWebController.dashboard` (`findAll().size()` para el contador) y `AdminWebController.orderList`. Los dos primeros **no deben cambiar**; solo `orderList` pasa al método nuevo. `findAll()` queda tal cual (sin orden garantizado).
- `AdminWebController`: `changeOrderState` y `notifyCustomer` ya redirigen a `redirect:/pasteleria/admin/order/{id}` con flash `adminMessage` / `adminError`. `orderDetail` ya publica `orderStates = OrderState.values()`.
- `order-detail.html`: enlace "Volver a pedidos" (línea 27) y dos formularios `th:action` (líneas 75 y 94), que ya llevan el `_csrf` oculto solos. El `<select name="orderState">` del formulario de estado es **el nuevo estado del pedido**, no el filtro (ojo con la confusión de nombres, ver riesgos).
- `OrderStateLabels.label(state)` ya da las cinco etiquetas en español; las dos plantillas lo llaman con `T(...)`.
- No existe ningún test del controlador de admin. `OrderServiceTest` es Mockito puro (`@Mock OrderRepository orderRepoMock`, `@InjectMocks OrderService`). Los tests de integración existentes (`RoutePermissionsIntTest`) usan `TestAuth.admin()` y no limpian la base entre tests.
- `AdminInterceptor` ya no existe (spec 002); el javadoc de `AdminWebController` aún lo nombra. Es un resto de la 002, no se toca aquí (ver Observaciones).

## Archivos y responsabilidades

### Nuevos

| Capa | Archivo | Responsabilidad | RF |
|---|---|---|---|
| helpers | `helpers/OrderStateFilter.java` | Función pura que convierte el texto que llega de la dirección en un `OrderState`. `Optional<OrderState> parse(String raw)` e `isInvalid(String raw)`. Sin Spring, sin excepciones. | RF-5..RF-7, RF-12, RF-16 |
| test | `src/test/.../helpers/OrderStateFilterTest.java` | JUnit puro de la función anterior. | RF-5..RF-7, RF-12, RF-16 |
| test | `src/test/.../controller/web/AdminOrderListIntTest.java` | `@SpringBootTest` + MockMvc + H2, `@Transactional` a nivel de clase (cada test revierte sus pedidos; la base de tests se comparte entre clases y otras no limpian). Cubre listado, filtro, avisos y recorrido del filtro por detalle, estado y notificación. | RF-1..RF-16, RNF-2 |

### Modificados

| Capa | Archivo | Cambio | RF |
|---|---|---|---|
| repository | `repository/OrderRepository.java` | Un método derivado con orden por parámetro: `List<Order> findByOrderState(OrderState orderState, Sort sort)`. El "todos con orden" usa `findAll(Sort)`, que ya hereda de `JpaRepository`. | RF-1..RF-3, RF-5, RNF-3 |
| service | `service/IOrderService.java` | `List<OrderDTO> findNewestFirst(OrderState state)` (`state == null` = todos) y `long count()`. `findAll()` no se toca. | RF-1..RF-3, RF-5, RF-6, RF-10, RF-11 |
| service | `service/OrderService.java` | Constante privada `NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "orderDate", "idOrder")`; `findNewestFirst` elige `findAll(NEWEST_FIRST)` o `findByOrderState(state, NEWEST_FIRST)` y mapea con `Mapper.toOrderDTO`; `count()` delega en `orderRepository.count()`. | ídem |
| controller/web | `controller/web/AdminWebController.java` | Ver "Interfaz". `orderList` y `orderDetail` reciben `state` como texto; los dos POST lo reciben también y lo reenvían al redirect con `RedirectAttributes.addAttribute`. Un método privado `redirectToDetail(id, activeState, redirectAttributes)` evita repetir el armado del redirect. | RF-4..RF-16 |
| template | `templates/admin/order-list.html` | Aviso RF-12, `<nav>` con las opciones, línea "Filtro activo", dos estados vacíos distintos, y el enlace "Ver" que lleva el filtro. | RF-4..RF-13, RNF-1, RNF-2 |
| template | `templates/admin/order-detail.html` | Un `<input type="hidden" name="state">` en cada uno de los dos formularios y el enlace "Volver a pedidos" con el filtro. | RF-13..RF-16 |
| static | `static/css/admin.css` | **Solo si** la revisión manual muestra que el `<nav>` reutilizando `.admin-toolbar` se ve mal en pantalla angosta. Una regla chica, sin colores nuevos. Por defecto no se toca. | RNF-1 |
| test | `src/test/.../service/OrderServiceTest.java` | Se agregan tests de `findNewestFirst` y `count`. Los existentes no cambian. | RF-1..RF-3, RF-5, RF-6 |

### Sin cambios (verificado)

`entity/Order`, `entity/OrderState`, `helpers/OrderStateLabels`, `helpers/Mapper`, `dto/OrderDTO`, `controller/rest/OrderRestController`, `config/RouteAccess`, `config/SecurityConfig` (la ruta `/pasteleria/admin/**` ya es ADMIN y el parámetro de consulta no la altera), `GlobalWebModelAdvice`, `admin/dashboard.html`.

## Mapa RF -> parte del plan -> prueba

| RF | Parte del plan | Prueba |
|---|---|---|
| RF-1 | `NEWEST_FIRST` (fecha desc) aplicado en la consulta | `OrderServiceTest` (Sort capturado) + `AdminOrderListIntTest` (fechas distintas, insertadas en desorden) |
| RF-2 | `NEWEST_FIRST` (`idOrder` desc como segundo criterio) | ídem, con dos pedidos del mismo día |
| RF-3 | Una sola constante para las dos consultas | `OrderServiceTest` (mismo Sort con y sin estado) + IT con filtro y dos pedidos del mismo día |
| RF-4 | `<nav>` que recorre `orderStates` + "Todos"; etiqueta de `OrderStateLabels` | IT: el HTML trae "Todos" y las cinco etiquetas dentro del `nav` |
| RF-5 | `findByOrderState` | `OrderServiceTest` (delegación) + IT (solo los de ese estado) |
| RF-6 | "Todos" = enlace sin parámetro | IT: `?state=` blanco y sin parámetro devuelven todos |
| RF-7 | Parámetro ausente -> `parse` vacío | IT: GET sin parámetro |
| RF-8 | Línea "Filtro activo: ..." + `aria-current` en la opción activa | IT: texto presente con filtro y ausente sin filtro |
| RF-9 | El filtro es el parámetro `state` de un GET; las opciones son enlaces | IT: dos GET iguales dan lo mismo; los `href` del nav llevan `state=`. Atrás y recargar: manual |
| RF-10 | Estado vacío "No hay pedidos en este estado" con el nav visible | IT: filtro sin pedidos en ese estado pero con pedidos en otros |
| RF-11 | `noOrdersAtAll` (usa `count()`), estado vacío actual | IT: base sin pedidos, con y sin filtro |
| RF-12 | `OrderStateFilter.isInvalid` + aviso, y lista completa | `OrderStateFilterTest` + IT: aviso, todos los pedidos y sin línea "Filtro activo" |
| RF-13 | Enlace "Ver" con `state` | IT: el `href` de cada fila del listado filtrado |
| RF-14 | Hidden `state` en los dos formularios + `redirectToDetail` | IT: POST state y POST notify (éxito y falla del mail) redirigen a `/order/{id}?state=...` |
| RF-15 | "Volver a pedidos" con `state` o sin él | IT: el `href` del detalle con y sin filtro |
| RF-16 | `parse` descarta el inválido sin aviso | IT: detalle con `state=xyz` -> "Volver" sin parámetro y sin aviso; POST con inválido -> redirect sin parámetro |
| RNF-1 | No se tocan columnas, etiquetas ni estilos; solo se agrega el nav | Revisión manual |
| RNF-2 | `<nav aria-label>` + enlaces nativos | IT (el `aria-label` está) + manual (Tab y Enter) |
| RNF-3 | Filtro y orden en la consulta | `OrderServiceTest` (el servicio no llama a `findAll()` sin parámetros y filtra en Java: verifica que se usa `findByOrderState`) |

Criterios de finalización de la spec: "todo RF con prueba" = tabla de arriba; "orden y filtros en el panel" y "recorrido con el mismo filtro" = IT + paso manual; "estado inválido no rompe" = IT de RF-12; "no se cambió ningún permiso" = `RoutePermissionsIntTest` sin modificar sigue verde y el IT nuevo comprueba que un CLIENT recibe 403 y un invitado va al login en `/pasteleria/admin/order?state=preparation`; "suite completa" = `./mvnw test`.

## Funciones puras

Ninguna lleva "hoy": no hay reglas de fecha, solo un orden.

```java
// helpers/OrderStateFilter
public static Optional<OrderState> parse(String raw)   // estado válido o vacío
public static boolean isInvalid(String raw)            // hay texto, pero no es un estado
```

## Algoritmos (pseudocódigo)

### Convertir el parámetro (`OrderStateFilter`)

```
parse(raw):
  si raw == null o raw.isBlank()               -> vacío        // sin filtro: "Todos"
  para cada s en OrderState.values():
     si s.name().equals(raw)                   -> Optional.of(s)   // comparación exacta, sin trim ni mayúsculas
  -> vacío                                                        // incluye "PREPARATION", " preparation", "a,b", "<script>"

isInvalid(raw) = raw != null && !raw.isBlank() && parse(raw).isEmpty()
```

No se usa `OrderState.valueOf` + `catch`: es lo mismo con una excepción de por medio. Tampoco se deja que Spring convierta el parámetro (`@RequestParam OrderState`): un valor inválido sería un 400 antes de entrar al método, justo lo que RF-12 prohíbe.

### Listado (`GET /pasteleria/admin/order`)

```
activeState   = OrderStateFilter.parse(state).orElse(null)
orders        = orderService.findNewestFirst(activeState)
noOrdersAtAll = orders.isEmpty() && (activeState == null || orderService.count() == 0)
model: orders, orderStates, activeState, invalidState = isInvalid(state), noOrdersAtAll
```

`count()` solo se consulta cuando el resultado vino vacío con filtro activo: distingue RF-10 ("hay pedidos, pero no en este estado") de RF-11 ("no hay ninguno").

### Servicio

```
findNewestFirst(state):
  orders = state == null ? orderRepository.findAll(NEWEST_FIRST)
                         : orderRepository.findByOrderState(state, NEWEST_FIRST)
  return orders mapeados con Mapper.toOrderDTO
```

### Detalle y acciones (`GET .../order/{id}`, `POST .../state`, `POST .../notify`)

```
orderDetail(id, state):  model.activeState = parse(state).orElse(null)      // inválido: se ignora, sin aviso (RF-16)
changeOrderState(id, orderState, state, ra):
   orderService.updateOrderState(id, orderState); flash adminMessage
   return redirectToDetail(id, parse(state).orElse(null), ra)
notifyCustomer(id, state, ra):  (igual que hoy)  return redirectToDetail(id, parse(state).orElse(null), ra)
redirectToDetail(id, activeState, ra):
   si activeState != null -> ra.addAttribute("state", activeState.name())
   return "redirect:/pasteleria/admin/order/" + id
```

El valor que viaja en el redirect y en los enlaces **sale siempre de `OrderState.name()`**, nunca del texto recibido. Por eso no hay redirección abierta (la ruta es fija y el único parámetro es uno de cinco nombres) ni inyección (el texto original solo se compara, no se refleja; el aviso de RF-12 tampoco lo repite).

## Interfaz

| Dónde | Texto o forma |
|---|---|
| Aviso RF-12 (`form-alert form-alert--error`, encima del filtro) | `Ese estado no existe. Se muestran todos los pedidos.` |
| `<nav aria-label="Filtrar pedidos por estado">` | Opciones: `Todos` y las cinco etiquetas de `OrderStateLabels`. Cada una es un enlace: "Todos" va a `/pasteleria/admin/order`, las demás a `/pasteleria/admin/order?state=<nombre>`. La activa lleva `aria-current="true"` y `btn--primary`; las otras `btn--outline`. Con filtro inválido, la activa es "Todos". |
| Línea RF-8 (solo con filtro activo) | `Filtro activo: En preparación` (con la etiqueta del estado) |
| Estado vacío RF-10 | Título `No hay pedidos en este estado` y texto `Elige otro estado o vuelve a ver todos los pedidos.` |
| Estado vacío RF-11 | El actual, sin cambios: `Todavía no hay pedidos` / `Cuando un cliente compre, va a aparecer acá.` |

El `<nav>` se muestra siempre, también sin pedidos: es una condición menos y evita que desaparezca el control al filtrar un estado vacío.

Rutas (todas ADMIN, sin cambios de permisos):

- `GET /pasteleria/admin/order[?state=<texto>]`
- `GET /pasteleria/admin/order/{id}[?state=<texto>]`
- `POST /pasteleria/admin/order/{id}/state` — campos `orderState` (el nuevo estado, ya existe) y `state` (el filtro, opcional)
- `POST /pasteleria/admin/order/{id}/notify` — campo `state` (opcional)
- Redirects: `/pasteleria/admin/order/{id}` con `?state=<nombre>` solo si el filtro era válido; el flash `adminMessage` / `adminError` sigue igual.

A VERIFICAR en la tarea (se corrige un nombre, no el diseño): que `th:attr="aria-current=${cond} ? 'true'"` omite el atributo cuando la condición es falsa; que `th:href="${activeState != null} ? @{...(state=...)} : @{...}"` renderiza bien; que el paquete de `@MockitoBean` en esta versión de Spring es `org.springframework.test.context.bean.override.mockito.MockitoBean`.

## Decisiones

1. **Orden y filtro en la consulta con un `Sort` compartido** (`findAll(Sort)` + `findByOrderState(OrderState, Sort)`). Una sola constante define el orden para los dos caminos, así RF-3 ("mismo orden con o sin filtro") no depende de que dos nombres de método largos digan lo mismo, y el test del servicio compara el `Sort` capturado. *Descartada:* métodos derivados `findAllByOrderByOrderDateDescIdOrderDesc()` y `findByOrderStateOrderByOrderDateDescIdOrderDesc(...)`: funcionan, pero repiten el orden en dos sitios y los nombres (con `IdOrder`, no `Id`) son fáciles de desalinear. *Descartada:* `@Query` con `(:state is null or o.orderState = :state)`: una sola consulta, pero el `null` de un parámetro enumerado con "o" opcional se comporta distinto según la base (H2 en tests, MySQL en producción) y es más difícil de leer. *Descartada:* `findAll()` + `stream().filter` + `sort` en Java: es lo que RNF-3 prohíbe.
2. **Un método nuevo `findNewestFirst(state)` con `null` = todos, sin tocar `findAll()`.** El controlador no decide qué consulta correr. El REST y el contador del panel siguen igual. *Descartada:* cambiar el orden de `findAll()`: cambiaría la respuesta del endpoint REST, que la spec deja fuera. *Descartada:* dos métodos (`findAllNewestFirst` y `findByStateNewestFirst`): evitaría el `null`, pero el controlador tendría que ramificar.
3. **Filtro como enlaces (`<nav>`), no como `<select>` con botón.** Sin JavaScript ni botón de enviar; "Todos" es un solo clic (HU-3) y su dirección queda limpia (sin `?state=` vacío); el filtro activo se ve y se anuncia (`aria-current`); reutiliza `btn--primary` y `btn--outline`; Tab y Enter funcionan nativamente (RNF-2). *Descartada:* `<select>` en un formulario GET con "Filtrar": un clic más, "Todos" mandaría `?state=` vacío. *Descartada:* `<select>` que envía al cambiar (`onchange`): requiere JavaScript y, con teclado, mover la flecha ya envía el formulario y dificulta recorrer las opciones.
4. **La conversión del texto es una función pura en `helpers/` y el parámetro llega como `String`.** Se testea sin Spring y cubre los tres casos (vacío, válido, inválido) en un solo lugar, para el listado y para el detalle. Comparación exacta y sin recortes: la dirección la arma la propia aplicación, así que cualquier otra forma es "no existe". Un valor en blanco cuenta como "Todos" y no dispara el aviso: no es el nombre de un estado, y es lo que produce un `?state=` escrito a mano. *Descartada:* `@RequestParam OrderState` o un `Converter`/`@ExceptionHandler` global: el error ocurre antes de entrar al método y habría que atrapar `MethodArgumentTypeMismatchException` para reconstruir la página. *Descartada:* tratar el blanco como inválido: avisa por algo que no es un error de la persona.
5. **El filtro viaja como parámetro de consulta `state` en toda la cadena** (enlace "Ver", campo oculto `state` en los dos formularios del detalle, `RedirectAttributes.addAttribute` en los redirects, enlace "Volver a pedidos"). El estado vive en la dirección, igual que RF-9 pide para el listado. *Descartada:* guardarlo en la sesión: dos pestañas con filtros distintos se pisan; un enlace directo al detalle heredaría un filtro viejo de otra visita (la spec pide "todos"); Atrás y recargar mostrarían algo que no coincide con la dirección; y habría que decidir cuándo borrarlo. *Descartada:* leer el `Referer`: el navegador puede no enviarlo y no está bajo nuestro control. *Descartada para los formularios:* poner `state` en la dirección del `th:action`: con valor nulo Thymeleaf puede renderizar `?state` sin valor; el campo oculto con `th:if` es explícito.
6. **Nombre del parámetro `state`** (no `filter` ni `orderState`): se lee en la dirección, es el que propuso la spec. Riesgo de confusión con el campo `orderState` del formulario de estado (que es el estado nuevo): en Java la variable se llama `filterState`/`activeState`, y un comentario en la plantilla lo aclara.
7. **`count()` para separar RF-10 de RF-11**, consultado solo cuando hay filtro y el resultado vino vacío. *Descartada:* traer todos los pedidos para saber si hay alguno (RNF-3), o mostrar siempre el mensaje de RF-10 aunque no haya ningún pedido (viola RF-11).
8. **Las pruebas de integración usan `@Transactional` a nivel de clase** (MockMvc corre en el mismo hilo, así que los pedidos de cada test se revierten). *Descartada:* `deleteAll()` en `@BeforeEach`/`@AfterEach`: más código y, si un test falla a mitad, deja datos. Si el rollback diera problemas con la renovación de sesión, se cambia a `deleteAll()` sin tocar los tests.

## Estrategia de tests (`./mvnw test`, en PowerShell `.\mvnw.cmd test`)

TDD estricto: cada tarea empieza con tests en rojo.

| Nivel | Qué se prueba | Estilo |
|---|---|---|
| Función pura | `OrderStateFilterTest`: los cinco nombres válidos; `null`, `""`, `"   "` -> vacío y no inválido; `"PREPARATION"`, `" preparation"`, `"preparation "`, `"todos"`, `"a,b"`, `"<script>"`, un valor largo -> vacío e inválido. | JUnit puro |
| Servicio | En `OrderServiceTest` (agregar, sin tocar los existentes): `findNewestFirst(null)` llama a `findAll(Sort)` con exactamente `Sort.by(DESC, "orderDate", "idOrder")` y no a `findByOrderState`; `findNewestFirst(state)` llama a `findByOrderState(state, <mismo Sort>)` y no a `findAll`; el resultado se mapea a DTO conservando el orden recibido; `count()` delega. | Mockito (`orderRepoMock`, `ArgumentCaptor<Sort>`) |
| Controlador | `AdminOrderListIntTest`: pedidos sembrados con `OrderRepository` en varios estados y fechas, **insertados en un orden distinto al esperado** (así el test no pasa por casualidad con el orden de inserción), dos de ellos con la misma fecha. Se leen los ids del atributo `orders` del modelo para comprobar el orden y el HTML para los textos y los `href`. Los POST llevan `.with(csrf())`; el de notify usa `@MockitoBean IEmailService` (el controlador redirige igual si el mail falla, y no se quiere un SMTP real). Autenticación con `TestAuth.admin()`. | `@SpringBootTest` + `@AutoConfigureMockMvc` + `@AutoConfigureTestDatabase` + `@ActiveProfiles("test")` + `@Transactional` |
| Manual | Aspecto (RNF-1: el listado se ve igual salvo el control nuevo; el nav no rompe la pantalla angosta), teclado (Tab recorre las opciones y Enter las activa; el foco se ve), lectura del nav con un lector de pantalla si se puede, y el recorrido real. | Navegador, `./mvnw -Dspring.profiles.active=dev spring-boot:run` |

Casos del IT, agrupados por RF: orden (RF-1..3), filtro y "Todos" (RF-4..7), indicador y dirección (RF-8, RF-9), vacíos (RF-10, RF-11), inválido (RF-12), recorrido (RF-13..16: `href` de "Ver", hidden en ambos formularios, redirect de state y de notify con y sin filtro, notify con mail fallido, estado nuevo distinto del filtro), permisos (CLIENT 403, invitado al login).

## Riesgos

| Riesgo | Mitigación |
|---|---|
| Un nombre mal escrito en el `Sort` (`"idOrder"`, `"orderDate"`) falla recién en tiempo de ejecución. | El IT lo recorre con la consulta real sobre H2. |
| Falta el campo oculto en uno de los dos formularios y se pierde el filtro al cambiar el estado o notificar. | El IT hace POST real con y sin filtro en los dos formularios y comprueba el redirect. |
| Confundir `state` (filtro) con `orderState` (estado nuevo) en el controlador o la plantilla. | Nombres de variable distintos, comentario en la plantilla, y un IT donde el filtro y el estado nuevo son diferentes. |
| No hay índice en `order_date` ni en `order_state`: la base recorre la tabla para filtrar y ordenar. | Ya no es en memoria (RNF-3). Para el volumen de una pastelería alcanza; si el volumen crece, un índice es un cambio de esquema aparte, fuera de esta spec. |
| El mapeo `Mapper.toOrderDTO` toca el cliente, el pago y las líneas de cada pedido (consultas por pedido). | Ya pasa hoy con `findAll()`; el filtro lo reduce. No se arregla aquí. |
| El nav de seis botones se ve mal en pantalla angosta. | `.admin-toolbar` ya hace `flex-wrap`; se revisa a mano y, solo si hace falta, una regla en `admin.css`. |
| Un `th:attr` o un `th:href` condicional no renderiza como se espera. | Marcados "A VERIFICAR"; los cubre el IT (que lee el HTML). |
| El detalle de un pedido inexistente falla hoy con `NotFoundException` (hereda de `NullPointerException`). | Sin cambios: esta spec no toca ese camino, y la conversión del filtro corre antes sin lanzar nada. |

## Orden de construcción sugerido (cada paso deja `./mvnw test` en verde)

1. `OrderStateFilter` + su test.
2. Repositorio + servicio (`findNewestFirst`, `count`) con su test Mockito.
3. Listado: controlador y `order-list.html` (RF-1..RF-12) con el IT correspondiente.
4. Propagación: enlace "Ver", detalle, los dos formularios, redirects y "Volver" (RF-13..RF-16) con el IT correspondiente.
5. Revisión manual y cierre.

## Pasos manuales

Con `./mvnw -Dspring.profiles.active=dev spring-boot:run` e ingresando como ADMIN (`pastelera@pasteleriapri.com` / `Pasteleria1!`), con al menos un pedido en dos estados distintos:

- El listado aparece del más nuevo al más antiguo; cada opción muestra solo su estado; "Todos" vuelve a la lista completa.
- Elegir un estado, recargar y volver atrás con el navegador: el filtro se mantiene (RF-9).
- Elegir un estado, abrir un pedido, cambiarle el estado, usar "Volver a pedidos": el listado conserva el filtro y el pedido ya no aparece si cambió de estado (RF-13..RF-15).
- Abrir `/pasteleria/admin/order?state=inventado`: aviso y todos los pedidos. Abrir un pedido con `?state=inventado`: "Volver a pedidos" va a la lista completa y sin aviso.
- Abrir un pedido desde un enlace directo: "Volver a pedidos" va a todos.
- Usar solo el teclado para elegir un estado (RNF-2) y mirar el aspecto en una ventana angosta (RNF-1).

## Observaciones (no bloquean)

- Los textos de interfaz de la tabla "Interfaz" son propuesta mía (la spec fija qué se dice, no las palabras); se aprueban con el plan.
- `AdminWebController` todavía dice en su javadoc que `AdminInterceptor` cubre las rutas; es un resto de la spec 002. No está en esta spec y no se cambia aquí; si se quiere, es una corrección de comentario aparte.
- La spec habla de "misma fecha y hora" pero el pedido guarda solo la fecha (ver arriba): RF-2 cubre el caso tal como está escrito.

## Decisiones que necesitan al usuario

Ninguna.
