# Tareas 012 — Montos exactos al centavo

Estado: completado (2026-12-18)

Spec: `spec.md` · Plan: `plan.md`. Una tarea por vez, con los tests primero (en rojo). En todas, «hecho» incluye la suite completa en verde con `./mvnw test`. Cada tarea dura 20-30 min, salvo T2 (ver abajo).

[x] **T1. Funciones puras: `Money` y `Validator.priceError`.** RF-1, RF-2, RF-3, RF-8, RF-9, RF-10, RF-11, RF-12, RF-13, RNF-2, RNF-5, RNF-6
  - `helpers/Money` (`ZERO` = `0.00`, `normalize`, `lineSubtotal`, `sum`) y `Validator.priceError` con las 4 constantes de mensaje del plan. Todavía no las usa nadie.
  - Hecho cuando: `./mvnw test -Dtest=MoneyTest,ValidatorTest` pasa con los casos del plan: 0,10 + 0,20 = 0,30; 3 × 0,10; 99.999,99 × 99 = 9.899.999,01; `sum` vacío = `0.00` con escala 2; `normalize(10.5)` y `normalize(10.500)` = `10.50`; null, 0, -5, -0,001 (da «mayor a 0»), 0,001 (da «2 decimales»), 0,01, 10,500, 1234,5678, 99.999.999,99, 100.000.000,00 (da el tope) y 100.000.000,001 (da «2 decimales»).

[x] **T2. Cambio de tipo de los montos en todo el proyecto.** RF-1, RF-15, RNF-3, RNF-4
  - Nota sobre `jsonPath` (2026-12-17): no hizo falta cambiar ninguno; ningún test existente compara montos con `jsonPath`. Suite: 677 en verde.
  - `CartService`, `Mapper.toCartDTO` y `OrderService` quedan con un puente `double` temporal (`doubleValue()` / `BigDecimal.valueOf`) que T3 y T4 reemplazan por `Money`.
  - **Excepción de unos 45 min:** no se puede partir sin dejar el proyecto sin compilar.
  - Entidades con `@Column(precision, scale)` según la decisión a; DTOs; `Mapper`; `ProductRepository`, `IProductService`/`ProductService` (firmas del filtro), `ProductWebController` (con `toPlainString()` en `buildReturnUrl`), `ProductRestController`, `CartService` y `OrderService` (solo lo justo para compilar: la lógica se cambia en T3 y T4), y `DevDataSeeder` con los mismos 12 precios.
  - Adaptación mecánica de los ~26 tests: `new BigDecimal("...")`, `isEqualByComparingTo`, y `jsonPath` según el plan. Si un `jsonPath(...).value(100.0)` falla por leer `100.00` como `BigDecimal`, se cambia a comparar con `isEqualByComparingTo` o a mirar el texto crudo, y se anota en esta tarea cuál fue.
  - Hecho cuando: compila, `./mvnw test` está en verde con la misma cantidad de tests que la línea de base más los de T1, y una búsqueda de `Double`/`double` en los campos de montos de `entity/` y `dto/` no encuentra nada.

[x] **T3. Carrito con montos exactos.** RF-2, RF-3
  - `CartService.getCart` y `Mapper.toCartDTO` con `Money.lineSubtotal` y `Money.sum`; un precio nulo da `Money.ZERO`.
  - Hecho cuando: `./mvnw test -Dtest=CartServiceTest,MapperTest` prueba que dos líneas de 0,10 y 0,20 dan un total de 0,30, que un producto sin precio da `0.00` y que un carrito vacío da `0.00` con escala 2.

[x] **T4. Pedido con montos exactos.** RF-2, RF-3, RF-4, RF-5, RF-18, RNF-3
  - `OrderService.createOrder` con `Money`; `OrderPersistenceIntTest` nuevo (H2).
  - Hecho cuando: `./mvnw test -Dtest=OrderServiceTest,OrderPersistenceIntTest` prueba que con líneas de 0,10 y 0,20 el pago es 0,30 e igual a la suma de los subtotales; que cada línea guarda el precio unitario del producto en ese momento; y que, al guardar y volver a leer, el pedido conserva `0.30` con escala 2.

[x] **T5. Validación del precio en los servicios.** RF-8, RF-9, RF-10, RF-11, RF-12, RF-13, RF-14
  - `InvalidPriceException extends InvalidProductDataException`; `ProductService.save/update` validan y normalizan; `AdminProductService.save` valida antes de guardar imágenes; nueva rama en `ApiErrorMapper` antes de la genérica de producto.
  - Hecho cuando: `./mvnw test -Dtest=ProductServiceTest,AdminProductServiceTest,ApiErrorMapperTest` prueba que un precio inválido lanza `InvalidPriceException` sin llamar al `save` del repositorio ni a `fileStorageService.store`; que se guarda `10.50` cuando llega `10.500` (`ArgumentCaptor`); que `InvalidPriceException` da 400 con su mensaje; y que `InvalidImageTypeException` sigue dando `BAD_IMAGE_TYPE`.

[x] **T6. Validación del precio de punta a punta (web y API).** RF-8, RF-9, RF-10, RF-11, RF-12, RF-14
  - `AdminWebPriceIntTest` (`TestAuth.admin()`, `.with(csrf())`) y `ApiProductPriceIntTest` (`csrf().asHeader()`), nuevos.
  - Hecho cuando: `./mvnw test -Dtest=AdminWebPriceIntTest,ApiProductPriceIntTest` prueba que cada uno de los 4 mensajes exactos aparece en el formulario del panel, que el formulario conserva lo escrito y que no se guarda nada; que un precio válido redirige con «Producto creado.»; que `POST /api/pasteleria/product/create` (JSON) y `POST`/`PUT /api/pasteleria/admin/product` (formulario) responden 400 `ApiErrorDTO` con el mismo `message`; y que un precio vacío en el panel da «El precio es obligatorio.».

[x] **T7. Filtro del catálogo por precio.** RF-15, RF-16
  - **Cambio (2026-12-17, aprobado):** `product/list.html` usa `step="0.01"` en los límites; con `step="50"` el navegador bloqueaba `0.30` (RF-16).
  - `ProductFilterIntTest` (nuevo o ampliado); `ProductServiceTest` para las firmas.
  - Hecho cuando: `./mvnw test -Dtest=ProductFilterIntTest` prueba, en la web y en `GET /api/pasteleria/product/price`, que un producto de 0,30 entra con `minPrice=0.3&maxPrice=0.30`; que los límites con decimales funcionan; que sin límites sigue igual que hoy; y que el `returnUrl` conserva los límites.
  - Nota (revisión): los límites con exponentes extremos (`1e999999999`, `1e-999999999`) se acotan con `Money.boundLimit` en la web y la API antes de la consulta y del `returnUrl`; el resultado del filtro no cambia.

[x] **T8. Formato de los montos: JSON con 2 decimales, HTML y correos.** RF-6, RF-7, RF-18
  - `ApiMoneyJsonIntTest` (nuevo) y `CheckoutFlowIntTest` (ampliado).
  - A VERIFICAR (Jackson 3): el cuerpo crudo trae `"prodPriceDTO":10.50`, `"totalDTO":0.00` (carrito vacío), `"totalDTO":0.30` (carrito de 0,10 + 0,20) y `"paymentAmountDTO":0.30` (pedido). **Si falla** (sale `10.5`, `0` o notación científica): se busca dónde se pierde la escala 2 y se corrige con `Money.normalize` en ese punto. Si no alcanza, se para y se consulta al usuario antes de configurar Jackson (decisión b).
  - A VERIFICAR (Thymeleaf): el HTML del carrito, checkout, confirmación y detalle de pedido del panel, y el HTML del correo (capturado con el mock de `JavaMailSender`), muestran «$ 1.234,50» y «$ 0,30» exactos. **Si falla** (otro separador, otro redondeo o un error de tipo), se para y se consulta al usuario con la salida real; no se cambian las plantillas sin aprobación.
  - Hecho cuando: `./mvnw test -Dtest=ApiMoneyJsonIntTest,CheckoutFlowIntTest` está en verde con esos textos exactos.

[x] **T9. Script SQL para la base MySQL local.** RF-17, RF-18
  - **Cambio (2026-12-17):** script escrito pero **no ejecutado**: la base local se recreó (spec, decisión 1) y sus 5 columnas quedaron en `DECIMAL`. Los puntos 1-6 de abajo no se hicieron; hay que hacerlos sobre una copia antes de usar el script en producción (spec 006).
  - `docs/migrations/012-montos-exactos.sql` con los pasos 0 a 5 del plan, comentados.
  - Hecho cuando el usuario, en el MySQL de XAMPP y con la app detenida, comprueba a mano lo siguiente:
    1. Hizo el backup y `SHOW COLUMNS` confirma los nombres.
    2. El chequeo previo no muestra productos sin precio ni con precio ≤ 0; si los hay, se les carga precio a mano antes de seguir.
    3. Después del script, las 5 columnas son `DECIMAL(10,2)` o `DECIMAL(15,2)` según el plan.
    4. Los conteos de filas son iguales a los de antes y las sumas difieren solo en centavos de ruido.
    5. A VERIFICAR: una fila de prueba con 10,005 queda en 10,01 (se prueba en una tabla temporal, no en los datos reales). Si da 10,00, se para y se consulta.
    6. La app arranca con el perfil `local` y un pedido viejo se ve con los mismos montos que antes.

[x] **T10. Cierre: suite, reviewer y verificación manual.** Todos los RF y RNF
  - `./mvnw test` completo en verde y la cantidad de tests anotada.
  - Revisión de RNF-1 (el `pom.xml` sin cambios), RNF-2 (ningún `double` en el camino de los montos) y RNF-4 (precios del seeder iguales a los de antes).
  - El `reviewer` valida la spec RF por RF.
  - Verificación manual con el perfil `local`:
    - catálogo con el filtro por precio;
    - carrito y su panel lateral (`cart.js`);
    - checkout y confirmación;
    - los dos correos del pedido;
    - el panel (alta y edición con precio inválido, listado de productos, listado y detalle de pedidos);
    - la API (`GET` de un producto y del carrito con 2 decimales, y `POST` de un producto con precio inválido).
  - Hecho cuando: suite en verde, reviewer APROBADO y el usuario confirma la verificación manual.

## Trazabilidad

| RF / RNF | Tareas |
|---|---|
| RF-1 | T1, T2, T4 |
| RF-2 | T1, T3, T4 |
| RF-3 | T1, T3, T4 |
| RF-4 | T4, T8 |
| RF-5 | T4 |
| RF-6 | T8, T10 (manual) |
| RF-7 | T8, T10 (manual) |
| RF-8 a RF-12 | T1, T5, T6 |
| RF-13 | T1, T5 |
| RF-14 | T5, T6 |
| RF-15 | T2, T7 |
| RF-16 | T7 |
| RF-17 | T9 (manual) |
| RF-18 | T4, T8, T9, T10 (manual) |
| RNF-1 | T10 (revisión) |
| RNF-2 | T1, T2, T10 (revisión) |
| RNF-3 | T2, T4 |
| RNF-4 | T2, T10 (revisión) |
| RNF-5 | T1 |
| RNF-6 | T1 |
