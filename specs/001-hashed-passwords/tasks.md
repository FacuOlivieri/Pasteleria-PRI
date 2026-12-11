# Tareas 001 — Contraseñas protegidas con hash

Prerrequisito: el usuario aprueba la dependencia `org.springframework.security:spring-security-crypto` (ver plan.md). Cada tarea arranca con sus tests en rojo, después va el código y al final `./mvnw test` en verde. El usuario commitea después de cada tarea.

[x] **T1. Agregar `spring-security-crypto` al `pom.xml` (sin versión, la gestiona el BOM) y crear `config/PasswordEncoderConfig` con el bean `PasswordEncoder` BCrypt.** RNF-1, RNF-2
  - Hecho cuando: un test que hace autowire del `PasswordEncoder` comprueba que dos `encode("Abcd1234!")` dan resultados distintos y que los dos pasan `matches`, y `./mvnw test` sigue en verde (35 tests o más).

[x] **T2. `Validator`: `passwordError`, `exceedsMaxPasswordBytes`, `isBlank` público y constantes de mensajes; `validateClientRegistration` usa `passwordError`.** RF-1, RF-2, RF-3
  - Hecho cuando: `ValidatorTest` cubre blanco, solo espacios de más de 72 bytes (-> "obligatoria"), 72 bytes OK, 73 bytes, ñ/acentos con 72 caracteres o menos pero más de 72 bytes, largo y débil (-> solo el mensaje de longitud) y sin trim, con los textos exactos de la spec, y todo está en verde.

[x] **T3. `ClientService.save` guarda el hash (encoder inyectado con `@Autowired`).** RF-4, RNF-1
  - Hecho cuando: `ClientServiceTest` usa `@Spy` con el encoder real. `createClient` comprueba que el valor capturado es distinto de "Abcd1234!" y que `matches` da true (reemplaza la aserción de `:70`). Un test nuevo muestra que dos `save` con la misma contraseña dan hashes distintos. Verde.

[x] **T4. `ClientService.login` verifica con `matches`, con guardas para null y para más de 72 bytes.** RF-6, RF-7, RF-8, RF-9
  - Hecho cuando: los tests de login (`:161-200`) usan fixtures con hash y además cubren: hash usado como contraseña, mayúsculas distintas, vacía o null, 73 bytes (vacío y sin excepción), espacios finales, y login correcto que devuelve id y rol. Verde.

[x] **T5. `ClientService.update`: si la contraseña está en blanco conserva el hash; si no, la valida, y si es válida la re-hashea; si es inválida lanza `InvalidClientDataException` sin llamar a `save`.** RF-10, RF-11, RF-12, RF-13
  - Hecho cuando: `updateClient` usa una contraseña válida (reemplaza `:89`/`:101`). Hay tests para null, "" y espacios de más de 72 bytes (conserva el hash), débil y 73 bytes (excepción con el mensaje exacto y `never().save`), y para que los demás campos se actualicen como hoy. Verde.

[x] **T6. `Mapper.toClientDTO` deja de copiar la contraseña; `@ToString.Exclude` en `ClientDTO.passwordDTO` y en `LoginFormDTO.passwordDTO`.** RF-17, RF-19
  - Hecho cuando: `MapperTest` comprueba que `toClientDTO(...).getPasswordDTO()` y `toOrderDTO(...).getClientDTO().getPasswordDTO()` son null y que `toString()` de ambos DTOs no contiene la contraseña. Verde.

[x] **T7. `ClientRestController`: `@ExceptionHandler` para `InvalidClientDataException` (400) y `DuplicateEmailException` (409) con `ProblemDetail`; tests del registro por la API.** RF-4, RF-14, RF-15, RF-17
  - Hecho cuando: `ClientControllerIntTest` cubre: alta OK (en la BD está el hash, `matches` da true, y el cuerpo no contiene ni la contraseña ni el hash), contraseña débil (400 con el mensaje), nombre en blanco + débil (un 400 con ambos mensajes), email duplicado (409 con "Ya existe una cuenta con ese email") e inválido + duplicado (400). Verde.

[ ] **T8. Tests de actualización y consulta por la API.** RF-10, RF-11, RF-12, RF-16, RF-17
  - Hecho cuando: los tests de integración comprueban que un PUT con contraseña débil o de 73 bytes da 400 con el mensaje y deja la BD igual (el hash y los demás campos); que un PUT sin contraseña la conserva (el hash guardado no cambia); que un PUT con contraseña válida hace que `matches` dé true con la nueva; y que los cuerpos de GET `/{id}`, GET lista y PUT no contienen la contraseña ni el hash. Verde.

[ ] **T9. `ClientWebController` vacía la contraseña antes del flash; tests web de registro y login, y captura de la salida.** RF-5, RF-6, RF-7, RF-8, RF-9, RF-19
  - Hecho cuando: `ClientWebIntTest` comprueba que un registro web inválido deja `clientDTO.passwordDTO` null en el flash; que el login correcto redirige a `/pasteleria`; que contraseña incorrecta, email desconocido y 73 bytes redirigen a `/pasteleria/login` con `loginError` = "El email o la contraseña no son correctos."; y que, con `OutputCaptureExtension`, la salida durante registro, login y update no contiene ni la contraseña ni el hash. Verde.

[ ] **T10. `DevDataSeeder.seedAdmin` guarda el hash del admin; propuesta de actualización de la constitución.** RF-18
  - Hecho cuando: `DevDataSeederTest` comprueba que la contraseña guardada no es "Pasteleria1!" y que `matches("Pasteleria1!")` da true, y que no se guarda nada si el email ya existe. La suite completa está en verde. Se le presenta al usuario el cambio a "Deuda conocida" de `docs/constitution.md` (requiere su aprobación) y el paso manual: recrear toda la base local y comprobar el login del admin.
