# V1 CI execution notes
- Initial setup action failed before Gradle: sdkmanager requested obsolete package "tools" and exited 1 (run 46692809151). Use runner's preinstalled cmdline tools, explicit platform-tools, platforms;android-35, build-tools;35.0.0 instead. Preserve all gate names.
- Include JVM domain tests explicitly in mali-unit; Android test tasks do not cover plain Kotlin modules.
- Test source committed before implementation; initial CI could not establish assertion-level RED due to the SDK setup error. Do not claim complete RED/GREEN proof.
- The public debug artifact is only a preview; release signing requires protected secrets.

- Run 46693604896 established that sdkmanager was not in PATH before setup. Read the pinned action's action.yml: its packages input defaults to obsolete `tools platform-tools`. Override packages explicitly and keep its actual SDK/path setup. CI-only edits trigger Android gates now.
- Local Kotlin compiler + JVM executed 12 domain smoke assertions (exact amounts, ledger, multilingual SMS, ignored patterns, encrypted backup); all passed. This is not a substitute for Android CI or the JUnit suite.

- Run 46693876500 reached Gradle, but the KSP plugin marker could not be resolved despite upstream publication. Use Kotlin's bundled KAPT processor for Room, as the working Halaqati build does; keep other dependency pins unchanged.

- Run 46694388630 failed resolving dozens of published Maven Central dependencies (Kotlin reflect, annotations, ASM, Gson, etc.), not just KSP. Add canonical repo1 and Google's documented Central mirror; diagnose HTTP status for the same known POM from each route. No changes to runtime Internet policy.

- Run 46694815928: Maven routes returned 200; app compile failed at MaliViewModel.kt lines 64,72,149 because RoomDatabase was hidden by implementation scope. API29 instrumentation independently failed on BigInteger.longValueExact(). Export room-runtime via api and use a checked bitLength conversion in the two ledger aggregations; add signed-boundary and overflow regression tests on JVM and device. Preserve all CI job names, memory, and minSdk 29. Await new CI evidence.
