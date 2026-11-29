package dev.freestylecompat.mixin;

import com.freestyle.mod.voice.Mic;

import dev.freestylecompat.audio.OpenALMicLine;

import javax.sound.sampled.TargetDataLine;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Mic.class, remap = false)
public abstract class MicMixin {

    @Inject(
        method = "open(Ljava/lang/String;)Ljavax/sound/sampled/TargetDataLine;",
        at = @At("HEAD"),
        cancellable = true,
        remap = false
    )
    private static void freestyleAndroidCompat$useOpenAL(
        String selectedDevice,
        CallbackInfoReturnable<TargetDataLine> callback
    ) {
        try {
            callback.setReturnValue(OpenALMicLine.create());
        } catch (Throwable exception) {
            throw new IllegalStateException(
                "FreestyleCompat could not initialize OpenAL microphone",
                exception
            );
        }
    }
}
