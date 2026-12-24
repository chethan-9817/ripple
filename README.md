This is a Kotlin Multiplatform project targeting Android, Desktop (JVM).

* [/shared](./shared/src) is for code that will be shared across your Compose Multiplatform applications.
  It contains several subfolders:
  - [commonMain](./shared/src/commonMain/kotlin) is for code that’s common for all targets.
  - Other folders are for Kotlin code that will be compiled for only the platform indicated in the folder name.
    For example, if you want to use Apple’s CoreCrypto for the iOS part of your Kotlin app,
    the [iosMain](./shared/src/iosMain/kotlin) folder would be the right place for such calls.
    Similarly, if you want to edit the Desktop (JVM) specific part, the [jvmMain](./shared/src/jvmMain/kotlin)
    folder is the appropriate location.

### Running the apps

Use the run configurations provided by the run widget in your IDE's toolbar. You can also use these commands and options:

- Android app: `./gradlew :androidApp:assembleDebug`
- Desktop app:
  - Hot reload: `./gradlew :desktopApp:hotRun --auto`
  - Standard run: `./gradlew :desktopApp:run`

### Running tests

Use the run button in your IDE's editor gutter, or run tests using Gradle tasks:

- Android tests: `./gradlew :shared:testAndroidHostTest`
- Desktop tests: `./gradlew :shared:jvmTest`

---

Learn more about [Kotlin Multiplatform](https://www.jetbrains.com/help/kotlin-multiplatform-dev/get-started.html)…

### Android playground

Select **playground** in Android Studio and run it on an emulator or phone.
Alternatively, run `./gradlew :playground:installDebug` and open **Ripple Playground**.
It installs alongside Ripple and has no release variant.

Edit [Playground()](playground/src/main/kotlin/com/example/ripple/playground/MainActivity.kt)
for local experiments. The app already depends on mesh, security, shared and testing.
Keep personal edits local so other teams can reuse the starter screen.

Select a peer, check its simulated trust status, connect and send a sample message.
Disconnect to switch peers. **Ask mock AI** works even while disconnected.
Everything runs in memory. Trust checks use a list of IDs, delivery uses a local queue
and AI replies are scripted. Use sample data only.

### Reusable test data

[Samples and fakes](testing/src/commonMain/kotlin/com/example/ripple/testing/Fakes.kt)
implement the [shared contracts](shared/src/commonMain/kotlin/com/example/ripple/shared/Services.kt).
Customize the peer list, trusted IDs or AI response function for each scenario.
Use `implementation(project(":testing"))` inside a KMP commonTest dependency block
or `debugImplementation(project(":testing"))` for Android debug builds.
Keep it out of production dependencies.

Run `./gradlew :testing:jvmTest :testing:testAndroidHostTest` to check the fakes.
