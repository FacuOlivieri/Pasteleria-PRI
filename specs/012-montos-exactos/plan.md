# Plan 012 — Montos exactos al centavo

Estado: aprobado (2026-12-17)

Cambio posterior (2026-12-17): la base local se recreó en vez de migrarse (spec, decisión 1). La decisión e, el paso de "Antes de implementar" sobre la base local y la prueba manual de RF-17 ya no aplican a la base local; el script queda para la spec 006, sin probar contra MySQL.

Spec: `spec.md` (aprobada el 2026-12-17). No agrega dependencias: `BigDecimal` es del JDK, y AssertJ ya viene con `spring-boot-starter-test`.

## Antes de implementar

- Rama `feature/spec-012-montos-exactos`, creada desde `main`. Acá no existe el código de cupones (ver "Integración posterior con la spec 005").
- Correr `./mvnw test` una vez para tener la línea de base (la última corrida conocida, en la rama 010, fue de 663 tests en verde).
- El usuario revisa la base MySQL local antes de migrar (paso 1 del script, decisión 6 de la spec).

## Archivos y responsabilidades

Rutas relativas a `src/main/java/com/pasteleriaPri/Pasteleria/` salvo indicación.

| Archivo | Cambio | RF |
|---|---|---|
| `helpers/Money` (nuevo) | Funciones puras de montos: `ZERO` (`0.00`), `normalize`, `lineSubtotal`, `sum` | 1–5, 7, RNF-2 |
| `helpers/Validator` | `priceError(BigDecimal)`: devuelve el primer mensaje incumplido o vacío | 8–13 |
| `exception/InvalidPriceException` (nuevo) | Extiende `InvalidProductDataException`, lleva el mensaje en español | 12, 14 |
| `helpers/ApiErrorMapper` | Rama para `InvalidPriceException` **antes** de la genérica de producto: 400 con `e.getMessage()` | 14 |
| `entity/Product` | `prodPrice`: `BigDecimal`, `@Column(precision = 10, scale = 2)` | 1, 11 |
| `entity/OrderProductDetail` | `unitPrice` (10,2) y `subtotal` (15,2): `BigDecimal` | 1, 5 |
| `entity/Payment` | `paymentAmount`: `BigDecimal` (15,2). `CBU_DESTINATION` no se toca: no es un monto y nadie la usa | 1, 4 |
| `entity/ProductBox` | `totalPrice`: `BigDecimal` (15,2). Solo cambia el tipo, sin validación (la spec no la pide) | 1 |
| `dto/ProductDTO`, `ProductBoxDTO`, `OrderProductDetailDTO`, `PaymentDTO`, `CartDTO`, `CartItemDTO`, `AdminProductFormDTO` | Los campos de montos pasan a `BigDecimal`, con los mismos nombres | 1, 7 |
| `helpers/Mapper` | `toCartDTO`: suma con `Money.sum` en vez de `mapToDouble` | 3 |
| `service/CartService` | `getCart`: subtotal con `Money.lineSubtotal` y total con `Money.sum`; precio nulo → `Money.ZERO` (como hoy) | 2, 3 |
| `service/OrderService` | `createOrder`: igual que hoy, pero con `Money` | 2–5 |
| `service/ProductService` | `save` y `update`: validan y normalizan el precio (las dos puertas de la API pasan por acá). `findAllByPriceRange` y `findAllByFilters` reciben `BigDecimal` | 8–16 |
| `service/IProductService` | Firmas del filtro con `BigDecimal` | 15, 16 |
| `service/AdminProductService` | `save`: valida el precio **antes** de guardar imágenes, para que un precio inválido no deje archivos huérfanos en disco | 8–14 |
| `repository/ProductRepository` | Parámetros del filtro con `BigDecimal` (la consulta no cambia) | 15 |
| `controller/web/ProductWebController` | `minPrice`/`maxPrice` con `BigDecimal`; `buildReturnUrl` con `toPlainString()` | 15, 16 |
| `controller/rest/ProductRestController` | `/price` con `BigDecimal` | 15 |
| `config/DevDataSeeder` | Los 12 precios pasan a `new BigDecimal("...")` con el mismo valor | RNF-4 |
| `resources/templates/**`, `email/**` | **Sin cambios** (salvo `product/list.html`, 2026-12-17: los dos campos del filtro pasan de `step="50"` a `step="0.01"`, RF-16): `#numbers.formatDecimal` recibe cualquier `Number` (A VERIFICAR con test, ver Interfaz) | 6, 18 |
| `resources/static/js/cart.js` | **Sin cambios**: `money()` formatea el número JSON igual que hoy | 6 |
| `docs/migrations/012-montos-exactos.sql` (nuevo, fuera de `src/`) | Script manual para la base MySQL local | 17 |
| `src/test/**` (~26 archivos que usan montos) | Adaptación mecánica (ver Estrategia de tests) | — |

## Interfaz

No hay rutas nuevas ni cambian nombres de campos.

| Lugar | Hoy | Después |
|---|---|---|
| Plantillas y correos | `'$ ' + ${#numbers.formatDecimal(x, 1, 'POINT', 2, 'COMMA')}` con `Double` | La misma expresión con `BigDecimal` → «$ 1.234,50». A VERIFICAR: que Thymeleaf no cambie el redondeo ni el separador con `BigDecimal`. Lo cubre un test de integración que busca el texto exacto |
| `order-list.html` | `paymentAmountDTO ?: 0` | Sin cambios: un `0` entero se sigue formateando «$ 0,00» |
| JSON de la API | `100.0`, `0.30000000000000004` | `100.00`, `0.30` (número, no texto) |
| Formulario del panel | Sin validación de precio en el servidor | Mismo `adminError` que ya usa el panel para imágenes, con el texto de la spec. El formulario se vuelve a mostrar con lo escrito (el controller ya lo hace al atrapar `InvalidProductDataException`) |
| API de productos (`POST /api/pasteleria/product/create`, `PUT /api/pasteleria/product/{id}`, `POST`/`PUT /api/pasteleria/admin/product`) | Acepta cualquier precio | 400 `ApiErrorDTO` con `message` = texto de la spec |

Mensajes (constantes en `Validator`):

```
PRICE_REQUIRED  = "El precio es obligatorio."
PRICE_POSITIVE  = "El precio debe ser mayor a 0."
PRICE_DECIMALS  = "El precio no puede tener más de 2 decimales."
PRICE_MAX       = "El precio no puede superar $ 99.999.999,99."
```

## Funciones puras

No hay reglas de fecha en esta spec: **no aplica** el parámetro "hoy".

- `Validator.priceError(BigDecimal price) : Optional<String>`: aplica las reglas en el orden de RF-12. Para contar decimales usa `stripTrailingZeros().scale()`, así `10.500` tiene 1 decimal y es válido (decidido con el usuario).
- `Money.normalize(BigDecimal) : BigDecimal`: `setScale(2, RoundingMode.UNNECESSARY)`. Solo se llama con un precio ya validado, así que nunca redondea; si alguna vez lo hiciera, lanza una excepción en vez de esconderlo.
- `Money.lineSubtotal(BigDecimal unitPrice, int quantity) : BigDecimal`: `unitPrice.multiply(BigDecimal.valueOf(quantity))`. La escala queda en 2, sin redondear.
- `Money.sum(Collection<BigDecimal>) : BigDecimal`: arranca de `Money.ZERO` (`0.00`, escala 2), así un carrito vacío da `0.00` y no `0` en el JSON (RF-7).

El redondeo de migración (RF-17) **no** es una función Java: los datos viejos solo se tocan una vez, con el script SQL. Escribir y probar en Java una regla que la app nunca ejecuta sería código muerto (ver decisión e).

## Algoritmo

```
priceError(price):
    si price == null                         -> PRICE_REQUIRED
    si price <= 0                            -> PRICE_POSITIVE      # compareTo
    si price.stripTrailingZeros().scale() > 2 -> PRICE_DECIMALS
    si price > 99999999.99                   -> PRICE_MAX
    vacío

ProductService.save(dto) / update(id, dto):
    error = Validator.priceError(dto.prodPriceDTO)
    si hay error -> throw InvalidPriceException(error)
    precio = Money.normalize(dto.prodPriceDTO)          # 10.5 -> 10.50, 10.500 -> 10.50
    ... sigue igual que hoy con ese precio

AdminProductService.save(form):
    error = Validator.priceError(form.prodPriceDTO)     # antes de guardar imágenes
    si hay error -> throw InvalidPriceException(error)
    ... igual que hoy (ProductService vuelve a validar: es barato y protege la otra puerta)

CartService.getCart():
    líneas = []
    por cada (productId, cantidad) en sesión:
        producto = buscar ; si no existe -> seguir
        precio = producto.precio ?: Money.ZERO           # como hoy
        líneas += (producto, cantidad, Money.lineSubtotal(precio, cantidad))
    total = Money.sum(subtotales de líneas)
    CartDTO(líneas, total)

OrderService.createOrder(request):
    ... cliente, productos y validación de líneas igual que hoy
    detalles = []
    por cada línea i:
        precio = productos[i].prodPrice                  # null sigue fallando como hoy (fuera de alcance)
        subtotal = Money.lineSubtotal(precio, línea.cantidad)
        detalles += OrderProductDetail(producto, cantidad, precio, subtotal)
    pago.monto = Money.sum(subtotales)                   # RF-3 y RF-4: el mismo valor
    guardar en cascada como hoy
```

## Decisiones

| # | Decisión | Por qué | Descartado |
|---|---|---|---|
| a | Precios (`prodPrice`, `unitPrice`) `DECIMAL(10,2)`; `subtotal`, `paymentAmount` y `totalPrice` de caja `DECIMAL(15,2)` | 10,2 llega justo a 99.999.999,99 (RF-11). 15,2 llega a 9.999.999.999.999,99 (RNF-6). Las bases nuevas (H2 de test y dev) los crean solos con `create-drop` (RNF-3) | Todo en 19,4: ocupa más y deja pasar fracciones de centavo |
| b | Escala 2 garantizada en el origen: lo que se guarda pasa por `Money.normalize`, la base devuelve escala 2 por la columna, y `lineSubtotal`/`sum` conservan esa escala. Jackson queda con la configuración por defecto | Ya hay un único punto de entrada de precios y la aritmética no cambia la escala: no hace falta configurar nada. A VERIFICAR con Jackson 3 (Spring Boot 4): que un `BigDecimal` con escala 2 se escriba como `100.00` (número, sin notación científica). Lo prueba un test que mira el JSON crudo | Serializador propio o `WRITE_BIGDECIMAL_AS_PLAIN` global: más configuración para un problema que no aparece con escala 2 |
| c | Comparar con `compareTo`, nunca con `equals` (`1.0` y `1.00` no son `equals`). En tests: `assertThat(x).isEqualByComparingTo("0.30")` para el valor, y `isEqualTo(new BigDecimal("0.30"))` solo donde importa la escala (RF-7) | `equals` mira la escala y daría fallas falsas | `doubleValue()` en los asserts: vuelve a meter la coma flotante |
| d | Binding: Spring convierte texto → `BigDecimal` con `new BigDecimal(texto)`, igual que hoy con `Double`: acepta punto y rechaza la coma. El `<input type="number">` siempre manda punto. Un valor que no es número da el mismo error que hoy: 400 con `BAD_PRODUCT` (API de admin) o `BAD_DATA` (filtro de la API), y la página de error por defecto en la web. Un campo de precio vacío llega como `null` → RF-8 | No cambia nada que la spec no pida | Aceptar coma en el servidor: la spec no lo pide y obliga a un `Formatter` propio |
| e | Script manual `docs/migrations/012-montos-exactos.sql`, que el usuario corre una vez (ver abajo). La spec de producción (006) lo copia como primera migración de Flyway | `ddl-auto=update` no cambia el tipo de una columna que ya existe (RF-17) | Recrear la base: pierde datos. Esperar a la 006: deja la base local con `DOUBLE` mientras tanto |
| f | Validar en `ProductService.save/update` y además en `AdminProductService.save` antes de las imágenes | `ProductService` es la puerta común de la API JSON y del formulario (RF-14). La segunda llamada evita archivos huérfanos | Validar solo en los controllers: son 3 y alguno se olvidaría (constitución, principio 2) |
| g | `InvalidPriceException extends InvalidProductDataException` | El panel ya atrapa la clase base y muestra `e.getMessage()`, así que la web no cambia. En la API alcanza con una rama nueva que va antes de la genérica | Reusar `InvalidProductDataException`: la API la traduce al mensaje genérico `BAD_PRODUCT` y perdería el texto exacto |

### Script SQL (decisión e)

Nombres verificados en las entidades: no hay estrategia de nombres propia, así que Spring usa la de por defecto (camelCase → snake_case).

| Tabla | Columna | Tipo final |
|---|---|---|
| `products` | `prod_price` | `DECIMAL(10,2)` |
| `order_detail_products` | `unit_price` | `DECIMAL(10,2)` |
| `order_detail_products` | `subtotal` | `DECIMAL(15,2)` |
| `payments` | `payment_amount` | `DECIMAL(15,2)` |
| `product_boxes` | `total_price` | `DECIMAL(15,2)` |

Pasos, todos dentro del script y comentados:

0. Backup: `mysqldump` de la base (comando en el comentario). Confirmar los nombres con `SHOW COLUMNS FROM <tabla>`.
1. Chequeo previo, solo lectura: productos con `prod_price IS NULL OR prod_price <= 0` (decisión 6: si hay, el usuario les carga precio a mano y no se sigue); conteo y `SUM` de cada columna para comparar después; filas con más de 2 decimales (`col <> ROUND(col, 2)`).
2. `ALTER TABLE ... MODIFY col DECIMAL(25,10)` en las 5 columnas: pasa de `DOUBLE` a decimal sin perder dígitos.
3. `UPDATE ... SET col = ROUND(col, 2)`: con `DECIMAL`, MySQL redondea la mitad hacia arriba, que es el redondeo al centavo de la spec (10,005 → 10,01). A VERIFICAR en el MySQL de XAMPP.
4. `ALTER TABLE ... MODIFY col DECIMAL(10,2)` / `DECIMAL(15,2)` según la tabla.
5. Verificación: los mismos conteos que en el paso 1; las sumas pueden diferir como mucho en centavos de ruido.

Se hace en dos pasos (2 y 3) porque convertir `DOUBLE` directo a `DECIMAL(10,2)` redondea el valor binario (10,005 se guarda como 10,00499…) y daría 10,00. Las columnas quedan con su nulabilidad actual (`MODIFY` sin `NOT NULL`). Se corre con la app detenida.

### Integración posterior con la spec 005 (cupones)

Es una nota para después: no hay tareas acá. Al integrar `main` en `feature/spec-005-cupones` (T1 hecha):
- `Coupon.discountValue` y `maxDiscount` pasan a `BigDecimal` con `precision`/`scale` explícitos.
- `CouponRules.discount` devuelve `BigDecimal` y usa `Money` para restar. El redondeo del descuento por porcentaje (modo y momento) lo define la spec de cupones (decisión 4 de esta spec).
- Revisar los tests de T1 con `isEqualByComparingTo`.

## Estrategia de tests

TDD con `./mvnw test`.

| Test | Tipo | Cubre |
|---|---|---|
| `MoneyTest` (nuevo) | unitario | 0,10 + 0,20 = 0,30; 3 × 0,10 = 0,30; 99.999,99 × 99 = 9.899.999,01; 99.999.999,99 × 99 sin perder exactitud; `sum` vacío = `0.00` con escala 2; `normalize(10.5)` = `10.50`; `normalize(10.500)` = `10.50`. RF-1–3, RNF-2, RNF-6 |
| `ValidatorTest` (ampliado) | unitario | null; 0; -5; -0,001 → «mayor a 0» (orden); 0,001 → «2 decimales»; 0,01 válido; 10,500 válido; 1234,5678; 99.999.999,99 válido; 100.000.000,00 → tope; 100.000.000,001 → «2 decimales» (orden). RF-8–13 |
| `ProductServiceTest` | Mockito | `save` y `update` lanzan `InvalidPriceException` y no llaman a `save` del repositorio; guarda el precio normalizado (`ArgumentCaptor`); filtro con `BigDecimal`. RF-8–16 |
| `AdminProductServiceTest` | Mockito | Un precio inválido no llama a `fileStorageService.store`. RF-14 |
| `CartServiceTest` (nuevo o ampliado) | Mockito | 0,10 + 0,20 en dos líneas; producto sin precio → `0.00`. RF-2, 3 |
| `OrderServiceTest` | Mockito | Líneas de 0,10 y 0,20 → pago = 0,30 = suma de subtotales; precio unitario guardado. RF-2–5 |
| `MapperTest` (o el existente que cubra `toCartDTO`) | unitario | Suma con `BigDecimal`. RF-3 |
| `ApiErrorMapperTest` | unitario | `InvalidPriceException` → 400 con su mensaje; `InvalidImageTypeException` sigue igual. RF-14 |
| `AdminWebPriceIntTest` (nuevo) | MockMvc + H2, `TestAuth.admin()`, `.with(csrf())` | Cada mensaje en el formulario con lo escrito conservado; nada guardado; precio válido redirige. RF-8–14 |
| `ApiProductPriceIntTest` (nuevo) | MockMvc + H2, `csrf().asHeader()` | `/product/create` (JSON) y `/admin/product` (form) → 400 `ApiErrorDTO` con el texto exacto; JSON crudo con `"prodPriceDTO":10.50`. RF-7, 14 |
| `ApiMoneyJsonIntTest` (nuevo) | MockMvc + H2 | Cuerpo crudo de producto, carrito vacío (`"totalDTO":0.00`), carrito 0,10 + 0,20 (`0.30`) y pedido creado (`paymentAmountDTO`). Prueba el A VERIFICAR de Jackson 3. RF-7 |
| `ProductFilterIntTest` (nuevo o ampliado) | MockMvc + H2 | Web y API: producto de 0,30 entra con `min=0.3&max=0.30`; límites decimales; `returnUrl` conservado. RF-15, 16 |
| `CheckoutFlowIntTest` (ampliado) | MockMvc + H2 | El HTML del carrito, checkout y confirmación muestra «$ 1.234,50» y «$ 0,30» exactos; correo del pedido renderizado con el mismo formato (mock de `JavaMailSender`, se captura el HTML). Prueba el A VERIFICAR de Thymeleaf. RF-6, 18 |
| `OrderPersistenceIntTest` (nuevo, `@DataJpaTest` o `@SpringBootTest` H2) | H2 | Guardar y leer un pedido conserva `0.30` con escala 2. RF-1, 5, 18, RNF-3 |

**Adaptación de los ~26 tests que hoy usan montos** (mecánica, en la misma tarea que el cambio de tipo, porque sin ella no compila):
- Builders y setters: `100.0` → `new BigDecimal("100.00")`.
- Asserts de valor: `assertEquals(100.0, x)` → `assertThat(x).isEqualByComparingTo("100.00")`.
- `jsonPath("$..prodPriceDTO").value(100.0)`: A VERIFICAR cómo lee `100.00` el `jsonPath` (como `Double` o como `BigDecimal`). Si falla, se cambia por `.value(closeTo(...))` o se compara el texto crudo.
- Parámetros del filtro en los tests (`minPrice=100.0`) siguen siendo válidos.
- Un test que compare el `returnUrl` del catálogo cambia de `100.0` a `100` (con `toPlainString()`).

Sin test automático: RF-17 (script SQL, se prueba a mano contra MySQL), `cart.js` (no hay runner de JS: prueba manual del panel lateral del carrito) y RNF-4 (revisión del seeder).

## Trazabilidad

| RF / RNF | Parte del plan | Test |
|---|---|---|
| RF-1 | Entidades `DECIMAL`, `Money` | `MoneyTest`, `OrderPersistenceIntTest` |
| RF-2 | `Money.lineSubtotal` en `CartService` y `OrderService` | `MoneyTest`, `CartServiceTest`, `OrderServiceTest` |
| RF-3 | `Money.sum` en `CartService`, `OrderService` y `Mapper.toCartDTO` | `MoneyTest`, `CartServiceTest`, `OrderServiceTest`, `MapperTest` |
| RF-4 | `OrderService`: pago = suma | `OrderServiceTest`, `ApiMoneyJsonIntTest` |
| RF-5 | `OrderProductDetail` con el precio del producto | `OrderServiceTest`, `OrderPersistenceIntTest` |
| RF-6 | Plantillas sin cambios + `BigDecimal` | `CheckoutFlowIntTest` + manual |
| RF-7 | Decisión b, `Money.ZERO` | `ApiMoneyJsonIntTest`, `ApiProductPriceIntTest` |
| RF-8–13 | `Validator.priceError`, `Money.normalize` | `ValidatorTest`, `ProductServiceTest` |
| RF-14 | `ProductService`, `AdminProductService`, `InvalidPriceException`, `ApiErrorMapper` | `ApiErrorMapperTest`, `AdminProductServiceTest`, `AdminWebPriceIntTest`, `ApiProductPriceIntTest` |
| RF-15, 16 | Filtro con `BigDecimal` | `ProductServiceTest`, `ProductFilterIntTest` |
| RF-17 | `docs/migrations/012-montos-exactos.sql` | Manual (pasos 1 y 5 del script) |
| RF-18 | No se recalculan los montos guardados; plantillas sin cambios | `OrderPersistenceIntTest`, `CheckoutFlowIntTest` + manual con un pedido viejo |
| RNF-1 | Sin dependencias | Revisión del `pom.xml` |
| RNF-2 | `Money`; ningún `double` en el camino de los montos | `MoneyTest` + búsqueda de `double`/`Double` en montos durante la revisión |
| RNF-3 | `create-drop` con `@Column(precision, scale)` | `OrderPersistenceIntTest` |
| RNF-4 | `DevDataSeeder` | Revisión |
| RNF-5 | Mensajes en español | `ValidatorTest` |
| RNF-6 | `DECIMAL(15,2)` | `MoneyTest` |

## Estimación de tareas

9 tareas, en orden de dependencia:

1. `Money` + `Validator.priceError` con sus tests unitarios (RF-1–3, 8–13).
2. Cambio de tipo en entidades, DTOs, `Mapper`, repositorio, firmas del servicio y controllers del filtro, y seeder, más la adaptación mecánica de los ~26 tests. **Es la más larga (unos 45 min) y no se puede partir sin dejar el proyecto sin compilar**; se acepta como excepción.
3. `CartService` y `Mapper.toCartDTO` con `Money` (RF-2, 3).
4. `OrderService.createOrder` con `Money` + `OrderPersistenceIntTest` (RF-2–5, 18).
5. Validación en `ProductService` y `AdminProductService`, `InvalidPriceException` y `ApiErrorMapper`, con tests unitarios (RF-8–14).
6. Integración del precio: `AdminWebPriceIntTest` y `ApiProductPriceIntTest` (RF-14).
7. Filtro del catálogo (RF-15, 16).
8. JSON con 2 decimales y formato en plantillas y correos (RF-6, 7): `ApiMoneyJsonIntTest` y `CheckoutFlowIntTest`.
9. Script SQL + prueba manual con MySQL local, el panel lateral del carrito y un pedido viejo (RF-17, 18).

## Riesgos

- Un `jsonPath` o un assert que hoy compara `100.0` puede fallar de formas poco obvias con `BigDecimal`. La tarea 2 corre la suite completa antes de seguir.
- Correr la app contra la base local **antes** del script funciona (el driver lee `DOUBLE` como `BigDecimal`), pero los montos siguen guardados como coma flotante hasta correrlo.
- Un pedido con un producto viejo sin precio sigue dando 500, como hoy (fuera de alcance).

- **Riesgo aceptado (usuario, 2026-12-17): desborde por cantidades enormes.** La cantidad por línea no tiene tope en el servidor (el `max="99"` es solo del HTML). Por la API, un pedido con cantidad 2.000.000.000 de un producto de 99.999.999,99 supera `DECIMAL(15,2)`: la base lo rechaza, no se guarda nada y la API responde 500. Un 400 con mensaje necesitaría un RF nuevo en una spec futura (tope de cantidad).
- **Deuda aceptada (usuario, 2026-12-17): precio de las cajas (`ProductBox.totalPrice`).** Solo cambia de tipo; su API (solo admin) sigue aceptando cualquier valor, incluidos negativos.

## Dudas para el usuario

- Ninguna.
