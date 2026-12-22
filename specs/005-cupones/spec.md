# Spec 005 — Cupones de descuento
Estado: aprobada

## Contexto y objetivo

Hoy la pastelería no tiene forma de hacer una promoción: el total de un pedido es siempre la suma de sus productos. Si quien administra quiere premiar a un cliente o lanzar una oferta, tiene que hacerlo por fuera de la tienda (transferencia de vuelta, arreglo por WhatsApp), sin registro y sin control de cuántas veces se usó.

El objetivo es que la administración pueda crear cupones (un código que el comprador escribe al comprar) con un límite total de usos, un límite opcional de usos por cliente, una fecha de vencimiento opcional y uno de tres tipos de descuento:

- un porcentaje del total;
- un monto fijo;
- un porcentaje con un tope máximo en dinero (por ejemplo, 20 % pero nunca más de $5.000).

Un cliente con sesión escribe el código al confirmar la compra y el pedido se guarda con el descuento aplicado. El sistema garantiza que un cupón nunca se use más veces que sus límites y que un pedido nunca quede con total $0 o menor.

Esta spec no cambia cómo se calculan los precios de los productos, ni los estados del pedido, ni los permisos existentes fuera de lo que se agrega acá.

## Usuarios

- **Administración de la pastelería** (rol ADMIN): crea, activa y desactiva cupones y consulta cuánto se usó cada uno.
- **Cliente con sesión**: escribe el código al confirmar la compra.
- **Invitado** (compra sin sesión): no puede usar cupones.

## Historias de usuario

- HU-1. Como administración, quiero crear un cupón con un código, un tipo de descuento y un límite de usos, para ofrecer promociones sin hacer cuentas a mano.
- HU-2. Como administración, quiero poner un tope en dinero a un cupón de porcentaje, para que una compra grande no se lleve un descuento desproporcionado.
- HU-3. Como administración, quiero limitar cuántas veces puede usar un cupón cada cliente, para que una sola persona no se quede con toda la promoción.
- HU-4. Como administración, quiero ponerle fecha de vencimiento a un cupón y poder desactivarlo, para cortar una promoción cuando termina o si me equivoqué.
- HU-5. Como administración, quiero ver cuántas veces se usó cada cupón y cuántos usos le quedan, para saber si la promoción funcionó.
- HU-6. Como cliente, quiero escribir un código de cupón al comprar y ver el descuento antes de confirmar, para saber cuánto voy a pagar.
- HU-7. Como cliente, quiero un mensaje claro si el código no sirve, para entender por qué no se aplicó.

## Definiciones

- **Cupón**: registro creado por la administración con un código, un tipo de descuento, un valor, un límite total de usos y, si se quiere, un tope, un límite por cliente y una fecha de vencimiento.
- **Código**: texto que identifica al cupón. Tiene entre 4 y 20 caracteres, solo letras sin acento y números. No distingue mayúsculas de minúsculas ni espacios al principio o al final (" verano20 " y "VERANO20" son el mismo código).
- **Subtotal**: suma de las líneas del pedido (precio unitario actual × cantidad), antes de cualquier descuento.
- **Descuento**: monto en dinero que se resta al subtotal, redondeado a 2 decimales (mitad hacia arriba).
- **Total**: subtotal menos descuento. Es lo que se paga. Nunca puede ser $0 ni menor.
- **Tipos de descuento**:
  - **Porcentaje**: descuento = subtotal × porcentaje / 100.
  - **Monto fijo**: descuento = el monto indicado.
  - **Porcentaje con tope**: descuento = el menor entre (subtotal × porcentaje / 100) y el tope.
- **Uso**: un pedido guardado con ese cupón aplicado. Los usos de un cliente son los pedidos de ese cliente guardados con ese cupón.
- **Vencido**: un cupón con fecha de vencimiento está vencido desde el día siguiente a esa fecha (vale durante todo el día indicado). Sin fecha, no vence.
- **Cupón disponible para un cliente**: el cupón existe, está activo, no está vencido, le quedan usos totales y ese cliente no alcanzó su límite por cliente (si lo tiene).

## Requisitos funcionales

### Alta de cupones (administración)
- RF-1: EL SISTEMA permite solo a la administración crear, ver, activar y desactivar cupones.
- RF-2: CUANDO la administración crea un cupón, EL SISTEMA pide: código, tipo de descuento (porcentaje, monto fijo o porcentaje con tope), valor (porcentaje o monto), tope (solo para porcentaje con tope), límite total de usos (obligatorio), límite de usos por cliente (opcional) y fecha de vencimiento (opcional).
- RF-3: CUANDO la administración crea un cupón, EL SISTEMA guarda el código sin espacios al principio ni al final y en mayúsculas, guarda el porcentaje, el monto fijo y el tope con su valor exacto (sin redondear; ver RF-47 a RF-52), y lo deja activo.
- RF-4: SI el código está vacío, ENTONCES EL SISTEMA no crea el cupón y muestra "El código es obligatorio.".
- RF-5: SI el código no tiene entre 4 y 20 caracteres, o tiene caracteres que no son letras sin acento o números, ENTONCES EL SISTEMA no crea el cupón y muestra "El código debe tener entre 4 y 20 letras o números, sin espacios ni símbolos.".
- RF-6: SI ya existe un cupón con el mismo código (sin distinguir mayúsculas), ENTONCES EL SISTEMA no crea el cupón y muestra "Ya existe un cupón con ese código.".
- RF-7: SI el tipo es porcentaje o porcentaje con tope y el porcentaje no es un número entre 1 y 99, ambos incluidos (se admiten hasta 2 decimales, por ejemplo 12,5 o 12,25; ver RF-51), ENTONCES EL SISTEMA no crea el cupón y muestra "El porcentaje debe ser un número entre 1 y 99.".
- RF-8: SI el tipo es monto fijo y el monto falta, no es un número o no es mayor a 0, ENTONCES EL SISTEMA no crea el cupón y muestra "El monto del descuento debe ser mayor a 0.". No se redondea antes de comparar.
- RF-9: SI el tipo es porcentaje con tope y el tope falta, no es un número o no es mayor a 0, ENTONCES EL SISTEMA no crea el cupón y muestra "El tope debe ser mayor a 0.". No se redondea antes de comparar.
- RF-10: SI el límite total de usos no es un número entero mayor a 0, ENTONCES EL SISTEMA no crea el cupón y muestra "El límite de usos debe ser un número entero mayor a 0.".
- RF-11: SI se indica un límite por cliente y no es un número entero mayor a 0, ENTONCES EL SISTEMA no crea el cupón y muestra "El límite de usos por cliente debe ser un número entero mayor a 0.".
- RF-12: SI el límite por cliente es mayor que el límite total, ENTONCES EL SISTEMA no crea el cupón y muestra "El límite por cliente no puede ser mayor que el límite total.".
- RF-13: SI la fecha de vencimiento es anterior a hoy, ENTONCES EL SISTEMA no crea el cupón y muestra "La fecha de vencimiento no puede ser anterior a hoy.".
- RF-45: SI el tipo de descuento falta o no es uno de los tres tipos, ENTONCES EL SISTEMA no crea el cupón y muestra "Elegí un tipo de descuento." (en ese caso no se muestran RF-7, RF-8, RF-9 ni RF-47 a RF-51, porque dependen del tipo).
- RF-46: SI se indica una fecha de vencimiento que no es una fecha válida, ENTONCES EL SISTEMA no crea el cupón y muestra "La fecha de vencimiento no es válida." (en ese caso no se muestra RF-13).
- RF-14: SI la creación falla por cualquiera de RF-4 a RF-13, RF-45, RF-46 o RF-47 a RF-51, ENTONCES EL SISTEMA conserva lo que la administración ya escribió y muestra todos los mensajes que correspondan a la vez, como máximo uno por campo, en este orden: código (RF-4, RF-5 o RF-6), tipo (RF-45), porcentaje o monto (porcentaje: RF-7 o RF-51; monto fijo: RF-8, RF-47 o RF-48), tope (RF-9, RF-49 o RF-50), límite total (RF-10), límite por cliente (RF-11 o RF-12), fecha de vencimiento (RF-46 o RF-13). Dentro de un campo se muestra el primero que falla en el orden indicado entre paréntesis.
- RF-15: CUANDO el cupón se crea bien, EL SISTEMA muestra "Cupón creado." y lo incluye en el listado de cupones.

### Precisión de los montos del cupón (mismas reglas que el precio de la spec 012)
- RF-47: SI el tipo es monto fijo y el monto tiene más de 2 decimales, ENTONCES EL SISTEMA no crea el cupón y muestra "El monto fijo no puede tener más de 2 decimales.". No se redondea.
- RF-48: SI el tipo es monto fijo y el monto supera 99.999.999,99, ENTONCES EL SISTEMA no crea el cupón y muestra "El monto fijo no puede superar $ 99.999.999,99.".
- RF-49: SI el tipo es porcentaje con tope y el tope tiene más de 2 decimales, ENTONCES EL SISTEMA no crea el cupón y muestra "El tope no puede tener más de 2 decimales.". No se redondea.
- RF-50: SI el tipo es porcentaje con tope y el tope supera 99.999.999,99, ENTONCES EL SISTEMA no crea el cupón y muestra "El tope no puede superar $ 99.999.999,99.".
- RF-51: SI el tipo es porcentaje o porcentaje con tope, el porcentaje está entre 1 y 99 y tiene más de 2 decimales, ENTONCES EL SISTEMA no crea el cupón y muestra "El porcentaje no puede tener más de 2 decimales.". No se redondea.
- RF-52: EL SISTEMA no cuenta los ceros finales como decimales en el porcentaje, el monto fijo y el tope (10,500 tiene un decimal y es válido), igual que en el precio de la spec 012.

### Listado, activar y desactivar (administración)
- RF-16: EL SISTEMA muestra a la administración un listado de cupones con: código, tipo, valor, tope (si tiene), usos hechos, límite total, límite por cliente (si tiene), fecha de vencimiento (si tiene) y si está activo, desactivado o vencido.
- RF-17: SI no hay cupones, ENTONCES EL SISTEMA muestra "Todavía no hay cupones.".
- RF-18: CUANDO la administración desactiva un cupón, EL SISTEMA deja de aceptarlo en nuevas compras y muestra "Cupón desactivado.".
- RF-19: CUANDO la administración activa un cupón desactivado, EL SISTEMA vuelve a aceptarlo (si no está vencido ni agotado) y muestra "Cupón activado.".
- RF-20: EL SISTEMA no permite editar ni borrar cupones; desactivar no cambia los pedidos ya guardados con ese cupón.

### Aplicar un cupón (cliente)
- RF-21: MIENTRAS el comprador tiene sesión de cliente, EL SISTEMA ofrece, al confirmar la compra, un campo opcional para escribir un código de cupón.
- RF-22: MIENTRAS el comprador es invitado, EL SISTEMA no muestra el campo del cupón y en su lugar muestra "Iniciá sesión para usar un cupón.".
- RF-23: SI un invitado envía un código de cupón de todas formas, ENTONCES EL SISTEMA no aplica descuento, no crea el pedido y muestra "Iniciá sesión para usar un cupón.".
- RF-24: CUANDO el cliente escribe un código, EL SISTEMA lo busca sin distinguir mayúsculas de minúsculas e ignorando espacios al principio y al final.
- RF-25: CUANDO el cliente aplica un cupón disponible para él, EL SISTEMA muestra, antes de confirmar, el subtotal, el descuento (con el código) y el total.
- RF-26: SI el código no existe o el cupón está desactivado, ENTONCES EL SISTEMA no aplica descuento y muestra "El código de cupón no es válido.".
- RF-27: SI el cupón está vencido, ENTONCES EL SISTEMA no aplica descuento y muestra "Este cupón está vencido.".
- RF-28: SI el cupón ya alcanzó su límite total de usos, ENTONCES EL SISTEMA no aplica descuento y muestra "Este cupón ya alcanzó su límite de usos.".
- RF-29: SI el cliente ya alcanzó el límite de usos por cliente del cupón, ENTONCES EL SISTEMA no aplica descuento y muestra "Ya usaste este cupón el máximo de veces permitido.".
- RF-30: SI el descuento calculado es igual o mayor que el subtotal, ENTONCES EL SISTEMA no aplica el cupón y muestra "El descuento del cupón no puede cubrir el total del pedido.".
- RF-31: SI un cupón falla por más de un motivo, ENTONCES EL SISTEMA muestra solo el primer mensaje en este orden: RF-26, RF-27, RF-28, RF-29, RF-30.
- RF-32: EL SISTEMA aplica como máximo un cupón por pedido; aplicar otro código reemplaza al anterior.
- RF-33: EL SISTEMA permite al cliente quitar el cupón aplicado antes de confirmar, y el total vuelve al subtotal.

### Cálculo del descuento
- RF-34: EL SISTEMA calcula el descuento según el tipo de cupón (ver Definiciones) sobre el subtotal calculado con los precios actuales de los productos, nunca con montos que envíe el navegador.
- RF-35: EL SISTEMA redondea el descuento a 2 decimales, mitad hacia arriba, antes de compararlo con el subtotal (RF-30) y de restarlo.

### Confirmar el pedido con cupón
- RF-36: CUANDO el cliente confirma la compra con un cupón aplicado, EL SISTEMA vuelve a comprobar que el cupón esté disponible para él y vuelve a calcular el descuento en ese momento.
- RF-37: SI al confirmar el cupón dejó de estar disponible o el descuento ya no cumple RF-30, ENTONCES EL SISTEMA no crea el pedido, conserva el carrito y los datos escritos, quita el cupón y muestra el mensaje que corresponda según RF-31.
- RF-38: CUANDO se guarda un pedido con cupón, EL SISTEMA cuenta el uso (total y del cliente) en la misma operación; si el pedido no se guarda, el uso no se cuenta.
- RF-39: SI varios pedidos con el mismo cupón se confirman a la vez y quedan menos usos que pedidos (en total, o para el mismo cliente), ENTONCES EL SISTEMA acepta solo tantos pedidos como usos queden y al resto le aplica RF-37.
- RF-43: SI queda un solo uso (total o del cliente) y llegan a la vez dos confirmaciones con ese cupón (de dos clientes distintos, o del mismo cliente desde dos sesiones distintas; el doble clic en una misma sesión está en "Casos límite"), ENTONCES EL SISTEMA crea exactamente un pedido con descuento; la otra confirmación no crea ningún pedido (ni parcial ni sin descuento), conserva el carrito de ese comprador y muestra "Este cupón ya alcanzó su límite de usos." si se agotó el total, o "Ya usaste este cupón el máximo de veces permitido." si se agotó el límite del cliente; y el contador de usos queda igual al límite, nunca por encima.
- RF-40: EL SISTEMA no devuelve un uso ya contado (hoy un pedido no se puede cancelar).
- RF-41: CUANDO se guarda un pedido con cupón, EL SISTEMA guarda en el pedido el código, el subtotal, el descuento y el total, y el pago registra el total con descuento.
- RF-42: CUANDO se muestra un pedido con cupón (detalle del panel y emails de confirmación a la pastelería y al destinatario), EL SISTEMA muestra el código, el descuento y el total.
- RF-44: SI el cliente confirma la compra y lo escrito en el campo del cupón no coincide con el cupón aplicado (hay un código escrito y ninguno aplicado, el escrito es distinto del aplicado, o el campo quedó vacío con un cupón aplicado; comparando sin distinguir mayúsculas ni espacios al principio o al final), ENTONCES EL SISTEMA no crea el pedido, trata lo escrito como si se hubiera aplicado (RF-24 a RF-33: con un código, muestra el desglose o el mensaje del cupón; con el campo vacío, quita el cupón) y vuelve a mostrar el checkout con los datos escritos y el carrito intactos para que confirme de nuevo.

## Requisitos no funcionales

- RNF-1: Un cupón nunca supera su límite total ni el límite por cliente, ni con confirmaciones simultáneas (RF-39, RF-43).
- RNF-2: Los montos se muestran con el mismo formato de dinero que ya usa la tienda.
- RNF-3: Un fallo al enviar el email no deshace el pedido ni el uso del cupón (constitución, principio 7).
- RNF-4: Los textos nuevos que ve el usuario están en español; el campo del cupón y los mensajes de error se pueden usar con teclado y los anuncia un lector de pantalla.
- RNF-5: Los pedidos sin cupón se comportan exactamente como hoy, incluidos los de invitados.

## Casos límite

- **Mayúsculas y espacios**: " Verano20 " aplica el cupón VERANO20 (RF-24). Crear "verano20" si existe "VERANO20" da RF-6.
- **Tope menor que el descuento**: 20 % con tope $5.000 sobre un subtotal de $40.000 da $5.000 (no $8.000). Sobre $10.000 da $2.000 (el tope no se alcanza).
- **Tope mayor que cualquier compra posible**: es válido; se comporta como porcentaje sin tope.
- **Descuento que cubre el total**: monto fijo de $5.000 sobre un subtotal de $5.000 o de $3.000 se rechaza con RF-30; el cliente puede agregar productos y volver a aplicarlo. Sobre $5.000,01 se aplica (total $0,01).
- **Porcentaje 100**: no se puede crear (RF-7). Un 99 % sobre un subtotal muy chico (por ejemplo $0,01) redondea el descuento a $0,01 y se rechaza con RF-30 (RF-35).
- **Precio o carrito cambian entre aplicar y confirmar**: el descuento se recalcula al confirmar (RF-36); si ahora cubre el total, RF-37.
- **Cupón agotado o vencido entre aplicar y confirmar**: RF-37; el cliente no paga sin descuento por sorpresa.
- **Vence hoy**: se acepta durante todo el día de la fecha; al día siguiente da RF-27. Una fecha de hoy al crearlo es válida (RF-13).
- **Último uso total disputado**: dos clientes con el último uso confirman a la vez; uno se guarda y el otro recibe "Este cupón ya alcanzó su límite de usos." (RF-39).
- **Último uso por cliente disputado**: el mismo cliente confirma dos veces a la vez (por ejemplo en dos navegadores) con un límite por cliente de 1; se guarda un pedido y el otro recibe "Ya usaste este cupón el máximo de veces permitido." (RF-39).
- **Dos envíos a la vez desde sesiones distintas con un solo uso restante**: se crea exactamente un pedido con descuento; el segundo envío no crea ningún pedido, conserva el carrito, muestra el mensaje de agotado o de límite del cliente, y el contador queda igual al límite (RF-43).
- **Doble clic en la misma sesión (también dos pestañas)**: los envíos comparten el carrito y se atienden de a uno. Cuando el primero guarda el pedido y vacía el carrito, el segundo no llega a comprobar el cupón, no crea nada y ve la confirmación de ese mismo pedido. Sigue habiendo un solo pedido y el contador suma un solo uso. El mensaje de RF-43 se ve cuando los envíos vienen de sesiones distintas. (Cambiado el 2026-12-22, auditoría punto 9: antes veía el mensaje de carrito vacío.)
- **Código escrito sin apretar "Aplicar"**: al confirmar no se crea el pedido; se aplica ese código y se muestra el desglose o el mensaje, y la persona confirma de nuevo (RF-44). Lo mismo si cambió el código aplicado por otro, o si borró el campo con un cupón aplicado (en ese caso se quita el cupón). " verano20 " con VERANO20 aplicado es el mismo código: se confirma normalmente.
- **Invitado que escribe un código y confirma**: se aplica RF-23 (no RF-44).
- **Porcentaje con decimales**: 12,5 % y 12,25 % son válidos; 0,5 % y 99,5 % no (RF-7). 12,345 % da RF-51 (no se redondea). 99,001 % y 0,005 % están fuera de rango y dan RF-7, no RF-51 (RF-14). 12,500 % es válido (RF-52).
- **Montos con más de 2 decimales**: un monto fijo de 100,555 da RF-47 y un tope de 100,555 da RF-49; no se guardan redondeados. Un monto de 0,004 es mayor que 0 pero tiene 3 decimales: da RF-47 (como el precio 0,001 de la spec 012). Un monto de 0 o negativo da RF-8. 10,500 es válido y se guarda como 10,50 (RF-52).
- **Montos demasiado grandes**: un monto fijo de 100.000.000 da RF-48 y un tope de 100.000.000 da RF-50; 99.999.999,99 es válido. 100.000.000,001 da el mensaje de decimales (RF-47 o RF-49), porque se revisa antes que el máximo (RF-14).
- **Tope con un tipo que no lo usa**: se ignora (no se valida ni se guarda), aunque tenga más de 2 decimales.
- **Tipo o fecha manipulados**: si llega un tipo desconocido o una fecha ilegible (por ejemplo, editando el formulario), se muestran RF-45 o RF-46 junto con los demás errores.
- **Límite por cliente igual al total**: válido (RF-12); un solo cliente puede agotar el cupón.
- **Límite por cliente sin indicar**: cada cliente puede usarlo hasta agotar el límite total.
- **Una persona con varias cuentas**: cada cuenta cuenta por separado; no se detecta.
- **Agotado y por cliente a la vez**: se muestra RF-28 (RF-31).
- **Invitado**: no ve el campo (RF-22); si lo fuerza, RF-23. Su compra sin cupón sigue igual que hoy.
- **Cliente inicia sesión en medio del checkout**: a partir de ahí ve el campo del cupón.
- **Código vacío**: no hace nada (el campo es opcional). Cualquier otro código que no exista da RF-26. No se revela si el código existe pero está desactivado.
- **Carrito vacío**: no se puede confirmar, como hoy; el cupón no cambia eso.
- **Desactivar un cupón aplicado antes de confirmar**: al confirmar da RF-26 (RF-37).

## Fuera de alcance

- Asignar cupones a clientes concretos o enviarlos por email (la administración difunde el código por su cuenta).
- Descuentos automáticos sin código, por producto, por categoría o por cantidad (2x1, etc.).
- Envío gratis como tipo de cupón.
- Combinar varios cupones en un pedido.
- Monto mínimo de compra para usar un cupón.
- Editar o borrar cupones (solo activar y desactivar).
- Cancelar pedidos o devolver usos. Pendiente futuro: devolver el uso del cupón cuando se cancele un pedido, cuando exista la cancelación.
- Precisión de los montos en general: la resolvió la spec 012; los montos del cupón siguen sus reglas (RF-47 a RF-52).
- Cupones para invitados.
- Aplicar cupones al crear pedidos por la API REST y administrar cupones por la API (spec posterior).
- Estadísticas de ventas por cupón más allá de los usos (RF-16).

## Criterios de finalización

- Todos los RF tienen al menos una prueba automática.
- Los tres tipos de descuento calculan lo esperado en los ejemplos de "Casos límite".
- Una prueba con confirmaciones simultáneas sobre el último uso total deja exactamente un pedido con el cupón; lo mismo para el último uso de un cliente.
- Una prueba con dos confirmaciones simultáneas sobre el último uso (dos clientes distintos, y el mismo cliente desde dos sesiones distintas) comprueba RF-43: un solo pedido creado, ningún pedido parcial, el carrito del rechazado intacto, el mensaje exacto y el contador igual al límite.
- Un pedido sin cupón (de cliente o de invitado) da el mismo total y los mismos emails que antes de la spec.
- Un comprador sin rol ADMIN no puede crear, ver, activar ni desactivar cupones.
- La suite de pruebas pasa completa.

## Decisiones

- Numeración: esta spec toma el 005 (primer número libre); la hoja de ruta de `MEMORY.md` corre un lugar ("producción y escalado" pasa al siguiente número).
- Fecha de vencimiento opcional; vale todo el día indicado (RF-13, RF-27).
- Un solo cupón por pedido (RF-32).
- Sin monto mínimo de compra.
- El uso se cuenta al guardar el pedido y no se devuelve; si el cupón deja de estar disponible al confirmar, el pedido no se crea (RF-37, RF-38, RF-40).
- Sin editar ni borrar; solo activar y desactivar; un cupón desactivado responde igual que uno inexistente (RF-18 a RF-20, RF-26).
- El pedido guarda código, subtotal, descuento y total, y se muestran en el detalle y en los emails (RF-41, RF-42).
- Código de 4 a 20 letras sin acento o números (RF-5).
- Redondeo del descuento a 2 decimales, mitad hacia arriba (RF-35).
- "Ofrecer a sus clientes" es solo crear el código.
- Cupones solo en el checkout web y el panel web; la API REST queda para una spec posterior.
- Invitados no pueden usar cupones (RF-21 a RF-23).
- El total nunca puede quedar en $0 ni menos; el porcentaje máximo es 99 (RF-7, RF-30).
- El límite total es obligatorio y el límite por cliente es opcional; si se indica, es un entero entre 1 y el límite total (RF-11, RF-12, RF-29).
- El invitado no ve el campo del cupón; en su lugar ve "Iniciá sesión para usar un cupón." (RF-22), y si envía un código igual se rechaza (RF-23).
- Si el descuento cubriría el total (total ≤ $0), el cupón se rechaza en vez de recortar el descuento (RF-30). Un cupón de monto fijo solo sirve en compras mayores a ese monto.
- Confirmar con un código escrito y no aplicado no crea el pedido: primero se muestra el desglose (RF-44).
- ~~El porcentaje admite decimales; el monto fijo y el tope se redondean a 2 decimales al guardar, sin mensaje.~~ Reemplazada el 2026-12-18 (decisión del usuario, al integrar la spec 012): el porcentaje, el monto fijo y el tope siguen las mismas reglas que el precio de la spec 012: como máximo 2 decimales (los ceros finales no cuentan), monto fijo y tope hasta 99.999.999,99, y lo que no cumple se rechaza con mensaje, sin redondear. El rango del porcentaje sigue siendo de 1 a 99 (RF-3, RF-7 a RF-9, RF-14, RF-47 a RF-52).
- Tipo ausente o desconocido y fecha ilegible tienen su propio mensaje (RF-45, RF-46).
- Doble clic en la misma sesión: el segundo envío ve la confirmación del pedido ya creado (caso límite de RF-43). Reemplaza el 2026-12-22 al mensaje de carrito vacío (decisión del usuario, auditoría punto 9).

## Dudas abiertas

Ninguna.
