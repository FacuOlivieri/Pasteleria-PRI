# Spec 001 — Contraseñas protegidas con hash
Estado: implementada

## Contexto y objetivo

Hoy las contraseñas de los clientes se guardan tal cual las escribe el usuario y el inicio de sesión las compara de forma literal. Además, los datos del cliente que el sistema devuelve (consultas de clientes, respuesta del alta y de la actualización, y el cliente que va dentro de cada orden) incluyen la contraseña. Cualquiera que lea la base de datos o una de esas respuestas ve todas las contraseñas. La constitución lo tiene registrado como deuda conocida.

El objetivo es que el sistema nunca guarde ni muestre una contraseña legible: solo guarda un hash irreversible y con sal, y el inicio de sesión se verifica contra ese hash. El flujo de inicio de sesión, la sesión y la protección del panel de administración siguen funcionando igual que hoy. Es el primer paso de una mejora de seguridad que va a seguir en specs posteriores.

Nota para el plan: calcular el hash requiere una dependencia nueva. Según la constitución (principio 1), el usuario tiene que aprobarla en la fase de plan.

## Usuarios

- **Cliente**: se registra (formulario web o API) e inicia sesión (formulario web).
- **Administración de la pastelería**: inicia sesión con la cuenta de administración (en desarrollo, la cuenta que el sistema crea automáticamente).
- **Quien consume la API**: da de alta, consulta y actualiza clientes, y consulta órdenes.

## Historias de usuario

- HU-1. Como cliente, quiero que mi contraseña no quede guardada de forma legible para que una filtración de la base de datos no la exponga.
- HU-2. Como cliente registrado después de este cambio, quiero iniciar sesión con mi email y mi contraseña sin notar ninguna diferencia respecto de hoy. (Las cuentas guardadas en claro antes del cambio solo existen en bases de desarrollo, que se recrean; ver Criterios de finalización.)
- HU-3. Como quien consume la API, quiero actualizar los datos de un cliente sin reenviar la contraseña, y que la contraseña guardada no se pierda por eso.
- HU-4. Como responsable de la pastelería, quiero que ninguna salida del sistema incluya contraseñas, ni siquiera en forma de hash.

## Definiciones

- **Contraseña en claro**: la contraseña tal como la escribe el usuario. El sistema nunca le quita espacios (no la recorta).
- **Hash**: el resultado de aplicar a la contraseña en claro una función irreversible con sal. Con sal significa que dos clientes con la misma contraseña obtienen hashes distintos, y que desde el hash no se puede recuperar la contraseña.
- **Contraseña en blanco**: contraseña ausente, vacía o compuesta solo por espacios.
- **Longitud de la contraseña en bytes**: cantidad de bytes que ocupa la contraseña en claro codificada en UTF-8. Una letra sin acento ocupa 1 byte; una letra acentuada o la ñ ocupan 2, y otros símbolos pueden ocupar más. El máximo permitido es 72 bytes.
- **Entrada y salida**: el sistema sigue **recibiendo** la contraseña en claro en el registro, en la actualización y en el inicio de sesión (entrada). Lo que cambia es que nunca la **devuelve** (salida).
- **Datos de cliente que salen del sistema**: toda información de un cliente que el sistema entrega hacia afuera: respuestas de alta, consulta (uno o todos) y actualización de clientes; el cliente incluido dentro de una orden; los datos del cliente que se ponen a disposición de las vistas web, y los emails que envía el sistema.
- **Error de datos inválidos (400)**: respuesta de la API con estado 400 (Bad Request) cuyo cuerpo contiene el o los mensajes de validación.
- **Conflicto (409)**: respuesta de la API con estado 409 (Conflict) cuyo cuerpo contiene el mensaje del conflicto.

## Requisitos funcionales

### Registro
- RF-1: CUANDO un cliente se registra, EL SISTEMA valida la contraseña en claro, sin recortarla, antes de calcular el hash, en este orden: primero que no esté en blanco, después la longitud máxima y por último la fortaleza (al menos 8 caracteres, con una mayúscula, una minúscula, un número y un carácter especial). Sobre la contraseña se informa un solo mensaje: el de la primera regla que falla.
- RF-2: SI la contraseña del registro está en blanco, ENTONCES EL SISTEMA rechaza el registro sin guardar nada con el mensaje "La contraseña es obligatoria."; SI no cumple la fortaleza, ENTONCES lo rechaza con el mensaje "La contraseña debe tener al menos 8 caracteres e incluir una mayúscula, una minúscula, un número y un carácter especial."
- RF-3: SI la contraseña del registro no está en blanco y supera los 72 bytes, ENTONCES EL SISTEMA rechaza el registro sin guardar nada con el mensaje "La contraseña es demasiado larga (máximo 72 caracteres sin acentos)."
- RF-4: CUANDO un registro es válido, EL SISTEMA guarda únicamente el hash con sal de la contraseña, nunca la contraseña en claro.
- RF-5: CUANDO el formulario web de registro se vuelve a mostrar después de un error, EL SISTEMA muestra el campo de contraseña vacío.

### Inicio de sesión
- RF-6: CUANDO un cliente inicia sesión, EL SISTEMA verifica la contraseña en claro ingresada, sin recortarla, contra el hash guardado para ese email.
- RF-7: SI el email no existe o la contraseña no coincide con el hash guardado, ENTONCES EL SISTEMA rechaza el inicio de sesión con el mismo mensaje genérico de hoy, sin distinguir entre ambos casos: "El email o la contraseña no son correctos."
- RF-8: SI la contraseña ingresada al iniciar sesión supera los 72 bytes, ENTONCES EL SISTEMA rechaza el inicio de sesión con el mensaje genérico "El email o la contraseña no son correctos.", sin un error inesperado.
- RF-9: CUANDO el inicio de sesión es correcto, EL SISTEMA abre la sesión y aplica los permisos según el rol exactamente igual que hoy.

### Actualización de datos del cliente (a través de la API existente)
- RF-10: CUANDO se actualizan los datos de un cliente con la contraseña en blanco, EL SISTEMA lo trata como "sin contraseña nueva" y conserva el hash que ya tenía guardado, aunque esa entrada supere los 72 bytes (por ejemplo, muchos espacios).
- RF-11: CUANDO se actualizan los datos de un cliente con una contraseña que no está en blanco, EL SISTEMA la valida en claro, sin recortarla, primero la longitud máxima y después la fortaleza, con las mismas reglas y mensajes del registro, y si las cumple guarda solo su hash.
- RF-12: SI la contraseña nueva de una actualización supera los 72 bytes o no cumple la fortaleza, ENTONCES EL SISTEMA rechaza la actualización completa sin modificar ningún dato del cliente, con el mensaje "La contraseña es demasiado larga (máximo 72 caracteres sin acentos)." o "La contraseña debe tener al menos 8 caracteres e incluir una mayúscula, una minúscula, un número y un carácter especial.", respectivamente.
- RF-13: EL SISTEMA solo valida la contraseña en la actualización; los demás campos se actualizan igual que hoy.

### Respuestas de la API
- RF-14: SI un registro por la API falla la validación (campos obligatorios en blanco, contraseña inválida o ambos), ENTONCES EL SISTEMA responde con una sola respuesta de error de datos inválidos (400) cuyo cuerpo contiene todos los mensajes de validación, unidos como hoy, en lugar de un error interno.
- RF-15: SI un registro por la API usa un email que ya está registrado, ENTONCES EL SISTEMA responde con un conflicto (409) cuyo cuerpo contiene el mensaje de hoy: "Ya existe una cuenta con ese email"
- RF-16: SI una actualización por la API se rechaza por la contraseña (RF-12), ENTONCES EL SISTEMA responde con un error de datos inválidos (400) cuyo cuerpo contiene el mensaje correspondiente. Las demás respuestas de la actualización siguen como hoy (RF-13).

### Datos que salen del sistema
- RF-17: EL SISTEMA sigue aceptando la contraseña en claro como entrada en el registro y en la actualización, pero no incluye la contraseña en claro ni su hash en ningún dato de cliente que sale del sistema (ver Definiciones), incluidos el cliente dentro de una orden, las vistas web y los emails.

### Cuenta de administración de desarrollo
- RF-18: CUANDO el sistema crea automáticamente la cuenta de administración en los entornos de desarrollo, EL SISTEMA la guarda con el hash de su contraseña, y esa cuenta puede iniciar sesión con su contraseña habitual.

### Permanente
- RF-19: EL SISTEMA no incluye la contraseña en claro ni su hash en la representación textual de los datos de un cliente ni en los registros (logs) que genera durante el registro, el inicio de sesión y la actualización de un cliente, incluidos los mensajes de error.

## Requisitos no funcionales

- RNF-1: El hash es irreversible y con sal: dos clientes con la misma contraseña tienen hashes distintos guardados.
- RNF-2: El algoritmo de hash es un estándar reconocido para contraseñas, con un costo de cálculo deliberadamente alto, no una función de resumen rápida de uso general.
- RNF-3: En la máquina de desarrollo, verificar una contraseña tarda menos de 1 segundo.
- RNF-4: La suite de tests completa sigue en verde y hay tests que demuestran cada RF.

## Casos límite

- Dos clientes con la misma contraseña: sus hashes guardados son distintos y ambos pueden iniciar sesión (RNF-1, RF-6).
- Contraseña correcta escrita con otra combinación de mayúsculas y minúsculas: el inicio de sesión falla con el mensaje genérico (RF-7).
- Email inexistente: el inicio de sesión falla con el mismo mensaje genérico que una contraseña incorrecta (RF-7).
- Inicio de sesión con la contraseña vacía o sin contraseña: falla con el mensaje genérico, sin error inesperado (RF-7).
- Inicio de sesión escribiendo el hash guardado como si fuera la contraseña: falla (RF-6).
- Inicio de sesión con una contraseña de más de 72 bytes: falla con el mensaje genérico, sin error inesperado (RF-8).
- Contraseña con espacios al principio o al final: se guarda y se verifica tal cual. Iniciar sesión sin esos espacios falla (RF-1, RF-6).
- Registro con la contraseña solo con espacios, aunque supere los 72 bytes: "La contraseña es obligatoria." (RF-1, RF-2).
- Registro con una contraseña de más de 72 bytes que además es débil: solo se muestra "La contraseña es demasiado larga (máximo 72 caracteres sin acentos)." (RF-1, RF-3).
- Contraseña de exactamente 72 bytes que cumple la fortaleza: se acepta en el registro y en la actualización (RF-3, RF-11).
- Contraseña con acentos o ñ que tiene 72 caracteres o menos pero más de 72 bytes: se rechaza con el mensaje de longitud (RF-3, RF-12). El formulario web limita a 72 caracteres, así que esta contraseña puede pasar el formulario y la rechaza el sistema.
- Registro web con error: el formulario vuelve a mostrarse con el campo de contraseña vacío (RF-5).
- Registro por la API con el nombre en blanco y una contraseña débil: una sola respuesta 400 cuyo cuerpo contiene "El nombre es obligatorio." y el mensaje de fortaleza de la contraseña (RF-14).
- Registro por la API con un email ya registrado y datos válidos: respuesta 409 con "Ya existe una cuenta con ese email" (RF-15).
- Registro por la API con datos inválidos y además un email ya registrado: respuesta 400 con los mensajes de validación, porque hoy la validación de los datos se hace antes que la del email repetido (RF-14).
- Actualización por la API con contraseña inválida: respuesta 400 con el mensaje en el cuerpo, no un error interno (RF-16).
- Actualización con la contraseña ausente, vacía o solo con espacios (aunque supere los 72 bytes): se conserva la anterior y se puede seguir iniciando sesión con ella (RF-10).
- Actualización con una contraseña nueva débil o de más de 72 bytes: no cambia ningún dato del cliente, tampoco los demás campos enviados (RF-12).
- Actualización con una contraseña nueva válida: la anterior deja de servir y la nueva funciona (RF-11).
- Cuenta guardada en claro antes de este cambio (solo en bases de desarrollo existentes): no puede iniciar sesión y recibe el mensaje genérico (RF-7). No se migra: se recrea la base (ver Criterios de finalización).

## Fuera de alcance

Queda para specs futuras:
- Adoptar el marco de seguridad completo: cadena de filtros, formulario de inicio de sesión gestionado por el marco, protección CSRF.
- Proteger la API (autenticación y autorización de sus rutas), incluido el uso de tokens (JWT).
- Cambiar el manejo de la sesión o la protección actual del panel de administración.
- Pedir la contraseña actual para poder cambiarla, recuperación de contraseña por email, bloqueo por intentos fallidos.
- Igualar el tiempo de respuesta del inicio de sesión entre un email inexistente y una contraseña incorrecta.
- Cambiar las reglas de fortaleza de la contraseña.
- Una pantalla web para editar el perfil: la actualización sigue siendo solo por la API.
- Validar en la actualización los campos que no son la contraseña.
- Migrar a hash las contraseñas ya guardadas en claro en bases existentes, sea de forma automática o mediante un script.

## Criterios de finalización

- Todos los RF tienen al menos un test que los demuestra y la suite completa está en verde.
- En una base de datos nueva, ninguna fila de clientes contiene una contraseña en claro.
- Ningún dato de cliente que sale del sistema contiene la contraseña ni su hash: respuestas de clientes, el cliente dentro de las órdenes, las vistas web y los emails (RF-17).
- Un cliente registrado puede iniciar sesión con su contraseña; con una contraseña incorrecta ve "El email o la contraseña no son correctos."
- Paso manual, sin lógica de migración: el desarrollador recrea **toda** la base local, no solo los usuarios, porque las órdenes referencian a los clientes. Después de eso, la cuenta de administración de desarrollo existe guardada con hash y puede iniciar sesión con su contraseña habitual (RF-18).
- La deuda de "contraseñas en texto plano" de la constitución se actualiza (resuelta en parte: queda pendiente el marco de seguridad completo).

## Dudas abiertas

Ninguna.
