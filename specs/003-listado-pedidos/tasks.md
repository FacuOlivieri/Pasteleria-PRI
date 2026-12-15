# Tareas 003 — Listado de pedidos: orden por fecha y filtro por estado
Estado: aprobado

Plan: `specs/003-listado-pedidos/plan.md`. Una tarea por vez: tests primero (en rojo), después el código, `.\mvnw.cmd test` en verde, marcar y parar. Sin dependencias nuevas.

[x] **T1. Función pura `helpers/OrderStateFilter` (`parse` e `isInvalid`).** RF-5, RF-6, RF-7, RF-12, RF-16
  - Tests primero: `OrderStateFilterTest` (JUnit puro): los cinco nombres válidos devuelven su estado; `null`, `""` y `"   "` dan vacío y `isInvalid` falso; `"PREPARATION"`, `" preparation"`, `"preparation "`, `"todos"`, `"a,b"`, `"<script>"` y un texto largo dan vacío e `isInvalid` verdadero.
  - Hecho cuando: los tests estaban en rojo antes del código, `.\mvnw.cmd test -Dtest=OrderStateFilterTest` y luego `.\mvnw.cmd test` completo pasan en verde.

[x] **T2. Repositorio y servicio: `findByOrderState(OrderState, Sort)`, `findNewestFirst(OrderState)` y `count()`.** RF-1, RF-2, RF-3, RF-5, RF-6, RNF-3
  - Tests primero (se agregan a `OrderServiceTest`, Mockito, `orderRepoMock`, `ArgumentCaptor<Sort>`): con `null` llama a `findAll(Sort)` con exactamente `Sort.by(DESC, "orderDate", "idOrder")` y nunca a `findByOrderState`; con un estado llama a `findByOrderState(estado, <mismo Sort>)` y nunca a `findAll`; el resultado se mapea a DTO conservando el orden recibido; `count()` delega en el repositorio.
  - Hecho cuando: rojo antes del código; `.\mvnw.cmd test -Dtest=OrderServiceTest` y la suite completa en verde; `findAll()` del servicio y `OrderRestController` sin cambios (`rg "findAll\(\)" src/main` muestra los mismos llamadores que antes).

[x] **T3. Listado ordenado y con filtro: `orderList` usa `OrderStateFilter` y `findNewestFirst`, y `order-list.html` muestra el `<nav>` de opciones.** RF-1, RF-2, RF-3, RF-4, RF-5, RF-6, RF-7, RF-8, RF-9
  - Tests primero (nuevo `AdminOrderListIntTest`: `@SpringBootTest` + `@AutoConfigureMockMvc` + `@AutoConfigureTestDatabase` + `@ActiveProfiles("test")` + `@Transactional`, `TestAuth.admin()`; pedidos sembrados con `OrderRepository` en varios estados y fechas, insertados en un orden distinto al esperado y con dos del mismo día): ids del atributo `orders` de más reciente a más antiguo y, con la misma fecha, el id mayor primero; igual orden con filtro; `?state=preparation` solo trae ese estado; sin parámetro y con `?state=` en blanco traen todos; el HTML trae `<nav aria-label="Filtrar pedidos por estado">` con "Todos" y las cinco etiquetas de `OrderStateLabels`; con filtro aparece `Filtro activo: En preparación` y sin filtro no; los `href` del nav son `/pasteleria/admin/order` para "Todos" y `/pasteleria/admin/order?state=<nombre>` para los demás; dos GET iguales dan el mismo resultado.
  - A VERIFICAR dentro de la tarea (y que el test lo cubra): `th:attr="aria-current=${cond} ? 'true'"` agrega `aria-current="true"` solo en la opción activa y omite el atributo en las demás; el `th:href` condicional de las opciones renderiza bien. Si alguno no se comporta así, se corrige el nombre o la forma, no el diseño.
  - Hecho cuando: rojo antes del código; `.\mvnw.cmd test -Dtest=AdminOrderListIntTest` y la suite completa en verde; los dos puntos A VERIFICAR comprobados con el HTML real del test.

[x] **T4. Estados vacíos y aviso de estado inexistente en el listado.** RF-10, RF-11, RF-12
  - Tests primero (en `AdminOrderListIntTest`): hay pedidos pero ninguno en el estado elegido -> `No hay pedidos en este estado` y el nav sigue visible; base sin pedidos, con y sin filtro -> `Todavía no hay pedidos` (y no el mensaje anterior); `?state=inventado` -> `Ese estado no existe. Se muestran todos los pedidos.`, todos los pedidos listados, sin línea `Filtro activo` y "Todos" como opción activa; `?state=inventado` con base vacía -> aviso más `Todavía no hay pedidos`; ni el aviso ni la página repiten el texto recibido (`?state=<script>` no aparece en el HTML); un CLIENT recibe 403 y un invitado va al login en `/pasteleria/admin/order?state=preparation`.
  - Hecho cuando: rojo antes del código; `AdminOrderListIntTest` y la suite completa en verde (incluido `RoutePermissionsIntTest` sin modificar, lo que confirma que no cambió ningún permiso).

[x] **T5. Conservar el filtro de la lista al detalle: enlace "Ver", `orderDetail` y "Volver a pedidos".** RF-13, RF-15, RF-16
  - Tests primero (`AdminOrderListIntTest`): en el listado filtrado cada fila trae `href` `/pasteleria/admin/order/{id}?state=preparation` y sin filtro `/pasteleria/admin/order/{id}`; el detalle con `?state=preparation` tiene "Volver a pedidos" con `href` `/pasteleria/admin/order?state=preparation`; sin parámetro, `/pasteleria/admin/order`; con `?state=inventado`, `/pasteleria/admin/order` exacto y sin ningún aviso; el detalle con filtro válido trae un `<input type="hidden" name="state" value="preparation">` dentro de cada uno de los dos formularios (state y notify) y sin filtro no trae ninguno.
  - A VERIFICAR dentro de la tarea: que el `th:href` condicional de "Ver" y de "Volver a pedidos" renderiza bien con y sin filtro.
  - Hecho cuando: rojo antes del código; `AdminOrderListIntTest` y la suite completa en verde; los `href` verificados con el HTML real.

[x] **T6. Redirects de cambio de estado y notificación conservan el filtro (`redirectToDetail`).** RF-14, RF-16
  - Tests primero (`AdminOrderListIntTest`, POST con `.with(csrf())`; `@MockitoBean IEmailService` para no usar SMTP real): `POST .../state` con `state=preparation` redirige a `/pasteleria/admin/order/{id}?state=preparation` y el estado se guardó; con un estado nuevo distinto del filtro, igual; sin `state` redirige a `/pasteleria/admin/order/{id}` sin parámetro; con `state=inventado` redirige sin parámetro; `POST .../notify` con y sin filtro, con el mail enviado y con el mail fallando (el mock lanza excepción): siempre redirige al detalle con el filtro válido y el flash `adminMessage` / `adminError` queda como hoy.
  - A VERIFICAR dentro de la tarea: el paquete de `@MockitoBean` en esta versión de Spring (`org.springframework.test.context.bean.override.mockito.MockitoBean` es el esperado); se confirma al compilar el test.
  - Hecho cuando: rojo antes del código; `AdminOrderListIntTest` y la suite completa en verde (`.\mvnw.cmd test`), y el import de `@MockitoBean` confirmado.

[x] **T7. Revisión manual (a cargo del usuario).** RNF-1, RNF-2, RF-9
  - Con `.\mvnw.cmd -Dspring.profiles.active=dev spring-boot:run`, ADMIN (`pastelera@pasteleriapri.com` / `Pasteleria1!`) y al menos un pedido en dos estados: (1) el listado conserva columnas, etiquetas y aspecto de hoy salvo el control nuevo, también en ventana angosta (RNF-1; si el nav se ve mal se agrega una regla chica en `admin.css`); (2) Tab recorre las opciones, Enter las activa y el foco se ve (RNF-2); (3) elegir un estado, recargar y volver atrás con el navegador conserva el filtro (RF-9); (4) recorrido completo: filtrar, abrir un pedido, cambiarle el estado, "Volver a pedidos" y ver el mismo filtro; enlace directo al detalle -> "Volver" lleva a todos.
  - Verificado por HTTP contra la app real (2026-12-14, perfil dev, H2 en memoria, 6 pedidos sembrados en 3 estados y 4 fechas, sin navegador): orden y desempate, filtro por estado, estado sin pedidos, estado inválido sin reflejar el texto, filtro en "Ver" / "Volver" / campos ocultos, redirect del POST de estado con y sin filtro, y redirección al login sin sesión. Todo pasa. **Falta, a cargo del usuario en un navegador:** aspecto del nav y del aviso (RNF-1, también en ventana angosta), teclado y foco (RNF-2), Atrás y recargar (RF-9) y el flash "Estado actualizado.". El envío de mail (`/notify`) no se probó en la app real a propósito (manda emails reales).
  - Repetido por HTTP con CSRF activo, ya con `main` integrada (2026-12-15, HEAD `ad04beb`): todo pasa de nuevo. Además: un POST de estado sin token da 403 y no cambia nada; con el token del formulario y `state=preparation` redirige a `/pasteleria/admin/order/{id}?state=preparation`, muestra "Estado actualizado." y "Volver a pedidos" conserva el filtro; los dos formularios del detalle traen `_csrf` y `state` a la vez; un CLIENT recibe 403 en el listado y el detalle. Sin sesión, el login pierde el filtro (queda solo `origin=/pasteleria/admin/order`); es de la spec 002 y no se tocó.
  - Confirmado por el usuario en el navegador (2026-12-15): "lo vi, anda todo bien". No se hicieron ajustes de CSS.
  - Hecho cuando: el usuario confirma cada punto, y `.\mvnw.cmd test` completo está en verde tras cualquier ajuste de CSS.

## Cobertura RF -> tarea

| RF / RNF | Tarea(s) |
|---|---|
| RF-1, RF-2, RF-3 | T2, T3 |
| RF-4, RF-8 | T3 |
| RF-5, RF-6 | T1, T2, T3 |
| RF-7 | T1, T3 |
| RF-9 | T3, T7 |
| RF-10, RF-11 | T4 |
| RF-12 | T1, T4 |
| RF-13, RF-15 | T5 |
| RF-14 | T6 |
| RF-16 | T1, T5, T6 |
| RNF-1 | T7 |
| RNF-2 | T3 (el `aria-label`), T7 |
| RNF-3 | T2 |
