# Technology choices

[Milestone 1](../mvp/01-account.md) must work offline after setup. Start with one Android application module and Gradle Kotlin DSL. Add dependencies when their first feature lands.

| Concern | Choice | Reason |
| --- | --- | --- |
| Language | Kotlin | Share money rules between JVM tests and Android. |
| UI | Jetpack Compose, Material 3, Navigation Compose | Build the [Persian design system](../design/design-system.md) with native controls and sheets. |
| State | MVVM, StateFlow, coroutines and Flow | Keep inputs flowing to the ViewModel and render immutable screen state. |
| Storage | Room for accounts, entries and audit events | Commit related writes atomically and observe balances. |
| Preferences | DataStore | Persist display units and theme separately from financial records. |
| Dependency injection | Hilt | Bind repository implementations at the application boundary. |
| Tests | JUnit, MockK where needed, Compose UI Test | Test arithmetic on the JVM, Room on Android, and user flows in Compose. |

## Later capabilities

Use WorkManager for deferrable background jobs when needed. Introduce Retrofit, OkHttp and Kotlinx Serialization with the first remote API. Keep backend work outside M1. The planned server uses ASP.NET Core, EF Core, PostgreSQL and Docker Compose. Keep AI providers behind a server interface.

[How the parts fit together](architecture.md)
