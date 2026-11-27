
package dev.freestylecompat.mixin;

import com.freestyle.mod.voice.VoskBundle;
import com.sun.jna.NativeLibrary;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;

@Mixin(value = VoskBundle.class, remap = false)
public abstract class VoskBundleMixin {

    @Redirect(
        method = "loadNatives(Ljava/nio/file/Path;)V",
        at = @At(
            value = "INVOKE",
            target = "Lcom/sun/jna/NativeLibrary;getInstance(Ljava/lang/String;)Lcom/sun/jna/NativeLibrary;"
        ),
        remap = false
    )
    private static NativeLibrary freestyleAndroidCompat$loadAndroidNative(String originalPath) {
        try {
            String tempDirectory = System.getProperty("java.io.tmpdir");

            if (tempDirectory == null || tempDirectory.isBlank()) {
                throw new IllegalStateException(
                    "java.io.tmpdir is not configured"
                );
            }

            Path nativeDirectory = Path.of(
                tempDirectory,
                "freestyle-android-compat",
                "natives"
            );

            Files.createDirectories(nativeDirectory);

            Path nativeFile = nativeDirectory.resolve("libvosk.so");
            Path temporaryFile = Files.createTempFile(
                nativeDirectory,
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
                        "Android ARM64 libvosk.so resource was not found"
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
                        nativeFile,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE
                    );
                } catch (AtomicMoveNotSupportedException exception) {
                    Files.move(
                        temporaryFile,
                        nativeFile,
                        StandardCopyOption.REPLACE_EXISTING
                    );
                }
            } finally {
                Files.deleteIfExists(temporaryFile);
            }

            return NativeLibrary.getInstance(
                nativeFile.toAbsolutePath().toString()
            );

        } catch (IOException exception) {
            throw new IllegalStateException(
                "Failed to prepare Android ARM64 Vosk library",
                exception
            );
        }
    }
}
