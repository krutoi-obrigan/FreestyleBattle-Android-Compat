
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
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;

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
        if (!isAndroidArm64()) {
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

        } catch (Exception exception) {
            throw new IllegalStateException(
                "Failed to initialize Android ARM64 Vosk",
                exception
            );
        }
    }

    private static boolean isAndroidArm64() {
        String arch = System.getProperty("os.arch", "")
            .toLowerCase();

        String runtime = System.getProperty("java.runtime.name", "")
            .toLowerCase();

        String vm = System.getProperty("java.vm.name", "")
            .toLowerCase();

        boolean arm64 =
            arch.equals("aarch64") || arch.equals("arm64");

        boolean android =
            runtime.contains("android") ||
            vm.contains("dalvik") ||
            vm.contains("android");

        return arm64 && android;
    }

    private static void loadAndroidLibrary() throws Exception {
        String tempDirectory = System.getProperty("java.io.tmpdir");

        if (tempDirectory == null || tempDirectory.isBlank()) {
            throw new IOException("java.io.tmpdir is not configured");
        }

        Path directory = Path.of(
            tempDirectory,
            "freestyle-android-compat",
            "natives"
        );

        Files.createDirectories(directory);

        Path libraryFile = directory.resolve("libvosk.so");
        Path temporaryFile = Files.createTempFile(
            directory,
            "libvosk-",
            ".tmp"
        );

        try {
            InputStream resource =
                VoskBundleMixin.class.getResourceAsStream(
                    "/android-aarch64/libvosk.so"
                );

            if (resource == null) {
                throw new IOException(
                    "Android ARM64 libvosk.so resource not found"
                );
            }

            try (InputStream input = resource) {
                Files.copy(
                    input,
                    temporaryFile,
                    StandardCopyOption.REPLACE_EXISTING
                );
            }

            try {
                Files.move(
                    temporaryFile,
                    libraryFile,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                );
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(
                    temporaryFile,
                    libraryFile,
                    StandardCopyOption.REPLACE_EXISTING
                );
            }

        } finally {
            Files.deleteIfExists(temporaryFile);
        }

        NativeLibrary library = NativeLibrary.getInstance(
            libraryFile.toAbsolutePath().toString()
        );

        Class<?> libVosk = Class.forName(
            "com.freestyle.mod.voice.LibVosk"
        );

        Method register = libVosk.getDeclaredMethod(
            "register",
            NativeLibrary.class
        );

        register.setAccessible(true);
        invoke(register, null, library);

        Method setLogLevel = libVosk.getDeclaredMethod(
            "vosk_set_log_level",
            int.class
        );

        setLogLevel.setAccessible(true);
        invoke(setLogLevel, null, -1);
    }

    private static Object invoke(
        Method method,
        Object receiver,
        Object... arguments
    ) throws Exception {
        try {
            return method.invoke(receiver, arguments);
        } catch (InvocationTargetException exception) {
            Throwable cause = exception.getCause();

            if (cause instanceof Exception) {
                throw (Exception) cause;
            }

            if (cause instanceof Error) {
                throw (Error) cause;
            }

            throw exception;
        }
    }
}
