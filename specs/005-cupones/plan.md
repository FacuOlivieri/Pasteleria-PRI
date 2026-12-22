# Plan 005 — Cupones de descuento
Estado: aprobado

Spec: `specs/005-cupones/spec.md` (aprobada, RF-1 a RF-52, RNF-1 a RNF-5, "Dudas abiertas: Ninguna"). RF-44, RF-45 y RF-46 y los ajustes de RF-3, RF-7, RF-8, RF-9 y RF-14 salen de las dudas del primer borrador de este plan, resueltas por el usuario. Cambio del 2026-12-18 (decisión del usuario al integrar la spec 012): RF-3, RF-7, RF-8, RF-9 y RF-14 se modificaron y se agregaron RF-47 a RF-52 (los montos del cupón siguen las reglas del precio de la 012, sin redondeo silencioso).

## Dependencias

Ninguna nueva. Todo sale de lo que ya está en el `pom.xml`: Spring Data JPA (`@Modifying`, `@Query`, `@Lock`), `java.math.BigDecimal`, Thymeleaf, Spring Security, Mockito, MockMvc, H2 y `java.util.concurrent` para el test de concurrencia.

## Lo que el código dice hoy (verificado leyendo `src/`)

- **Montos en `BigDecimal` (spec 012, integrada en esta rama)**: `Product.prodPrice` (`DECIMAL(10,2)`), `OrderProductDetail.unitPrice` (10,2) y `subtotal` (15,2), `Payment.paymentAmount` (15,2), y en los DTO `CartDTO.totalDTO`, `CartItemDTO.subtotalDTO`, `OrderProductDetailDTO`, `PaymentDTO.paymentAmountDTO`. `helpers/Money` tiene `ZERO` (`0.00`), `normalize` (`setScale(2, UNNECESSARY)`: lanza excepción si tendría que redondear), `lineSubtotal(precio, cantidad)` y `sum(colección)` (arranca en `0.00`). `OrderService.createOrder` calcula cada línea con `Money.lineSubtotal` y guarda `Money.sum` de los subtotales en `Payment.paymentAmount`. Todos los montos guardados tienen escala 2. El pedido **no tiene** un campo de total propio: el total que muestran el detalle del panel, la confirmación y los dos emails es `order.paymentDTO.paymentAmountDTO`. Las plantillas formatean `BigDecimal` con el mismo `#numbers.formatDecimal` (verificado en la 012).
- **Transacción**: `OrderService` es `@Transactional` a nivel de clase. `CheckoutService` **no** es transaccional: llama a `orderService.createOrder` (una transacción), después `cartService.clear()` y después los emails. Una excepción dentro de `createOrder` deshace todo y deja el carrito intacto (ya está así; es lo que pide RF-37).
- **Carrito**: `CartService` es `@SessionScope` y recalcula el total con los precios actuales en cada `getCart()` (RF-34 ya se cumple para el subtotal).
- **Checkout**: `CheckoutFormDTO` **ya tiene** `couponDTO` y `checkout/form.html` ya muestra un campo "Código de descuento" **a todos, también a invitados**, con el texto "Todavía no aplicamos descuentos, pero guardá el código". Nadie lo lee. Esta spec reemplaza ese campo. El formulario usa `required` de HTML en los datos de envío y no tiene hoy ningún mensaje de error del servidor.
- **Permisos**: `RouteAccess` ya pone `/pasteleria/admin/**` como ADMIN y `/pasteleria/checkout` + `/pasteleria/checkout/**` como públicas (invitados compran). `CsrfRequiredMatcher` exige CSRF en todo POST web. Las rutas nuevas caen en esas dos reglas: **`RouteAccess` no se toca**.
- **REST**: `OrderRestController` y el checkout web terminan en el mismo `IOrderService.createOrder(OrderRequestDTO)`. La spec deja los cupones fuera de la API, así que el cupón **no** puede viajar dentro de `OrderRequestDTO` (si no, un JSON con el campo lo aplicaría, también para invitados).
- **Esquema**: no hay migraciones. `test` y `dev` usan H2 con `ddl-auto=create-drop`; `local` (MySQL, `application-local.properties.example`) usa `ddl-auto=update`; `application-prod.properties` está vacío (spec 006).
- **Emails**: `EmailService.renderOrderEmail` pasa el `OrderDTO` a `email/order-confirmation-shop.html` y `email/order-confirmation-client.html`; los dos pintan líneas y `Total` con `#numbers.formatDecimal(x, 1, 'POINT', 2, 'COMMA')` (formato "$ 5.000,00", RNF-2).
- **Fecha**: `OrderService.createNewOrder` usa `LocalDate.now()` (zona de la JVM). No hay un bean `Clock`.
- **Después de integrar la spec 010** (recuperar contraseña; revisado sobre la rama con `main` integrada, 2026-12-17):
  - `ClientRepository` ya usa el patrón de este plan: `@Modifying` + `@Transactional` en el método del repositorio + `UPDATE` con condición, y "0 filas = no se pudo". Allí lleva `clearAutomatically = true`; acá **no** (ver decisión 1).
  - `ClientRepositoryResetTest` prueba esas consultas contra H2 con `@SpringBootTest`, sin `@Transactional`, con `TransactionTemplate` y borrando lo creado en `@AfterEach`. Se copia ese estilo para `CouponRepositoryTest`.
  - `CredentialsVersionFilter` compara el `credentialsVersionDTO` del principal con el de la base en cada petición y cierra la sesión si no coinciden. En los tests con sesión de cliente hay que autenticar con `TestAuth.asClient(guardado)` (lleva la versión real), como ya hace `CheckoutFlowIntTest`.
  - `Client` ahora tiene `@DynamicUpdate` y columnas de recuperación. No afecta a este plan: `CouponClientUsage` guarda `clientId` como número (decisión 6) y nada de esta spec escribe en `Client`.
  - `EmailService` sumó `sendPasswordReset`, `sendPasswordChanged` y un `sendHtml` privado. `AsyncConfig` solo vuelve asíncrono el pedido de recuperación; los emails de pedido siguen siendo síncronos y después del commit en `CheckoutService`. Nada de esto cambia RF-42 ni RNF-3.
  - `RouteAccess` sumó las rutas públicas de `/pasteleria/password/**`. Las reglas de `/pasteleria/admin/**` (ADMIN) y `/pasteleria/checkout/**` (públicas) siguen iguales.
  - `Mapper.toClientDTO` copia `credentialsVersionDTO`; `toOrderDTO` no cambió.
- **Después de integrar la spec 012** (montos exactos; `main` integrada en esta rama, 2026-12-18): no queda ningún `Double` de dinero fuera de los cupones. El código de T1 ya pasó a `BigDecimal` (commit 4b43cfc): `Coupon.discountValue/maxDiscount` son `BigDecimal` `@Column(precision = 10, scale = 2)` y `CouponRules.discount(DiscountType, BigDecimal value, BigDecimal cap, BigDecimal subtotal)`; `CouponRules.money` (`HALF_UP`) se queda solo para el descuento (decisiones 2 y 12).
- **Tests**: `CheckoutFlowIntTest` arma el carrito con `POST /api/pasteleria/cart/items/{id}/increment` + `csrf().asHeader()` sobre una `MockHttpSession`, confirma con `.with(csrf())` y `TestAuth.asClient(...)`, y mockea `IEmailService` con `@MockitoBean`. `CheckoutServiceTest` y `OrderServiceTest` son Mockito puro.

## Archivos y responsabilidades

### Nuevos

| Capa | Archivo | Responsabilidad | RF |
|---|---|---|---|
| entity | `entity/DiscountType.java` | Enum `PERCENTAGE`, `FIXED_AMOUNT`, `CAPPED_PERCENTAGE`. | RF-2 |
| entity | `entity/Coupon.java` | `@Table(name = "coupons")`. `idCoupon`, `code` (`unique = true, nullable = false, length = 20`), `discountType` (`@Enumerated(STRING)`), `discountValue` (`BigDecimal`: porcentaje o monto), `maxDiscount` (`BigDecimal`, solo tope), ambos `@Column(precision = 10, scale = 2)`, como el precio en la 012 (confirmado 2026-12-18: los dos valores tienen como máximo 2 decimales y no superan 99.999.999,99, RF-47 a RF-51), `usageLimit` (Integer), `perClientLimit` (Integer, null = sin límite), `usedCount` (Integer, empieza en 0), `expiresOn` (LocalDate, null = no vence), `active` (Boolean). Lombok como `Order`. | RF-2, RF-3, RF-16 |
| entity | `entity/CouponClientUsage.java` | `@Table(name = "coupon_client_usages", uniqueConstraints = (coupon_id, client_id))`. `id`, `coupon` (`@ManyToOne`), `clientId` (Long, **sin** FK a `Client`, ver decisión 6), `uses` (Integer). Una fila por cliente que usó un cupón con límite por cliente. | RF-29, RF-38, RF-39, RF-43 |
| repository | `repository/CouponRepository.java` | `Optional<Coupon> findByCode(String)`, `boolean existsByCode(String)`, `List<Coupon> findAll(Sort)` (heredado) y, como en `ClientRepository`, `@Modifying(flushAutomatically = true)` + `@Transactional` (se une a la transacción del pedido) + `@Query("update Coupon c set c.usedCount = c.usedCount + 1 where c.idCoupon = :id and c.active = true and (c.expiresOn is null or c.expiresOn >= :today) and c.usedCount < c.usageLimit") int incrementUsage(Long id, LocalDate today)`. | RF-6, RF-16, RF-18, RF-24, RF-27, RF-38, RF-39, RF-43 |
| repository | `repository/CouponClientUsageRepository.java` | `Optional<CouponClientUsage> findByCouponIdCouponAndClientId(Long, Long)` (lectura normal, para la vista previa) y `@Lock(PESSIMISTIC_WRITE) @Query(...) Optional<CouponClientUsage> lockUsage(Long couponId, Long clientId)` (lectura con bloqueo, para confirmar). | RF-29, RF-39, RF-43 |
| dto | `dto/CouponFormDTO.java` | Lo que escribe la administración, **todo como `String`** (código, tipo, valor, tope, límite total, límite por cliente, fecha `yyyy-MM-dd`). `@Builder`. | RF-2, RF-14 |
| dto | `dto/CouponDTO.java` | Una fila del listado: id, código, tipo, valor, tope, usos hechos, límite total, límite por cliente, vencimiento, `active` y `statusLabelDTO` ("Activo" / "Desactivado" / "Vencido"). `@Builder`. | RF-16 |
| dto | `dto/CouponPreviewDTO.java` | Resultado de aplicar: `codeDTO`, `subtotalDTO`, `discountDTO`, `totalDTO` (`BigDecimal`, escala 2). `@Builder`. | RF-25, RF-41 |
| exception | `exception/InvalidCouponDataException.java` | `RuntimeException` con la **lista** de mensajes del alta (RF-14). Mismo patrón que `InvalidProductDataException`, pero con lista. | RF-4..RF-14, RF-45..RF-51 |
| exception | `exception/CouponRejectedException.java` | `RuntimeException` con **un** mensaje en español para el comprador (RF-23, RF-26..RF-30). Al ser `RuntimeException`, hace rollback de la transacción del pedido. | RF-23, RF-26..RF-31, RF-37, RF-43 |
| helpers | `helpers/CouponRules.java` | Funciones puras (sin Spring, sin repositorios). Ver "Funciones puras". | RF-3..RF-14, RF-24, RF-26..RF-31, RF-34, RF-35, RF-44..RF-52 |
| service | `service/ICouponService.java` + `service/CouponService.java` | `@Service @Transactional`, `@Autowired` de campo. Alta, listado, activar, desactivar (panel); `preview` (checkout) y `redeem` (dentro de la transacción del pedido). Además un `@PersistenceContext EntityManager`, usado **solo** para releer el cupón con bloqueo cuando `incrementUsage` devuelve 0 (decisión 1). | RF-1..RF-19, RF-24..RF-31, RF-36..RF-40, RF-43, RF-45..RF-52 |
| controller/web | `controller/web/AdminCouponWebController.java` | `@Controller @RequestMapping("/pasteleria/admin/coupon")`. Listado, formulario, alta, activar, desactivar. Sin chequeo de rol propio (lo hace `RouteAccess`, igual que `AdminWebController`). | RF-1..RF-20 |
| template | `templates/admin/coupon-list.html` | Tabla del listado, estado vacío, botones Activar/Desactivar (formularios POST, CSRF automático de `th:action`). | RF-15..RF-19, RNF-2, RNF-4 |
| template | `templates/admin/coupon-form.html` | Formulario de alta con la lista de errores arriba y los valores conservados. | RF-2, RF-4..RF-14, RF-45..RF-51, RNF-4 |
| test | ver "Estrategia de tests" | `CouponRulesTest`, `CouponServiceTest`, `AdminCouponIntTest`, `CheckoutCouponIntTest`, `CouponConcurrencyIntTest`, `OrderCouponDisplayIntTest`. | todos |

### Modificados

| Capa | Archivo | Cambio | RF |
|---|---|---|---|
| helpers | `helpers/Money.java` (de la 012) | Se agregan `public static final BigDecimal MAX_AMOUNT = new BigDecimal("99999999.99")` y `public static boolean hasAtMostTwoDecimals(BigDecimal)` (`stripTrailingZeros().scale() <= 2`). Las dos reglas salen tal cual de `Validator.priceError` (decisión 12). | RF-47..RF-52 |
| helpers | `helpers/Validator.java` (de la 012) | `priceError` usa `Money.MAX_AMOUNT` y `Money.hasAtMostTwoDecimals` en lugar de su `MAX_PRICE` privado y su `stripTrailingZeros` propio. Mismos mensajes, mismo orden: `ValidatorTest` no cambia. | (012: RF-10, RF-11) |
| entity | `entity/Order.java` | Tres columnas nuevas, todas nullables: `couponCode` (String, copia del código), `subtotalAmount` (`BigDecimal`, `@Column(precision = 15, scale = 2)`, como `paymentAmount` en la 012), `discountAmount` (`BigDecimal`, `@Column(precision = 15, scale = 2)`). Solo se llenan en pedidos con cupón. El total sigue en `Payment.paymentAmount`. | RF-41 |
| dto | `dto/OrderDTO.java` | `couponCodeDTO`, `subtotalDTO`, `discountDTO`. | RF-41, RF-42 |
| helpers | `helpers/Mapper.java` | `toOrderDTO` copia los tres campos nuevos. `toCouponDTO(Coupon, String statusLabel)` (la etiqueta la calcula el servicio con `hoy`; el Mapper sigue sin saber de fechas). No hay `toCoupon(...)`: el alta arma la entidad en el servicio desde valores ya validados (mismo criterio que `toClient` para no aceptar ids ni `usedCount` desde afuera). | RF-16, RF-41, RF-42 |
| service | `service/IOrderService.java` + `OrderService.java` | Nueva sobrecarga `createOrder(OrderRequestDTO, String couponCode)`. La existente `createOrder(request)` delega con `null` (REST sin cambios). Si hay código: llama a `couponService.redeem(...)` **dentro de la misma transacción**, llena los campos del pedido y pone el total con descuento en el `Payment`. | RF-34..RF-41, RF-43, RNF-5 |
| dto | `dto/CheckoutFormDTO.java` | Se agrega `appliedCouponDTO` (código ya aplicado, viaja oculto). Se corrige el javadoc de `couponDTO` (ya no está "sin usar"). | RF-21, RF-32, RF-33, RF-36 |
| service | `service/ICheckoutService.java` + `CheckoutService.java` | `previewCoupon(String code, ClientDTO client)`: rechaza invitados (RF-23), toma el subtotal del carrito y delega en `couponService.preview`. `placeOrder`: si es invitado y trae código (escrito o aplicado) lanza `CouponRejectedException` **antes** de crear nada; si hay `appliedCouponDTO` llama a `createOrder(request, código)`. Vaciado del carrito y emails, igual que hoy. | RF-21..RF-25, RF-32, RF-33, RF-36, RF-37, RNF-3, RNF-5 |
| controller/web | `controller/web/CheckoutWebController.java` | `POST /pasteleria/checkout/coupon` (aplicar), `POST /pasteleria/checkout/coupon/remove` (quitar); `place` primero comprueba RF-44 (lo escrito no coincide con lo aplicado → hace lo mismo que aplicar/quitar y no confirma) y atrapa `CouponRejectedException` para volver a pintar el formulario. Ver "Interfaz". | RF-21..RF-33, RF-36, RF-37, RF-43, RF-44 |
| template | `templates/checkout/form.html` | Campo del cupón solo con sesión; aviso para invitados; botones Aplicar/Quitar; resumen con subtotal, descuento y total. | RF-21, RF-22, RF-25, RF-32, RF-33, RNF-2, RNF-4 |
| template | `templates/admin/order-detail.html` | Si `order.couponCodeDTO != null`: líneas "Subtotal" y "Descuento (CÓDIGO)" encima de "Total". | RF-42 |
| template | `templates/email/order-confirmation-shop.html` y `order-confirmation-client.html` | Igual que el detalle: subtotal y descuento con el código, solo si hay cupón. | RF-42, RNF-5 |
| template | `templates/admin/dashboard.html` | Una tarjeta "Cupones" con enlace a `/pasteleria/admin/coupon`. Sin contador (no lo pide la spec). | RF-1 |
| test | `OrderServiceTest`, `CheckoutServiceTest`, `RoutePermissionsIntTest` | Se agregan casos (ver tests). Los existentes no cambian. | RF-1, RF-23, RF-36..RF-41, RNF-3, RNF-5 |

### Sin cambios (verificado)

`config/RouteAccess`, `config/SecurityConfig`, `CsrfRequiredMatcher`, `entity/Payment`, `OrderRequestDTO`, `OrderRestController`, `CartService`, `EmailService` (los templates reciben el `OrderDTO` completo), `email/order-status-update.html` (RF-42 habla solo de los emails de confirmación), `checkout/confirmation.html` (ya muestra `paymentAmountDTO`, que pasa a ser el total con descuento), `DevDataSeeder` (los cupones se crean desde el panel; no hace falta sembrar).

## Funciones puras (`helpers/CouponRules`)

Todas estáticas, sin Spring. Las que dependen de la fecha reciben `today` (`LocalDate`) como parámetro; el servicio pasa `LocalDate.now()`.

```java
static final String CODE_REQUIRED = "El código es obligatorio.";                        // RF-4
static final String CODE_FORMAT = "El código debe tener entre 4 y 20 letras o números, sin espacios ni símbolos."; // RF-5
static final String CODE_TAKEN = "Ya existe un cupón con ese código.";                  // RF-6
static final String PERCENT_RANGE = "El porcentaje debe ser un número entre 1 y 99.";   // RF-7
static final String AMOUNT_POSITIVE = "El monto del descuento debe ser mayor a 0.";     // RF-8
static final String CAP_POSITIVE = "El tope debe ser mayor a 0.";                       // RF-9
static final String LIMIT_POSITIVE = "El límite de usos debe ser un número entero mayor a 0.";               // RF-10
static final String CLIENT_LIMIT_POSITIVE = "El límite de usos por cliente debe ser un número entero mayor a 0."; // RF-11
static final String CLIENT_LIMIT_ABOVE_TOTAL = "El límite por cliente no puede ser mayor que el límite total.";  // RF-12
static final String EXPIRY_IN_PAST = "La fecha de vencimiento no puede ser anterior a hoy.";                  // RF-13
static final String TYPE_REQUIRED = "Elegí un tipo de descuento.";                       // RF-45
static final String EXPIRY_INVALID = "La fecha de vencimiento no es válida.";            // RF-46
static final String AMOUNT_DECIMALS = "El monto fijo no puede tener más de 2 decimales.";  // RF-47
static final String AMOUNT_MAX = "El monto fijo no puede superar $ 99.999.999,99.";       // RF-48
static final String CAP_DECIMALS = "El tope no puede tener más de 2 decimales.";          // RF-49
static final String CAP_MAX = "El tope no puede superar $ 99.999.999,99.";                 // RF-50
static final String PERCENT_DECIMALS = "El porcentaje no puede tener más de 2 decimales."; // RF-51
static final String GUEST = "Iniciá sesión para usar un cupón.";                         // RF-22, RF-23
static final String INVALID = "El código de cupón no es válido.";                        // RF-26
static final String EXPIRED = "Este cupón está vencido.";                                // RF-27
static final String EXHAUSTED = "Este cupón ya alcanzó su límite de usos.";              // RF-28, RF-43
static final String CLIENT_EXHAUSTED = "Ya usaste este cupón el máximo de veces permitido."; // RF-29, RF-43
static final String COVERS_TOTAL = "El descuento del cupón no puede cubrir el total del pedido."; // RF-30

static String normalizeCode(String raw)                    // null -> ""; trim + toUpperCase(Locale.ROOT)        RF-3, RF-24
static boolean hasValidCodeFormat(String normalized)       // ^[A-Z0-9]{4,20}$                                     RF-5
static List<String> validateCreation(CouponFormDTO form, boolean codeTaken, LocalDate today)        // RF-4..RF-14, RF-45..RF-52
static BigDecimal money(BigDecimal amount)                 // setScale(2, HALF_UP): SOLO para el descuento calculado        RF-35
static boolean sameCode(String typed, String applied)      // normalizeCode(typed).equals(normalizeCode(applied))           RF-44
static boolean isExpired(LocalDate expiresOn, LocalDate today)                                      // RF-27
static BigDecimal discount(DiscountType type, BigDecimal value, BigDecimal cap, BigDecimal subtotal) // RF-34, RF-35
static Optional<String> rejection(Coupon coupon, int clientUses, BigDecimal subtotal, LocalDate today) // RF-26..RF-31
static String statusLabel(Coupon coupon, LocalDate today)                                           // RF-16
```

### Cálculo del descuento (RF-34, RF-35)

```
discount(type, value, cap, subtotal):                            // todo BigDecimal; subtotal ya viene con escala 2 (Money.sum)
  percentOf = money(subtotal × value, movePointLeft(2))         // exacto hasta acá; money = setScale(2, HALF_UP)
  d = switch type:
        PERCENTAGE        -> percentOf
        FIXED_AMOUNT      -> money(value)
        CAPPED_PERCENTAGE -> percentOf.min(money(cap))
  return d                                                       // escala 2
```

El redondeo se hace **antes** de comparar con el subtotal y de restar (RF-35). Se usa `CouponRules.money` (`HALF_UP`) y no `Money.normalize`: el porcentaje de un subtotal casi siempre deja más de 2 decimales (99 % de 0,01 = 0,0099) y `normalize` (`UNNECESSARY`) lanzaría una excepción. La resta es `total = subtotal.subtract(d)` en `CouponService` (los dos con escala 2, así que el total también; no hace falta un método nuevo en `Money`). Comparaciones siempre con `compareTo`, nunca con `equals` (`1.0` y `1.00` no son `equals`, decisión c de la 012). Ejemplos de la spec que se testean tal cual: 20 % tope 5.000 sobre 40.000 → 5.000; sobre 10.000 → 2.000; fijo 5.000 sobre 5.000,01 → total 0,01; 99 % sobre 0,01 → 0,0099 → 0,01 → rechazo RF-30.

### Rechazo al aplicar o confirmar (RF-26..RF-31)

```
rejection(coupon, clientUses, subtotal, today):
  si coupon == null o !coupon.active                         -> INVALID            // RF-26 (desactivado = inexistente)
  si isExpired(coupon.expiresOn, today)                      -> EXPIRED            // RF-27
  si coupon.usedCount >= coupon.usageLimit                   -> EXHAUSTED          // RF-28
  si coupon.perClientLimit != null y clientUses >= perClientLimit -> CLIENT_EXHAUSTED // RF-29
  si discount(...).compareTo(subtotal) >= 0                  -> COVERS_TOTAL       // RF-30 (subtotal BigDecimal, escala 2)
  -> vacío
isExpired(expiresOn, today) = expiresOn != null && today.isAfter(expiresOn)          // vale todo el día indicado
```

El orden de los `si` **es** RF-31: devuelve solo el primero.

### Validación del alta (RF-4..RF-14, RF-45..RF-52)

Devuelve **todos** los mensajes que correspondan, en el orden fijo de RF-14 (uno por campo como máximo):

```
validateCreation(form, codeTaken, today):
  errors = []
  code = normalizeCode(form.code)
  si code vacío                         -> CODE_REQUIRED                      // RF-4 (y no RF-5)
  si no, si !hasValidCodeFormat(code)   -> CODE_FORMAT                        // RF-5 ("VERANO 20", "año2026", "ab")
  si no, si codeTaken                   -> CODE_TAKEN                         // RF-6 (el servicio solo consulta si el formato es válido)
  type = parseType(form.type)                              // nombre exacto del enum o null
  si type == null                                          -> TYPE_REQUIRED                       // RF-45 (y se saltan RF-7..RF-9)
  value = parseDecimal(form.value)                         // null si vacío o no numérico
  // un mensaje por campo: el primero que falla; todo con compareTo, sin redondear
  si type ∈ {PERCENTAGE, CAPPED}:
     si value == null o value < 1 o value > 99             -> PERCENT_RANGE      // RF-7 (12.5 vale; 0.5, 99.5 y 99.001 no)
     si no, si !Money.hasAtMostTwoDecimals(value)          -> PERCENT_DECIMALS   // RF-51 (12.345); 12.500 vale (RF-52)
  si type == FIXED_AMOUNT:
     amountError(value, AMOUNT_POSITIVE, AMOUNT_DECIMALS, AMOUNT_MAX)            // RF-8, RF-47, RF-48
  si type == CAPPED:
     amountError(parseDecimal(form.cap), CAP_POSITIVE, CAP_DECIMALS, CAP_MAX)     // RF-9, RF-49, RF-50
  limit = parsePositiveInt(form.usageLimit)                // null si vacío, decimal, texto, 0 o negativo
  si limit == null                                         -> LIMIT_POSITIVE                     // RF-10
  si form.perClientLimit no está vacío:
     perClient = parsePositiveInt(form.perClientLimit)
     si perClient == null                                  -> CLIENT_LIMIT_POSITIVE              // RF-11
     si no, si limit != null y perClient > limit           -> CLIENT_LIMIT_ABOVE_TOTAL           // RF-12
  si form.expiresOn no está vacío:
     date = parseDate(form.expiresOn)                      // LocalDate.parse (yyyy-MM-dd) en un try; null si no se puede leer
     si date == null                                       -> EXPIRY_INVALID                     // RF-46 (y no RF-13)
     si no, si date < today                                -> EXPIRY_IN_PAST                     // RF-13
  return errors

amountError(amount, positive, decimals, max):              // privada; mismo orden que Validator.priceError (012, RF-12)
  si amount == null o amount <= 0                           -> positive           // falta, no es número, 0 o negativo
  si no, si !Money.hasAtMostTwoDecimals(amount)             -> decimals           // 0.004 y 100.555; 100000000.001 (decimales antes que máximo)
  si no, si amount > Money.MAX_AMOUNT                       -> max                // 100000000.00
```

`parseDecimal` usa `new BigDecimal(text.trim())` dentro de un `try` (sin excepciones hacia afuera). `parsePositiveInt` rechaza "2.5", "abc", "0", "-1" y números que no entran en `int`. El tope que llega con un tipo distinto de "porcentaje con tope" se ignora (no se valida ni se guarda). Ya validados, el porcentaje, el monto fijo y el tope se guardan con `Money.normalize` (RF-3: valor exacto, `10.500` → `10.50`; nunca redondea porque la validación garantiza como máximo 2 decimales). `CouponRules.money` (`HALF_UP`) **no** se usa en el alta: queda solo para el descuento calculado (RF-35). Como en la 012 (decisión d), el texto se lee con `new BigDecimal(...)`: acepta punto y no coma (el `<input type="number">` manda punto). Los valores enormes o diminutos (`1e999999999`, `1e-999999999`) se rechazan sin costo: `stripTrailingZeros` y `compareTo` no expanden el número, y nada llama a `setScale` antes de validar; por eso no hace falta `Money.boundLimit`.

### Estado en el listado (RF-16)

```
statusLabel(coupon, today):
  si isExpired(coupon.expiresOn, today) -> "Vencido"
  si !coupon.active                     -> "Desactivado"
  -> "Activo"
```

## Algoritmos (pseudocódigo)

### Alta (`CouponService.create(CouponFormDTO form)`, RF-3..RF-15)

```
today = LocalDate.now()
code  = CouponRules.normalizeCode(form.code)
taken = CouponRules.hasValidCodeFormat(code) && couponRepository.existsByCode(code)
errors = CouponRules.validateCreation(form, taken, today)
si errors no vacío -> throw InvalidCouponDataException(errors)
coupon = new Coupon(code, type,
                    Money.normalize(value) (porcentaje o monto fijo, ya validado),
                    Money.normalize(cap) solo si CAPPED, usageLimit, perClientLimit o null,
                    expiresOn o null, usedCount = 0, active = true)                   // RF-3
try couponRepository.saveAndFlush(coupon)
catch DataIntegrityViolationException -> throw InvalidCouponDataException([CODE_TAKEN])   // dos altas iguales a la vez
```

`existsByCode` compara contra el código ya en mayúsculas: como todos se guardan así, "verano20" choca con "VERANO20" (RF-6) sin depender de la intercalación de la base.

### Listado, activar, desactivar (RF-16..RF-20)

```
findAll():   couponRepository.findAll(Sort.by(DESC, "idCoupon")) mapeados con Mapper.toCouponDTO(c, statusLabel(c, today))
activate(id) / deactivate(id):
   coupon = findById(id).orElseThrow(NotFoundException("Coupon not found"))
   coupon.active = true / false; save
```

Activar no mira vencimiento ni usos: un cupón activo pero vencido o agotado ya se rechaza al aplicarlo (RF-19, "si no está vencido ni agotado"). No hay editar ni borrar (RF-20); los pedidos guardan su propia copia del código y los montos, así que desactivar no los toca.

### Aplicar en el checkout (`POST /pasteleria/checkout/coupon`, RF-21..RF-33)

```
controller.applyCoupon(form, client):
  si cartService.getItemCount() == 0 -> redirect al carrito con el mensaje actual de carrito vacío
  form.appliedCouponDTO = null                                    // RF-32: aplicar otro reemplaza al anterior
  si normalizeCode(form.couponDTO) vacío -> re-render sin cupón y sin mensaje   // "Código vacío: no hace nada"
  try:
     preview = checkoutService.previewCoupon(form.couponDTO, client)
     form.appliedCouponDTO = preview.codeDTO; form.couponDTO = preview.codeDTO
     model.couponPreview = preview
  catch CouponRejectedException e -> model.couponError = e.message
  re-render "checkout/form" (con cart y checkoutForm)

checkoutService.previewCoupon(code, client):
  si client == null -> throw CouponRejectedException(GUEST)                               // RF-23
  subtotal = cartService.getCart().totalDTO                                               // precios actuales, RF-34
  return couponService.preview(code, client.idClientDTO, subtotal, LocalDate.now())

couponService.preview(code, clientId, subtotal, today):            // solo lectura, no cuenta usos
  coupon = couponRepository.findByCode(normalizeCode(code)).orElse(null)
  uses   = coupon == null ? 0 : usageRepository.findByCouponIdCouponAndClientId(...).map(uses).orElse(0)
  rejection(coupon, uses, subtotal, today) presente -> throw CouponRejectedException(msg)
  return previewOf(coupon, subtotal)                               // subtotal, descuento = discount(...), total = subtotal − descuento; todo BigDecimal
```

### Quitar (`POST /pasteleria/checkout/coupon/remove`, RF-33)

```
form.appliedCouponDTO = null; form.couponDTO = null; re-render sin couponPreview   // el resumen vuelve a mostrar solo el total del carrito
```

### Confirmar (`POST /pasteleria/checkout`, RF-36..RF-44)

```
controller.place(form, client):
  // un envío por vez en cada sesión (auditoría punto 9, 2026-12-22)
  si carrito vacío -> si la sesión ya tiene un pedido, su confirmación (2.º envío de un doble clic, caso límite de RF-43); si no, como hoy
  si client != null y !CouponRules.sameCode(form.couponDTO, form.appliedCouponDTO):   // RF-44 (null y "" cuentan como vacío)
     si normalizeCode(form.couponDTO) vacío -> igual que "Quitar"   // borró el campo con un cupón aplicado
     si no                               -> igual que "Aplicar"     // escrito sin aplicar, o distinto del aplicado
     return re-render "checkout/form"                               // no se crea ningún pedido; confirma de nuevo
  // invitados no pasan por RF-44: siguen a placeOrder, que aplica RF-23
  try   order = checkoutService.placeOrder(form, client); PRG a /confirmation (como hoy)
  catch CouponRejectedException e:
     form.appliedCouponDTO = null                                   // RF-37: se quita el cupón
     model.couponError = e.message; re-render "checkout/form"       // datos escritos y carrito intactos

checkoutService.placeOrder(form, client):
  cart = getCart(); vacío -> IllegalStateException (como hoy)
  applied = blank(form.appliedCouponDTO) ? null : form.appliedCouponDTO
  si client == null y (applied != null o !blank(form.couponDTO)) -> throw CouponRejectedException(GUEST)  // RF-23, antes de crear nada
  order = orderService.createOrder(request, applied)                // una transacción
  cartService.clear(); sendOrderEmails(order)                       // como hoy; un fallo de mail solo se loguea (RNF-3)

orderService.createOrder(request, couponCode):                      // @Transactional
  ... igual que hoy: cliente, productos, líneas con Money.lineSubtotal(precio del producto, cantidad) ...
  subtotal = Money.sum(subtotales de las líneas)                    // BigDecimal, escala 2 (spec 012)
  payment.amount = subtotal
  si couponCode != null:
     si client == null -> throw CouponRejectedException(GUEST)      // defensa en profundidad
     applied = couponService.redeem(couponCode, client.idClient, subtotal, order.orderDate)
     order.couponCode = applied.code; order.subtotalAmount = applied.subtotal
     order.discountAmount = applied.discount; payment.amount = applied.total   // RF-41
  return Mapper.toOrderDTO(orderRepository.save(order))

couponService.redeem(code, clientId, subtotal, today):              // se une a la transacción del pedido (REQUIRED)
  coupon = couponRepository.findByCode(normalizeCode(code)).orElse(null)
  uses   = (lectura normal de la fila de uso, 0 si no hay)
  rejection(coupon, uses, subtotal, today) presente -> throw CouponRejectedException(msg)   // RF-36, orden RF-31
  // A partir de acá decide la base, no la lectura de arriba (que puede estar vieja):
  si couponRepository.incrementUsage(coupon.id, today) == 0:                                              // RF-38, RF-39, RF-43
     entityManager.refresh(coupon, LockModeType.PESSIMISTIC_READ)   // relee lo último confirmado (no la foto de la transacción)
     throw CouponRejectedException(rejection(coupon, uses, subtotal, today).orElse(EXHAUSTED))         // mensaje según RF-31
  si coupon.perClientLimit != null:
     usage = usageRepository.lockUsage(coupon.id, clientId)          // SELECT ... FOR UPDATE: lee lo último confirmado
     si usage presente y usage.uses >= perClientLimit -> throw CouponRejectedException(CLIENT_EXHAUSTED) // RF-29, RF-39, RF-43
     usage presente ? usage.uses += 1 : save(new CouponClientUsage(coupon, clientId, 1))
  return previewOf(coupon, subtotal)
```

Cualquier `CouponRejectedException` sale de `createOrder` y Spring hace rollback: ni el pedido, ni el pago, ni las líneas, ni el `+1` del contador quedan guardados (RF-38, "ningún pedido parcial" de RF-43). El carrito no se vacía porque `cartService.clear()` está después.

## Interfaz

Todos los montos con `'$ ' + #numbers.formatDecimal(x, 1, 'POINT', 2, 'COMMA')`, como el resto de la tienda (RNF-2). Los textos marcados con "(spec)" son exactos de la spec; el resto (títulos, botones, etiquetas) es propuesta y se aprueba con el plan.

### Checkout (`checkout/form.html`)

| Situación | Qué se ve |
|---|---|
| Invitado (`loggedClient == null`) | Sin campo. En la sección "Cupón": `<p>Iniciá sesión para usar un cupón.</p>` (spec) con enlace "Iniciá sesión" a `/pasteleria/login?origin=%2Fpasteleria%2Fcheckout` (el mismo que ya usa la página). |
| Con sesión, sin cupón aplicado | `<label for="coupon">Código de cupón (opcional)</label>`, `<input id="coupon" name="couponDTO" maxlength="40" autocomplete="off">` y botón **Aplicar** (`formaction="/pasteleria/checkout/coupon"`, `formnovalidate`). |
| Con cupón aplicado | El campo muestra el código; `<input type="hidden" name="appliedCouponDTO">`; botón **Quitar cupón** (`formaction=".../coupon/remove"`, `formnovalidate`). En el resumen: `Subtotal $ X`, `Descuento (VERANO20) − $ Y`, `Total $ Z` (RF-25). |
| Rechazo (aplicar o confirmar) | `<p id="coupon-error" class="form-alert form-alert--error" role="alert">` con el mensaje exacto (spec); el input lleva `aria-invalid="true"` y `aria-describedby="coupon-error"` (RNF-4). El resumen vuelve a "Total" del carrito. |

Confirmar con lo escrito distinto de lo aplicado (RF-44): la página vuelve igual que después de "Aplicar" o "Quitar" (desglose o mensaje), sin pedido creado; la persona aprieta "Confirmar pedido" otra vez.

Los tres botones (Aplicar, Quitar, Confirmar pedido) están en **el mismo `<form>`**: así aplicar o quitar envía también lo que la persona ya escribió y la página vuelve con esos datos (no se pierde nada). `formnovalidate` evita que el `required` de los datos de envío bloquee "Aplicar" antes de completarlos. Se borra el texto "Todavía no aplicamos descuentos, pero guardá el código."

Rutas (todas bajo `/pasteleria/checkout/**`, públicas en `RouteAccess`, con CSRF por ser POST):

- `POST /pasteleria/checkout/coupon` — aplicar.
- `POST /pasteleria/checkout/coupon/remove` — quitar.
- `POST /pasteleria/checkout` — confirmar (existente).

### Panel (`/pasteleria/admin/coupon`, ADMIN por la regla existente)

| Ruta | Qué hace |
|---|---|
| `GET /pasteleria/admin/coupon` | Listado (RF-16). Vacío: `Todavía no hay cupones.` (spec). Flash `adminMessage`: `Cupón creado.` / `Cupón desactivado.` / `Cupón activado.` (spec). |
| `GET /pasteleria/admin/coupon/new` | Formulario vacío. |
| `POST /pasteleria/admin/coupon` | Alta. Error: re-render del formulario (sin redirect) con `<ul role="alert">` de todos los mensajes (RF-14) y los valores escritos. Éxito: redirect al listado con flash `Cupón creado.` |
| `POST /pasteleria/admin/coupon/{id}/deactivate` | Redirect al listado con `Cupón desactivado.` |
| `POST /pasteleria/admin/coupon/{id}/activate` | Redirect al listado con `Cupón activado.` |

Columnas del listado: Código · Tipo ("Porcentaje" / "Monto fijo" / "Porcentaje con tope") · Valor ("20,00 %" / "12,50 %" con el mismo `formatDecimal` de 2 decimales, o "$ 5.000,00") · Tope ("$ 5.000,00" o "—") · Usos ("3 de 10") · Por cliente (número o "—") · Vence ("dd/MM/yyyy" o "—") · Estado ("Activo" / "Desactivado" / "Vencido") · Acción (botón "Desactivar" si `active`, "Activar" si no). Orden: el más nuevo primero.

Formulario: código (`maxlength="20"`), tipo (`<select>` con las tres opciones, "Porcentaje" preseleccionado), valor ("Porcentaje o monto"), tope ("Tope en $ (solo para porcentaje con tope)"), límite total, límite por cliente ("(opcional)"), vencimiento (`type="date"`, "(opcional)"). Cada `input` con su `<label for>`. Sin JavaScript.

Dashboard: tercera tarjeta "Cupones" · "Crear códigos de descuento y ver cuánto se usaron." · botón "Gestionar cupones".

### Detalle del pedido y emails (RF-42)

Solo si `order.couponCodeDTO != null`, encima de la línea "Total" que ya existe: `Subtotal $ X` y `Descuento (VERANO20) − $ Y`. "Total" sigue leyendo `paymentDTO.paymentAmountDTO`, que en estos pedidos ya es el total con descuento. Pedidos sin cupón: exactamente el HTML de hoy (RNF-5).

## Decisiones

1. **Concurrencia (RF-38, RF-39, RF-43, RNF-1): `UPDATE` condicional para el límite total + lectura con bloqueo para el límite por cliente, todo en la transacción que guarda el pedido.**
   - *Total*: `update Coupon set usedCount = usedCount + 1 where idCoupon = :id and active = true and (expiresOn is null or expiresOn >= :today) and usedCount < usageLimit`, con `today` como parámetro (la misma fecha del pedido). La base evalúa **todas** las condiciones de disponibilidad del cupón y suma en una sola instrucción, así que un cupón desactivado o que vence justo mientras alguien confirma tampoco se acepta. Si devuelve 0 filas, el cupón dejó de estar disponible: se relee con `entityManager.refresh(coupon, PESSIMISTIC_READ)` (un `SELECT ... FOR SHARE` que trae lo último confirmado y pisa el objeto viejo de la sesión de Hibernate), se vuelve a pasar por `rejection` para elegir el mensaje en el orden de RF-31 (desactivado → RF-26, vencido → RF-27, agotado → RF-28; si por algún motivo no encuentra ninguno, RF-28) y se lanza `CouponRejectedException` (rollback). Se usa `refresh` y no un `findById`, porque `findById` devuelve el objeto que Hibernate ya tiene en memoria, sin ir a la base; y no una consulta normal, porque en MySQL con REPEATABLE READ leería la foto vieja de la transacción. *Descartada:* `@Modifying(clearAutomatically = true)`, aunque es lo que usa `ClientRepository` en la spec 010: vaciaría la sesión entera, desconectaría el cliente y los productos que el pedido todavía tiene que guardar, y además el `refresh(coupon)` fallaría porque el cupón ya no estaría en la sesión. En la 010 no pasa porque nada sigue usando entidades después del `UPDATE`. En MySQL/InnoDB un `UPDATE` siempre lee la última versión confirmada (aunque el nivel por defecto sea REPEATABLE READ) y bloquea la fila hasta el commit; en H2 (READ COMMITTED por defecto) igual. Efecto secundario útil: **la fila del cupón queda bloqueada hasta el commit**, así que todas las confirmaciones de ese cupón pasan de a una por la parte que sigue.
   - *Por cliente*: tabla `coupon_client_usages` con un contador por (cupón, cliente). Después del `UPDATE`, se lee la fila con `@Lock(PESSIMISTIC_WRITE)` (`SELECT ... FOR UPDATE`, que también lee lo último confirmado, no la foto vieja de REPEATABLE READ), se compara con el límite y se suma o se crea. Crear la fila es seguro porque ninguna otra transacción con ese cupón puede estar en ese punto (sigue esperando el `UPDATE`); la restricción única (cupón, cliente) queda como red de seguridad.
   - Siempre se bloquea **primero el cupón y después la fila del cliente**: mismo orden en todas las transacciones, sin interbloqueos (y sin los bloqueos de hueco de InnoDB entre dos inserciones de la misma fila).
   - *Descartada: `@Version` (bloqueo optimista)*. Con dos compras a la vez, la segunda falla con `OptimisticLockException` **aunque queden usos** (límite 10, van 3): habría que reintentar en un bucle para cumplir RF-39 ("acepta tantos como usos queden"). Más código y más difícil de testear.
   - *Descartada: bloqueo pesimista del cupón (`findByIdForUpdate`) y chequeo en Java*. Funciona y es igual de seguro, pero deja la garantía repartida entre un `SELECT FOR UPDATE`, un `if` y el dirty checking de Hibernate; el `UPDATE` condicional la deja en una línea que se lee sola. Para la fila por cliente sí se usa bloqueo pesimista, porque la fila puede no existir todavía y un `UPDATE` condicional no sabe crearla.
   - *Descartada: contar los pedidos del cliente con ese cupón* (la definición literal de "uso" de la spec). En MySQL con REPEATABLE READ, el `COUNT` dentro de la transacción puede leer la foto tomada antes de que la otra compra confirmara y dejar pasar un segundo uso; habría que hacerlo con bloqueo sobre un agregado, que JPQL no permite. El contador da el mismo número y se puede bloquear.
   - *Descartada: crear la fila por cliente antes, en otra transacción, y usar también ahí un `UPDATE` condicional*. Evita el bloqueo pesimista, pero suma una transacción extra y hay que atrapar el choque de la restricción única cuando dos pestañas la crean a la vez.
   - Regla para quien implemente: en esa transacción **nunca** se modifica `coupon.usedCount` en Java ni se llama a `save(coupon)`; el valor del objeto cargado queda viejo después del `UPDATE` masivo y el dirty checking lo pisaría.
2. **Dinero: todo en `BigDecimal`, de punta a punta, como el resto del proyecto desde la spec 012.** Entidades (`Coupon.discountValue/maxDiscount`, `Order.subtotalAmount/discountAmount`), DTOs (`CouponPreviewDTO`, `OrderDTO`, `CouponDTO`) y `CouponRules.discount(DiscountType, BigDecimal value, BigDecimal cap, BigDecimal subtotal)` reciben y devuelven `BigDecimal`; no hay ningún `double` ni `valueOf`/`doubleValue` en el camino. El subtotal sale de `Money.sum` (escala 2), el descuento de `CouponRules.money` (`setScale(2, HALF_UP)`, RF-35) y el total de `subtotal.subtract(descuento)`. Se compara siempre con `compareTo` (RF-30 depende de comparar exacto al centavo). *Descartada:* redondear con `Money.normalize`: es `UNNECESSARY` a propósito (en la 012 un precio con más de 2 decimales es un error) y lanzaría una excepción con 99 % de 0,01 = 0,0099; el descuento **sí** tiene que redondear, por eso `CouponRules.money` se queda. *Descartada:* agregar `Money.subtract` o `Money.round`: `subtract` de dos montos de escala 2 ya da escala 2, y el único redondeo con `HALF_UP` es propio de los cupones. `CouponRules.money` se usa **solo** para el descuento calculado (RF-35); el porcentaje, el monto fijo y el tope nunca se redondean: se validan (decisión 12) y se guardan con `Money.normalize`.
3. **Dónde vive en el pedido (RF-41).** `Order` guarda `couponCode` (copia del texto), `subtotalAmount` y `discountAmount`; el total es `Payment.paymentAmount`, que ahora es el total con descuento. Así "el pago registra el total con descuento" sin tocar `Payment`, y todas las pantallas y emails que ya muestran `paymentAmountDTO` como "Total" quedan bien sin cambios. Los tres campos solo se llenan con cupón: un pedido sin cupón queda idéntico a hoy (RNF-5). *Descartada:* una columna `total` en `Order`: duplicaría `paymentAmount` y podrían quedar distintos. *Descartada:* `@ManyToOne Coupon` en `Order` en vez de la copia del código: el pedido tiene que mostrar el código que se usó aunque el cupón cambie de estado, y la copia no agrega una relación más al mapeo de cada pedido.
4. **El cupón aplicado viaja en un campo oculto del formulario (`appliedCouponDTO`), no en la sesión.** Lo que se confirma es exactamente lo que la persona vio en esa página. Como al confirmar se vuelve a comprobar todo y a calcular el descuento (RF-36), el navegador no puede sacar ventaja de cambiarlo: es solo un código, el mismo que podría escribir. *Descartada:* guardarlo en un bean de sesión (como el carrito): con dos pestañas, aplicar en una cambiaría lo que confirma la otra sin que lo vea, y habría que decidir cuándo borrarlo (al vaciar el carrito, al cerrar sesión, al cambiar de cuenta). *Descartada:* usar directamente lo escrito en `couponDTO` al confirmar: se aplicaría un descuento que nunca se mostró (RF-25). Por eso, si al confirmar lo escrito no coincide con lo aplicado, no se confirma: se aplica o se quita y se muestra la página de nuevo (RF-44, comparación con `CouponRules.sameCode`).
5. **El cupón no entra en `OrderRequestDTO`; hay una sobrecarga `createOrder(request, couponCode)`.** La API REST sigue llamando a `createOrder(request)` y no puede aplicar cupones (fuera de alcance), ni siquiera mandando un campo de más en el JSON. *Descartada:* agregar `couponCodeDTO` al DTO: abriría la puerta por la API, también para invitados.
6. **`CouponClientUsage.clientId` es un `Long` sin clave foránea a `Client`.** Con FK, borrar un cliente cuyos pedidos ya se borraron (la API permite borrar pedidos) fallaría con un error de integridad en vez del 409 actual, y habría que tocar `ClientService`. El contador solo necesita el número. *Descartada:* `@ManyToOne Client`.
7. **El formulario del alta liga todo como `String` y la conversión la hace `CouponRules`.** Así "abc" o "2.5" en el límite muestran el mensaje de RF-10 en vez de un 400 de Spring antes de entrar al método, y RF-14 (todos los mensajes a la vez, sin perder lo escrito) sale natural. *Descartada:* campos `Integer`/`BigDecimal`/`LocalDate` con `BindingResult`: habría que traducir los errores de conversión a los textos de la spec en otro lugar.
8. **Controlador de panel propio (`AdminCouponWebController`).** `AdminWebController` ya maneja productos y pedidos; los cupones son otra responsabilidad (SOLID). La regla de `RouteAccess` (`/pasteleria/admin/**` → ADMIN) lo cubre sin tocar nada. *Descartada:* agregar los métodos a `AdminWebController`.
9. **"Hoy" = `LocalDate.now()` en el servicio, pasado como parámetro a las funciones puras.** Las reglas de fecha se testean con fechas fijas sin Spring. En la confirmación se usa la misma fecha que el pedido (`order.orderDate`). *Descartada:* inyectar un `Clock`: sería un bean nuevo solo para tests que ya cubren las funciones puras.
10. **Errores del comprador con una excepción con mensaje (`CouponRejectedException`)**, el mismo patrón que `InvalidProductDataException` en el panel. Hace rollback por ser `RuntimeException` y el controlador la convierte en un mensaje en la misma página. *Descartada:* devolver un objeto resultado desde `OrderService`: el rollback tendría que marcarse a mano.
11. **Esquema (e).** `test` y `dev` recrean todo con `create-drop`. `local` (MySQL) tiene `update`: Hibernate crea `coupons` y `coupon_client_usages` (con su índice único) y agrega `coupon_code`, `subtotal_amount` y `discount_amount` (`DECIMAL(15,2)`, directo, sin pasar por `DOUBLE`) a `orders` como columnas que aceptan nulos, así los pedidos viejos quedan con `NULL` y se ven como "sin cupón". **No hace falta ningún script a mano** (a diferencia de la 012, acá no se cambia el tipo de ninguna columna existente). Cuando llegue la spec 006 (producción, con Flyway), su migración inicial tiene que incluir estas dos tablas y estas tres columnas, además del script de la 012. Por eso los campos nuevos son objetos (`BigDecimal`, `Integer`, `Boolean`), no primitivos: un primitivo pediría `NOT NULL` y fallaría con filas existentes. Producción (perfil vacío) queda para la spec 006.
12. **Montos del cupón con las reglas del precio de la 012 (decisión del usuario, 2026-12-18; RF-3, RF-7..RF-9, RF-14, RF-47..RF-52).** Reemplaza el redondeo silencioso aprobado antes. `discountValue` y `maxDiscount` quedan en `DECIMAL(10,2)` (como `prodPrice`), que es justo lo que aceptan las reglas: así la columna nunca redondea ni desborda. **Reuso:** las dos reglas compartidas (máximo 2 decimales sin contar ceros finales, y tope 99.999.999,99) pasan de `Validator.priceError` a `Money.hasAtMostTwoDecimals` y `Money.MAX_AMOUNT`; `priceError` y `CouponRules.amountError` las llaman, cada uno con sus mensajes. El orden (positivo → decimales → máximo) es el mismo en los dos. `Money` es el lugar porque son reglas de dinero, no de un formulario. *Descartada:* llamar a `Validator.priceError` desde `CouponRules` y traducir su mensaje ("El precio…" → "El monto fijo…"): ata los textos del cupón a los del producto y compara cadenas. *Descartada:* copiar `stripTrailingZeros().scale() > 2` y el `99999999.99` en `CouponRules`: dos copias de la misma regla que pueden separarse. *Descartada:* `Money.boundLimit` para los valores enormes: con estas reglas se rechazan antes de cualquier `setScale`, así que no hace falta.

## Estrategia de tests (`./mvnw test`, en PowerShell `.\mvnw.cmd test`)

TDD estricto: cada tarea empieza con tests en rojo.

| Nivel | Clase | Qué prueba | Estilo |
|---|---|---|---|
| Función pura | `CouponRulesTest` | `normalizeCode` (" verano20 " → "VERANO20", null → ""). Formato: 3, 4, 20, 21 caracteres; espacio interno; "ñ"/"á"; símbolos. `validateCreation` con `today = 2026-12-15` fijo: cada mensaje RF-4..RF-13 por separado; RF-4 sin RF-5; varios a la vez y en orden (RF-14); "2.5"/"abc"/"0" en límites; límite por cliente igual al total (válido) y mayor (RF-12); vencimiento hoy (válido) y ayer (RF-13); tope ignorado si el tipo no es con tope. Decimales y máximos: porcentaje 12.5, 12.25 y 12.500 válidos; 0.5, 99.5 y 99.001 → RF-7; 12.345 → RF-51. Monto fijo: 0 y -1 → RF-8; 0.004 y 100.555 → RF-47; 100000000.00 → RF-48; 100000000.001 → RF-47 (decimales antes que máximo); 99999999.99 y 10.500 válidos. Tope: lo mismo con RF-9, RF-49 y RF-50. `1e999999999` → RF-48 y `1e-999999999` → RF-47 sin demora. Tope con 3 decimales y tipo sin tope → ignorado. `money(100.555)` = 100.56 y `money(0.004)` = 0.00 siguen como prueba del redondeo del descuento (RF-35). Tipo vacío o "OTRO" → solo RF-45, sin RF-7..RF-9 ni RF-47..RF-51 (RF-45). Fecha "2026-13-40" o "abc" → RF-46 y no RF-13 (RF-46). Lista completa con todos los errores en el orden de RF-14. `sameCode`: " verano20 " = "VERANO20"; null = ""; "A" ≠ "B"; "" ≠ "VERANO20" (RF-44). `discount` (entradas `new BigDecimal("...")`, asserts con `isEqualByComparingTo`, decisión c de la 012): todos los ejemplos de "Casos límite" y redondeo mitad hacia arriba (0,005 → 0,01); el resultado tiene escala 2. `rejection`: cada motivo y combinaciones (agotado + límite del cliente → RF-28; desactivado + vencido → RF-26). `isExpired`: día anterior, mismo día, día siguiente. `statusLabel`. | JUnit puro |
| Función pura | `MoneyTest`, `ValidatorTest` (de la 012) | `hasAtMostTwoDecimals` ("10.500" sí, "0.001" no, "1e999999999" sí) y `MAX_AMOUNT`; `ValidatorTest` sin cambios y en verde (prueba que `priceError` no cambió al reusar). | JUnit puro |
| Servicio | `CouponServiceTest` | Alta: guarda en mayúsculas, activo, `usedCount = 0`, porcentaje, monto fijo y tope con su valor exacto y escala 2 (`10.500` → `10.50`, captor) (RF-3); un formulario con monto de 3 decimales no llama a `save` (RF-47); no consulta `existsByCode` si el formato es inválido; código tomado → RF-6; `DataIntegrityViolationException` al guardar → RF-6. Activar/desactivar: cambia el flag; id inexistente → `NotFoundException`. Listado: orden y etiqueta. `preview` no llama a `incrementUsage`. `redeem`: `incrementUsage` recibe la fecha del pedido; si devuelve 0 → se relee el cupón (`refresh`, `EntityManager` mockeado que cambia el estado) y el mensaje sale del estado releído: desactivado → RF-26, vencido → RF-27, agotado o sin motivo → RF-28; sin límite por cliente no toca la tabla de usos; con límite: fila ausente → guarda una con 1; fila en el límite → RF-29; fila debajo → suma 1. | Mockito (`@Mock` repos, `@InjectMocks`, `@Captor`) |
| Servicio | `OrderServiceTest` (agregar) | Con cupón: llama a `redeem` con el subtotal calculado de los precios del producto (no del pedido), llena `couponCode/subtotalAmount/discountAmount` y `payment.amount = total` (montos comparados con `isEqualByComparingTo`). Sin cupón: `redeem` nunca se llama y los campos quedan nulos (RNF-5). Invitado con código → `CouponRejectedException` y nada se guarda. | Mockito |
| Servicio | `CheckoutServiceTest` (agregar) | Invitado con `couponDTO` o `appliedCouponDTO` → excepción, `createOrder` y `clear` no se llaman (RF-23). Con cupón aplicado pasa el código a `createOrder(request, code)`. `createOrder` lanza `CouponRejectedException` → no `clear`, no emails (RF-37). Pedido con cupón y email que falla → devuelve el pedido sin lanzar (RNF-3). | Mockito |
| Controlador | `AdminCouponIntTest` | Permisos: CLIENT → 403, invitado → login, `noRole()` → 403, en GET y POST (RF-1). Alta correcta → flash y fila en el listado (RF-15); errores → todos los mensajes en el orden de RF-14 y los valores en los `input` (RF-14); tipo manipulado → RF-45; fecha ilegible → RF-46; monto "100.555" → RF-47 con "100.555" conservado en el `input` y nada guardado; "verano20" con "VERANO20" existente → RF-6. Listado vacío (RF-17), columnas (RF-16), "Vencido" con un cupón guardado directo con fecha pasada. Desactivar/activar → flash y efecto en el estado (RF-18, RF-19). POST sin CSRF → 403. | `@SpringBootTest` + `@AutoConfigureMockMvc` + `@AutoConfigureTestDatabase` + `@ActiveProfiles("test")` + `@Transactional` de clase, `TestAuth.admin()`, `.with(csrf())` |
| Controlador | `CheckoutCouponIntTest` | Invitado: sin `name="couponDTO"`, con el aviso (RF-22); POST a `/coupon` y a `/checkout` con código → mensaje, ningún pedido (RF-23). Cliente: aplicar " verano20 " → subtotal, descuento con código y total en el HTML (RF-24, RF-25); cada mensaje de rechazo (RF-26..RF-30) y la prioridad (RF-31); aplicar otro reemplaza (RF-32); quitar (RF-33); confirmar → pedido con código, subtotal, descuento, `paymentAmount` = total (comparados con `compareTo`/`isEqualByComparingTo`), `usedCount` = 1 y fila de uso (RF-38, RF-41); confirmar después de agotar/desactivar/vencer el cupón o de subir el precio del producto → mensaje, datos escritos en los `input`, carrito igual, sin `appliedCouponDTO`, ningún pedido nuevo, contador sin cambio (RF-36, RF-37). Sin cupón (invitado y cliente): total = suma, campos nulos, los dos emails llamados (RNF-5). RF-44: confirmar con código escrito y ninguno aplicado → desglose, ningún pedido; con un código distinto del aplicado → se aplica el nuevo (o su mensaje), ningún pedido; con el campo vacío y un cupón aplicado → se quita, ningún pedido; con " verano20 " y VERANO20 aplicado → se crea el pedido con descuento; invitado con código → RF-23, no RF-44. Doble clic tardío en la misma sesión: confirmar, y confirmar otra vez con la misma sesión → confirmación del mismo pedido, un solo pedido, contador igual al límite (caso límite de RF-43). Desactivar el cupón entre aplicar y confirmar → RF-26 (lo decide el `UPDATE` con `active`). Accesibilidad: `label for`, `role="alert"`, `aria-describedby` (RNF-4). | Igual que `CheckoutFlowIntTest` (sesión mock, `@MockitoBean IEmailService`), sin `@Transactional` si la sesión del carrito lo complica; datos con códigos y productos únicos (UUID) |
| Repositorio | `CouponRepositoryTest` | Las consultas contra H2 real, con el estilo de `ClientRepositoryResetTest` (sin `@Transactional`, `TransactionTemplate`, borrado en `@AfterEach`): `incrementUsage` devuelve 1 y suma con usos libres, y devuelve 0 sin tocar el contador si está agotado, desactivado o vencido (vence hoy → 1; venció ayer → 0); `lockUsage` devuelve la fila de (cupón, cliente) y vacío si no existe; la restricción única (cupón, cliente) rechaza una segunda fila. | `@SpringBootTest` + `@AutoConfigureTestDatabase` + `@ActiveProfiles("test")` |
| Concurrencia | `CouponConcurrencyIntTest` | Ver abajo. | `@SpringBootTest` + `@ActiveProfiles("test")`, **sin** `@Transactional` (cada hilo tiene que confirmar de verdad) |
| Controlador | `OrderCouponDisplayIntTest` | Detalle del panel de un pedido con cupón: código, "Descuento", "$ 5.000,00" y total (RF-42, RNF-2); sin cupón: sin esas líneas. Emails: se procesan `email/order-confirmation-shop` y `-client` con el `TemplateEngine` real y un `OrderDTO` con y sin cupón; se comprueba el texto. | `@SpringBootTest` + MockMvc + H2 |
| Permisos | `RoutePermissionsIntTest` (agregar) | `/pasteleria/admin/coupon` en la matriz: ADMIN 200, CLIENT 403, invitado al login. | Existente |
| Manual | — | Aspecto del panel y del checkout, teclado (Tab llega a "Aplicar" y "Quitar"; Enter en el campo del cupón **envía el formulario con el botón por defecto**, ver Riesgos), lector de pantalla si se puede, MySQL `local` arrancando con la base existente. | Navegador |

### Test de concurrencia (RF-39, RF-43, RNF-1)

Llama directo a `orderService.createOrder(request, código)` desde varios hilos: ahí está la transacción y la garantía. Se usa el servicio y no MockMvc porque `MockMvc` no está documentado como seguro entre hilos y el carrito es un bean de sesión que necesitaría una petición por hilo.

```
escenario(threads, usageLimit, perClientLimit, mismoCliente):
  guardar producto (precio new BigDecimal("10000.00")) y clientes con UUID; crear cupón con código único
  pool = Executors.newFixedThreadPool(threads); listos = CountDownLatch(threads); largada = CountDownLatch(1)
  por cada hilo: listos.countDown(); largada.await(); try createOrder(...) -> éxito
                                                     catch CouponRejectedException e -> guardar e.message
  listos.await(); largada.countDown(); esperar todos (con timeout)
  assert éxitos == min(threads, límite que aplica)
  assert rechazos con el mensaje exacto (EXHAUSTED o CLIENT_EXHAUSTED)
  assert coupon.usedCount == éxitos (nunca más que el límite)
  assert pedidos con ese couponCode == éxitos; pagos y líneas solo de esos pedidos (ningún parcial)
  assert fila de uso del cliente == éxitos (si hay límite por cliente)
```

Casos: (a) 2 clientes distintos, límite total 1 → 1 pedido, el otro "Este cupón ya alcanzó su límite de usos." (RF-43). (b) Mismo cliente dos veces, límite total 5 y por cliente 1 → 1 pedido, "Ya usaste este cupón el máximo de veces permitido." (RF-43, doble clic / dos pestañas). (c) Mismo cliente, límite total 1 y por cliente 1 → 1 pedido, mensaje de agotado (RF-31). (d) 10 hilos, límite total 3 → exactamente 3 (RF-39). Se corre cada caso varias veces (`@RepeatedTest(5)`) porque el resultado tiene que ser correcto en cualquier intercalado. Que el carrito del perdedor queda intacto se prueba en `CheckoutCouponIntTest` (rechazo al confirmar), que es determinista.

## Riesgos

| Riesgo | Mitigación |
|---|---|
| H2 espera un bloqueo de fila un tiempo limitado y después falla con una excepción de bloqueo (no con nuestro mensaje). | Cada transacción es corta (los emails van después del commit). A VERIFICAR en la tarea del test de concurrencia; si aparece, se agrega `;LOCK_TIMEOUT=10000` a la URL de `application-test.properties` (configuración, no dependencia). En MySQL la espera por defecto es 50 s. |
| Que H2 vuelva a evaluar el `WHERE` del `UPDATE` después de esperar el bloqueo (si no lo hiciera, el contador podría pasarse). | El test de concurrencia lo comprueba en H2; MySQL/InnoDB lo hace por diseño. Si H2 fallara, se cambia a bloqueo pesimista del cupón (decisión 1, alternativa) sin tocar el resto. |
| `refresh` con `PESSIMISTIC_READ`: que el dialecto de H2 lo traduzca a un bloqueo compartido y no falle. | A VERIFICAR en la tarea 7 (test del rechazo por desactivado después de la lectura previa). Si H2 no lo soporta, se usa `PESSIMISTIC_WRITE` (mismo resultado: solo corre cuando el pedido ya se va a rechazar). |
| Doble clic en la **misma** sesión: el segundo envío espera al primero, encuentra el carrito vacío y ve la confirmación del pedido ya creado, no el mensaje del cupón. | Es lo que dice la spec (caso límite de RF-43): sigue habiendo un solo pedido y el contador igual al límite. `CheckoutCouponIntTest` lo prueba en secuencia. |
| Con un cupón con usos de sobra y sin límite por cliente, un doble clic crea dos pedidos (pasa también hoy sin cupón). | Resuelto el 2026-12-22 (auditoría punto 9): los envíos de una misma sesión se atienden de a uno. |
| Enter dentro del campo del cupón dispara el **primer** botón de envío del formulario. | El orden del HTML decide cuál es; se ubica "Confirmar pedido" al final y se revisa a mano qué hace Enter. Si confunde, se discute antes de agregar JavaScript. |
| La spec 006 (producción) cambia `ddl-auto=update` por migraciones Flyway. | Su migración inicial tiene que incluir `coupons`, `coupon_client_usages` y las tres columnas nuevas de `orders` (decisión 11). |
| `LocalDate.now()` usa la zona de la JVM: cerca de medianoche, "vence hoy" depende de la zona del servidor. | Igual que `orderDate` hoy. Se anota para la spec 006 (producción). |
| Un valor o tope enorme o diminuto escrito en el alta (`1e999999999`, `1e-999999999`): un `setScale` lo expandiría y podría agotar la memoria (el problema que la 012 resolvió en el filtro con `Money.boundLimit`), y un monto que no entra en `DECIMAL(10,2)` daría un 500. | Cubierto por RF-48/RF-50 y RF-47/RF-49/RF-51: se rechaza solo con `compareTo` y `stripTrailingZeros` (no expanden), antes de cualquier `setScale`; lo validado entra siempre en la columna. Test en `CouponRulesTest`. |
| `incrementUsage` es un `@Modifying`: sin transacción activa falla. | Lleva `@Transactional` en el repositorio (como `ClientRepository`), que se une a la de `createOrder`; en producción solo se llama desde `redeem`. |

## Orden de construcción y estimación de tareas (20-30 min cada una)

**Decisión del usuario: una sola spec en dos bloques.** Son 12 tareas (más la revisión manual y el cierre). Cada tarea lleva su commit, como siempre; además, **al cerrar cada bloque** se corre la suite completa, el reviewer valida los RF del bloque y se hace el commit de cierre del bloque antes de empezar el siguiente.

**Bloque A — Panel de cupones** (RF-1..RF-20, RF-45..RF-52; RNF-2 y RNF-4 en el panel). Se puede usar solo: el panel funciona aunque todavía nadie aplique cupones.

1. `DiscountType`, `Coupon`, `CouponClientUsage`, repositorios; `CouponRules.normalizeCode`, `hasValidCodeFormat`, `money`, `discount` + tests. (RF-3, RF-5, RF-24, RF-34, RF-35)
2. `Money.hasAtMostTwoDecimals` y `Money.MAX_AMOUNT` (y `Validator.priceError` usándolos); `CouponRules.validateCreation` + tests. (RF-4..RF-14, RF-45..RF-52)
3. `CouponRules.rejection`, `isExpired`, `statusLabel`, `sameCode` + tests. (RF-16, RF-26..RF-31, RF-44)
4. `CouponService` del panel (alta, listado, activar, desactivar) + `Mapper.toCouponDTO` + Mockito. (RF-3, RF-6, RF-15..RF-20)
5. Panel: `AdminCouponWebController`, `coupon-form.html`, alta, permisos + IT. (RF-1, RF-2, RF-4..RF-15, RF-45..RF-51)
6. Panel: `coupon-list.html`, activar/desactivar, tarjeta del dashboard + IT. (RF-16..RF-20)

**Bloque B — Checkout y pedido** (RF-21..RF-44; RNF-1..RNF-5).

7. `CouponService.preview` y `redeem` (con `incrementUsage(id, today)`, relectura con `refresh` y `lockUsage`) + Mockito. (RF-18, RF-26..RF-31, RF-36, RF-38, RF-40)
8. `Order`/`OrderDTO`/`Mapper` + `OrderService.createOrder(request, code)` + Mockito. (RF-41, RNF-5)
9. `CouponConcurrencyIntTest`. (RF-39, RF-43, RNF-1)
10. `CheckoutService` + `CheckoutWebController` (aplicar, quitar, invitado) + `checkout/form.html` + IT. (RF-21..RF-25, RF-32, RF-33, RNF-2, RNF-4)
11. Confirmar con cupón, RF-44, rechazos al confirmar y doble clic tardío + IT, pedidos sin cupón sin cambios. (RF-23, RF-36, RF-37, RF-41, RF-43, RF-44, RNF-3, RNF-5)
12. Detalle del panel y los dos emails + IT. (RF-42, RNF-2)

## Trazabilidad RF → parte del plan → test

| RF | Parte del plan | Test |
|---|---|---|
| RF-1 | Regla existente `/pasteleria/admin/**` = ADMIN; `AdminCouponWebController`; tarjeta del dashboard | `AdminCouponIntTest` (CLIENT 403, invitado login, sin rol 403), `RoutePermissionsIntTest` |
| RF-2 | `CouponFormDTO`, `coupon-form.html` | `AdminCouponIntTest` (el formulario trae los siete campos) |
| RF-3 | `normalizeCode`, `create` (activo, mayúsculas, montos exactos con `Money.normalize`) | `CouponRulesTest`, `CouponServiceTest` |
| RF-4 | `validateCreation` | `CouponRulesTest`, `AdminCouponIntTest` |
| RF-5 | `hasValidCodeFormat`, `validateCreation` | `CouponRulesTest` |
| RF-6 | `existsByCode` sobre el código normalizado + `DataIntegrityViolationException` | `CouponServiceTest`, `AdminCouponIntTest` ("verano20" vs "VERANO20") |
| RF-7 | `validateCreation` (tipos de porcentaje, con decimales) | `CouponRulesTest` (0, 0.5, 1, 12.5, 99, 99.001, 99.5, 100, "abc") |
| RF-8 | `amountError` (monto fijo, sin redondear) | `CouponRulesTest` (0, -1, vacío, "abc"; 0.01 válido) |
| RF-9 | `amountError` (tope, sin redondear) | `CouponRulesTest` |
| RF-10 | `parsePositiveInt` | `CouponRulesTest` ("0", "-1", "2.5", "abc", vacío) |
| RF-11 | `parsePositiveInt` sobre el opcional | `CouponRulesTest` |
| RF-12 | `validateCreation` (comparación) | `CouponRulesTest` (igual válido, mayor inválido) |
| RF-13 | `validateCreation` con `today` | `CouponRulesTest` (hoy válido, ayer inválido) |
| RF-14 | Lista de errores en el orden fijo + re-render sin redirect con los valores | `CouponRulesTest` (todos a la vez, en orden), `AdminCouponIntTest` (mensajes y `value` de los `input`) |
| RF-15 | Flash `Cupón creado.` + redirect al listado | `AdminCouponIntTest` |
| RF-16 | `CouponDTO`, `statusLabel`, `coupon-list.html` | `CouponRulesTest` (estado), `AdminCouponIntTest` (columnas, "Vencido") |
| RF-17 | Estado vacío del listado | `AdminCouponIntTest` |
| RF-18 | `deactivate` + `rejection` (inactivo = inválido) + `active = true` en el `UPDATE` | `CouponServiceTest`, `AdminCouponIntTest`, `CheckoutCouponIntTest` (desactivado entre aplicar y confirmar) |
| RF-19 | `activate` (sin mirar fecha ni usos) | `CouponServiceTest`, `AdminCouponIntTest` |
| RF-20 | Sin rutas de editar ni borrar; el pedido guarda copia del código y los montos | `AdminCouponIntTest` (no hay `/edit` ni `/delete`: 404/405), `CheckoutCouponIntTest` (desactivar después de comprar no cambia el pedido) |
| RF-21 | Campo solo con `loggedClient` | `CheckoutCouponIntTest` |
| RF-22 | Aviso para invitados | `CheckoutCouponIntTest` |
| RF-23 | Chequeo en `previewCoupon`, `placeOrder` y `createOrder` | `CheckoutServiceTest`, `OrderServiceTest`, `CheckoutCouponIntTest` |
| RF-24 | `normalizeCode` + `findByCode` | `CouponRulesTest`, `CheckoutCouponIntTest` (" verano20 ") |
| RF-25 | `CouponPreviewDTO` en el resumen | `CheckoutCouponIntTest` |
| RF-26 | `rejection` (inexistente o inactivo); relectura tras `incrementUsage == 0` | `CouponRulesTest`, `CouponServiceTest`, `CheckoutCouponIntTest` |
| RF-27 | `isExpired` con `today`; condición de vencimiento en el `UPDATE` | `CouponRulesTest`, `CouponServiceTest`, `CouponRepositoryTest`, `CheckoutCouponIntTest` |
| RF-28 | `rejection` + `incrementUsage == 0` + relectura | `CouponRulesTest`, `CouponServiceTest`, `CheckoutCouponIntTest` |
| RF-29 | `rejection` + `lockUsage` | `CouponRulesTest`, `CouponServiceTest`, `CheckoutCouponIntTest` |
| RF-30 | `rejection` con `discount` redondeado | `CouponRulesTest` (fijo = subtotal, mayor, 99 % de 0,01), `CheckoutCouponIntTest` |
| RF-31 | Orden de los `si` en `rejection` | `CouponRulesTest` (combinaciones), `CouponConcurrencyIntTest` caso (c) |
| RF-32 | `applyCoupon` pone `appliedCouponDTO = null` antes de aplicar | `CheckoutCouponIntTest` |
| RF-33 | `POST /coupon/remove` | `CheckoutCouponIntTest` |
| RF-34 | Subtotal del carrito (precios actuales) al aplicar; de las filas de producto al confirmar | `OrderServiceTest`, `CheckoutCouponIntTest` (precio cambiado entre aplicar y confirmar) |
| RF-35 | `discount` con `BigDecimal` y `HALF_UP` | `CouponRulesTest` |
| RF-36 | `redeem` vuelve a evaluar y calcular dentro de `createOrder` | `CouponServiceTest`, `CheckoutCouponIntTest` |
| RF-37 | `CouponRejectedException` → rollback, re-render con datos, sin cupón, carrito intacto | `CheckoutServiceTest`, `CheckoutCouponIntTest` |
| RF-38 | `incrementUsage` y fila de uso en la transacción del pedido | `CouponServiceTest`, `CouponRepositoryTest`, `CheckoutCouponIntTest` (contador 1), `CouponConcurrencyIntTest` (rechazados no suman) |
| RF-39 | `UPDATE` condicional + `lockUsage` | `CouponRepositoryTest`, `CouponConcurrencyIntTest` (d) y (b) |
| RF-40 | No existe ningún camino que reste usos | `CouponServiceTest` (no hay método de devolución); revisión de código |
| RF-41 | `Order.couponCode/subtotalAmount/discountAmount` + `Payment.paymentAmount = total` | `OrderServiceTest`, `CheckoutCouponIntTest` (lee el pedido guardado) |
| RF-42 | `order-detail.html` y los dos emails | `OrderCouponDisplayIntTest` |
| RF-43 | Decisión 1 completa; doble clic en la misma sesión = confirmación del pedido ya creado (caso límite) | `CouponConcurrencyIntTest` (a), (b), (c); `CheckoutCouponIntTest` (mensaje exacto y carrito intacto al perder; doble clic tardío en la misma sesión) |
| RF-44 | `CouponRules.sameCode` + chequeo en `place` antes de `placeOrder` (reusa aplicar/quitar) | `CouponRulesTest` (`sameCode`), `CheckoutCouponIntTest` (escrito sin aplicar, distinto, vacío con aplicado, mismo código con espacios, invitado) |
| RF-45 | `parseType` + `TYPE_REQUIRED` en `validateCreation` | `CouponRulesTest`, `AdminCouponIntTest` (tipo manipulado) |
| RF-46 | `parseDate` + `EXPIRY_INVALID` en `validateCreation` | `CouponRulesTest`, `AdminCouponIntTest` (fecha ilegible) |
| RF-47 | `amountError` + `Money.hasAtMostTwoDecimals` (monto fijo) | `CouponRulesTest` (0.004, 100.555, 100000000.001), `CouponServiceTest` (no guarda), `AdminCouponIntTest` |
| RF-48 | `amountError` + `Money.MAX_AMOUNT` (monto fijo) | `CouponRulesTest` (100000000.00, 1e999999999; 99999999.99 válido) |
| RF-49 | `amountError` + `Money.hasAtMostTwoDecimals` (tope) | `CouponRulesTest` |
| RF-50 | `amountError` + `Money.MAX_AMOUNT` (tope) | `CouponRulesTest` |
| RF-51 | `validateCreation` (porcentaje en rango + `Money.hasAtMostTwoDecimals`) | `CouponRulesTest` (12.345 → RF-51; 99.001 → RF-7) |
| RF-52 | `Money.hasAtMostTwoDecimals` (`stripTrailingZeros`) + `Money.normalize` al guardar | `MoneyTest`, `CouponRulesTest` (10.500, 12.500), `CouponServiceTest` (`10.500` → `10.50`) |
| RNF-1 | Decisión 1 | `CouponConcurrencyIntTest` (contador nunca por encima) |
| RNF-2 | `#numbers.formatDecimal(..., 'POINT', 2, 'COMMA')` en todo lo nuevo | `CheckoutCouponIntTest`, `OrderCouponDisplayIntTest`, `AdminCouponIntTest` ("$ 5.000,00") |
| RNF-3 | `sendOrderEmails` sin cambios, después del commit | `CheckoutServiceTest` (pedido con cupón y email que falla) |
| RNF-4 | `label for`, `role="alert"`, `aria-invalid`, `aria-describedby`, botones nativos | `CheckoutCouponIntTest`, `AdminCouponIntTest` (atributos en el HTML) + manual (teclado, lector) |
| RNF-5 | Campos nuevos nulos sin cupón; `createOrder(request)` delega con `null`; templates condicionados | `OrderServiceTest`, `CheckoutCouponIntTest` (invitado y cliente sin cupón: total y emails), suite existente (`CheckoutFlowIntTest`, `ApiOrderCreationIntTest`) en verde |

Criterios de finalización: "todo RF con prueba" = tabla de arriba; "tres tipos con los ejemplos" = `CouponRulesTest`; "simultáneas sobre el último uso total y por cliente" y "RF-43" = `CouponConcurrencyIntTest` + `CheckoutCouponIntTest`; "pedido sin cupón igual que antes" = RNF-5; "sin ADMIN no se administra" = RF-1; "suite completa" = `./mvnw test`.

## Observaciones (no bloquean)

- "Sesión de cliente" (RF-21) se interpreta como "hay alguien con sesión" (`@AuthenticationPrincipal` no nulo), igual que el prellenado del checkout hoy: una cuenta ADMIN que compra también puede usar cupones.
- Si un cupón está a la vez desactivado y vencido, el listado dice "Vencido" (activarlo no lo haría usable); el botón sigue siendo "Activar" porque refleja el interruptor.
- Los textos de interfaz que no vienen de la spec (títulos, botones, etiquetas de columnas y de tipo) son propuesta y se aprueban con el plan.
- `checkout/confirmation.html` y el email de cambio de estado no muestran el desglose (la spec no lo pide); el total que muestran ya es el que se pagó.

## Dudas para el usuario

Ninguna. Las dos que surgieron al integrar la spec 012 (más de 2 decimales en monto fijo y tope; tamaño de las columnas y máximo de los montos) las resolvió el usuario el 2026-12-18: los montos del cupón siguen las reglas del precio de la 012 y las columnas quedan en `DECIMAL(10,2)` (spec: RF-3, RF-7 a RF-9, RF-14, RF-47 a RF-52; plan: decisión 12).

Las cinco del primer borrador quedaron resueltas por el usuario:

1. Código escrito sin aplicar → RF-44 (no se crea el pedido; se aplica o se quita y se confirma de nuevo).
2. Decimales → RF-7 admite porcentaje con decimales; RF-3, RF-8 y RF-9 redondeaban monto fijo y tope sin mensaje. **Reemplazada el 2026-12-18** por la decisión 12 (máximo 2 decimales con mensaje, sin redondeo).
3. Entradas manipuladas → RF-45 ("Elegí un tipo de descuento.") y RF-46 ("La fecha de vencimiento no es válida."), dentro del orden de RF-14.
4. Doble clic tardío en la misma sesión → caso límite de RF-43 (un solo pedido; contador igual al límite). El mensaje de carrito vacío se reemplazó el 2026-12-22 por la confirmación del pedido.
5. Una sola spec en dos bloques (ver "Orden de construcción").

Además, agregado aceptado: el `UPDATE` condicional también exige cupón activo y no vencido, con relectura para elegir el mensaje (decisión 1). Con eso desaparece el riesgo aceptado de "desactivado en el mismo instante".
