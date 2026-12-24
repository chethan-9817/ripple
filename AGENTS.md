# Ripple

Ripple is an offline-first Kotlin Multiplatform messaging app. Peers exchange
messages over a mesh without requiring a central server or internet access.
A Windows desktop can participate as a peer and offer local AI through Ollama
and optional online web search. Messaging must work without those services.

## Before editing

1. Identify the team and module named in the task. Read this file and the
   nearest `AGENTS.md` for each directory you will change.
2. Each team maintains its own `AGENTS.md` in its module root. Use it for local
   conventions, implementation decisions, build commands and tests. Keep
   repository-wide ownership and dependency rules here.
3. Default to changes inside the assigned module. You may read public contracts
   and consumer code to understand integration. Leave other teams' code,
   dependencies and instructions untouched unless the task explicitly calls
   for a coordinated change. Preserve unrelated work in the checkout.
4. If the task needs an exception, identify the affected teams and the smallest
   contract or dependency change. Coordinate it before crossing the boundary.
   Continue independent work with a fake when possible.

## Team ownership

| Team | Owned directory | Responsibilities |
| --- | --- | --- |
| Android | `androidApp/` | Compose UI, navigation, profiles, conversations, local persistence, notifications and Android service wiring |
| Desktop | `desktopApp/` | Windows desktop UI, background services, Ollama, web search, request queues, context and desktop service wiring |
| Mesh | `mesh/` | Discovery, connections, packet format, routing, forwarding, retries, acknowledgements and platform transports |
| Security | `security/` | Identities, authentication, key storage, encryption, integrity and group security |

The four teams share `shared/`, `testing/` and `playground/` for the specific
purposes below. Root Gradle files and the version catalog affect every team.
Keep changes there minimal and explain which module needs them.

## Dependency rules

These are the allowed direct project dependencies. An existing Gradle
dependency does not authorize use of another team's internal implementation.

| Consumer | Allowed project dependencies |
| --- | --- |
| `shared` | None |
| `mesh` | `shared` |
| `security` | `shared` |
| `androidApp`, `desktopApp` | `shared`, plus `mesh` and `security` for integration |
| `testing` | `shared` |
| `playground` | `shared`, `testing`, `mesh`, `security` |

- Develop features against interfaces in `shared`. Use another team's real
  library only for an explicitly requested integration or a focused playground
  experiment. Construct real services at the app's wiring point and pass
  interfaces to feature code. Keep concrete imports out of screens and business logic.
- Neither app may import the other app. Libraries must never depend on an app.
  Never introduce circular dependencies or reach across modules using source
  paths, copied implementations or another team's private helpers.
- Keep mesh and security independent. Mesh routes opaque bytes. Security handles
  cryptographic operations without choosing a transport. For an outgoing message,
  the app coordinates encryption and passes the resulting bytes to mesh.
- Declare third-party dependencies directly in the module that uses them.
  Reuse versions from `gradle/libs.versions.toml`. Do not rely on another
  module's transitive libraries or change its dependencies to support your feature.
- No module may depend on `playground`. The four team modules may also use
  `testing` in test source sets. The two apps may use it in debug-only
  configurations. Never include test doubles in production builds.

## Where code belongs

- Keep team-specific models, helpers, storage, SDK adapters and implementation
  details in the owning module. Prefer `internal` visibility for private module APIs.
- Put agreed cross-team interfaces, data models and protocol constants in
  `shared`. Start with `shared/src/commonMain/kotlin/com/example/ripple/shared/Services.kt`.
  Keep new contracts independent of UI, platform SDKs and concrete services.
  Avoid moving code into `shared` solely because two implementations look similar.
- Before changing a shared contract, identify consumers and agree on signatures,
  behavior, errors and compatibility. Update affected fakes, tests and authorized
  callers together. If a contract is missing, use a local adapter or test double
  while the teams agree on the public API.
- In KMP modules, put portable code in `commonMain`, Android integrations in
  `androidMain` and desktop implementations in `jvmMain`. Keep portable tests
  in `commonTest`. The standalone apps use their existing source layouts.

## One Android playground for all teams

`playground/` is a debug-only Android app with its own application ID. Run
**playground** in Android Studio or use `./gradlew :playground:installDebug`
and open **Ripple Playground**.

- Freely replace `Playground()` in
  `playground/src/main/kotlin/com/example/ripple/playground/MainActivity.kt`
  in your local checkout. Keep personal experiments out of shared commits.
  Coordinate permanent changes to the starter screen with the other teams.
- Exercise one real service at a time and fake the rest. For example, test a
  mesh connection with sample bytes without waiting for security or the app UI.
  Move reusable production logic into its owning module and repeatable checks
  into automated tests.
- The starter screen simulates delivery, trust and AI responses in memory.
  Use synthetic data only. Android cannot run desktop JVM or Windows-native
  implementations. Test those in the desktop or JVM environment.

## Reusable testing support

`testing/` is a KMP library for Android and JVM. It provides `Samples`,
`FakeMeshService`, `FakeSecurityService` and `FakeAiService` in
`testing/src/commonMain/kotlin/com/example/ripple/testing/Fakes.kt`.

- Use fresh fake instances per test. Configure peers, trusted IDs or scripted
  replies to exercise success and failure cases. A simulated trust decision
  provides no authentication or encryption.
- Keep one-off doubles in the owning module's tests. Put reusable fixtures and
  fakes in `testing` against the agreed `shared` contracts.
- For KMP tests, add `implementation(project(":testing"))` inside
  `commonTest.dependencies`. For Android app development, use
  `debugImplementation(project(":testing"))` and keep fake wiring in `src/debug`.
  Never add a dependency from `shared` back to `testing`.

## Verification

Use the Gradle wrapper. Run the checks for the modules you changed and report
what passed, what failed and which behavior was simulated.

| Scope | Command |
| --- | --- |
| Android app | `./gradlew :androidApp:assembleDebug` |
| Desktop app | `./gradlew :desktopApp:classes` |
| Mesh | `./gradlew :mesh:assemble :mesh:jvmTest :mesh:testAndroidHostTest` |
| Security | `./gradlew :security:assemble :security:jvmTest :security:testAndroidHostTest` |
| Shared contracts | `./gradlew :shared:jvmTest :shared:testAndroidHostTest` |
| Reusable fakes | `./gradlew :testing:jvmTest :testing:testAndroidHostTest` |
| Playground | `./gradlew :playground:assembleDebug` |

After shared contract, dependency or integration changes, check both apps with
`./gradlew :androidApp:assembleDebug :desktopApp:classes`. Verify real device
connectivity and platform security separately from simulated tests.
