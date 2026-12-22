## Project

Spring Boot 4.1.0 / Java 21 e-commerce backend and frontend with Thymeleaf for a pastry shop (`Pasteleria-PRI`). Base package: `com.pasteleriaPri.Pasteleria`. Maven build.

## Commands

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev  # run the app; a profile is required (dev = H2, local = MariaDB/XAMPP)
./mvnw test                                            # run all tests
./mvnw test -Dtest=ClientServiceTest                   # run a single test class
./mvnw test -Dtest=ClientServiceTest#createClient      # run a single test method
```

Use the Maven wrapper (`./mvnw`, or `.\mvnw.cmd` in PowerShell): `mvn` is not on the PATH of this machine's shell.

There is no separate lint/format tool configured — rely on `./mvnw test` (surefire) and compilation for validation.

## Architecture

Classic layered Spring MVC stack, one vertical per domain concept:

```
controller (@RestController | @Controller) -> service interface + impl (@Service) -> repository (Spring Data JPA) -> entity (@Entity)
```

- **Controllers** live in two sibling subpackages, split by what they return:
  - `controller/rest/` — `@RestController`, thin: bind HTTP to a service call and wrap the result in `ResponseEntity`. All routes under `/api/pasteleria/<resource>`.
  - `controller/web/` — `@Controller`, returns Thymeleaf view names, never `ResponseEntity`. All routes under `/pasteleria/<resource>` (no `/api`). Governed by `THYMELEAF-CONVENTIONS.md`.

  Both call the same service layer; neither touches a repository directly. `@SpringBootApplication` scans the whole base package, so subpackages need no extra component-scan config.
- **Services** are split into an interface (`IXxxService`) and implementation (`XxxService`), injected via `@Autowired` field injection (not constructor injection) — follow this pattern for new services.
- **DTOs vs entities**: controllers and services never leak JPA entities across the API boundary — everything crossing the controller layer is a `dto/*DTO` (Lombok `@Builder`). Conversion between entity and DTO is centralized in one static class, `helpers/Mapper.java` (no MapStruct/ModelMapper) — add new conversions there rather than inlining mapping logic in services.
- **Not-found handling**: `exception/NotFoundException` is thrown from services (`repository.findById(...).orElseThrow(...)`) — note it extends `NullPointerException` (so it is a `RuntimeException`, but a genuine NPE must not be treated as not-found), which is unusual and matters if you're writing `catch`/`@ExceptionHandler` logic around it.
- **`helpers/Validator.java`** is no longer a stub: `validateClientRegistration` (required fields + password strength: 8+ chars with upper, lower, digit and special char) is called from `ClientService.save`, which throws `InvalidClientDataException`; `validateImageFile` checks uploaded product images. `orderDataError` (recipient name, email, phone and address) runs in `OrderService.createOrder`, so web and API share it; `CheckoutService` also requires street, postal code and city before joining them. Test data for registration must satisfy these rules. Validation only happens where it is explicitly called — don't assume it elsewhere.
- **SOLID Principles**: Maintain use of SOLID principles.

### Security (specs 002 and 004)

- Spring Security protects the web. `config/SecurityConfig` defines `formLogin` on `/pasteleria/login` (parameters `emailDTO` and `passwordDTO`), session with `changeSessionId` and CSRF on.
- `config/RouteAccess` is the single place with the route/role matrix; anything not listed requires authentication (closed by default). `CsrfRequiredMatcher` decides where a CSRF token is required: every write (POST/PUT/PATCH/DELETE) to the web and to `/api/**`, except logout. Permissions win over CSRF (a guest on a protected route gets 401, not a CSRF error).
- Login allows 20 attempts per email every 15 minutes (`helpers/LoginAttemptLimiter`, in memory, cleared by a successful login). Over the limit it fails with the usual message.
- The principal is a `ClientDTO` (`@AuthenticationPrincipal ClientDTO`, null for guests). `AdminInterceptor`, `WebMvcConfig`, `recordLogin` and `getLoggedClient` no longer exist; the `loggedClient` model attribute is still published by `GlobalWebModelAdvice`.
- `/pasteleria/checkout` allows guests. `/pasteleria/login?origin=...` returns to the origin route (`LoginOrigin`). The H2 console only opens with the `dev` profile.
- The REST API uses the same session as the web (no JWT). Errors from `/api/**` always use one JSON shape (`ApiErrorDTO`: `status`, `error`, `message`, `path`), built by `helpers/ApiErrorMapper` from `RestExceptionAdvice` (controllers), `ApiNoHandlerExceptionResolver` (405/415/unknown route) and the security handlers `ApiAuthenticationEntryPoint` and `ApiAccessDeniedHandler`.
- `GET /api/pasteleria/csrf` hands the CSRF token to scripts (header `X-CSRF-TOKEN`). The masked default token handler is kept.
- Ownership of clients and orders is checked in the REST controllers with `helpers/ApiOwnership` (403 for foreign client ids, 404 for foreign orders). An account with a null role has no authorities.
- Deleting a resource with dependencies gives 409 (`HasDependenciesException`).
- Tests that write (POST/PUT/PATCH/DELETE) need `.with(csrf())` on the web and `csrf().asHeader()` on `/api/**`. Authenticate with `support/TestAuth` (`admin()`, `client()`, `asClient(entity)`, `noRole()`).

### Password recovery (spec 010)

- Web only and CLIENT accounts only: `GET/POST /pasteleria/password/forgot` and `/pasteleria/password/reset` (`PasswordResetWebController`, public in `RouteAccess`). Logic in `PasswordResetService`.
- `Client` stores only the hash of the link's secret (`resetTokenHash`), `resetExpiresAt` (30 min), `resetRequestedAt` (2 min between requests) and `credentialsVersion`. The link is issued and spent with one conditional `UPDATE` each (`ClientRepository`). The entity has `@DynamicUpdate`.
- `requestReset` is `@Async` (`config/AsyncConfig`), so the response does not reveal whether the account exists. The email always goes to the stored address, and neither the token nor the URL is ever logged.
- At most `app.password-reset.max-emails-per-hour` (10) link emails per clock hour, counted in memory (`helpers/HourlyCap`).
- `config/CredentialsVersionFilter` signs out sessions opened before a password change (web and API). Any new way of changing a password must raise `credentialsVersion`. Changing it by hand in SQL: also raise `credentials_version` and clear `reset_token_hash`.
- Tests that need the async email to run on the calling thread use `@Import(support/SyncAsyncConfig)`.
- **Production:** set `APP_BASE_URL` to the public `https://` address (otherwise links point to `localhost`); do not enable DEBUG logging for Spring Security or web, and keep query strings of `/pasteleria/password/reset` out of proxy/access logs.

### Spec Driven Development (SDD)

Rules and flow live in the `sdd` skill; project files are:

- `docs/constitution.md` — non-negotiable principles of this project.
- `specs/NNN-name/` — `spec.md`, `plan.md`, `tasks.md` for each feature.
- `MEMORY.md` (repo root) — current stage and decisions; updated at the end of each SDD phase.
- `.claude/agents/` — `coordinator` (main agent: `claude --agent coordinator`), `planner` (spec/plan/tasks, never writes code), `implementer` (one task per call, tests first), `reviewer` (read-only QA and RF-by-RF validation).

Small changes that don't deserve a spec go through `/feature`. The user approves every phase and makes the commit after each task.

### Entity relationships

- `Client` 1—* `Order`
- `Order` *—1 `Payment` (`@OneToOne`, cascade ALL — payment is created/saved together with its order)
- `Order` 1—* `OrderProductDetail` (cascade ALL, `orphanRemoval = true`) — the order-line snapshot (product, quantity, unit price, subtotal) at time of purchase
- `Order` *—* `ProductBox` (join table `order_product_boxes`)
- `ProductBox` *—* `Product` (join table `product_box_products`)
- `Cart` is a plain POJO (not `@Entity`) — not persisted, used as an in-flight product/box holder.

`OrderService.createOrder` is the main write path worth understanding before touching order logic: it resolves the client and each requested product, builds `OrderProductDetail` lines with computed subtotals, sums the total into a new `Payment`, and cascades the save through `Order`.

`OrderService.findNewestFirst(state, page)` is the only listing of all orders: 20 per page, pages start at 1. `GET /api/pasteleria/order?page=N` returns `OrderPageDTO` (`orders`, `page`, `totalPages`, `totalOrders`): page < 1 gives 400 and a page past the end comes back empty. The admin panel shows the nearest valid page instead. `GET /order/client/{id}` is not paginated.

`hibernate.default_batch_fetch_size=20` (all profiles) loads relations in groups instead of one query per order. Don't `JOIN FETCH` a collection in a paginated query: Hibernate would load every row and page in memory. `OrderListQueryCountIntTest` fails if the number of queries grows with the orders.

### Persistence / profiles

- Spring profiles via `application-{dev,prod,test,local}.properties`; `application.properties` holds the common settings (including `app.base-url`). A profile is required: with none, startup fails on purpose (`spring.datasource.embedded-database-connection=none`) instead of silently using in-memory H2.
- `test` profile: H2 in-memory (`create-drop`), used by `@SpringBootTest`/`@ActiveProfiles("test")` integration tests.
- `prod` profile: MariaDB from `DB_URL`, `DB_USERNAME` and `DB_PASSWORD` (no defaults: startup fails if one is missing or wrong), `ddl-auto=validate`. Hibernate never changes the production tables, so every entity change needs its own script in `docs/migrations/`. Adding an enum constant needs one too: enums are native `ENUM` columns, and don't count on `validate` to catch it.
- First production deploy:
  1. Create an empty database and run `docs/migrations/000-esquema-inicial.sql` (not `012`, already included).
  2. Give the app its own database user, not `root`, with only `SELECT, INSERT, UPDATE, DELETE`.
  3. Set `SPRING_PROFILES_ACTIVE=prod`, the three `DB_*` variables and `APP_BASE_URL`.
  4. Create the admin: register on the web, run `UPDATE clients SET role='ADMIN' WHERE email='...'`, sign in again. `DevDataSeeder` must never run in `prod`.
- MySQL driver (`mysql-connector-j`) is a runtime dependency for non-test/dev use; H2 console dependency is also present.
- `application-local.properties` is git-ignored (it holds local DB credentials). Create it by copying `application-local.properties.example`; never commit real credentials.
- Email sending config (`config/EmailConfig.java`) reads `email.username`/`email.password` from `classpath:email.properties` and builds the `JavaMailSender` bean for Gmail SMTP. `EmailService` sends the home-page contact message and the order-confirmation emails (to the shop and to the order's recipient). `CheckoutService` calls them after the order is saved and only logs a failure — a broken mail server must never make a saved order look failed. `EmailService` also sends the password reset link and the password changed notice. `EmailConfig` sets SMTP timeouts. Order confirmations and contact messages are capped per clock hour (`app.checkout.max-order-emails-per-hour`, `app.contact.max-emails-per-hour`, `helpers/HourlyCap`): over the limit the order is still saved, without emails.

### Testing conventions

Two distinct styles are used side by side — match the existing one for the layer you're testing:

- **Service unit tests** (e.g. `ClientServiceTest`): `@ExtendWith(MockitoExtension.class)`, `@Mock` repository, `@InjectMocks` service, `@Captor`/`ArgumentCaptor` to assert on saved entities.
- **Controller integration tests** (e.g. `ClientControllerIntTest`): `@SpringBootTest` + `@AutoConfigureMockMvc` + `@AutoConfigureTestDatabase` + `@ActiveProfiles("test")`, driving real HTTP through `MockMvc` against the H2 test DB.

### WorkFlow

- Before editing, resume the changes in 5 bullet points and ask me
- Asume that im a junior, explain the decisions, not just the code
- Be skeptic in the changes I recommend, if something is weird, tell me
- If you re less than 80% sure, ask me. Don't invent
- When you finish, list what did you test and what not
- Do the commits after completing a task, respecting the commit format

### Commit Format

After validating tha everything is in order and validated, make a commit to the repo, using the next format:

- "feat: (.....)" when creating a new feature
- "fix: (.....)" when fixing a bug or modifying an existing file
- "test: (.....)" for new Unit Test and Integration Test

No `Co-Authored-By` or AI attribution lines in commit messages.

## Restrictions

- Don't install dependencies without asking