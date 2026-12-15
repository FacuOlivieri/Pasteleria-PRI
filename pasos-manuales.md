# Pasos manuales — spec 004 (API REST con la misma sesión)

Lo que los tests no pueden probar. Hacelo antes de desplegar. Marcá cada paso al terminar.

## Antes de empezar

- Levantar la app con H2 (la base no cambia de esquema):
  `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev`
  (no usar `-Dspring.profiles.active=dev`: no llega a la JVM que arranca el plugin).
- Puerto por defecto 8080, salvo que `server.port` diga otro.
- Cuenta ADMIN del seeder (solo `dev` y `local`): `pastelera@pasteleriapri.com` / `Pasteleria1!`.
- En PowerShell usar `curl.exe` (no el alias `curl`, que es `Invoke-WebRequest`). `-c` y `-b` comparten el archivo de cookies `jar.txt`.

## 1. La web sigue igual (RF-27)

- [ ] Catálogo, carrito (`+` y `-` con el contador y el panel), checkout como invitado y como cuenta, cerrar sesión.
- [ ] Panel de administración: crear y editar producto con imagen, cambiar el estado de una orden.
- [ ] Un CLIENT en el panel ve "No tienes permiso para acceder a esta página.".
- [ ] Con sesión de ADMIN en el navegador, abrir `http://localhost:8080/api/pasteleria/client`: lista en JSON.
- [ ] Con sesión de un CLIENT, abrir la misma URL: 403 en JSON, no una página.
- [ ] Sin sesión, abrir `/api/pasteleria/order` y `/api/pasteleria/admin/product`: 401 en JSON, sin ir al login.

## 2. Consumidor sin navegador, como ADMIN (RF-22, RF-24, RF-25)

1. [ ] Pedir el token:
   `curl.exe -c jar.txt -b jar.txt http://localhost:8080/api/pasteleria/csrf`
   Devuelve `{"token":"T1","headerName":"X-CSRF-TOKEN"}`.
2. [ ] Iniciar sesión con ese token:
   `curl.exe -c jar.txt -b jar.txt -i -X POST http://localhost:8080/pasteleria/login -H "X-CSRF-TOKEN: T1" -d "emailDTO=pastelera@pasteleriapri.com&passwordDTO=Pasteleria1!"`
   Da 302 y la cookie de sesión cambia.
3. [ ] Repetir el paso 1: devuelve un token nuevo `T2`. `T1` ya no sirve.
4. [ ] Escribir como ADMIN con `T2`:
   `curl.exe -c jar.txt -b jar.txt -i -X POST http://localhost:8080/api/pasteleria/admin/product -H "X-CSRF-TOKEN: T2" -F prodNameDTO=Prueba -F prodPriceDTO=10 -F prodDescriptionDTO=x`
   Da 201.
5. [ ] Lo mismo sin la cabecera: 403 con "Tu sesión venció o la petición ya no es válida. Vuelve a intentarlo.".
6. [ ] Lo mismo con `T1` en lugar de `T2`: 403.

## 3. Invitado (RF-8, RF-24)

Usar un `jar.txt` nuevo (borrar el anterior).

- [ ] Pedir el token (paso 1 de arriba).
- [ ] `POST /api/pasteleria/order/create` con `Content-Type: application/json`, el token en la cabecera y un cuerpo con un producto existente: 201 con `clientDTO` nulo.
- [ ] Sin la cabecera: 403.
- [ ] Con un `clientIdDTO` en el cuerpo: 403 con "No tienes permiso para realizar esta acción.".

## 4. CORS (RF-24)

- [ ] Servir un HTML en otro origen (por ejemplo `python -m http.server 9000`) que haga `fetch('http://localhost:8080/api/pasteleria/csrf')`.
- [ ] La consola del navegador muestra el bloqueo de CORS y la respuesta no trae `Access-Control-Allow-Origin`.

## 5. HEAD con sesión real (corrección de la revisión)

Lo probaron los tests con MockMvc, no con un servidor real.

- [ ] Con sesión de CLIENT (registrar una cuenta desde la web y hacer el login del paso 2 con ella, en otro archivo de cookies, por ejemplo `jar-client.txt`): `curl.exe -I -b jar-client.txt http://localhost:8080/api/pasteleria/client` da 403, no 200 ni 404.
- [ ] Lo mismo con `/api/pasteleria/order`: 403.

## 6. Registro y mensajes (RNF-1, RNF-4)

- [ ] Buscar `T1` y `T2` en la salida del servidor: no deben aparecer.
- [ ] Leer a ojo el español neutro de los mensajes de error de la API (sin voseo ni regionalismos).

## Deuda conocida que NO hace falta probar

- Rutas malformadas que corta el firewall (`//api/...`, `;jsessionid`, `..%2f`): responden 400 fuera del formato único. Está registrado en `docs/constitution.md`.
- Borrar un producto con dependencias desde el panel web da 500 (la API da 409).
