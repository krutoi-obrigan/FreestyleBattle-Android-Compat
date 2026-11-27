package dev.freestylecompat.mixin;

import com.sun.jna.NativeLibrary;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

@Mixin(targets = "com.freestyle.mod.voice.VoskBundle")
public abstract class VoskBundleMixin {
    private static final String ANDROID_NATIVE_RESOURCE =
            "/android-aarch64/libvosk.so";

    @Redirect(
            method = "loadNatives(Ljava/nio/file/Path;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/sun/jna/NativeLibrary;getInstance(Ljava/lang/String;)Lcom/sun/jna/NativeLibrary;"
            ),
            require = 1
    )
    private static NativeLibrary freestyleCompat$loadAndroidVosk(String ignoredOriginalPath) {
        try {
            String tempProperty = System.getProperty("java.io.tmpdir");
            if (tempProperty == null || tempProperty.isBlank()) {
                throw new IOException("java.io.tmpdir is not set. Set it to an app-private writable directory.");
            }

            Path privateDirectory = Path.of(tempProperty)
                    .toAbsolutePath()
                    .normalize()
                    .resolve("freestyle-android-compat")
                    .resolve("natives");
            Files.createDirectories(privateDirectory);

            Path nativeFile = privateDirectory.resolve("libvosk.so");
            try (InputStream input = VoskBundleMixin.class.getResourceAsStream(ANDROID_NATIVE_RESOURCE)) {
                if (input == null) {
                    throw new IOException("Android libvosk.so is missing from the compatibility mod.");
                }
                Path stagingFile = privateDirectory.resolve("libvosk.so.new");
                Files.copy(input, stagingFile, StandardCopyOption.REPLACE_EXISTING);
                try {
                    Files.move(stagingFile, nativeFile,
                            StandardCopyOption.REPLACE_EXISTING,
                            StandardCopyOption.ATOMIC_MOVE);
                } catch (IOException atomicMoveUnavailable) {
                    Files.move(stagingFile, nativeFile, StandardCopyOption.REPLACE_EXISTING);
                }
            }

            return NativeLibrary.getInstance(nativeFile.toAbsolutePath().toString());
        } catch (Throwable error) {
            throw new IllegalStateException(
                    "FreestyleBattle Android Compat could not prepare/load private Android libvosk.so. " +
                    "Check that -Djava.io.tmpdir points to a writable app-private directory.",
                    error
            );
        }
    }
}
