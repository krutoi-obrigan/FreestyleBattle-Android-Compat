# FreestyleBattle Android Compatibility (test build)

Separate client-side Forge adapter for the FreestyleBattle 1.0.0 voice loader.

Target:
- Minecraft 1.20.1
- Forge 47.4.28
- Java 17
- Android ARM64 / AArch64

The mixin redirects the `NativeLibrary.getInstance(String)` call made by
`com.freestyle.mod.voice.VoskBundle.loadNatives(Path)`. It copies the supplied
Android `libvosk.so` into `${java.io.tmpdir}/freestyle-android-compat/natives/`
and asks JNA to load it from there.

## Required launcher JVM argument

Set `-Djava.io.tmpdir` to a writable directory inside the launcher's private
app storage, not `/storage/emulated/0` or another shared-storage location.
The exact directory depends on the launcher installation.

## Build

Requires JDK 17 and Gradle 8.1.1:

```sh
gradle build --no-daemon
```

The output JAR is in `build/libs/`.

## Important

This is an experimental compatibility adapter. It does not include or modify
the FreestyleBattle mod. Install the original FreestyleBattle 1.0.0 separately.
The Android native library is the user-supplied ARM64 binary; successful
loading still depends on the launcher/JVM native linker namespace and the
runtime's JNA setup.
