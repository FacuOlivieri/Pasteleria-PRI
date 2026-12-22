# Tareas 005 — Cupones de descuento
Estado: aprobado

Spec: `specs/005-cupones/spec.md` (aprobada). Plan: `specs/005-cupones/plan.md` (aprobado).

Reglas para cada tarea: tests primero y en rojo (TDD estricto), después el código, después `./mvnw test` completo en verde (en PowerShell `.\mvnw.cmd test`); se marca la tarea, se hace el commit y se para. Una sola spec en dos bloques (decisión aprobada): Bloque A = panel (T1-T6), Bloque B = checkout y pedido (T7-T12). T7, T10 y T11 están partidas en "a" y "b" para que cada parte entre en 20-30 minutos.

## Bloque A — Panel de cupones

[x] **T1. Entidades, repositorios y cálculo del descuento.** RF-3, RF-5, RF-24, RF-34, RF-35
  - Crear `DiscountType`, `Coupon`, `CouponClientUsage` (`clientId` como `Long`, sin FK; restricción única cupón + cliente), `CouponRepository` (con `incrementUsage(id, today)`: `@Modifying(flushAutomatically = true)` sin `clearAutomatically` + `@Transactional`, como `ClientRepository`, y condiciones de activo, vencimiento y usos) y `CouponClientUsageRepository` (lectura normal + `lockUsage` con `PESSIMISTIC_WRITE`). En `CouponRules`: constantes de mensajes, `normalizeCode`, `hasValidCodeFormat`, `money` y `discount` (`BigDecimal`, `HALF_UP`).
  - Hecho cuando: `./mvnw test -Dtest=CouponRulesTest` pasa con: " verano20 " → "VERANO20", null → ""; formato con 3/4/20/21 caracteres, espacio interno, "ñ", "á" y símbolos; `money(100.555)` = 100.56; los ejemplos de descuento de la spec (20 % tope 5.000 sobre 40.000 → 5.000, sobre 10.000 → 2.000; fijo 5.000; 99 % de 0,01 → 0,01; 0,005 → 0,01). El contexto arranca con las tablas nuevas (`PasteleriaApplicationTests` en verde) y la suite completa sigue en verde.
  - Integración con la spec 012 (hecha, commit 4b43cfc): `Coupon.discountValue/maxDiscount` son `BigDecimal` `@Column(precision = 10, scale = 2)` (confirmado, decisión 12 del plan) y `CouponRules.discount(DiscountType, BigDecimal value, BigDecimal cap, BigDecimal subtotal)` devuelve `BigDecimal` con escala 2, sin `valueOf` ni `doubleValue`. Los tests de `CouponRulesTest` usan `new BigDecimal("...")` y `isEqualByComparingTo`.
  - Corrección por el cambio de spec del 2026-12-18: `money` (`HALF_UP`) ya **no** sirve para RF-3 (el monto fijo y el tope no se redondean al guardar: se validan con RF-47 a RF-50). `money(100.555)` = 100.56 sigue valiendo, pero como prueba del redondeo del descuento (RF-35), no de RF-3. RF-3 de esta tarea queda cubierto solo por `normalizeCode`.

[x] **T2. Validación del alta.** RF-4, RF-5, RF-6, RF-7, RF-8, RF-9, RF-10, RF-11, RF-12, RF-13, RF-14, RF-45, RF-46, RF-47, RF-48, RF-49, RF-50, RF-51, RF-52
  - `Money.MAX_AMOUNT` (`99999999.99`) y `Money.hasAtMostTwoDecimals` (`stripTrailingZeros().scale() <= 2`), sacados de `Validator.priceError`, que pasa a usarlos sin cambiar mensajes ni orden (decisión 12 del plan).
  - `CouponRules.validateCreation(form, codeTaken, today)` con `CouponFormDTO` (todo `String`), `parseType`, `parseDecimal` (`new BigDecimal(texto.trim())`, punto decimal como en la 012; comparaciones con `compareTo`, sin redondear), `amountError` (positivo → decimales → máximo, como `priceError`), `parsePositiveInt` y `parseDate`, en el orden de RF-14. Nada llama a `money` ni a `setScale` antes de validar.
  - Hecho cuando: `./mvnw test -Dtest=MoneyTest,ValidatorTest` pasa (`hasAtMostTwoDecimals`: "10.500" sí, "0.001" no, "1e999999999" sí; `ValidatorTest` sin cambios) y `./mvnw test -Dtest=CouponRulesTest` pasa con `today = 2026-12-15` fijo, con un caso por mensaje y además: RF-4 sin RF-5; porcentaje 0.5/1/12.5/12.25/12.500/99/99.001/99.5/100/"abc" (RF-7) y 12.345 (RF-51); monto 0 y -1 (RF-8), 0.004, 100.555 y 100000000.001 (RF-47), 100000000.00 y 1e999999999 (RF-48), 0.01, 10.500 y 99999999.99 válidos; tope con los mismos casos (RF-9, RF-49, RF-50); tope con 3 decimales y otro tipo → ignorado; límites "0", "-1", "2.5", "abc" y vacío; límite por cliente igual al total (válido) y mayor (RF-12); vencimiento hoy (válido), ayer (RF-13), "abc" y "2026-13-40" (RF-46, sin RF-13); tipo vacío u "OTRO" (solo RF-45, sin RF-7 a RF-9 ni RF-47 a RF-51); tope ignorado con otro tipo; un formulario con todo mal devuelve todos los mensajes en el orden de RF-14.

[x] **T3. Reglas de rechazo, estado del listado y comparación de códigos.** RF-16, RF-26, RF-27, RF-28, RF-29, RF-30, RF-31, RF-44
  - `CouponRules.isExpired`, `rejection(coupon, clientUses, subtotal, today)`, `statusLabel` y `sameCode`.
  - Hecho cuando: `./mvnw test -Dtest=CouponRulesTest` pasa con: cada motivo por separado (null/inactivo → RF-26; vencido el día siguiente y no el mismo día → RF-27; agotado → RF-28; límite del cliente → RF-29; fijo igual o mayor al subtotal → RF-30, y fijo 5.000 sobre 5.000,01 aceptado); combinaciones en el orden de RF-31 (desactivado + vencido → RF-26; agotado + límite del cliente → RF-28); `statusLabel` "Activo"/"Desactivado"/"Vencido" (vencido gana); `sameCode` (" verano20 " = "VERANO20", null = "", "" ≠ "VERANO20", "A" ≠ "B").

[x] **T4. Servicio del panel.** RF-3, RF-6, RF-15, RF-16, RF-18, RF-19, RF-20, RF-47, RF-52
  - `ICouponService`/`CouponService` (`@Transactional`, `@Autowired` de campo): `create`, `findAll`, `activate`, `deactivate`; `InvalidCouponDataException`; `CouponDTO` y `Mapper.toCouponDTO(coupon, statusLabel)`.
  - Hecho cuando: `./mvnw test -Dtest=CouponServiceTest` pasa con: alta guardada en mayúsculas, activa, `usedCount = 0`, y porcentaje, monto fijo y tope con su valor exacto pasado por `Money.normalize` (`10.500` → `10.50`, captor, `isEqualByComparingTo`); un monto con 3 decimales → `InvalidCouponDataException` con RF-47 y `save` no se llama; `existsByCode` no se consulta con formato inválido; código tomado → RF-6; `DataIntegrityViolationException` al guardar → RF-6; listado del más nuevo al más viejo con su etiqueta; activar/desactivar cambian el interruptor; id inexistente → `NotFoundException`; no hay métodos para editar ni borrar.

[x] **T5. Panel: formulario de alta y permisos.** RF-1, RF-2, RF-4, RF-5, RF-6, RF-7, RF-8, RF-9, RF-10, RF-11, RF-12, RF-13, RF-14, RF-15, RF-45, RF-46, RF-47, RF-48, RF-49, RF-50, RF-51, RNF-4
  - `AdminCouponWebController` (`GET /pasteleria/admin/coupon/new`, `POST /pasteleria/admin/coupon`) y `admin/coupon-form.html` (campos con `<label for>`, lista de errores con `role="alert"`, valores conservados). `RouteAccess` no se toca.
  - Hecho cuando: `./mvnw test -Dtest=AdminCouponIntTest` pasa con: el formulario trae los siete campos; un alta correcta redirige al listado con el aviso "Cupón creado."; un alta con errores devuelve la página con todos los mensajes en orden y los `value` escritos; "verano20" con "VERANO20" ya existente → RF-6; tipo manipulado → RF-45; fecha ilegible → RF-46; monto "100.555" → "El monto fijo no puede tener más de 2 decimales." con "100.555" conservado en el `input` y ningún cupón guardado; CLIENT → 403, invitado → login, `noRole()` → 403 (GET y POST); POST sin CSRF → 403. Además se agrega la ruta a `RoutePermissionsIntTest` y pasa.

[x] **T6. Panel: listado, activar, desactivar y tarjeta del dashboard.** RF-1, RF-15, RF-16, RF-17, RF-18, RF-19, RF-20, RNF-2, RNF-4
  - `GET /pasteleria/admin/coupon`, `POST .../{id}/deactivate` y `.../{id}/activate`; `admin/coupon-list.html`; tarjeta "Cupones" en `admin/dashboard.html`.
  - Hecho cuando: `./mvnw test -Dtest=AdminCouponIntTest` pasa con: sin cupones → "Todavía no hay cupones."; las columnas de RF-16 con montos en formato "$ 5.000,00", el estado "Vencido" de un cupón guardado con fecha pasada y "—" donde no hay valor; desactivar → "Cupón desactivado." y estado "Desactivado"; activar → "Cupón activado."; no existen `/edit` ni `/delete` (404 o 405); el dashboard enlaza a `/pasteleria/admin/coupon`.

[ ] **Cierre del Bloque A.** RF-1 a RF-20, RF-45 a RF-52
  - Hecho cuando: `./mvnw test` completo en verde; el reviewer valida RF por RF el bloque (RF-1 a RF-20, RF-45 a RF-52 y RNF-2/RNF-4 en el panel) sin hallazgos bloqueantes; revisión rápida en el navegador del panel (perfil `dev`, cuenta admin del seeder); commit de cierre del bloque.

## Bloque B — Checkout y pedido

[x] **T7a. Vista previa y canje del límite total.** RF-18, RF-24, RF-25, RF-26, RF-27, RF-28, RF-30, RF-31, RF-36, RF-38, RF-40
  - `CouponPreviewDTO` (subtotal, descuento y total en `BigDecimal`; total = `subtotal.subtract(descuento)`), `CouponRejectedException`, `CouponService.preview` (solo lectura) y `redeem` hasta el `UPDATE`: chequeo previo con `rejection`, `incrementUsage(id, today)` y, si devuelve 0, `entityManager.refresh(coupon, PESSIMISTIC_READ)` y mensaje según RF-31.
  - Hecho cuando: `./mvnw test -Dtest=CouponServiceTest` pasa con: `preview` busca por el código normalizado, devuelve subtotal, descuento y total (comparados con `isEqualByComparingTo`) y nunca llama a `incrementUsage`; cada rechazo previo lanza la excepción con el mensaje exacto; `incrementUsage` recibe la fecha del pedido; si devuelve 0 y el `refresh` (mockeado) deja el cupón desactivado → RF-26, vencido → RF-27, agotado o sin motivo → RF-28; no existe ningún método que reste usos (RF-40).

[x] **T7b. Canje del límite por cliente.** RF-29, RF-38, RF-39
  - En `redeem`, después del `UPDATE`: si hay límite por cliente, `lockUsage(couponId, clientId)` → rechazo, suma o creación de la fila.
  - Además `CouponRepositoryTest`, contra H2 real y con el estilo de `ClientRepositoryResetTest` (spec 010: sin `@Transactional`, `TransactionTemplate`, borrado en `@AfterEach`).
  - Hecho cuando: `./mvnw test -Dtest=CouponRepositoryTest` pasa con: `incrementUsage` devuelve 1 y suma con usos libres; devuelve 0 y no toca el contador si el cupón está agotado, desactivado o vencido (vence hoy → 1, venció ayer → 0); `lockUsage` devuelve la fila o vacío; la restricción única rechaza una segunda fila (cupón, cliente). Y `./mvnw test -Dtest=CouponServiceTest` pasa con: sin límite por cliente no se toca la tabla de usos; fila ausente → se guarda una con `uses = 1` (captor); fila debajo del límite → suma 1; fila en el límite → RF-29; el orden de llamadas es `incrementUsage` antes de `lockUsage` (`InOrder`); nunca se llama a `save(coupon)`.

[x] **T8. Pedido con cupón.** RF-23, RF-34, RF-36, RF-41, RNF-5
  - `Order` (`couponCode` String; `subtotalAmount` y `discountAmount` `BigDecimal` con `@Column(precision = 15, scale = 2)`, como `paymentAmount`; todos nullables), `OrderDTO` (montos `BigDecimal`), `Mapper.toOrderDTO`, `IOrderService`/`OrderService.createOrder(request, couponCode)`; `createOrder(request)` delega con `null`. El subtotal es el mismo `Money.sum` de los subtotales de línea que hoy va al pago.
  - Hecho cuando: `./mvnw test -Dtest=OrderServiceTest,MapperTest` pasa con: con cupón, `redeem` recibe el subtotal calculado con el precio de la fila del producto (`Money.lineSubtotal` + `Money.sum`) y la fecha del pedido, y el pedido guardado (captor) tiene código, subtotal, descuento y `payment.paymentAmount` = total (montos con `isEqualByComparingTo`); sin cupón, `redeem` nunca se llama y los tres campos quedan nulos; invitado con código → `CouponRejectedException` y `save` no se llama; el Mapper copia los tres campos. `ApiOrderCreationIntTest` y `CheckoutFlowIntTest` siguen en verde sin cambios.

[x] **T9. Test de concurrencia real.** RF-31, RF-38, RF-39, RF-43, RNF-1
  - `CouponConcurrencyIntTest` (`@SpringBootTest`, `@ActiveProfiles("test")`, sin `@Transactional`): varios hilos llaman a `orderService.createOrder(request, código)` y largan juntos con `CountDownLatch` (`listos` + `largada`); `ExecutorService` con timeout; datos únicos con UUID (producto con precio `new BigDecimal("10000.00")`); `@RepeatedTest(5)`.
  - Casos: (a) 2 clientes, límite total 1 → 1 pedido, el otro "Este cupón ya alcanzó su límite de usos."; (b) mismo cliente ×2, total 5 y por cliente 1 → 1 pedido, "Ya usaste este cupón el máximo de veces permitido."; (c) mismo cliente ×2, total 1 y por cliente 1 → 1 pedido, mensaje de agotado; (d) 10 hilos, total 3 → exactamente 3.
  - En cada caso se comprueba: éxitos esperados, mensajes exactos de los rechazados, `usedCount` igual a los éxitos (nunca por encima del límite), pedidos con ese `couponCode` igual a los éxitos, ningún pago ni línea de pedidos rechazados, y la fila de uso del cliente igual a sus éxitos.
  - A VERIFICAR (H2): (1) **espera de los bloqueos**: si algún hilo falla con una excepción de bloqueo o de timeout en vez de nuestro mensaje, se agrega `;LOCK_TIMEOUT=10000` a la URL de `application-test.properties` (configuración, no dependencia) y se vuelve a correr; (2) **reevaluación del `WHERE`** después de esperar: si el contador supera el límite, **plan B**: cambiar el `UPDATE` condicional por bloqueo pesimista del cupón (`findByIdForUpdate` con `PESSIMISTIC_WRITE` + chequeo con `rejection` + suma en Java dentro de la misma transacción) sin tocar el resto, y avisar antes de seguir; (3) **`PESSIMISTIC_READ` en el `refresh`**: un caso extra que desactiva el cupón entre la lectura previa y el `UPDATE` tiene que dar RF-26 sin error de SQL; si H2 no acepta ese modo de bloqueo, se usa `PESSIMISTIC_WRITE` en el `refresh`.
  - Hecho cuando: `./mvnw test -Dtest=CouponConcurrencyIntTest` pasa las 5 repeticiones de los cuatro casos, y queda anotado en la tarea qué resultado dieron los tres puntos A VERIFICAR (y si hizo falta el plan B).

  - Resultado (2026-12-18), H2: (1) las esperas de bloqueo terminan bien, sin tocar `LOCK_TIMEOUT`; (2) el `WHERE` del `UPDATE` se reevalúa después de esperar, el contador nunca pasó el límite; (3) `PESSIMISTIC_READ` en el `refresh` funciona (caso de desactivado durante la confirmación → RF-26). No hizo falta el plan B. MySQL sin probar.

[x] **T10a. Servicio del checkout: vista previa e invitados.** RF-23, RF-25, RF-34, RF-37, RNF-3
  - `CheckoutFormDTO.appliedCouponDTO` (y javadoc de `couponDTO` corregido); `ICheckoutService.previewCoupon(code, client)`; `placeOrder` rechaza al invitado con código (escrito o aplicado) antes de crear nada y pasa el código aplicado a `createOrder(request, code)`.
  - Hecho cuando: `./mvnw test -Dtest=CheckoutServiceTest` pasa con: `previewCoupon` de invitado → "Iniciá sesión para usar un cupón."; `previewCoupon` usa el total del carrito; invitado con `couponDTO` o con `appliedCouponDTO` → excepción, sin `createOrder` ni `clear`; con cupón aplicado llama a `createOrder(request, "VERANO20")`; `createOrder` lanza `CouponRejectedException` → sin `clear` y sin emails; pedido con cupón y email que falla → devuelve el pedido sin lanzar. Los tests existentes siguen sin cambios.

[x] **T10b. Checkout web: aplicar, quitar e invitado.** RF-21, RF-22, RF-23, RF-24, RF-25, RF-26, RF-27, RF-28, RF-29, RF-30, RF-31, RF-32, RF-33, RNF-2, RNF-4
  - `POST /pasteleria/checkout/coupon` y `/pasteleria/checkout/coupon/remove` en `CheckoutWebController`; `checkout/form.html`: campo solo con sesión, aviso para invitados, botones Aplicar/Quitar con `formaction` + `formnovalidate` en el mismo `<form>`, "Confirmar pedido" al final, campo oculto `appliedCouponDTO`, resumen con subtotal, descuento (con el código) y total, error con `role="alert"`, `aria-invalid` y `aria-describedby`. Se borra el texto "Todavía no aplicamos descuentos…".
  - Los clientes del test se guardan en la base y se autentican con `TestAuth.asClient(guardado)`: desde la spec 010, `CredentialsVersionFilter` cierra la sesión de un principal cuya versión de credenciales no coincide con la de la base.
  - Hecho cuando: `./mvnw test -Dtest=CheckoutCouponIntTest` pasa con: invitado sin `name="couponDTO"` y con "Iniciá sesión para usar un cupón."; POST de invitado a `/coupon` → mismo mensaje; cliente que aplica " verano20 " → subtotal, "Descuento (VERANO20)" y total en formato "$ 5.000,00" y los datos de envío conservados; un caso por cada mensaje de RF-26 a RF-30 y uno de prioridad de RF-31; aplicar otro código reemplaza al anterior; quitar vuelve al total del carrito; código vacío → sin mensaje y sin cupón; atributos de accesibilidad presentes; POST sin CSRF → 403.

[x] **T11a. Confirmar con cupón y rechazos al confirmar.** RF-23, RF-34, RF-36, RF-37, RF-38, RF-41, RF-43, RNF-3, RNF-5
  - `place` atrapa `CouponRejectedException` y vuelve a pintar el formulario sin cupón, con el mensaje y con los datos escritos.
  - Hecho cuando: `./mvnw test -Dtest=CheckoutCouponIntTest` pasa con: confirmar con cupón aplicado → pedido con código, subtotal, descuento y `paymentAmount` = total (comparados con `isEqualByComparingTo`), `usedCount` = 1 y fila de uso; agotar, desactivar o vencer el cupón entre aplicar y confirmar → mensaje exacto (RF-28, RF-26, RF-27), datos escritos en los `input`, carrito igual, sin `appliedCouponDTO`, ningún pedido nuevo, contador sin cambio; subir el precio del producto entre aplicar y confirmar → descuento recalculado (o RF-30 si ahora cubre el total); invitado que fuerza el POST de confirmación con un código → RF-23 y ningún pedido; pedidos sin cupón (invitado y cliente) → total igual a la suma, campos nulos y los dos emails llamados; con el email que falla, el pedido y el uso quedan guardados.

[x] **T11b. Código escrito sin aplicar y doble clic tardío.** RF-43, RF-44
  - En `place`, antes de `placeOrder`: si hay sesión y `!CouponRules.sameCode(couponDTO, appliedCouponDTO)`, se hace lo mismo que Aplicar (o Quitar si el campo está vacío) y se vuelve a pintar la página sin crear el pedido.
  - Hecho cuando: `./mvnw test -Dtest=CheckoutCouponIntTest` pasa con: código escrito sin ninguno aplicado → desglose y ningún pedido; código distinto del aplicado → se aplica el nuevo (o su mensaje) y ningún pedido; campo vacío con un cupón aplicado → se quita y ningún pedido; " verano20 " con VERANO20 aplicado → se crea el pedido con descuento; invitado con código → RF-23 (no RF-44); doble clic tardío en la misma sesión (confirmar, y confirmar otra vez) → confirmación del mismo pedido (cambiado el 2026-12-22, auditoría punto 9), un solo pedido y contador igual al límite.

[x] **T12. Detalle del pedido en el panel y emails de confirmación.** RF-20, RF-42, RNF-2, RNF-5
  - `admin/order-detail.html`, `email/order-confirmation-shop.html` y `email/order-confirmation-client.html`: líneas "Subtotal" y "Descuento (CÓDIGO)" encima de "Total", solo si `couponCodeDTO != null`.
  - Hecho cuando: `./mvnw test -Dtest=OrderCouponDisplayIntTest` pasa con: el detalle del panel de un pedido con cupón muestra código, descuento y total en formato "$ 5.000,00"; uno sin cupón no muestra esas líneas; los dos emails, renderizados con el `TemplateEngine` real y un `OrderDTO` con y sin cupón, muestran o no las líneas igual que el detalle; desactivar el cupón después de comprar no cambia lo que muestra el pedido (RF-20).

[ ] **Cierre del Bloque B.** RF-21 a RF-44, RNF-1 a RNF-5
  - Hecho cuando: `./mvnw test` completo en verde; el reviewer valida RF por RF el bloque (RF-21 a RF-44 y RNF-1 a RNF-5) sin hallazgos bloqueantes; verificación manual de abajo hecha; commit de cierre del bloque y spec marcada "implementada".

## Verificación manual (navegador)

Con `.\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=dev` (H2) y, si está disponible, una vez con `local` (MySQL, base ya existente):

- **Panel** (admin `pastelera@pasteleriapri.com` / `Pasteleria1!`): crear un cupón de cada tipo; un alta con todo mal muestra todos los mensajes y conserva lo escrito; el listado muestra usos, límites, vencimiento y estado; desactivar y activar muestran su aviso. Recorrer el formulario solo con el teclado.
- **Checkout como invitado**: no hay campo de cupón y aparece "Iniciá sesión para usar un cupón."; la compra sin cupón funciona igual que antes.
- **Checkout con sesión de cliente**: aplicar " verano20 " (desglose correcto), aplicar otro, quitar; confirmar con un código escrito sin aplicar (RF-44: no se crea el pedido); confirmar con el cupón aplicado y comprobar el detalle del panel y el contador "1 de N". Tab llega a "Aplicar" y "Quitar"; revisar qué botón dispara Enter dentro del campo del cupón (riesgo del plan) y anotarlo.
- **MySQL `local`**: la aplicación arranca con la base existente, crea `coupons` y `coupon_client_usages`, agrega las tres columnas a `orders`, y los pedidos viejos se ven como "sin cupón".
- Emails: solo si hay credenciales de correo configuradas; si no, queda cubierto por `OrderCouponDisplayIntTest`.

## Trazabilidad RF → tarea

| RF | Tareas |
|---|---|
| RF-1 | T5, T6 |
| RF-2 | T5 |
| RF-3 | T1 (solo el código), T4 |
| RF-4 | T2, T5 |
| RF-5 | T1, T2, T5 |
| RF-6 | T2, T4, T5 |
| RF-7 | T2, T5 |
| RF-8 | T2, T5 |
| RF-9 | T2, T5 |
| RF-10 | T2, T5 |
| RF-11 | T2, T5 |
| RF-12 | T2, T5 |
| RF-13 | T2, T5 |
| RF-14 | T2, T5 |
| RF-15 | T4, T5, T6 |
| RF-16 | T3, T4, T6 |
| RF-17 | T6 |
| RF-18 | T4, T6, T7a, T11a |
| RF-19 | T4, T6 |
| RF-20 | T4, T6, T12 |
| RF-21 | T10b |
| RF-22 | T10b |
| RF-23 | T8, T10a, T10b, T11a, T11b |
| RF-24 | T1, T7a, T10b |
| RF-25 | T7a, T10a, T10b |
| RF-26 | T3, T7a, T10b, T11a |
| RF-27 | T3, T7a, T7b, T10b, T11a |
| RF-28 | T3, T7a, T10b, T11a |
| RF-29 | T3, T7b, T10b |
| RF-30 | T3, T7a, T10b, T11a |
| RF-31 | T3, T7a, T9, T10b |
| RF-32 | T10b |
| RF-33 | T10b |
| RF-34 | T1, T8, T10a, T11a |
| RF-35 | T1 |
| RF-36 | T7a, T8, T11a |
| RF-37 | T10a, T11a |
| RF-38 | T7a, T7b, T9, T11a |
| RF-39 | T7b, T9 |
| RF-40 | T7a |
| RF-41 | T8, T11a |
| RF-42 | T12 |
| RF-43 | T9, T11a, T11b |
| RF-44 | T3, T11b |
| RF-45 | T2, T5 |
| RF-46 | T2, T5 |
| RF-47 | T2, T4, T5 |
| RF-48 | T2, T5 |
| RF-49 | T2, T5 |
| RF-50 | T2, T5 |
| RF-51 | T2, T5 |
| RF-52 | T2, T4 |
| RNF-1 | T9 |
| RNF-2 | T6, T10b, T12 |
| RNF-3 | T10a, T11a |
| RNF-4 | T5, T6, T10b + verificación manual |
| RNF-5 | T8, T11a, T12 |
