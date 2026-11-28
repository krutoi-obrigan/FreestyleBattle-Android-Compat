
package dev.freestylecompat.mixin;

import com.freestyle.mod.voice.VoskBundle;
import com.sun.jna.NativeLibrary;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

@Mixin(value = VoskBundle.class, remap = false)
public abstract class VoskBundleMixin {

    @Shadow
    private static boolean nativesLoaded;

    @Inject(
        method = "loadNatives(Ljava/nio/file/Path;)V",
        at = @At("HEAD"),
        cancellable = true,
        remap = false
    )
    private static void freestyleAndroidCompat$loadAndroid(
        Path originalPath,
        CallbackInfo callback
    ) {
        String osName = System.getProperty("os.name", "").toLowerCase();
        String osArch = System.getProperty("os.arch", "").toLowerCase();

        boolean linuxArm64 = osName.contains("linux")
            && (osArch.equals("aarch64") || osArch.equals("arm64"));

        if (!linuxArm64) {
            return;
        }

        if (nativesLoaded) {
            callback.cancel();
            return;
        }

        try {
            loadAndroidLibrary();

            nativesLoaded = true;
            callback.cancel();

            System.out.println(
                "[FreestyleCompat] Android ARM64 Vosk loaded successfully"
            );

        } catch (Throwable exception) {
            exception.printStackTrace();

            throw new IllegalStateException(
                "Failed to initialize Android ARM64 Vosk",
                exception
            );
        }
    }

    private static void loadAndroidLibrary() throws Exception {
        String tmpDir = System.getProperty("java.io.tmpdir");

        if (tmpDir == null || tmpDir.isEmpty()) {
            throw new IOException("java.io.tmpdir is not configured");
        }

        Path nativeDirectory = Path.of(tmpDir)
            .resolve("freestyle-android-compat")
            .resolve("natives");

        Files.createDirectories(nativeDirectory);

        Path libraryPath = nativeDirectory.resolve("libvosk.so");

        String[] resourcePaths = {
            "android-aarch64/libvosk.so",
            "FreestyleBattle-Android-Compat/src/main/resources/android-aarch64/libvosk.so",
            "src/main/resources/android-aarch64/libvosk.so"
        };

        InputStream input = null;
        String foundPath = null;

        ClassLoader modLoader = VoskBundleMixin.class.getClassLoader();

        for (String resourcePath : resourcePaths) {
            input = modLoader.getResourceAsStream(resourcePath);

            if (input == null) {
                input = Thread.currentThread()
                    .getContextClassLoader()
                    .getResourceAsStream(resourcePath);
            }

            if (input == null) {
                input = VoskBundleMixin.class
                    .getResourceAsStream("/" + resourcePath);
            }

            if (input != null) {
                foundPath = resourcePath;
                break;
            }
        }

        if (input == null) {
            throw new IOException(
                "libvosk.so not found in mod resources. Checked: "
                    + String.join(", ", resourcePaths)
            );
        }

        System.out.println(
            "[FreestyleCompat] Found native resource: " + foundPath
        );

        try (InputStream resource = input) {
            Path temporaryFile = nativeDirectory.resolve("libvosk.so.tmp");

            Files.copy(
                resource,
                temporaryFile,
                StandardCopyOption.REPLACE_EXISTING
            );

            try {
                Files.move(
                    temporaryFile,
                    libraryPath,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                );
            } catch (IOException exception) {
                Files.move(
                    temporaryFile,
                    libraryPath,
                    StandardCopyOption.REPLACE_EXISTING
                );
            }
        }

        System.out.println(
            "[FreestyleCompat] Native library copied to: " + libraryPath
        );

        NativeLibrary nativeLibrary =
            NativeLibrary.getInstance(libraryPath.toAbsolutePath().toString());

        Class<?> libVoskClass =
            Class.forName("com.freestyle.mod.voice.LibVosk");

        Class<?> nativeLibraryClass =
            Class.forName("com.sun.jna.NativeLibrary");

        Method registerMethod = libVoskClass.getDeclaredMethod(
            "register",
            nativeLibraryClass
        );

        registerMethod.setAccessible(true);
        registerMethod.invoke(null, nativeLibrary);

        Method logLevelMethod = libVoskClass.getDeclaredMethod(
            "vosk_set_log_level",
            int.class
        );

        logLevelMethod.setAccessible(true);
        logLevelMethod.invoke(null, -1);
    }
}
