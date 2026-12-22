# Auditoría de Pasteleria-PRI (2026-12-21)

Tienda web de una pastelería: catálogo, carrito, compra con cupones, panel de administración y API REST. Carga supuesta: una sola tienda, con pocas decenas de visitantes a la vez.

Los hallazgos salen de leer el código. No se ejecutó nada para reproducirlos.

**Veredicto:** bien construido para aprender y mostrar. Antes de vender, arreglar 1, 2 y 3.

## Hay que arreglar

### [x] 1. En producción los datos se pueden perder

- **Dónde:** `src/main/resources/application-prod.properties`
- **Qué es:** la configuración para el servidor real.
- **Problema:** el archivo está vacío. Sin base configurada, la app arranca con H2 en memoria y no avisa.
- **Arreglo:** poner la conexión a MariaDB por variables de entorno y `spring.jpa.hibernate.ddl-auto=validate` (solo comprueba las tablas).
- **Si se deja:** al reiniciar se borran los pedidos y las cuentas.
- **Resuelto (2026-12-21):** además, sin perfil la app ya no arranca con H2, y `docs/migrations/000-esquema-inicial.sql` crea las tablas.

### [x] 2. Se puede comprar sin nombre, email ni dirección

- **Dónde:** `service/CheckoutService.java:72-108`, `service/OrderService.java`
- **Qué es:** el paso que convierte el carrito en pedido.
- **Problema:** solo el HTML exige esos campos. El servidor no los revisa, y la API tampoco.
- **Arreglo:** validarlos en `OrderService.createOrder`, por donde pasan la web y la API.
- **Si se deja:** llegan pedidos que no se pueden entregar.
- **Resuelto (2026-12-21):** reglas en `Validator.orderDataError` (también el teléfono); la web exige además calle, código postal y ciudad. No se validan los pedidos ya guardados.

### [x] 3. Las cantidades no tienen máximo

- **Dónde:** `service/CartService.java:31-35`, `OrderService.validateLines`
- **Qué es:** sumar productos al carrito.
- **Problema:** agregar 2147483647 dos veces da una cantidad negativa. La página muestra totales negativos y la compra falla.
- **Arreglo:** un tope (por ejemplo, 100) en el carrito y en `validateLines`.
- **Si se deja:** cualquiera provoca errores, y por la API se aceptan pedidos absurdos.
- **Resuelto (2026-12-22):** máximo de 100 unidades por producto (`Validator.MAX_QUANTITY_PER_PRODUCT`). El carrito recorta a 100 sin avisar; el pedido suma las líneas del mismo producto y responde 400. No hay límite de productos distintos.

### [x] 4. Cualquiera puede usar el Gmail de la tienda para mandar correos

- **Dónde:** checkout de invitado y `POST /pasteleria/contact`
- **Qué es:** la confirmación de pedido y el formulario de contacto.
- **Problema:** no hay límite de envíos. Un script puede crear pedidos falsos con el email de otra persona.
- **Arreglo:** un límite por hora, como el `HourlyCap` de la recuperación de contraseña.
- **Si se deja:** llegan pedidos basura y Gmail puede bloquear la cuenta.
- **Resuelto en parte (2026-12-22):** por hora, 10 pedidos con correo y 5 mensajes de contacto. Sobre el tope, el pedido se guarda sin correos (tampoco el aviso a la tienda) y el contacto muestra un error. Sigue pendiente: los pedidos basura se crean igual, un script puede agotar el cupo de la hora, no hay límite por destinatario ni tope diario.

### [x] 5. El login permite intentos sin límite

- **Dónde:** `config/ClientAuthenticationProvider.java`
- **Qué es:** la comprobación de email y contraseña.
- **Problema:** un script puede probar contraseñas sin parar, también contra la admin.
- **Arreglo:** frenar tras varios fallos seguidos por email.
- **Si se deja:** una contraseña adivinable termina cayendo.
- **Resuelto (2026-12-22):** 20 intentos por email cada 15 minutos (`helpers/LoginAttemptLimiter`); entrar bien borra la cuenta. Se cuenta en memoria y por email: quien conozca un email puede dejarlo bloqueado, y no frena a quien prueba una contraseña en muchos emails.

## Convendría arreglar

### [ ] 6. La base cambia sola

- **Dónde:** `application-local.properties.example` (`ddl-auto=update`)
- **Qué es:** Hibernate ajusta las tablas al arrancar.
- **Problema:** agrega columnas, pero no convierte los datos existentes. Ya pasó con los montos (spec 012).
- **Arreglo:** migraciones versionadas con Flyway (dependencia nueva, requiere aprobación).
- **Si se deja:** un cambio futuro puede dejar la base real inconsistente.

### [ ] 7. Los tests no usan la base real

- **Dónde:** `application-test.properties`
- **Qué es:** toda la suite corre sobre H2.
- **Problema:** la compra con cupón fallaba en MariaDB con los tests en verde.
- **Arreglo:** correr los tests de compra y concurrencia también contra MariaDB antes de cada merge.
- **Si se deja:** el próximo error de SQL lo encuentra un cliente.

### [ ] 8. La API de cajas está a medias

- **Dónde:** `helpers/Mapper.java:68-113`, `service/ProductBoxService.java`
- **Qué es:** crear y editar cajas de productos.
- **Problema:** al crear una caja con productos se pierde el id de cada producto y el guardado falla. Además acepta precios negativos.
- **Arreglo:** si las cajas no se usan, borrar la función. Si se usan, buscar los productos por id y validar el precio.
- **Si se deja:** error 500 y precios inválidos.

### [x] 9. Un doble clic puede crear dos pedidos

- **Dónde:** `controller/web/CheckoutWebController.java:66-98`
- **Qué es:** el botón de confirmar.
- **Problema:** dos envíos casi simultáneos leen el carrito antes de que el primero lo vacíe.
- **Arreglo:** un token de un solo uso en el formulario, comprobado en el servidor.
- **Si se deja:** un pedido se prepara y se cobra dos veces.
- **Resuelto (2026-12-22):** sin token. Las confirmaciones de una misma sesión se atienden de a una; la segunda encuentra el carrito vacío y muestra el pedido ya creado. Vale para un solo servidor y no cubre los pedidos creados por la API.

### [x] 10. Las listas traen todo de una vez

- **Dónde:** `service/OrderService.java:117-133`
- **Qué es:** el listado de pedidos del panel y de la API.
- **Problema:** no hay paginado, y cada pedido dispara consultas extra para sus líneas y su pago.
- **Arreglo:** paginar.
- **Si se deja:** el panel se pone lento a medida que crecen los pedidos.
- **Resuelto (2026-12-22):** 20 pedidos por página en el panel y en la API, que ahora responde `{ orders, page, totalPages, totalOrders }`. Las relaciones se cargan por grupos: listar 20 pedidos pasó de 102 consultas a 7 (medido en H2). Siguen sin paginar los pedidos de un cliente, los productos y los cupones.

### [x] 11. Hay código que no se usa

- **Dónde:** `PaymentService`, `IPaymentService`, `EmailService.sendEmail`, métodos vacíos de `Validator`
- **Qué es:** restos de etapas anteriores.
- **Problema:** nadie los llama, y los métodos vacíos devuelven `null`.
- **Arreglo:** borrarlos (unas 110 líneas).
- **Si se deja:** confunden a quien lee el código.
- **Resuelto (2026-12-22):** borrados, junto con `PaymentRepository` y `EmailDTO`, que solo usaba ese código. La entidad `Payment` sigue: los pedidos la guardan en cascada.

## Sin revisar

- Plantillas (salvo el checkout), CSS y JavaScript.
- El recorrido completo de recuperación de contraseña.
- La subida de imágenes del panel en ejecución.
- Vulnerabilidades de las dependencias.
