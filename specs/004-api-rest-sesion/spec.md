# Spec 004 — Seguridad de la API REST con la misma sesión de la web
Estado: implementada

## Contexto y objetivo

La spec 002 cerró la web, pero dejó la API REST (`/api/pasteleria/`) como estaba (RF-27 (002)), salvo la API de administración y el carrito. Hoy, sin iniciar sesión, cualquiera puede:

- listar todos los clientes y ver los datos de cualquiera;
- ver, listar y borrar órdenes y clientes;
- crear, cambiar y borrar productos, tipos de producto y cajas;
- cambiar el estado de una orden;
- crear una orden a nombre de cualquier cliente.

Además, la API responde de forma inconsistente: un cambio sobre un id que no existe termina en error inesperado (500), pedir por id algo que no existe también, borrar algo que tiene datos asociados también, y los errores no tienen un formato común.

El objetivo es que la API use la MISMA sesión que la web (sin tokens de autenticación aparte): quien inició sesión en el navegador queda reconocido en la API. La lectura del catálogo sigue pública, la administración del catálogo y de las órdenes es solo para ADMIN, y un CLIENT solo ve y edita lo suyo. Crear una orden queda abierto también a invitados (igual que el checkout de la web), pero nadie puede crearla a nombre de una cuenta que no es la suya. La API responde en JSON (nunca redirige al login), con un formato único de errores, y exige token CSRF en toda escritura, también la de los invitados.

**No se puede desplegar a internet antes de cerrar esta spec** (constitución, deuda conocida).

Principios que se mantienen de la spec 002: cerrado por defecto, permisos decididos en un solo lugar, CSRF en toda escritura con sesión, textos nuevos en español neutro.

Esta spec no es la 003 (listado de pedidos): aquí solo se decide quién puede usar los endpoints de órdenes que ya existen; no se agregan pantallas ni endpoints nuevos de pedidos. El único endpoint nuevo es la lectura del token CSRF (RF-24).

## Usuarios

- **Invitado**: sin sesión iniciada. Puede ser un navegador sin cuenta o un script.
- **Cliente (CLIENT)**: tiene cuenta e inició sesión.
- **Administración (ADMIN)**: inició sesión y gestiona catálogo, órdenes y clientes.
- **Consumidor sin navegador**: herramienta o script que usa la API. Como CLIENT o ADMIN sigue este orden: 1) pide el token (RF-24), 2) inicia sesión por el formulario de la web mandando ese token y la misma cookie de sesión, 3) pide un token nuevo (RF-25) y 4) escribe mandando ese token. Como invitado solo hace los pasos 1 y 4: obtiene la sesión y el token con la lectura de RF-24 y manda el token en cada escritura.

## Historias de usuario

- HU-1. Como visitante, quiero ver el catálogo por la API sin iniciar sesión, para que scripts y herramientas sin navegador puedan mostrarlo (otra página web no puede leer el token ni usar la sesión de la persona desde su navegador, porque no se habilita CORS).
- HU-2. Como administración, quiero que solo yo pueda crear, cambiar o borrar productos, tipos y cajas y cambiar el estado de las órdenes, para que nadie arruine el catálogo ni los pedidos.
- HU-3. Como cliente, quiero ver y editar mis datos y ver mis órdenes por la API, y que no pueda hacerlo con los de otra persona, para proteger mi privacidad.
- HU-4. Como responsable de la pastelería, quiero que nadie sin sesión pueda listar clientes ni ver o borrar órdenes, para no exponer datos personales.
- HU-5. Como persona que usa la API, quiero respuestas de error claras y siempre en el mismo formato JSON (401, 403, 404, 405, 415, 400, 409 y 500), para entender qué pasó sin recibir páginas HTML.
- HU-6. Como persona con sesión abierta en el navegador, quiero que otra página no pueda enviar cambios a la API en mi nombre, para no sufrir acciones que no pedí.
- HU-7. Como responsable de la pastelería, quiero que una ruta nueva de la API quede cerrada por defecto, para que no se abra por olvido.
- HU-8. Como visitante sin cuenta o script sin navegador, quiero crear una orden por la API sin iniciar sesión, igual que en el checkout de la web, para comprar sin registrarme.
- HU-9. Como persona que usa la API desde un script, quiero poder obtener el token CSRF y la sesión por la API, para poder escribir sin un navegador.

## Definiciones

- **API**: las rutas bajo `/api/pasteleria/`.
- **Catálogo**: productos, tipos de producto y cajas.
- **Lectura**: petición que no modifica datos (consulta).
- **Escritura**: alta, cambio o baja (POST, PUT, PATCH, DELETE).
- **Escritura pública**: escritura que puede hacer un invitado: crear un cliente (RF-9) y crear una orden (RF-8). Exige token CSRF como cualquier otra (RF-22).
- **Orden de invitado**: orden creada sin sesión; no queda asociada a ningún cliente.
- **Recurso propio**: el cliente cuyo id es el de la sesión; las órdenes asociadas a ese cliente; y la orden que lo tiene como cliente. Las órdenes de invitado (sin cliente asociado) no son de ningún CLIENT.
- **Recurso ajeno**: cualquier otro cliente u orden, o una orden sin cliente.
- **Formato único de error**: cuerpo JSON con estos campos: `status` (número del estado HTTP), `error` (nombre estándar del estado HTTP, por ejemplo "Bad Request", "Forbidden", "Conflict"), `message` (texto en español para quien usa la API; si hay varios mensajes de validación, van concatenados en este campo) y `path` (la ruta pedida, sin query string). Sin detalles internos (nada de trazas, nombres de clases ni de tablas).
- **Token CSRF**: igual que en la spec 002; en la API se manda en un encabezado de la petición.
- **Sesión vencida**: pasadas 2 horas sin actividad (RF-30 (002)), la persona vuelve a ser invitada.
- **Rol nulo**: persona autenticada cuyos datos no traen rol (dato inconsistente).
- **Ruta propia**: la del cliente por id (ver y editar un cliente) y la de órdenes por cliente.

## Requisitos funcionales

### Quién accede a qué
- RF-1: EL SISTEMA permite a cualquier persona, con o sin sesión, hacer lecturas del catálogo: productos (todos, por id, por tipo y por rango de precio), tipos de producto (todos y por id) y cajas (todas, por id, por tipo y por tamaño).
- RF-2: EL SISTEMA permite solo a un ADMIN las escrituras del catálogo: alta, cambio y baja de productos, tipos de producto y cajas.
- RF-3: EL SISTEMA permite solo a un ADMIN, sobre las órdenes: listar todas (la lista general), ver cualquiera por id, borrar, cambiar el estado y consultar las de cualquier cliente. Un CLIENT que llama a la lista general recibe 403 (RF-15), no una lista filtrada.
- RF-4: EL SISTEMA permite solo a un ADMIN listar todos los clientes y borrar un cliente. Un ADMIN también puede ver y editar los datos de cualquier cliente. Un CLIENT no puede borrar ningún cliente, ni siquiera el suyo: recibe 403 (RF-15).
- RF-5: MIENTRAS la persona esté autenticada como CLIENT, EL SISTEMA le permite ver y editar solo los datos de su propio cliente.
- RF-6: MIENTRAS la persona esté autenticada como CLIENT, EL SISTEMA le permite listar solo las órdenes de su propio cliente, y solo a través de la ruta de órdenes por cliente con su propio id (nunca con la lista general, RF-3).
- RF-7: MIENTRAS la persona esté autenticada como CLIENT, EL SISTEMA le permite ver una orden por id solo si es suya.
- RF-8: CUANDO cualquier persona (invitado, CLIENT o ADMIN) crea una orden por la API, EL SISTEMA la crea según quién es y qué cliente indica el pedido:
  - Invitado sin cliente indicado: se crea una orden de invitado, sin cliente asociado, igual que en el checkout de la web.
  - Invitado que indica cualquier cliente: 403 (RF-15), sin crear nada. Un invitado no puede crear órdenes a nombre de una cuenta, exista o no.
  - CLIENT sin cliente indicado: la orden queda a su nombre.
  - CLIENT que indica su propio cliente: la orden queda a su nombre.
  - CLIENT que indica otro cliente: 403 (RF-15), sin crear nada, exista o no ese cliente.
  - ADMIN sin cliente indicado: la orden queda a su nombre.
  - ADMIN que indica un cliente existente: la orden queda a nombre de ese cliente. Si el cliente no existe, 404 (RF-18).
  - Si la petición no trae token CSRF válido, antes de lo anterior aplica RF-23 (RF-21).
- RF-9: CUANDO cualquier persona crea un cliente por la API (un invitado, o también alguien que ya inició sesión), EL SISTEMA lo registra siempre con rol CLIENT, aunque el pedido indique otro rol. Esto sigue la regla de registro público de la constitución.
- RF-10: EL SISTEMA no permite cambiar el rol de un cliente a través de la API de clientes (ni un CLIENT sobre sí mismo ni un ADMIN): un cambio con otro rol se ignora y el rol queda como estaba.
- RF-11: EL SISTEMA mantiene como hoy el comportamiento del carrito de la API (público, con token CSRF) y la regla de acceso de la API de administración (solo ADMIN, con token CSRF). Cambian únicamente: el trato al invitado (recibe 401 en JSON, formato único, RF-14, en lugar de 403 sin cuerpo), el formato de sus errores (formato único, RF-20) y los estados de RF-18, RF-31 y RF-32; nada más.
- RF-12: EL SISTEMA exige autenticación a toda ruta de la API que no esté listada en RF-1, RF-8 (crear orden), RF-9, RF-11 (carrito) y RF-24, y los permisos de la API se deciden en el mismo único lugar que los de la web. La ruta del token (RF-24) es pública y está exenta de CSRF (es una lectura). Una ruta nueva no listada queda cerrada hasta que se liste a propósito. Las peticiones OPTIONS (incluido el preflight) no tienen trato especial: caen en "cerrado por defecto" como cualquier otra.
- RF-13: SI una persona autenticada tiene rol nulo, ENTONCES EL SISTEMA no le da acceso a las rutas propias (cliente por id, órdenes por cliente) ni a nada que exija ADMIN o CLIENT, y le responde 403 con el mensaje de RF-15, porque esas rutas exigen explícitamente rol CLIENT o ADMIN. Puede usar lo público (incluida la creación de una orden sin cliente indicado, como un invitado; si indica un cliente, 403 por RF-8).

### Datos y errores de estado (clientes, órdenes, borrados y errores generales)
- RF-28: CUANDO un CLIENT (sobre sí mismo) o un ADMIN (sobre cualquier cliente) edita un cliente por la API, EL SISTEMA aplica el cambio como un PUT completo:
  - Nunca cambia la contraseña: queda la que hay, aunque el pedido traiga una (cambiarla será otra spec). Tampoco valida la contraseña que venga en el pedido.
  - Si faltan campos obligatorios (los mismos que exige el registro, salvo la contraseña), responde 400 en el formato único y no cambia ningún dato (no pisa lo que había).
  - Si el email ya lo usa OTRA cuenta, responde 409 con el mensaje "Ya existe una cuenta con ese email" (es el mensaje actual del registro). Mandar el email propio sin cambios NO es 409. Si el pedido cumple a la vez el 400 y el 409, gana el 400 (orden de RF-21). Ese 409 permite saber si un email existe (el registro público ya lo permite hoy; riesgo aceptado).
  - El rol se rige por RF-10.
  - Cambio de comportamiento: hoy el PUT de cliente valida y puede cambiar la contraseña; con esta spec deja de hacer ambas cosas.
- RF-29: CUANDO se crea una orden por la API, EL SISTEMA responde 404 con el mensaje "No se encontró el recurso pedido." si alguna línea indica un producto que no existe, y 400 en el formato único (con el motivo en `message`) si los datos son inválidos (líneas vacías, cantidad menor o igual a 0, etc.); en ambos casos no crea nada. Hoy estos casos terminan en 500. Los mensajes de datos de orden inválidos se redactan en español (hoy están en inglés; RNF-1). La regla de identidad de RF-8 (qué cliente puede indicar cada rol) no cambia el comportamiento del checkout de la web.
  - Nota para el plan: RF-21 exige 404 (producto inexistente) antes que 400 (validación de datos), y hoy la validación de las líneas es un paso aparte; el plan debe fijar ese orden.
- RF-30: CUANDO un ADMIN consulta las órdenes de un cliente que no existe, EL SISTEMA responde 404 (RF-18) en lugar del 200 con lista vacía de hoy. La lista general de órdenes vacía sigue respondiendo 200 con `[]`, y la lista de clientes vacía sigue respondiendo 404 como hoy (ahora en el formato único).
- RF-31: SI se borra un cliente con órdenes, o un producto, tipo de producto o caja que está referenciado, ENTONCES EL SISTEMA responde 409 en el formato único con el mensaje "No se puede borrar porque tiene datos asociados." y no borra nada, en lugar del 500 de hoy. "Referenciado" significa: un producto que está en líneas de órdenes o en cajas; un tipo de producto que tienen productos; una caja que está en órdenes.
- RF-32: EL SISTEMA responde en el formato único, sin detalles internos, a estos errores:
  - 405 (método HTTP no soportado en una ruta que existe): "Método no permitido para esta ruta."
  - 415 (tipo de contenido no soportado): "Tipo de contenido no soportado."
  - 400 por JSON mal formado: "La petición no tiene un formato válido."
  - 400 por id no numérico: "El identificador no es válido."
  - 400 por valor inválido de estado de orden: "El estado indicado no es válido."
  - 400 porque algún otro dato de la petición no es válido: un parámetro de consulta ausente o no convertible (por ejemplo un precio que no es un número) o un valor inválido de tipo o tamaño en las rutas de cajas por tipo y por tamaño: "Algún dato de la petición no es válido."
  - 400 en la API de administración de productos: imagen que no es JPG o PNG, "La imagen debe ser JPG o PNG."; imagen que no se pudo guardar, "No se pudo guardar la imagen."; datos de producto inválidos, "Los datos del producto no son válidos."
  - 400 en el carrito cuando la petición del carrito no es válida: "La petición del carrito no es válida."
  - 500 por cualquier error inesperado: "Ocurrió un error inesperado. Inténtalo de nuevo más tarde."
  - Ninguno de estos casos responde 500 (salvo el inesperado de verdad).

### Errores de la API
- RF-14: SI un invitado (o alguien con la sesión vencida) pide una ruta de la API que exige autenticación (incluida la API de administración), ENTONCES EL SISTEMA responde 401 en JSON, en el formato único, con el mensaje "Inicia sesión para continuar.", sin redirigir al formulario de inicio de sesión.
- RF-15: SI una persona (autenticada o, en los casos de RF-8, invitada) pide algo para lo que su rol o su identidad no alcanza (por ejemplo, un CLIENT que escribe en el catálogo o lista todos los clientes, o un invitado que crea una orden a nombre de un cliente), ENTONCES EL SISTEMA responde 403 en JSON, en el formato único, con el mensaje "No tienes permiso para realizar esta acción.", sin ejecutar nada y sin cerrarle la sesión.
- RF-16: SI un CLIENT pide, edita o lista por id de cliente un cliente distinto del suyo (la ruta de cliente por id, su edición, y la lista de órdenes por cliente), ENTONCES EL SISTEMA responde 403 con el mensaje de RF-15, exista o no ese cliente. Si el pedido de crear una orden indica otro cliente, aplica RF-8. El 403 nunca revela si el cliente existe. En las escrituras, este 403 se evalúa después del CSRF (RF-21): sin token válido, la respuesta es el 403 de RF-23 (mensaje distinto, que tampoco revela si el cliente existe).
- RF-17: SI un CLIENT pide una orden por id que no es suya, ENTONCES EL SISTEMA responde igual que si no existiera: 404 con el mensaje de RF-18 (no se revela si la orden existe).
- RF-18: SI se pide, edita, borra o se cambia el estado de un recurso por un id que no existe (y la persona tiene permiso para esa operación), ENTONCES EL SISTEMA responde 404 en JSON, en el formato único, con el mensaje "No se encontró el recurso pedido." Esto reemplaza al error inesperado (500) de hoy en los cambios (PUT), en los borrados y en las consultas por id. Incluye a un ADMIN que crea una orden a nombre de un cliente que no existe (RF-8), un producto inexistente en una línea de una orden (RF-29) y un ADMIN que consulta las órdenes de un cliente que no existe (RF-30).
- RF-19: SI llega una petición de la API a una ruta que no existe, es decir, que no cae bajo ningún patrón listado en RF-1 a RF-11 (si cae bajo un patrón con regla de rol, por ejemplo un POST de un CLIENT a una ruta de escritura de catálogo, prevalece RF-21: 403 por rol), ENTONCES EL SISTEMA responde 401 al invitado (RF-12, cerrado por defecto) y, a la persona autenticada, 404 en JSON, formato único. Para una escritura (por ejemplo un POST) de una persona autenticada, sin token CSRF válido responde antes 403 por CSRF (como hoy, RF-23) y con token válido 404.
- RF-20: EL SISTEMA responde con el formato único de error todos los errores de la API de este alcance (401, 403 por rol, por recurso ajeno o por CSRF, 404, 405, 415, 400, 409 y 500, estos últimos según RF-28 a RF-32), incluida la API de administración y el carrito. Los errores 400 (datos de cliente inválidos) y 409 (email duplicado) que ya existen conservan su estado y su mensaje y pasan al mismo formato: cambia solo el cuerpo.
- RF-21: CUANDO una petición cumple varios motivos de rechazo, EL SISTEMA aplica este orden y responde solo el primero que corresponda:
  1. 401 (sin sesión en ruta protegida).
  2. 403 por rol (incluido el rol nulo, RF-13).
  3. 403 por CSRF (RF-23), también en las escrituras públicas.
  4. 405 (método no soportado en esa ruta) y 415 (tipo de contenido no soportado).
  5. 400 por petición que no se puede interpretar: id no numérico, valor inválido de estado de orden, JSON mal formado, parámetro de consulta ausente o no convertible y valor inválido de tipo o tamaño de caja (RF-32). Va antes de lo ajeno porque sin interpretar la petición no se sabe a qué cliente se refiere.
  6. 403 por cliente o recurso ajeno (incluido el invitado o el CLIENT que indica otro cliente al crear una orden, RF-8, RF-16).
  7. 404 por id inexistente (incluidos la orden ajena de un CLIENT, el cliente indicado inexistente, el cliente inexistente en la consulta de órdenes de un ADMIN y el producto inexistente en una línea).
  8. Validaciones de datos (400: datos de cliente, de orden, de producto e imagen, carrito) y después conflictos (409: email duplicado, borrado con datos asociados); si se cumplen ambos, gana el 400.
  El 500 inesperado (RF-32) no tiene lugar en el orden: es lo que responde el sistema si falla algo no previsto.

### CSRF en la API
- RF-22: EL SISTEMA exige un token CSRF válido en toda escritura de la API (POST, PUT, PATCH, DELETE), incluidas las escrituras públicas (crear un cliente y crear una orden, también para invitados), además de lo que ya exigen la API de administración y el carrito. Las lecturas nunca lo exigen, incluida la de RF-24. Deja de regir la exención de la API de la spec 002 (RF-27 (002)).
- RF-23: SI una escritura de la API llega sin token CSRF o con uno inválido a una ruta a la que la persona sí puede acceder por rol (incluidas las escrituras públicas, también de un invitado), ENTONCES EL SISTEMA responde 403 en JSON, formato único, con el mensaje "Tu sesión venció o la petición ya no es válida. Vuelve a intentarlo.", sin ejecutar la acción y sin cambiar datos. Si la persona no puede acceder a la ruta, gana RF-14 (invitado en ruta protegida) o RF-15 (rol). Este 403 gana también sobre el 403 por cliente ajeno (RF-21).
- RF-24: EL SISTEMA ofrece una lectura pública de la API, disponible para invitados y para personas con sesión de cualquier rol, que entrega el token CSRF vigente de la sesión y el nombre del encabezado donde mandarlo. Cumple lo siguiente:
  - La respuesta es un JSON con solo dos campos: `token` (el valor del token) y `headerName` (el nombre del encabezado). No incluye ningún dato de la persona, de su rol ni de otros recursos.
  - El valor entregado sirve como token en el encabezado indicado: el sistema lo acepta en la escritura siguiente de esa sesión. El valor puede ser distinto en cada lectura (el token se entrega enmascarado, como ya lo hace la web); no se promete un valor estable y todo valor entregado dentro de la sesión vigente es aceptado.
  - Si la persona no tiene sesión (invitado), la lectura le crea una y se la entrega en la cookie de sesión, de modo que el token quede asociado a esa sesión y pueda usarse en su próxima escritura.
  - Un GET siempre responde con éxito (nunca 401 ni 403); otros métodos sobre esa ruta dan 405, o 403 por CSRF, según el orden de RF-21. El token solo viaja en el cuerpo de la respuesta, nunca en la URL.
  - La respuesta lleva la cabecera de no almacenar en caché (`Cache-Control: no-store`).
  - No se habilita CORS: una página de otro origen no puede leer la respuesta desde el navegador de la persona.
- RF-25: CUANDO la sesión se renueva o se invalida (inicio o cierre de sesión), EL SISTEMA no acepta ningún token obtenido antes de ese momento (igual que RF-20 (002)). Quien lo usa debe pedir uno nuevo con la lectura de RF-24; por eso un script sin navegador pide el token, inicia sesión con él y la misma cookie, y pide un token nuevo antes de escribir.

### Misma sesión
- RF-26: EL SISTEMA reconoce en la API a la misma persona y el mismo rol que en la web, con la misma cookie de sesión y sin ningún otro mecanismo de autenticación. Iniciar y cerrar sesión se hace solo por la web (formulario y cierre de sesión de la spec 002).
- RF-27: EL SISTEMA no cambia el comportamiento de la web: las pantallas, redirecciones y mensajes de la spec 002 siguen igual, el checkout de la web sigue igual y el uso del carrito desde el navegador no se rompe.

### Requisitos de la spec 002 que esta spec reemplaza
- RF-27 (002): la API de clientes, órdenes y catálogo queda de nuevo bajo permisos y CSRF según esta spec; deja de ser "como estaba".
- La parte de RF-28 (002) sobre la respuesta sin cuerpo (403 vacío al invitado en la API de administración): ahora el invitado recibe 401 en JSON con cuerpo (RF-11, RF-14).
- RF-6 (002), en lo que respecta a la API: la redirección al formulario de inicio de sesión pasa a 401 en JSON (RF-14). Para la web sigue igual.
- La página HTML de 403 de la web (spec 002): en la API pasa a 403 en JSON, formato único (RF-15). La web conserva su página.
- Siguen vigentes: RF-30 (002) (sesión vence tras 2 horas sin actividad) y RF-20 (002), que se reafirma en RF-25 para el token CSRF.

## Requisitos no funcionales

- RNF-1: Los mensajes nuevos que ve quien usa la API están en español neutro ("Inicia", "Vuelve", "tienes"). Los campos del formato único están en inglés (`status`, `error`, `message`, `path`), igual que el código (constitución, principio 10).
- RNF-2: Ningún cuerpo de error ni de respuesta de la API expone contraseñas, trazas, nombres internos ni datos de otro cliente. En las respuestas que devuelven un cliente, `passwordDTO` viene null (como hoy). La respuesta de RF-24 solo contiene el token y el nombre del encabezado.
- RNF-3: Para un CLIENT, pedir un cliente ajeno que existe y uno que no existe se ve idéntico (mismo estado y mismo cuerpo); lo mismo para una orden ajena y una inexistente. Lo mismo vale para el CLIENT o el invitado que indica al crear una orden un cliente ajeno que existe o uno que no existe (403 idéntico).
- RNF-4: El token CSRF no aparece en URLs ni en los logs. Se verifica a mano.
- RNF-5: La suite de tests completa sigue en verde y hay al menos un test que demuestra cada RF y cada RNF verificable automáticamente; el resto se verifica a mano.

## Casos límite

- Invitado pide el listado de clientes o una orden: 401 JSON, no una página de login (RF-14).
- Invitado pide una ruta de la API de administración: 401 JSON, ya no 403 sin cuerpo (RF-11, RF-14).
- Invitado pide el catálogo por la API: respuesta normal (RF-1).
- CLIENT autenticado pide el listado de todos los clientes: 403 (RF-4, RF-15).
- CLIENT pide la lista general de órdenes: 403, no una lista filtrada; sus órdenes las lee por órdenes por cliente con su propio id (RF-3, RF-6).
- CLIENT intenta borrar su propio cliente: 403 (RF-4, RF-15).
- CLIENT pide `client/{su id}`: ve sus datos; pide `client/{id ajeno}`: 403 aunque el id no exista (RF-5, RF-16, RNF-3).
- CLIENT edita `client/{id ajeno}` con token: 403 de permiso (RF-15); sin token: 403 de CSRF (RF-23). Son mensajes distintos y ninguno revela si el cliente existe (RF-16, RF-21).
- CLIENT pide las órdenes de otro cliente por id de cliente: 403 (RF-16).
- CLIENT pide una orden ajena o inexistente por id de orden: 404 idéntico (RF-17, RNF-3).
- CLIENT pide una orden hecha como invitado (sin cliente): 404 (RF-17).
- ADMIN pide un cliente, una orden o un producto con id inexistente: 404 (RF-18).
- ADMIN cambia (PUT) un producto, tipo, caja o cliente con id inexistente: 404, no 500 (RF-18).
- ADMIN cambia el estado de una orden inexistente: 404 (RF-18).
- ADMIN pide las órdenes de un cliente inexistente: 404 (hoy 200 con lista vacía) (RF-30). Con un cliente existente sin órdenes: lista vacía como hoy.
- Lista general de órdenes vacía: 200 `[]` (sin cambios). Lista de clientes vacía: 404 como hoy, con el formato único (RF-30, RF-20).
- CLIENT o ADMIN edita un cliente con PUT sin campos obligatorios: 400, no se pisa ningún dato (RF-28).
- PUT de cliente que trae una contraseña: se ignora, la contraseña queda como estaba, y no se valida la que venga en el pedido (RF-28).
- PUT de cliente con el email de otra cuenta: 409 "Ya existe una cuenta con ese email" (RF-28). Con su propio email sin cambios: se guarda normal, no es 409. Con email de otra cuenta y a la vez campos obligatorios faltantes: 400 (RF-21).
- Un CLIENT hace POST a una ruta de escritura de catálogo (que existe): 403 por rol, no 404 (RF-19, RF-21).
- Petición con parámetro de consulta no convertible (precio que no es número) o ausente, o tipo o tamaño de caja inválido: 400 "Algún dato de la petición no es válido." (RF-32).
- ADMIN sube una imagen que no es JPG o PNG, o la imagen no se puede guardar, o los datos del producto son inválidos: 400 con el mensaje de RF-32 en el formato único, no 500. Petición inválida al carrito: 400 con el mensaje de RF-32 (RF-32).
- GET al token siempre funciona; un DELETE al mismo endpoint: 405 (o 403 por CSRF si falta el token) (RF-24, RF-21).
- PUT de cliente que cambia nombre o email de la persona con sesión abierta: el dato de la sesión puede quedar desactualizado hasta volver a iniciar sesión (fuera de alcance).
- Invitado con token válido crea una orden sin indicar cliente: se crea una orden de invitado (RF-8).
- Invitado crea una orden sin token CSRF: 403 por CSRF, no 401 (ruta pública, RF-22, RF-23).
- Invitado crea una orden indicando un cliente (exista o no): con token, 403 de permiso con el mensaje de RF-15 y sin crear nada; sin token, 403 de CSRF con el mensaje de RF-23 (RF-21). Ambos mensajes son distintos, ninguno revela si el cliente existe y no se crea nada (RF-8, RNF-3).
- CLIENT crea una orden sin indicar cliente o indicando el suyo: queda a su nombre (RF-8).
- CLIENT crea una orden con `clientId` de otro (exista o no): con token, 403 de permiso; sin token, 403 de CSRF; no se crea nada (RF-8, RF-21).
- ADMIN crea una orden indicando un cliente existente: queda a nombre de ese cliente; indicando uno inexistente: 404; sin indicar cliente: queda a su nombre (RF-8, RF-18).
- Crear una orden con un producto inexistente en una línea: 404 y no se crea nada; con líneas vacías o cantidad menor o igual a 0: 400 en el formato único (RF-29).
- Crear una orden en el checkout de la web: sin cambios (RF-27, RF-29).
- Persona con rol nulo crea una orden sin indicar cliente: se trata como invitado y se crea una orden de invitado; si indica un cliente, 403 (RF-8, RF-13).
- Persona con rol nulo pide `client/{id}` u órdenes por cliente (aunque sea el id de su sesión): 403 (RF-13).
- Persona que crea un cliente enviando rol ADMIN: se crea como CLIENT, también si ya tenía sesión iniciada (RF-9).
- CLIENT edita su cliente enviando rol ADMIN: se ignora, sigue siendo CLIENT (RF-10).
- ADMIN edita un cliente enviando otro rol: se ignora (RF-10).
- Borrar un cliente con órdenes, un producto en líneas de órdenes o en cajas, un tipo con productos o una caja en órdenes: 409 con el mensaje de RF-31, no 500; no se borra nada.
- Escritura en la API sin token con sesión de ADMIN: 403 con el mensaje de RF-23, nada cambia (RF-22, RF-23).
- Escritura sin token de un invitado en una ruta protegida: 401, no 403 por CSRF (RF-21).
- Escritura sin token de un invitado en una escritura pública (crear cliente u orden): 403 por CSRF (RF-22, RF-23).
- Persona autenticada hace POST a una ruta inexistente: sin token, 403 por CSRF; con token, 404; invitado: 401 (RF-19).
- Invitado pide el token (RF-24) y lo usa en su siguiente escritura pública con la misma cookie: funciona. Si manda el token sin la cookie de sesión: 403 por CSRF (RF-23, RF-24).
- Invitado pide el token varias veces en la misma sesión: puede recibir valores distintos y todos sirven en la cabecera de su próxima escritura (RF-24). Cada lectura sin cookie crea una sesión nueva (riesgo aceptado).
- Persona con sesión (CLIENT o ADMIN) pide el token (RF-24): recibe solo `token` y `headerName`, sin datos propios (RF-24, RNF-2).
- Una página de otro origen intenta leer el token desde el navegador: la respuesta no trae permisos CORS y la lectura se bloquea (RF-24).
- Sesión vencida: lecturas públicas y RF-24 funcionan; rutas protegidas dan 401; escrituras públicas dan 403 por token inválido hasta que se pida un token nuevo (RF-14, RF-23, RF-24).
- Persona con rol nulo: lecturas públicas bien; lo que exige ADMIN o CLIENT, 403 (RF-13).
- Dos pestañas, una cierra sesión: la otra recibe 403 por token inválido en su próxima escritura (RF-25).
- Consumidor sin navegador: pide el token (RF-24), inicia sesión por el formulario de la web con ese token y la misma cookie, pide un token nuevo y lo manda en cada escritura; sin él, 403 (RF-22, RF-23, RF-25). Como invitado solo pide el token y escribe.
- Método no soportado en una ruta que existe (por ejemplo DELETE sobre una ruta solo de lectura): 405 en el formato único, después de 401 y de CSRF (RF-21, RF-32).
- Tipo de contenido no soportado: 415. JSON mal formado: 400. Id no numérico: 400. Estado de orden inválido: 400. Otro dato de petición inválido: 400. Todos en el formato único y sin detalles internos (RF-32).
- Fallo inesperado: 500 en el formato único, sin traza ni nombres internos (RF-32).
- Petición OPTIONS (incluido el preflight): sin trato especial, cerrado por defecto; sin CORS (RF-12, RF-24).
- Ruta nueva de la API sin listar: 401 al invitado (RF-12).
- Rutas del carrito: sin cambios; rutas de administración: misma regla de acceso, el invitado ahora recibe 401 JSON (RF-11).
- Errores de validación y de email duplicado al crear o editar clientes: mismo estado y mensaje de hoy, nuevo formato; los mensajes de validación van concatenados en `message` (RF-20).

## Fuera de alcance

- JWT u otro mecanismo de autenticación por token: solo si aparece una app móvil.
- CORS: no se habilita; otra web no puede usar la API desde el navegador de la persona.
- Limitar frecuencia o tamaño de peticiones (rate limiting): queda para otra spec (ver riesgos conocidos más abajo).
- Auditoría o registro de quién hizo qué.
- Producción y escalado: sesión compartida, migraciones, perfil `prod` sin cuenta de desarrollo, imágenes compartidas, `ClientDTO` serializable (spec 005).
- Listado de pedidos y pantallas de "mis pedidos" (spec 003).
- Que un CLIENT borre su propia cuenta (borrar mi cuenta será otra spec).
- Cambiar la contraseña por la API: el PUT de cliente nunca la cambia (RF-28); será otra spec.
- Refrescar los datos de la sesión abierta tras editar nombre o email (el principal de la sesión puede quedar desactualizado).
- Qué pasa con la sesión abierta de un cliente que fue borrado, y borrarse a sí mismo o borrar al único ADMIN: riesgo conocido, sin resolver aquí.
- Asociar órdenes de invitado a una cuenta.
- Endpoints nuevos de inicio de sesión por JSON: el inicio y cierre de sesión siguen siendo los de la web.
- Paginación, filtros nuevos o cambios en lo que devuelve cada endpoint, salvo los cambios de estado de RF-28 a RF-32 (el único endpoint nuevo es el de RF-24).
- Un esquema de errores para toda la web (la web mantiene sus páginas de error de la spec 002).
- Que un cambio de rol se refleje en sesiones abiertas (igual que la spec 002).
- Decidir si el listado de clientes vacío debería ser 200 en lugar de 404: sigue 404 como hoy.
- Cambiar el rol de un cliente por la API (ni el ADMIN): queda fuera por RF-10.
- Agregar validación nueva de nombre o precio de producto: solo se cubre el fallo de datos que ya existe (por ejemplo un precio que no es número, RF-32).
- Cambiar la forma en que se entrega el token CSRF (por ejemplo a un valor plano y estable): se mantiene el token enmascarado que ya usa la web.

### Riesgos conocidos aceptados

- **Órdenes falsas sin sesión**: como un invitado puede crear órdenes por la API (RF-8), cualquiera con el token CSRF (que se obtiene sin cuenta, RF-24) puede llenar la base con órdenes falsas. Además, cada lectura de RF-24 sin cookie crea una sesión, lo que suma al mismo riesgo (sesiones y órdenes basura). El token CSRF protege contra páginas ajenas, no contra un script que lo pide por su cuenta. La mitigación (limitar por frecuencia, rate limiting) queda para otra spec. El usuario aceptó este riesgo conscientemente. Debe quedar anotado en `MEMORY.md` y en la deuda de la constitución.
- **Existencia de emails**: el 409 de RF-28 (y el del registro público, que ya existe hoy) permite saber si un email tiene cuenta.
- **Sesión de un cliente borrado**: la sesión abierta de un cliente borrado y el borrarse a sí mismo o borrar al único ADMIN quedan sin resolver (fuera de alcance).

## Criterios de finalización

- Cada RF y cada RNF verificable automáticamente tiene al menos un test que lo demuestra, y la suite completa está en verde (RNF-5).
- Los tests existentes de la API (por ejemplo los de clientes) siguen funcionando adaptados: los que escriben mandan token CSRF; los que usan endpoints de ADMIN o de clientes actúan como la persona que corresponde (ADMIN, CLIENT, invitado); los que cubren el contrato de errores 400 y 409 comprueban el nuevo formato (RF-20).
- Hay tests de matriz por cada recurso (cliente, orden, producto, tipo, caja): invitado, CLIENT propio, CLIENT ajeno, ADMIN, con y sin token en escrituras, y el orden de rechazos de RF-21 (por ejemplo, invitado o CLIENT que apunta a un cliente ajeno: sin token 403 de CSRF, con token 403 de permiso).
- Hay tests de la creación de órdenes para cada combinación de RF-8 (invitado, CLIENT y ADMIN, con y sin cliente indicado, propio, ajeno e inexistente), de que sin token da 403 por CSRF también para el invitado, y de RF-29 (producto inexistente 404, datos inválidos 400) con el checkout de la web sin cambios.
- Un test demuestra el PUT de cliente (RF-28): la contraseña no cambia, faltan campos obligatorios da 400 sin pisar datos, y el email de otra cuenta da 409; para CLIENT sobre sí mismo y para ADMIN.
- Tests demuestran RF-30 (órdenes de cliente inexistente 404, listas vacías como hoy), RF-31 (borrado con dependencias 409) y RF-32 (405, 415, 400 de JSON mal formado, de id no numérico y de estado inválido, parámetro de consulta inválido, valor inválido de tipo o tamaño de caja, errores de imagen y de datos de producto, errores del carrito, y 500, todos sin detalles internos y ninguno en 500 salvo el inesperado). Un test demuestra que RF-19 no tapa el 403 por rol (POST de un CLIENT a una ruta de escritura de catálogo) y que el PUT de cliente con su propio email no da 409.
- Un test demuestra que un CLIENT recibe 403 en la lista general de órdenes y que una persona con rol nulo recibe 403 en las rutas propias (RF-3, RF-13).
- Un test demuestra la lectura de RF-24: la sirve a un invitado y a una persona con sesión, devuelve solo `token` y `headerName`, trae la cabecera de no almacenar en caché y no trae permisos CORS, el token obtenido es aceptado en la cabecera indicada para una escritura pública (aunque dos lecturas den valores distintos, ambos sirven), y un token obtenido antes de iniciar o cerrar sesión ya no sirve después (RF-25).
- Un test con una ruta de prueba no listada demuestra que queda protegida por defecto (RF-12); otro, que no hay redirección al login en la API, ni siquiera en la API de administración (RF-11, RF-14).
- Un test demuestra que los ids ajenos y los inexistentes son indistinguibles para un CLIENT (RNF-3), incluido el cliente indicado al crear una orden.
- Un test demuestra que el rol no se puede cambiar ni elevar por la API (RF-9, RF-10), y que `passwordDTO` viene null en las respuestas que devuelven un cliente (RNF-2).
- Manual: la web (catálogo, carrito, checkout, panel de administración) sigue igual (RF-27).
- Manual: con una herramienta externa se pide el token (RF-24), se inicia sesión con ese token y la misma cookie, se pide un token nuevo y se hace una escritura como ADMIN; sin token da 403. También, sin iniciar sesión, se pide el token y se crea una orden de invitado.
- Manual: revisión de que los mensajes nuevos están en español neutro (RNF-1) y de que el log no muestra el token (RNF-4).
- La deuda de la constitución sobre la API abierta se marca como resuelta, el riesgo de órdenes falsas sin sesión queda anotado como deuda nueva y `MEMORY.md` se actualiza.

## Dudas abiertas

Ninguna. Las seis dudas del borrador fueron respondidas por el usuario y están reflejadas en los requisitos; la revisión QA posterior también quedó resuelta (orden de rechazos, PUT de cliente y los demás ajustes).
