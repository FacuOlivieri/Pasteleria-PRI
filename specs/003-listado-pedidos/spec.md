# Spec 003 — Listado de pedidos: orden por fecha y filtro por estado
Estado: implementada

## Contexto y objetivo

El panel de administración ya tiene un listado de pedidos (número, fecha, quién recibe, total y estado, con acceso al detalle). Hoy ese listado muestra todos los pedidos juntos y sin un orden garantizado:

- Quien administra no puede contar con que lo más reciente aparezca primero, que es lo que suele necesitar para atender los pedidos nuevos.
- Para encontrar, por ejemplo, los pedidos que están "En preparación", tiene que recorrer la lista completa a ojo. A medida que crezca la cantidad de pedidos, esto se vuelve cada vez más lento y propenso a errores.

El objetivo es que el listado muestre siempre los pedidos más recientes primero y que se pueda ver solo los pedidos de un estado a la vez.

Además, hoy el camino listado → detalle del pedido → "Volver a pedidos" pierde cualquier filtro: quien filtró por un estado y abre un pedido (o le cambia el estado) vuelve a ver la lista completa. Esta spec hace que el filtro se conserve en ese recorrido.

Esta spec no cambia lo que el detalle del pedido muestra ni hace, ni el cambio de estado ni las notificaciones por email (solo cómo se vuelve al listado), y no agrega listados nuevos (por ejemplo, para clientes).

## Usuarios

- **Administración de la pastelería**: único rol que accede al listado (los permisos ya los fija la spec 002; esta spec no los cambia).

## Historias de usuario

- HU-1. Como administración, quiero ver primero los pedidos más recientes, para atender enseguida lo que acaba de entrar.
- HU-2. Como administración, quiero ver solo los pedidos de un estado (por ejemplo, los que están en preparación), para saber qué me falta hacer sin recorrer toda la lista.
- HU-3. Como administración, quiero volver a ver todos los pedidos con un solo gesto, para no quedar atrapada en un filtro.
- HU-4. Como administración, quiero que al abrir un pedido desde una lista filtrada, cambiarle el estado y volver, la lista siga con el mismo filtro, para atender los pedidos de un estado uno tras otro sin tener que volver a elegirlo cada vez.

## Definiciones

- **Pedido**: lo que hoy se llama orden en el panel de administración; una compra ya confirmada.
- **Estado del pedido**: una de las cinco etapas por las que pasa un pedido. Cada una se muestra con la etiqueta en español que ya existe hoy en el panel.
- **Filtro activo**: el estado elegido para ver solo esos pedidos. Sin filtro activo, se ven todos los pedidos.

## Requisitos funcionales

### Orden
- RF-1: EL SISTEMA muestra los pedidos del listado del más reciente al más antiguo, según la fecha del pedido.
- RF-2: CUANDO dos pedidos tienen la misma fecha, EL SISTEMA muestra primero el que se creó después (el de número mayor).
- RF-3: EL SISTEMA aplica el mismo orden (RF-1 y RF-2) con o sin filtro activo.

### Filtro por estado
- RF-4: EL SISTEMA ofrece en el listado una opción "Todos" y una opción por cada estado del pedido, con la misma etiqueta que ya muestra el panel.
- RF-5: CUANDO la persona elige un estado, EL SISTEMA muestra solo los pedidos que están en ese estado en ese momento.
- RF-6: CUANDO la persona elige "Todos", EL SISTEMA muestra todos los pedidos.
- RF-7: AL abrir el listado sin haber elegido nada, EL SISTEMA muestra todos los pedidos (sin filtro activo).
- RF-8: MIENTRAS haya un filtro activo, EL SISTEMA indica de forma visible cuál es.
- RF-9: EL SISTEMA conserva el filtro activo en la dirección de la página, de modo que al recargar la página o al volver atrás con el navegador se siga viendo el mismo filtro.

### Casos sin resultados y entradas inválidas
- RF-10: SI no hay ningún pedido en el estado elegido, ENTONCES EL SISTEMA muestra un mensaje que lo dice (distinto del de "todavía no hay pedidos") y mantiene el filtro visible para poder cambiarlo.
- RF-11: SI no existe ningún pedido en absoluto, ENTONCES EL SISTEMA muestra el mensaje actual de "todavía no hay pedidos".
- RF-12: SI la dirección del listado trae un estado que no existe, ENTONCES EL SISTEMA muestra un aviso visible que dice que ese estado no existe y, debajo, todos los pedidos (sin filtro activo).

### Conservar el filtro al abrir un pedido
- RF-13: CUANDO la persona abre un pedido desde un listado con filtro activo, EL SISTEMA recuerda ese filtro mientras ella navega por el detalle de ese pedido.
- RF-14: CUANDO la persona cambia el estado de un pedido o notifica al cliente desde el detalle, EL SISTEMA vuelve al detalle de ese pedido (como hoy) y sigue recordando el filtro.
- RF-15: CUANDO la persona usa "Volver a pedidos" desde el detalle, EL SISTEMA la lleva al listado con el mismo filtro con el que lo había abierto; si no había filtro, con todos los pedidos.
- RF-16: SI el filtro recordado no es un estado válido, ENTONCES EL SISTEMA lo ignora en el detalle y "Volver a pedidos" lleva al listado con todos los pedidos, sin aviso.

## Requisitos no funcionales

- RNF-1: El listado conserva el aspecto, las columnas y las etiquetas que tiene hoy; solo se agrega el control del filtro.
- RNF-2: El control del filtro se puede usar con teclado y tiene una etiqueta que lo describe para lectores de pantalla.
- RNF-3: Filtrar y ordenar no deben requerir traer todos los pedidos a memoria para descartar la mayoría; el costo debe crecer razonablemente al aumentar la cantidad de pedidos.

## Casos límite

- Un pedido cambia de estado mientras la persona tiene el listado abierto: la lista que ve queda desactualizada hasta que la recargue. No se pide actualización en vivo.
- Dos pedidos con la misma fecha y hora: se aplica RF-2.
- La persona cambia el estado de un pedido a uno distinto del filtro que recuerda: al volver, ese pedido ya no aparece en la lista filtrada. Es lo esperado, porque RF-5 muestra solo los pedidos que están en ese estado en ese momento.
- La persona abre el detalle de un pedido sin pasar por el listado (por ejemplo, con un enlace directo): no hay filtro que recordar y "Volver a pedidos" lleva a todos los pedidos.
- Un estado con muchos pedidos: no hay paginación en esta spec (ver Fuera de alcance), así que se ven todos.

## Fuera de alcance

- Buscar por nombre o por número de pedido.
- Filtrar por rango de fechas o por cliente.
- Paginación. (Agregada después, el 2026-12-22, por el punto 10 de `docs/auditoria-2026-12-21.md`: 20 pedidos por página.)
- Ordenar por estado o por otra columna, o invertir el orden por fecha.
- Contar pedidos por estado en las opciones del filtro.
- Listado de "Mis pedidos" para el cliente y listado en la API REST.
- Cualquier cambio en lo que el detalle muestra, en cómo se cambia el estado o en los emails; solo se conserva el filtro (RF-13 a RF-16).
- Conservar el filtro en otras pantallas del panel (productos, inicio del panel).

## Criterios de finalización

- Todos los RF tienen al menos una prueba automática que los cubre.
- En el panel, con pedidos en distintos estados y fechas, el listado aparece del más reciente al más antiguo y cada filtro muestra solo los pedidos de ese estado.
- Un estado inválido en la dirección no rompe la página: el listado muestra el aviso y todos los pedidos.
- Filtrando por un estado, abriendo un pedido, cambiándole el estado y usando "Volver a pedidos", se vuelve al listado con el mismo filtro.
- No se cambió ningún permiso: el listado sigue siendo solo para ADMIN.
- La suite de pruebas pasa completa.

## Dudas abiertas

Ninguna. (La duda de numeración se resolvió el 2026-12-15: la API REST salió como spec 004 y la hoja de ruta de `MEMORY.md` ya lista esta como 003.)
