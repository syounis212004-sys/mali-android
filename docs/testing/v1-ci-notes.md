# V1 CI execution notes
- Initial setup action failed before Gradle: sdkmanager requested obsolete package "tools" and exited 1 (run 46692809151). Use runner's preinstalled cmdline tools, explicit platform-tools, platforms;android-35, build-tools;35.0.0 instead. Preserve all gate names.
- Include JVM domain tests explicitly in mali-unit; Android test tasks do not cover plain Kotlin modules.
- Test source committed before implementation; initial CI could not establish assertion-level RED due to the SDK setup error. Do not claim complete RED/GREEN proof.
- The public debug artifact is only a preview; release signing requires protected secrets.
