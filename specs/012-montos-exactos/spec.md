# Spec 012 — Montos exactos al centavo

Estado: aprobada (2026-12-17)

## Contexto y objetivo
Hoy los montos de dinero (precios, subtotales, totales y pagos) se guardan y se calculan con números de coma flotante. Esos números no representan bien muchos valores con centavos: 0,1 + 0,2 da 0,30000000000000004. En pantalla no se nota porque se muestran con 2 decimales, pero el valor guardado puede quedar corrido y las sumas pueden no cuadrar por un centavo. Esto es un problema antes de agregar descuentos con cupones y pagos reales, donde un centavo de diferencia entre lo cobrado y lo registrado importa.

Esta spec hace que todos los montos sean exactos al centavo, sin cambiar lo que ve el usuario. Venía anotado como cambio pendiente y se hace antes de seguir con cupones, que después se adaptan a esta forma de guardar montos.

El número 012 es el siguiente libre: del 005 al 011 ya están usados o reservados en la hoja de ruta.

## Usuarios
- **Cliente o invitado:** ve precios en el catálogo, el carrito, el checkout, la confirmación y el correo del pedido.
- **Administrador:** carga precios de productos en el panel y ve los montos de los pedidos.
- **Scripts y clientes de la API REST:** leen y envían montos en JSON.

## Historias de usuario
- HU-1. Como pastelería, quiero que el total cobrado sea exactamente la suma de lo que compró el cliente para que mis cuentas cuadren al centavo.
- HU-2. Como cliente, quiero ver los precios y totales igual que hoy para no notar ningún cambio.
- HU-3. Como administrador, quiero que el panel me avise si cargo un precio inválido para no publicar un producto con un precio mal escrito.
- HU-4. Como administrador, quiero seguir viendo los pedidos viejos con los mismos montos para no perder el historial.

## Definiciones
- **Monto:** cualquier valor de dinero del sistema: precio de un producto, precio de una caja de productos, precio unitario y subtotal de una línea de pedido, monto del pago (total del pedido), subtotal de una línea del carrito y total del carrito.
- **Exacto al centavo:** el monto tiene como máximo 2 decimales y se guarda y opera sin perder ni agregar fracciones de centavo.
- **Formato de pantalla:** «$ » seguido del monto con punto como separador de miles y coma con 2 decimales. Ejemplos: «$ 1.234,50», «$ 0,30», «$ 0,00».
- **Redondeo al centavo:** se lleva el monto a 2 decimales; si la tercera cifra decimal en adelante es la mitad exacta o más, se redondea hacia arriba (ej. 10,005 → 10,01; 10,004 → 10,00). Solo se usa para migrar datos existentes (RF-17).
- **Precio válido:** entre 0,01 y 99.999.999,99, ambos incluidos, con 2 decimales como máximo.

## Requisitos funcionales

### Cálculos
- RF-1: EL SISTEMA guarda y calcula todos los montos exactos al centavo.
- RF-2: CUANDO calcula el subtotal de una línea del carrito o de un pedido, EL SISTEMA lo obtiene como precio unitario por cantidad, sin redondeos intermedios.
- RF-3: CUANDO calcula el total del carrito o de un pedido, EL SISTEMA lo obtiene como la suma exacta de los subtotales de sus líneas.
- RF-4: CUANDO se crea un pedido, EL SISTEMA registra un monto de pago igual al total del pedido, al centavo.
- RF-5: CUANDO se crea un pedido, EL SISTEMA guarda en cada línea el precio unitario y el subtotal vigentes en ese momento, exactos al centavo (como hoy, el pedido no cambia si después cambia el precio del producto).

### Presentación
- RF-6: EL SISTEMA muestra todos los montos en el formato de pantalla en todas las páginas web que hoy muestran montos (catálogo, detalle de producto, carrito, panel lateral del carrito, checkout, confirmación del pedido, listado de productos, listado y detalle de pedidos del panel) y en los dos correos de confirmación del pedido (a la pastelería y al destinatario).
- RF-7: EL SISTEMA devuelve los montos en la API REST como número JSON (no como texto), siempre con 2 decimales (por ejemplo `100.00` y `0.30`), con los mismos nombres de campo que hoy.

### Precio de un producto
- RF-8: SI al crear o editar un producto el precio está vacío, ENTONCES EL SISTEMA no guarda el producto y muestra «El precio es obligatorio.».
- RF-9: SI al crear o editar un producto el precio es 0 o negativo, ENTONCES EL SISTEMA no guarda el producto y muestra «El precio debe ser mayor a 0.».
- RF-10: SI al crear o editar un producto el precio tiene más de 2 decimales, ENTONCES EL SISTEMA no guarda el producto y muestra «El precio no puede tener más de 2 decimales.». No se redondea.
- RF-11: SI al crear o editar un producto el precio supera 99.999.999,99, ENTONCES EL SISTEMA no guarda el producto y muestra «El precio no puede superar $ 99.999.999,99.».
- RF-12: SI el precio incumple más de una regla, ENTONCES EL SISTEMA muestra un solo mensaje: el de la primera regla incumplida en este orden: RF-8, RF-9, RF-10, RF-11.
- RF-13: CUANDO al crear o editar un producto el precio es un precio válido, EL SISTEMA lo acepta y lo guarda tal cual.
- RF-14: EL SISTEMA aplica RF-8 a RF-13 tanto en el formulario del panel web como en el alta y la edición de productos por la API REST. En el panel, el error se muestra en el mismo formulario y conserva lo que se escribió; en la API, la respuesta es 400 con el formato único de errores y el mismo texto en `message`.

### Filtro del catálogo por precio
- RF-15: CUANDO se filtra el catálogo (web o API) por precio mínimo y/o máximo, EL SISTEMA incluye los productos cuyo precio es mayor o igual al mínimo y menor o igual al máximo, comparando al centavo (un producto de $ 0,30 entra con mínimo 0.3 y máximo 0.30).
- RF-16: EL SISTEMA acepta límites del filtro con decimales y mantiene el resto del comportamiento actual del filtro (límites opcionales, orden por precio en la API, límites conservados al volver del detalle de un producto).

### Datos existentes
- RF-17: CUANDO se aplica este cambio sobre una base con datos, EL SISTEMA conserva todos los productos, cajas, pedidos, líneas y pagos existentes, con sus montos llevados al centavo con el redondeo al centavo. En la base local esto se hace con un procedimiento manual documentado, que se ejecuta una vez y no recrea la base.
- RF-18: EL SISTEMA muestra los pedidos anteriores al cambio con los montos guardados en su momento, sin recalcularlos, y con el mismo formato de pantalla que tenían.

## Requisitos no funcionales
- RNF-1: No se agregan dependencias sin aprobación (constitución, principio 1).
- RNF-2: Ningún cálculo de montos pasa por números de coma flotante, ni siquiera de forma intermedia.
- RNF-3: Las bases que se crean desde cero (pruebas y desarrollo) quedan con los montos guardados exactos al centavo.
- RNF-4: Los datos de ejemplo de desarrollo conservan los mismos precios que hoy.
- RNF-5: Los mensajes de error están en español (constitución, principio 10).
- RNF-6: Los totales admiten hasta 9.999.999.999.999,99 sin perder exactitud.

## Casos límite
- 0,10 + 0,20: el total da exactamente 0,30, guardado y mostrado como «$ 0,30».
- Tres unidades de $ 0,10: subtotal 0,30 exacto.
- Precio 0: se rechaza con «El precio debe ser mayor a 0.» (RF-9).
- Precio -0,001: se rechaza con «El precio debe ser mayor a 0.», porque RF-9 va antes que RF-10 (RF-12).
- Precio 0,001: es mayor que 0 pero tiene más de 2 decimales; se rechaza con «El precio no puede tener más de 2 decimales.» (RF-10).
- Precio 0,01: es el mínimo válido y se acepta.
- Precio 99.999.999,99: es el máximo válido y se acepta; 100.000.000,00 se rechaza (RF-11).
- Precio con muchos decimales (ej. 1234,5678) cargado en el panel o por la API: se rechaza (RF-10). Ya guardado en una base vieja: queda en 1234,57 tras la migración (RF-17).
- Precio con ceros de más (ej. 10,500): se acepta como 10,50, porque no tiene más de 2 decimales significativos.
- Cantidades grandes: precio 99.999,99 por 99 unidades da 9.899.999,01 exacto. La cantidad máxima por línea no cambia en esta spec.
- Precio vacío al cargar: se rechaza (RF-8).
- Productos que ya existen en la base con precio 0 o sin precio: no se validan ni se corrigen solos. Siguen como están hasta que alguien los edite, y ahí se les exige un precio válido. El carrito muestra un producto sin precio como «$ 0,00», como hoy.
- Pedido viejo cuyo total guardado tenía ruido de coma flotante (ej. 0,30000000000000004): tras la migración queda 0,30 y se ve igual que antes.
- Filtro con mínimo mayor que el máximo: se comporta como hoy (no se agrega validación).
- Precio negativo enviado por la API saltando el formulario: se rechaza (RF-9).

## Fuera de alcance
- Descuentos, cupones y cualquier redondeo de porcentajes (van en la spec de cupones, que se adapta después).
- Monedas distintas del peso, impuestos y conversión de moneda.
- Herramienta de migraciones versionadas de base de datos: la spec de producción (006) toma el procedimiento manual de RF-17 como primera migración.
- Validar o corregir de forma retroactiva los productos existentes con precio 0 o sin precio, y arreglar el pedido de un producto viejo sin precio (hoy probablemente da un error interno). Antes de migrar se revisa la base local y, si hay productos así, se les carga un precio a mano.
- Cambiar el diseño o el texto de las pantallas y correos.
- Tope de cantidad por línea del carrito o del pedido.
- Validar que el mínimo del filtro sea menor que el máximo.

## Criterios de finalización
- Todos los RF tienen al menos un test automático y la suite completa (`./mvnw test`) está en verde.
- Hay un test que comprueba 0,10 + 0,20 = 0,30 exacto en el carrito y en un pedido.
- El `reviewer` valida la spec RF por RF.
- Prueba manual con la base MySQL local, después de revisar que no haya productos sin precio y de correr el procedimiento de RF-17: catálogo, carrito, checkout, correo y panel se ven igual que antes, y un pedido viejo se ve con los mismos montos.

## Decisiones (2026-12-17, aceptadas por el usuario)
1. Base MySQL local: procedimiento manual (script SQL que cambia el tipo de las columnas de montos a decimal exacto) que conserva los datos. No se recrea la base. La spec de producción (006) lo toma como primera migración.
2. API: los montos salen como número JSON con 2 decimales siempre (`100.00`, `0.30`).
3. Un precio con más de 2 decimales se rechaza; no se redondea.
4. No se adelanta ninguna regla de redondeo para descuentos; el redondeo al centavo solo se usa para migrar datos viejos.
5. Tope del precio: 99.999.999,99, con el mensaje «El precio no puede superar $ 99.999.999,99.». Totales hasta 9.999.999.999.999,99.
6. Productos viejos sin precio: fuera de alcance; se revisa la base local antes de migrar.
7. El precio mínimo es mayor que 0 (0,01): el precio 0 se rechaza.

## Dudas abiertas
- Ninguna.
