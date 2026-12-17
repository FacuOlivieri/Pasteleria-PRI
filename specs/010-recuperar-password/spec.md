# Spec 010 — Recuperar contraseña olvidada

Estado: implementada (2026-12-16)

## Contexto y objetivo
Hoy un cliente que olvida su contraseña no puede volver a entrar a su cuenta: no hay ninguna forma de cambiarla. Esta spec agrega el flujo clásico de recuperación por correo en la web: pedir el email, recibir un enlace y elegir una contraseña nueva.

El número 010 es el siguiente libre: la hoja de ruta ya reserva del 005 al 009.

## Usuarios
- **Cliente:** persona con cuenta de rol CLIENT que no recuerda su contraseña.
- **Administrador:** queda fuera de la recuperación por correo (ver "Fuera de alcance").

## Historias de usuario
- HU-1. Como cliente, quiero pedir un enlace a mi correo para recuperar el acceso a mi cuenta cuando olvido la contraseña.
- HU-2. Como cliente, quiero elegir una contraseña nueva desde ese enlace para volver a iniciar sesión.
- HU-3. Como cliente, quiero enterarme de que mi contraseña cambió para reaccionar si no fui yo.

## Definiciones
- **Cuenta habilitada:** cuenta registrada con ese email y con rol CLIENT. Los administradores y las cuentas sin rol no lo están.
- **Mensaje neutro:** «Si hay una cuenta con ese email, te enviamos un enlace para cambiar la contraseña.»
- **Enlace vigente:** enlace que no se usó, no venció y no fue anulado.

## Requisitos funcionales

### Pedir el enlace
- RF-1: EL SISTEMA muestra en la pantalla de inicio de sesión un acceso «¿Olvidaste tu contraseña?» que lleva al formulario donde se pide el email.
- RF-2: CUANDO se envía un email con formato válido, EL SISTEMA muestra el mensaje neutro, exista o no una cuenta habilitada.
- RF-3: SI el email está vacío o no tiene formato de email, ENTONCES EL SISTEMA muestra un error de validación y no envía ningún correo.
- RF-4: CUANDO el email corresponde a una cuenta habilitada, EL SISTEMA envía a ese email un correo con un enlace para cambiar la contraseña.
- RF-5: SI el email no corresponde a una cuenta habilitada, ENTONCES EL SISTEMA no envía ningún correo.
- RF-6: SI ya se pidió un enlace para la misma cuenta hace menos de 2 minutos, ENTONCES EL SISTEMA muestra el mensaje neutro, no envía otro correo y conserva el enlace anterior.
- RF-7: CUANDO se genera un enlace nuevo para una cuenta, EL SISTEMA anula los enlaces anteriores de esa cuenta.
- RF-8: SI el correo con el enlace no se puede enviar, ENTONCES EL SISTEMA muestra igualmente el mensaje neutro y deja el error registrado en el log.
- RF-21: SI ya se enviaron 10 correos con enlace en la hora en curso, sumando todas las cuentas (valor configurable), ENTONCES EL SISTEMA muestra el mensaje neutro, no envía el correo, conserva el enlace anterior y deja un aviso en el log.

### Usar el enlace
- RF-9: CUANDO se abre un enlace vigente, EL SISTEMA muestra un formulario para escribir la contraseña nueva dos veces.
- RF-10: EL SISTEMA no consume el enlace al abrirlo, solo al cambiar la contraseña.
- RF-11: SI el enlace está vencido, usado, anulado, incompleto o no existe, ENTONCES EL SISTEMA muestra un único mensaje de enlace no válido, con un acceso para pedir otro, y no cambia nada.
- RF-12: EL SISTEMA da por vencido un enlace 30 minutos después de generarlo.
- RF-13: SI la contraseña nueva no cumple las reglas del registro (obligatoria, al menos 8 caracteres con mayúscula, minúscula, número y carácter especial, y sin superar el máximo), ENTONCES EL SISTEMA muestra el error, no cambia la contraseña y conserva el enlace vigente.
- RF-14: SI las dos contraseñas escritas no coinciden, ENTONCES EL SISTEMA muestra el error, no cambia la contraseña y conserva el enlace vigente.
- RF-15: CUANDO se envían dos contraseñas válidas e iguales con un enlace vigente, EL SISTEMA reemplaza la contraseña de la cuenta y deja el enlace usado.

### Después del cambio
- RF-16: CUANDO cambia la contraseña, EL SISTEMA cierra todas las sesiones abiertas de esa cuenta.
- RF-17: CUANDO cambia la contraseña, EL SISTEMA lleva a la pantalla de inicio de sesión con un aviso de éxito, sin iniciar sesión automáticamente. Si en ese navegador había una sesión iniciada, aunque sea de otra cuenta, la cierra.
- RF-18: CUANDO cambia la contraseña, EL SISTEMA envía a la cuenta un correo que avisa del cambio, sin incluir la contraseña.
- RF-19: SI el correo de aviso no se puede enviar, ENTONCES EL SISTEMA mantiene el cambio de contraseña y deja el error registrado en el log.
- RF-20: SI cambia el email o el rol de una cuenta, o se elimina, ENTONCES EL SISTEMA deja sin efecto los enlaces pendientes de esa cuenta.

## Requisitos no funcionales
- RNF-1: La contraseña nueva se guarda con el mismo resguardo (hash) que las del registro.
- RNF-2: Lo que se guarda de un enlace no permite reconstruirlo: quien lea la base de datos no puede usarlo.
- RNF-3: El secreto del enlace no se puede adivinar y no aparece en los logs de la aplicación.
- RNF-4: La dirección del sitio que figura en el enlace sale de la configuración, nunca de los datos del pedido del navegador.
- RNF-5: El tiempo de respuesta al pedir el enlace no permite distinguir si la cuenta existe (no espera al envío del correo).
- RNF-6: Los dos formularios tienen la misma protección CSRF que el resto de la web.
- RNF-7: Las pantallas y los correos están en español y siguen el estilo del sitio.
- RNF-8: No se agregan dependencias sin aprobación.

## Casos límite
- El email se compara igual que en el inicio de sesión: coincidencia exacta, distinguiendo mayúsculas.
- El mismo enlace se envía dos veces a la vez (doble clic, dos pestañas): solo un cambio se aplica; el otro recibe el mensaje de enlace no válido.
- Un antivirus o la vista previa del correo abre el enlace antes que la persona: sigue funcionando (RF-10).
- Se abre el enlace con una sesión iniciada: el formulario funciona igual y el cambio cierra las sesiones de la cuenta del enlace (RF-16) y la de ese navegador (RF-17).
- Un invitado con productos en el carrito cambia su contraseña: conserva el carrito, porque no tenía sesión iniciada que cerrar.
- La contraseña nueva es igual a la anterior: se acepta.
- Falla el envío del enlace: el enlace anterior ya quedó anulado y hay que esperar los 2 minutos para pedir otro.

## Riesgos conocidos
- El registro responde «Ya existe una cuenta con ese email», así que hoy igual se puede averiguar quién está registrado. El mensaje neutro evita sumar otra vía, pero no cierra esa. Queda para otra spec.
- No hay límite por IP. El tope por hora (RF-21) acota cuántos correos puede provocar un ataque, pero mientras dure puede dejar sin enlace a clientes reales. El límite por IP va en una spec aparte, antes de publicar.
- El envío real depende de tener configuradas las credenciales de correo.

## Fuera de alcance
- API REST para recuperar o cambiar la contraseña.
- Cambiar la contraseña desde un perfil con la sesión iniciada.
- Recuperación de cuentas de administrador o sin rol (se cambian a mano en la base).
- Códigos por SMS o WhatsApp, segundo factor y preguntas de seguridad.
- Límite por IP (spec futura) y captcha.
- Cerrar la enumeración de cuentas en el registro.

## Criterios de finalización
- Todos los RF tienen al menos un test automático y la suite completa está en verde.
- El `reviewer` valida la spec RF por RF.
- Prueba manual en el navegador con un correo real: pedir el enlace, cambiar la contraseña, entrar con la nueva, comprobar que la vieja ya no sirve y que llega el aviso.

## Dudas abiertas
- Ninguna.
