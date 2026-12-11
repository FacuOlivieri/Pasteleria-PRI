# Plan 001 — Contraseñas protegidas con hash

Spec: `specs/001-hashed-passwords/spec.md` (aprobada).

## Dependencia nueva (REQUIERE APROBACIÓN, constitución #1)

```xml
<dependency>
    <groupId>org.springframework.security</groupId>
    <artifactId>spring-security-crypto</artifactId>
    <!-- sin <version>: la gestiona el BOM de spring-boot-starter-parent 4.1.0 -->
</dependency>
```

- Solo trae `PasswordEncoder` / `BCryptPasswordEncoder`. No activa cadena de filtros, login gestionado ni CSRF (fuera de alcance).
- **Descartada:** `spring-boot-starter-security`. Activaría la cadena de filtros, protegería todas las rutas con login básico y CSRF, y rompería el login y los formularios actuales.
- **Descartada:** hacer BCrypt o PBKDF2 a mano con `javax.crypto`. Es código de seguridad propio y sin auditar.
- Sin esta aprobación no arranca ninguna tarea.

## Archivos y responsabilidades

| Capa | Archivo | Cambio | RF |
|---|---|---|---|
| config | `config/PasswordEncoderConfig.java` (nuevo) | `@Configuration` con `@Bean PasswordEncoder passwordEncoder()` que devuelve `new BCryptPasswordEncoder()` (costo por defecto 10). | RNF-1, RNF-2, RNF-3 |
| helpers | `helpers/Validator.java` | Agrega `passwordError(String)` y `exceedsMaxPasswordBytes(String)`; `isBlank` pasa a `public`; `validateClientRegistration` usa `passwordError` para la contraseña. Los textos de los mensajes son constantes. | RF-1, RF-2, RF-3, RF-8, RF-11 |
| service | `service/ClientService.java` | `@Autowired private PasswordEncoder passwordEncoder;`. `save`: guarda `encode(raw)`. `login`: `matches` con guardas. `update`: contraseña en blanco conserva el hash; si no, la valida, y si es válida guarda `encode`; si es inválida lanza `InvalidClientDataException` antes de tocar la entidad. | RF-4, RF-6..RF-13 |
| service | `service/IClientService.java` | Sin cambios de firma. Solo se ajusta el javadoc de `login`. | — |
| helpers | `helpers/Mapper.java` | `toClientDTO` deja de copiar la contraseña (se borra la línea 20). `toClient` la sigue copiando: es la entrada. Como `toOrderDTO` usa `toClientDTO`, el cliente dentro de la orden también queda limpio. | RF-17 |
| dto | `dto/ClientDTO.java`, `dto/LoginFormDTO.java` | `@ToString.Exclude` en `passwordDTO` (Lombok `@Data` hoy la imprime). | RF-19 |
| controller/rest | `controller/rest/ClientRestController.java` | Dos `@ExceptionHandler` locales al controller: `InvalidClientDataException` -> 400 y `DuplicateEmailException` -> 409. Ambos devuelven `ProblemDetail.forStatusAndDetail(status, e.getMessage())`. | RF-14, RF-15, RF-16 |
| controller/web | `controller/web/ClientWebController.java` | En el `catch`, `clientDTO.setPasswordDTO(null)` antes de poner el DTO en flash. | RF-5 |
| config | `config/DevDataSeeder.java` | `seedAdmin(ClientRepository, PasswordEncoder)`: guarda `passwordEncoder.encode("Pasteleria1!")`. Se actualiza el comentario de "plain text". | RF-18 |
| entity / repository | `Client`, `ClientRepository` | Sin cambios. Un hash BCrypt mide 60 caracteres y entra en el `VARCHAR(255)` por defecto. | — |
| docs | `docs/constitution.md` (Deuda conocida) | Pasa a "resuelta en parte". Cambiar la constitución requiere aprobación del usuario, así que se propone en la última tarea. | Criterio de finalización |

`OrderDTO`, las vistas web y los emails se limpian solos porque todos pasan por `Mapper.toClientDTO`. La copia de sesión (`recordLogin`) ya descarta la contraseña.

## Funciones puras (en `Validator`, sin estado; no hay reglas de fecha, así que no reciben "hoy")

```java
static final int MAX_PASSWORD_BYTES = 72;
static final String PASSWORD_REQUIRED  = "La contraseña es obligatoria.";
static final String PASSWORD_TOO_LONG  = "La contraseña es demasiado larga (máximo 72 caracteres sin acentos).";
static final String PASSWORD_TOO_WEAK  = "La contraseña debe tener al menos 8 caracteres e incluir una mayúscula, una minúscula, un número y un carácter especial.";

public static boolean exceedsMaxPasswordBytes(String raw)   // raw != null && raw.getBytes(UTF_8).length > 72
public static Optional<String> passwordError(String raw)    // primer error de la contraseña, o vacío
public static boolean isBlank(String value)                  // ya existe, pasa a public
```

## Algoritmo (pseudocódigo)

```
passwordError(raw):                       // RF-1: blanco -> longitud -> fortaleza, nunca trim
  si isBlank(raw)                 -> PASSWORD_REQUIRED
  si exceedsMaxPasswordBytes(raw) -> PASSWORD_TOO_LONG
  si !validatePassword(raw)       -> PASSWORD_TOO_WEAK
  vacío

validateClientRegistration(dto):          // mismos mensajes de campos, mismo orden de hoy
  ...campos obligatorios...
  passwordError(dto.password).ifPresent(errors::add)

save(dto):
  errores = validateClientRegistration(dto); si hay -> InvalidClientDataException(join " ")   // igual que hoy
  si emailExists -> DuplicateEmailException                                                  // igual que hoy (validación primero)
  client = Mapper.toClient(dto); client.password = encoder.encode(dto.password); role = CLIENT
  return Mapper.toClientDTO(repo.save(client))

login(email, raw):
  repo.findByEmail(email)
    .filter(c -> raw != null && c.password != null
                 && !exceedsMaxPasswordBytes(raw)          // RF-8: antes de matches
                 && encoder.matches(raw, c.password))
    .map(Mapper::toClientDTO)

update(id, dto):
  client = findById(id) o NotFoundException                // igual que hoy
  raw = dto.password
  si !isBlank(raw):
     passwordError(raw).ifPresent(m -> throw InvalidClientDataException(m))   // antes de tocar nada (RF-12)
     nuevoHash = encoder.encode(raw)
  setear los demás campos como hoy (RF-13)
  si nuevoHash != null -> client.password = nuevoHash       // si no, conserva el hash (RF-10)
  repo.save(client); return Mapper.toClientDTO(client)
```

## Interfaz

- `IClientService`: mismas firmas. El cambio es de comportamiento.
- API `POST /api/pasteleria/client/create`: 201 si sale bien (sin la contraseña en el cuerpo). 400 `application/problem+json` con `detail` = mensajes unidos. 409 con `detail` = "Ya existe una cuenta con ese email".
- API `PUT /api/pasteleria/client/{id}`: 200 si sale bien (sin la contraseña). 400 con `detail` = mensaje de contraseña. El resto queda como hoy.
- Web `POST /pasteleria/client`: igual que hoy, pero el `clientDTO` en flash lleva `passwordDTO = null`.
- Web `POST /pasteleria/login`: sin cambios visibles.

## Decisiones

1. **BCrypt mediante `spring-security-crypto`**, en lugar del starter completo (ver arriba). Así se cumple RNF-2 sin salir del alcance.
2. **Controlar los 72 bytes antes de llamar a `encode` o `matches`.** BCrypt solo usa los primeros 72 bytes. En las versiones recientes de Spring Security, `encode` lanza `IllegalArgumentException` si la entrada supera 72 bytes, y `matches` puede lanzar o truncar según la versión. Con el control previo el comportamiento es determinista y no depende de la versión: en registro y actualización se rechaza con mensaje, y en login devuelve vacío (RF-8). Lo confirma un test de login con 73 bytes. *Descartada:* atrapar la excepción del encoder, porque depende de la versión y truncar en silencio aceptaría contraseñas distintas.
3. **`PasswordEncoder` como `@Bean` inyectado con `@Autowired`** en `ClientService` y como parámetro en `DevDataSeeder.seedAdmin`. *Descartada:* `new BCryptPasswordEncoder()` dentro del servicio, porque no se puede reemplazar en tests y duplicaría la configuración con el seeder.
4. **Una sola función `passwordError`** para registro y actualización: un único orden de reglas y mensajes idénticos (RF-11). *Descartada:* duplicar las reglas en `update`.
5. **Sacar la contraseña en `Mapper.toClientDTO`** en lugar de marcar `passwordDTO` como solo escritura en JSON (`@JsonProperty(WRITE_ONLY)`). El mapper también limpia las vistas web y los emails, no solo el JSON. Además, `WRITE_ONLY` rompería `ClientControllerIntTest`, que serializa el request con el `ObjectMapper` de la app. Consecuencia: la respuesta JSON puede traer `"passwordDTO": null`. No es la contraseña ni el hash, así que cumple RF-17.
6. **`@ExceptionHandler` dentro de `ClientRestController`** en lugar de un `@RestControllerAdvice` global. El global cambiaría las respuestas de otros controllers, y esa decisión queda para otra spec. Se usa `ProblemDetail` (viene con Spring) en lugar de un DTO de error nuevo.
7. **`update` busca el cliente antes de validar la contraseña:** un id inexistente sigue respondiendo como hoy (RF-13). *Descartada:* validar primero, porque cambiaría la respuesta para ids inexistentes.
8. **Tests de servicio con el encoder real** (`@Spy PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();`, que `@InjectMocks` inyecta). *Descartada:* `@Mock` del encoder, porque un test podría pasar sin que se hashee nada de verdad. Costo: unos 100 ms por hash, aceptable.

## Estrategia de tests (`./mvnw test`)

| Test | Estilo | Cubre |
|---|---|---|
| `helpers/ValidatorTest` (nuevo) | JUnit puro | RF-1, RF-2, RF-3: blanco, solo espacios largos, exactamente 72 bytes, 73 bytes, ñ/acentos con 72 caracteres o menos pero más de 72 bytes, largo y débil -> solo el mensaje de longitud, sin trim, mensajes exactos. |
| `service/ClientServiceTest` (se actualiza) | Mockito (`@Mock` repo, `@Spy` encoder real, `@Captor`) | RF-4, RNF-1 (dos `save` -> hashes distintos); RF-6, RF-7, RF-8, RF-9 (login: ok con rol e id, incorrecta, email desconocido, hash como contraseña, mayúsculas distintas, vacía/null, 73 bytes sin excepción, espacios finales); RF-10..RF-13 (update en blanco/espacios conserva, válida re-hashea, débil/larga lanza sin `save`, otros campos como hoy). Hay que cambiar las aserciones en texto plano de `:70` y `:101`, el `"5678"` de `:89` por una contraseña válida, y los fixtures de login `:161-200` por hashes. `:123` (`getClientById`) solo prueba el mock y sigue pasando. |
| `helpers/MapperTest` (nuevo) | JUnit puro | RF-17: `toClientDTO` y `toOrderDTO(...).clientDTO` sin contraseña. RF-19: `toString()` de `ClientDTO` y `LoginFormDTO` sin la contraseña. |
| `controller/rest/ClientControllerIntTest` (se amplía) | `@SpringBootTest` + MockMvc + H2 | RF-4 (en la BD está el hash y `matches` da true), RF-14 (400, incluido nombre en blanco + débil), RF-15 (409), invalid + duplicado -> 400, RF-16 (PUT con contraseña inválida -> 400 y la BD no cambia), RF-17 (los cuerpos de POST/GET/PUT no contienen la contraseña ni el hash guardado), RF-10/RF-11 de punta a punta con login. Cada test usa un email único porque la BD H2 se comparte en el contexto. |
| `controller/web/ClientWebIntTest` (nuevo) | `@SpringBootTest` + MockMvc + H2 + `OutputCaptureExtension` | RF-5 (flash `clientDTO.passwordDTO` null), RF-6..RF-9 por `POST /pasteleria/login` (redirect y `loginError` con el texto exacto), RF-19 (la salida capturada durante registro, login y update no contiene la contraseña ni el hash). |
| `config/DevDataSeederTest` (nuevo) | JUnit + Mockito | RF-18: `seedAdmin(repoMock, encoder).run()` guarda un hash que `matches("Pasteleria1!")`, y sigue sin hacer nada si el email ya existe. |
| `config/PasswordEncoderConfig` | cubierto indirectamente por los int tests (el contexto arranca e inyecta el bean) | RNF-2 |

RNF-3 (menos de 1 s) queda cubierto en la práctica por el tiempo de la suite. No se agrega un test de tiempo, porque sería frágil.

## Paso manual (sin código)

Después de mergear: borrar y recrear **toda** la base MySQL/MariaDB local (las órdenes referencian a los clientes), arrancar con `-Dspring.profiles.active=local` y comprobar que `pastelera@pasteleriapri.com` / `Pasteleria1!` inicia sesión (RF-18).
