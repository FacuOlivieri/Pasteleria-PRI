# Spec 002 — Seguridad de la web: inicio de sesión real, CSRF y roles
Estado: implementada

## Contexto y objetivo

Hoy la web "sabe" quién inició sesión, pero no la protege de verdad:

- El inicio de sesión guarda al cliente en la sesión, pero no renueva el identificador de sesión. Una sesión anónima que ya existía antes del login sigue siendo la misma después (riesgo de fijación de sesión).
- El cierre de sesión solo olvida al cliente: la sesión sigue viva y conserva cosas, por ejemplo el carrito.
- Ningún formulario ni petición del carrito tiene protección CSRF: una página ajena puede hacer que el navegador de un cliente (o del admin) envíe acciones sin que lo sepa.
- La protección del panel de administración existe, pero está limitada a dos prefijos de ruta. Cualquier ruta nueva queda abierta salvo que alguien se acuerde de protegerla.
- Tras iniciar sesión, la persona siempre vuelve al inicio, aunque venga del checkout o de una página protegida.

El objetivo es que la web tenga inicio y cierre de sesión reales (sesión renovada al entrar, invalidada al salir), protección CSRF en todo lo que modifica datos desde el navegador, y permisos por rol decididos en un solo lugar. Para el visitante, el sitio sigue sintiéndose igual: catálogo, carrito y checkout siguen abiertos, y comprar no obliga a crear una cuenta.

Es la segunda spec de la mejora de seguridad. La 001 protegió las contraseñas (y fija que ninguna salida del sistema las expone; esta spec no lo repite). La 003 va a proteger la API REST; la 004, a preparar producción y escalado.

Nota para el plan: esta spec requiere una dependencia nueva de seguridad. Según la constitución (principio 1), el usuario tiene que aprobarla en la fase de plan.

## Usuarios

- **Visitante (invitado)**: navega el catálogo, arma el carrito y compra sin cuenta.
- **Cliente**: tiene cuenta, inicia sesión y compra con sus datos.
- **Administración de la pastelería**: inicia sesión y gestiona productos y órdenes en el panel.

## Historias de usuario

- HU-1. Como visitante, quiero ver el catálogo, armar el carrito y comprar sin crear una cuenta, para no tener fricción al pedir.
- HU-2. Como cliente, quiero iniciar y cerrar sesión de forma segura, para que nadie más use mi sesión.
- HU-3. Como cliente, quiero que mi carrito no se pierda al iniciar sesión, y volver al checkout si inicié sesión desde ahí, para seguir comprando sin repetir pasos.
- HU-4. Como administración, quiero que solo yo pueda entrar al panel, para que nadie más modifique productos ni vea órdenes.
- HU-5. Como persona que usa el sitio (cliente o admin), quiero que otra página no pueda hacer acciones en mi nombre desde mi navegador (en la web ni en la API de administración), para no sufrir cambios que no pedí.
- HU-6. Como responsable de la pastelería, quiero que los permisos se definan en un único lugar y que lo no listado quede cerrado por defecto, para que una ruta nueva no quede abierta por olvido.

## Definiciones

- **Ruta de la web**: toda dirección del sitio bajo `/pasteleria/`, la raíz `/` (que lleva al mismo lugar que la página de inicio), más los recursos que el sitio necesita para mostrarse: archivos estáticos (estilos, scripts, imágenes del sitio), imágenes de productos subidas (`/uploads/`), la página de error (`/error`) y el ícono del sitio (`/favicon.ico`). La API REST (`/api/pasteleria/`) no es una ruta de la web. Cualquier otra dirección que no esté bajo `/pasteleria/`, bajo `/api/pasteleria/` ni sea `/` o uno de los recursos listados también se trata como ruta de la web protegida (RF-4).
- **Ruta de administración**: toda ruta de la web bajo `/pasteleria/admin/`.
- **Invitado**: quien no tiene sesión iniciada. Puede tener sesión de navegador (por ejemplo, con carrito), pero no está autenticado.
- **Autenticado**: quien inició sesión con email y contraseña correctos. Su rol es CLIENT o ADMIN.
- **Ruta protegida**: ruta de la web que exige estar autenticado (ver RF-4).
- **API de administración**: las rutas de la API REST bajo `/api/pasteleria/admin/`, que gestionan los productos desde fuera de la web (hoy solo las puede usar un ADMIN).
- **Rutas del carrito de la API**: todas las rutas de la API REST bajo `/api/pasteleria/cart`, que el navegador usa, entre otras cosas, para sumar y restar cantidades.
- **Operaciones del carrito**: agregar, quitar, vaciar, sumar y restar cantidades. Agregar, quitar y vaciar se hacen con formularios de la web; sumar y restar, con peticiones del navegador a la API del carrito.
- **Acción que modifica datos**: toda petición del navegador que no es de solo lectura (alta, cambio, baja, cierre de sesión, inicio de sesión, contacto, operaciones del carrito, checkout). El cierre de sesión es una de ellas, pero está exento de CSRF (RF-17).
- **Token CSRF**: valor secreto de la sesión que los formularios y las peticiones del carrito deben incluir; sin él, la acción se rechaza.
- **Renovar la sesión**: cambiar el identificador de la sesión al autenticarse, conservando el contenido que ya tenía (carrito), para que un identificador conocido antes del login deje de servir.
- **Origen del login**: el checkout (la única página desde la que se decide iniciar sesión y se recuerda como origen) o la ruta protegida que intentó abrir (RF-6). Solo cuenta si es una **ruta interna válida**: empieza con `/pasteleria/`, no apunta al inicio de sesión ni al cierre de sesión, no es una dirección externa ni empieza con `//`, y no contiene barras invertidas, caracteres de control ni codificaciones que escondan alguno de estos casos.
- **Página de inicio**: `/pasteleria`. Un ADMIN que la abre es llevado al panel de administración, como hoy.
- **Acceso denegado**: la persona está autenticada pero su rol no alcanza para la ruta.

## Requisitos funcionales

### Quién ve qué
- RF-1: EL SISTEMA permite a cualquier invitado acceder a: la página de inicio (tanto `/pasteleria` como `/`) y el envío del formulario de contacto, el catálogo y el detalle de producto, el carrito (ver y modificar), el checkout y su confirmación, el formulario de registro y su envío, el formulario de inicio de sesión y su envío, el cierre de sesión (ver RF-17), los archivos estáticos, las imágenes de productos, la página de error y el ícono del sitio.
- RF-2: MIENTRAS la persona esté autenticada con rol CLIENT o ADMIN, EL SISTEMA le permite acceder a las rutas del RF-1 igual que a un invitado, con las excepciones de RF-14 (el formulario de inicio de sesión) y la que ya existe hoy y se conserva: un ADMIN que abre la página de inicio es llevado al panel de administración.
- RF-3: EL SISTEMA permite acceder a las rutas de administración solo a quien está autenticado con rol ADMIN.
- RF-4: EL SISTEMA trata como protegida toda ruta de la web que no esté listada en RF-1, incluidas las que están fuera de `/pasteleria/`, salvo lo dispuesto en RF-5: exige estar autenticado y, si además es de administración, exige rol ADMIN.
- RF-5: MIENTRAS el sistema se ejecuta con el perfil de desarrollo, EL SISTEMA permite abrir y usar la consola web de la base de datos (`/h2-console`) sin iniciar sesión y sin token CSRF, como hoy. En cualquier otro perfil, la consola no existe y su ruta se trata como protegida (RF-4).

### Acceso denegado y autenticación requerida
- RF-6: SI un invitado pide una ruta protegida (de administración o no, exista o no), ENTONCES EL SISTEMA lo lleva al formulario de inicio de sesión con el mensaje "Inicia sesión para continuar.". Esto tiene prioridad sobre cualquier otro rechazo, incluido el de CSRF (RF-21). Solo se recuerda la ruta pedida si la petición era de lectura; una acción que modifica datos nunca se reenvía ni se ejecuta después de iniciar sesión.
- RF-7: CUANDO una persona se autentica con un origen del login válido (el que RF-6 recordó, o el checkout si inició sesión desde su enlace, RF-25), EL SISTEMA la lleva a ese origen. SI no hay origen, no es válido, o la persona inició sesión desde cualquier otra página, ENTONCES la lleva a la página de inicio, como hoy (un ADMIN termina en el panel por RF-2, no por una regla nueva).
- RF-8: SI una persona autenticada con rol CLIENT pide una ruta de administración, ENTONCES EL SISTEMA responde con la página de acceso denegado (estado 403) con el mensaje "No tienes permiso para acceder a esta página.", sin revelar nada del contenido pedido y sin cerrarle la sesión. Este rechazo por rol gana sobre el de CSRF (RF-21): un CLIENT que envía una acción al panel, con o sin token, recibe el acceso denegado.
- RF-9: CUANDO una persona autenticada con rol ADMIN pide una ruta de administración, EL SISTEMA le muestra el panel igual que hoy (productos con imágenes, órdenes, detalle de orden y sus acciones).
- RF-10: SI una persona autenticada pide una ruta de la web que no existe, ENTONCES EL SISTEMA muestra el error habitual de página no encontrada (404). Excepción: un CLIENT que pide una ruta inexistente bajo la administración recibe el acceso denegado de RF-8 (403), porque gana el rol.

### Inicio de sesión
- RF-11: CUANDO una persona envía su email y contraseña correctos, EL SISTEMA la autentica y renueva la sesión conservando su contenido, en particular el carrito (RF-26).
- RF-12: SI el email no existe o la contraseña no coincide, ENTONCES EL SISTEMA vuelve a mostrar el formulario de inicio de sesión con el mensaje "El email o la contraseña no son correctos.", idéntico en ambos casos, sin autenticar y sin indicar si el email existe.
- RF-13: SI se envía el inicio de sesión con email o contraseña en blanco, o con una contraseña más larga que el máximo de la spec 001, ENTONCES EL SISTEMA responde con el mismo mensaje de RF-12, sin error inesperado.
- RF-14: CUANDO una persona ya autenticada abre el formulario de inicio de sesión, o lo envía, EL SISTEMA la lleva a la página de inicio sin mostrar el formulario y, si lo envió, sin cambiar de cuenta ni procesar el envío ni evaluar el token CSRF.
- RF-15: MIENTRAS la persona esté autenticada, EL SISTEMA muestra en las vistas su nombre y, si es ADMIN, los accesos al panel, igual que hoy.

### Cierre de sesión
- RF-16: CUANDO una persona autenticada cierra sesión, EL SISTEMA invalida la sesión por completo (también el carrito), la lleva a la página de inicio como invitada con el mensaje "Cerraste sesión." (solo se muestra a quien estaba autenticado) y no vuelve a reconocerla con el identificador de sesión anterior.
- RF-17: EL SISTEMA permite cerrar sesión a cualquiera, solo mediante una acción que modifica datos, y sin exigir token CSRF: funciona siempre (pestaña vieja, sesión vencida, sin sesión) y termina en la página de inicio sin error. SI un invitado (o alguien cuya sesión venció) la envía, ENTONCES lo lleva a la página de inicio sin error y sin el mensaje "Cerraste sesión.". SI llega una petición de solo lectura a la ruta de cierre de sesión, ENTONCES no cierra la sesión y responde con el error habitual de método no permitido (405). Riesgo aceptado: un sitio ajeno puede forzar el cierre de sesión de una persona (molestia, no robo de datos).

### Protección CSRF
- RF-18: EL SISTEMA exige un token CSRF válido en toda acción que modifica datos hecha desde el navegador en la web, incluidos: inicio de sesión, registro, contacto, operaciones del carrito, checkout y todas las acciones del panel de administración. Las excepciones son el cierre de sesión (RF-17), el envío de inicio de sesión de quien ya está autenticado (RF-14) y la consola de desarrollo (RF-5).
- RF-19: EL SISTEMA incluye el token CSRF en todos los formularios de la web que modifican datos (salvo el de cierre de sesión, que no lo necesita), incluidos los formularios del carrito (agregar, quitar, vaciar), y en las peticiones del navegador a la API del carrito (sumar y restar cantidades), de modo que el uso normal del sitio no cambia.
- RF-20: CUANDO se renueva o invalida la sesión (RF-11, RF-16), EL SISTEMA no deja válido el token CSRF anterior.
- RF-21: SI una acción que modifica datos llega sin token CSRF o con uno inválido a una ruta a la que la persona sí puede acceder, ENTONCES (con las excepciones de RF-18: cierre de sesión, envío de inicio de sesión de quien ya está autenticado y consola de desarrollo) EL SISTEMA la rechaza sin ejecutarla y sin perder los datos guardados: en la web muestra una página de error 403 con el mensaje "Tu sesión venció o el formulario ya no es válido. Vuelve a intentarlo." y un enlace a la página de inicio; en una petición del carrito, ver RF-29. Si la persona no puede acceder a la ruta, gana RF-6 (invitado) o RF-8 (rol insuficiente).

### Compra como invitado y como cliente
- RF-22: CUANDO un invitado confirma el checkout con datos válidos, EL SISTEMA guarda la orden sin cliente asociado, con los datos de contacto y entrega que ingresó, envía los emails de confirmación igual que hoy y muestra la confirmación.
- RF-23: CUANDO una persona autenticada (CLIENT o ADMIN) confirma el checkout, EL SISTEMA guarda la orden asociada a su cuenta, con el formulario precargado con sus datos, igual que hoy.
- RF-24: EL SISTEMA no obliga a iniciar sesión ni a registrarse en ningún paso del checkout (RF-1 lo permite; este RF fija la intención).
- RF-25: EL SISTEMA hace que el enlace de iniciar sesión del checkout indique que el origen del login es el checkout, de modo que CUANDO la persona se autentica desde ahí, vuelve al checkout (RF-7) con el carrito intacto (RF-26). El carrito no tiene ese enlace hoy y no se agrega.
- RF-26: CUANDO una persona inicia sesión con productos en el carrito, EL SISTEMA conserva ese carrito intacto (concreta RF-11).

### La API REST durante esta spec
- RF-27: MIENTRAS no se haga la spec 003, EL SISTEMA mantiene el comportamiento de hoy de las rutas de la API REST que no son la API de administración ni las rutas del carrito de la API: siguen abiertas, sin exigir token CSRF, con las mismas respuestas.
- RF-28: EL SISTEMA mantiene la protección de hoy de la API de administración (solo ADMIN autenticado; cualquier otra persona recibe 403) y además exige token CSRF válido en sus operaciones de alta, cambio y baja; sin él, las rechaza con 403 sin ejecutarlas. Todas las rutas del carrito de la API exigen también token CSRF válido en sus operaciones que modifican datos; sin él, las rechaza con 403 sin ejecutarlas (RF-29).
- RF-29: SI una petición del navegador a la API del carrito es rechazada con 403 (token inválido o sesión vencida), ENTONCES EL SISTEMA no cambia el carrito y la página muestra un aviso visible: "No se pudo actualizar el carrito. Recarga la página e inténtalo de nuevo." El aviso reemplaza al silencio actual.

### Duración de la sesión
- RF-30: CUANDO una sesión pasa 2 horas sin actividad, EL SISTEMA la vence: la persona vuelve a ser invitada y se pierde todo lo que la sesión guardaba, incluido el carrito de los invitados. Tras el vencimiento, una petición de lectura a una ruta pública funciona como la de un invitado; una ruta protegida se resuelve según RF-6; y una acción de escritura (RF-21) en una ruta pública se rechaza por token inválido, mientras que el cierre de sesión sigue funcionando (RF-17).
### Permanente
- RF-31: EL SISTEMA aplica los permisos de RF-1 a RF-5 a cualquier ruta de la web, incluidas las que se agreguen en el futuro, sin depender de que cada ruta se proteja a mano.

## Requisitos no funcionales

- RNF-1: La cookie de sesión no es accesible desde scripts del navegador (HttpOnly) y no se envía en peticiones originadas en otros sitios salvo navegación normal (SameSite=Lax).
- RNF-2: El token CSRF no aparece en ninguna dirección (URL) ni en los logs.
- RNF-3: En la máquina de desarrollo, iniciar sesión sigue tardando menos de 1 segundo (RNF-3 de la spec 001).
- RNF-4: Los textos nuevos que ve el usuario están en español neutro ("Inicia", "Vuelve", "tienes"); los textos existentes (algunos con voseo) no se tocan. El código y los comentarios están en inglés (constitución, principio 10).
- RNF-5: La suite de tests completa sigue en verde y hay al menos un test que demuestra cada RF y cada RNF verificable automáticamente; el resto, incluidos RNF-1 y RNF-4, se verifica a mano (ver Criterios de finalización).

## Casos límite

- Invitado abre una ruta de administración: va al inicio de sesión con "Inicia sesión para continuar."; al entrar como ADMIN vuelve a esa ruta (RF-6, RF-7).
- Invitado abre una ruta de administración e inicia sesión como CLIENT: llega a la página de acceso denegado, no al panel (RF-7, RF-8).
- CLIENT autenticado abre el panel: acceso denegado 403 y sigue con la sesión iniciada; antes lo mandaban al inicio sin mensaje (RF-8).
- ADMIN inicia sesión sin origen: cae en la página de inicio y de ahí va al panel, como hoy (RF-2, RF-7).
- Invitado envía una acción que modifica datos a una ruta protegida (por ejemplo, un formulario del panel con la sesión vencida): va al inicio de sesión; la acción no se ejecuta ni se reenvía después de iniciar sesión (RF-6).
- Origen del login inválido (`//otro-sitio`, `https://...`, la propia ruta de inicio de sesión o de cierre de sesión, con `\`, con `%2f%2f` o `%5c`, con saltos de línea): se ignora y se lleva a la página de inicio (RF-7).
- Persona que inicia sesión desde el checkout con 3 productos: vuelve al checkout y sigue viendo los 3 (RF-25, RF-26).
- Persona que inicia sesión desde cualquier página distinta del checkout y sin ruta recordada: va a la página de inicio, con el carrito intacto (RF-7, RF-26).
- Persona autenticada cierra sesión: el carrito se pierde y ve "Cerraste sesión." (RF-16).
- Botón "atrás" tras cerrar sesión: la página anterior puede verse en pantalla, pero cualquier acción que modifica datos se rechaza con el mensaje de RF-21, sin perder datos; las rutas protegidas llevan al inicio de sesión (RF-6, RF-20).
- Botón "atrás" tras iniciar sesión: el formulario de inicio de sesión viejo se rechaza con el mensaje de RF-21 si se reenvía, porque su token ya no sirve (RF-20).
- Dos pestañas abiertas: cerrar sesión o iniciarla en una deja inválido el token de la otra; su próxima acción que modifica datos se rechaza con el mensaje de RF-21, sin perder datos (RF-20).
- Sesión vencida con el formulario del checkout abierto: al enviarlo se muestra el mensaje de RF-21 y la persona vuelve a armar el carrito (RF-30).
- Sesión vencida y botón de sumar en el carrito: aviso visible de RF-29, el carrito no cambia.
- Doble clic o reenvío del mismo formulario con el mismo token: el token se acepta igual que hoy (es por sesión, no de un solo uso). En el checkout, el segundo envío no duplica la orden porque el carrito queda vacío tras la primera confirmación. Un doble envío realmente simultáneo quedaba fuera de alcance; lo resolvió la auditoría del 2026-12-21 (punto 9).
- Petición de solo lectura a la ruta de cierre de sesión (por ejemplo, pegada en el navegador): 405 y no cierra la sesión (RF-17).
- Cierre de sesión enviado sin token, con token viejo, desde una pestaña vieja, con la sesión vencida o sin sesión: se completa y la persona queda en la página de inicio sin error (RF-17).
- Persona autenticada que envía el inicio de sesión (con o sin token válido): se ignora y va al inicio, sin cambiar de cuenta y sin error de CSRF (RF-14).
- CLIENT que pide una ruta inexistente bajo la administración: acceso denegado 403, no 404 (RF-8, RF-10).
- Invitado o sesión vencida que envía el cierre de sesión: va al inicio sin error y sin el mensaje "Cerraste sesión." (RF-17).
- CLIENT que envía una acción al panel de administración, con o sin token: acceso denegado (403 con el mensaje de RF-8), no el error de CSRF (RF-8, RF-21).
- Invitado abre `/` : ve la página de inicio, igual que `/pasteleria` (RF-1). Una dirección fuera de `/pasteleria/`, `/api/pasteleria/` y `/` lleva al inicio de sesión (RF-4).
- Ruta inexistente de la web: invitado va al inicio de sesión; persona autenticada ve el 404 normal, salvo un CLIENT bajo la administración, que recibe 403 (RF-6, RF-8, RF-10).
- Imágenes de productos, archivos estáticos y página de error: se ven sin iniciar sesión (RF-1). El ícono del sitio hoy no existe (responde 404): la ruta es pública, pero la spec no pide crearlo.
- Consola de la base de datos: usable sin sesión ni token solo en desarrollo; en otro perfil no existe (RF-5).
- ADMIN compra en el checkout: la orden queda a su nombre, como hoy (RF-23).
- Cliente con cuenta compra sin iniciar sesión: la orden queda como de invitado, sin asociarse a su cuenta, aunque use el email de su cuenta (RF-22).
- El admin de desarrollo (cuenta creada automáticamente) inicia sesión con su contraseña habitual y entra al panel (RF-9, RF-11; ver RF-18 de la spec 001).
- Alguien usa la API de administración sin navegador (herramienta, script): debe mandar el token CSRF o recibe 403 (RF-28).
- Cambio de rol o de datos de la cuenta con la sesión abierta: la sesión conserva lo que tenía hasta que vence o se cierra (ver Fuera de alcance).

## Fuera de alcance

Queda para specs futuras o no se hace:
- Autorización de la API REST (autenticación, 401/403 en JSON, proteger sus escrituras): spec 003. Aquí solo rigen RF-27 y RF-28. **Riesgo conocido: la API (clientes, órdenes y escrituras que no son de administración) queda abierta como hoy; no conviene desplegar a internet antes de la 003.**
- Quien use la API de administración sin navegador tiene que mandar el token CSRF (RF-28): riesgo conocido hasta que la 003 defina cómo se autentican esos consumidores.
- Uso de tokens (JWT): no se usa.
- Producción y escalado: sesión compartida entre servidores, migraciones de base de datos, perfil de producción sin cuenta de desarrollo: spec 004.
- Que un cambio de rol, de contraseña o de cuenta se refleje en sesiones ya abiertas: la sesión conserva los datos hasta que vence o se cierra. Riesgo conocido para la 003/004.
- Arquitectura de pagos, webhooks y notificaciones (005 a 008).
- "Recordarme" / sesión persistente, recuperación de contraseña por email, doble factor (2FA), bloqueo por intentos fallidos, verificación del email de registro.
- Aviso previo al vencimiento de la sesión por inactividad (el vencimiento en sí entra: RF-30).
- Pantalla web "mis pedidos" o de perfil del cliente, y asociar a una cuenta las órdenes hechas como invitado.
- Cambiar las reglas de fortaleza de la contraseña o los mensajes de registro (spec 001).
- Cabeceras de seguridad adicionales (CSP, HSTS), HTTPS obligatorio y cookie "solo HTTPS": dependen del despliegue (spec 004).
- Limitar el tamaño o frecuencia de peticiones.
- Tocar el voseo de los textos existentes.
- Exigir CSRF al cierre de sesión: queda exento por decisión del usuario. Riesgo aceptado: un sitio ajeno puede forzar el cierre de sesión (molestia, no robo de datos).
- Doble envío realmente simultáneo del checkout (resuelto después: auditoría del 2026-12-21, punto 9).
- Crear un ícono del sitio (`/favicon.ico`).

## Criterios de finalización

- Cada RF y cada RNF verificable automáticamente (RNF-2 en la URL) tiene al menos un test que lo demuestra, y la suite completa está en verde (RNF-5). Los RNF restantes y lo visual se verifican a mano, como se indica abajo. En particular: RF-5 (consola disponible solo en desarrollo), RF-24 (recorrer todo el checkout como invitado sin pasar por el inicio de sesión) y RF-25 (el enlace de iniciar sesión del checkout indica el checkout como origen).
- RF-29: un test comprueba que el carrito rechazado con 403 no cambia; una revisión manual en el navegador comprueba que el aviso se ve.
- RF-30: el vencimiento puede probarse con un valor corto, y un test demuestra el vencimiento y lo que pasa después.
- Las pruebas automáticas existentes siguen funcionando: las que envían formularios o peticiones de escritura llevan el token CSRF; las que ejercen el panel o la API de administración actúan como un ADMIN autenticado; las que prueban acceso denegado, como un CLIENT o un invitado.
- Los permisos se deciden en un solo lugar: no queda ninguna comprobación de rol o de sesión iniciada aparte que pueda contradecir a RF-1 a RF-5, y una ruta nueva no listada queda protegida por defecto (RF-31). Un test lo demuestra con una ruta de prueba no listada.
- RNF-2: un test comprueba que el token no aparece en la URL de ninguna redirección ni enlace de la web; el log de las pruebas se revisa a mano para confirmar que no aparece el token.
- RNF-3: se mide a mano que iniciar sesión en desarrollo tarda menos de 1 segundo.
- RNF-4: revisión manual de que los textos nuevos están en español neutro.
- Manual: un invitado recorre catálogo, carrito y checkout y compra sin cuenta; un cliente inicia sesión desde el checkout, vuelve ahí sin perder el carrito, compra y cierra sesión; la admin entra al panel y un cliente no.
- Manual: el identificador de sesión es distinto antes y después de iniciar sesión, y el cierre de sesión deja inutilizable el identificador anterior. La cookie de sesión tiene HttpOnly y SameSite=Lax (RNF-1).
- Manual: ninguno de los formularios existentes (carrito, producto, checkout, registro, login, contacto, panel, cierre de sesión) ni los botones de sumar y restar del carrito se rompe; un formulario sin token es rechazado con el mensaje de RF-21 y un botón del carrito sin token muestra el aviso de RF-29.
- La deuda de "marco de seguridad completo" de la constitución se actualiza (resuelta para la web; queda pendiente la API en la spec 003 y la cuenta de desarrollo en la 004).

## Dudas abiertas

Ninguna. El valor del vencimiento de la sesión (RF-30) quedó confirmado por el usuario en 2 horas.
