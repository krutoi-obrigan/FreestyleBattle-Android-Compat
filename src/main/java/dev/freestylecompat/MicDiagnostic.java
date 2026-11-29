package dev.freestylecompat;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.BufferUtils;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.ALC11;
import org.lwjgl.openal.AL10;
import org.slf4j.Logger;

import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicBoolean;

@Mod.EventBusSubscriber(
    modid = "freestyle_android_compat",
    value = Dist.CLIENT,
    bus = Mod.EventBusSubscriber.Bus.FORGE
)
public final class MicDiagnostic {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final AtomicBoolean TEST_RUNNING = new AtomicBoolean(false);

    private MicDiagnostic() {
    }

    @SubscribeEvent
    public static void registerCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(
            Commands.literal("freestylecompat_mic_test")
                .executes(context -> {
                    if (!TEST_RUNNING.compareAndSet(false, true)) {
                        context.getSource().sendFailure(
                            Component.literal("[Compat] Microphone test is already running.")
                        );
                        return 0;
                    }

                    context.getSource().sendSuccess(
                        () -> Component.literal(
                            "[Compat] Starting OpenAL Capture test (48 kHz, then 16 kHz). Check latest.log."
                        ),
                        false
                    );

                    Thread testThread = new Thread(() -> {
                        try {
                            runTests();
                        } finally {
                            TEST_RUNNING.set(false);
                            Minecraft.getInstance().execute(() -> {
                                if (Minecraft.getInstance().player != null) {
                                    Minecraft.getInstance().player.displayClientMessage(
                                        Component.literal(
                                            "[Compat] OpenAL mic test finished. Check latest.log for 'OpenAL Capture'."
                                        ),
                                        false
                                    );
                                }
                            });
                        }
                    }, "FreestyleCompat-OpenALMicTest");

                    testThread.setDaemon(true);
                    testThread.start();
                    return 1;
                })
        );
    }

    private static void runTests() {
        LOGGER.info("[FreestyleCompat] ===== OpenAL Capture microphone test started =====");
        LOGGER.info("[FreestyleCompat] os.name={}, os.arch={}, java.version={}",
            System.getProperty("os.name"),
            System.getProperty("os.arch"),
            System.getProperty("java.version"));

        testCaptureFormat(48000);
        testCaptureFormat(16000);

        LOGGER.info("[FreestyleCompat] ===== OpenAL Capture microphone test finished =====");
    }

    private static void testCaptureFormat(int sampleRate) {
        final int channels = 1;
        final int bytesPerSample = 2;
        final int requestedBufferSamples = sampleRate * 2;
        long device = 0L;

        LOGGER.info("[FreestyleCompat] OpenAL Capture: trying {} Hz, mono, signed 16-bit PCM",
            sampleRate);

        try {
            device = ALC11.alcCaptureOpenDevice(
                (ByteBuffer) null,
                sampleRate,
                AL10.AL_FORMAT_MONO16,
                requestedBufferSamples
            );

            if (device == 0L) {
                int error = ALC10.alcGetError(0L);
                LOGGER.error(
                    "[FreestyleCompat] OpenAL Capture {} Hz RESULT: OPEN FAILED; ALC error=0x{}",
                    sampleRate,
                    Integer.toHexString(error)
                );
                return;
            }

            int openError = ALC10.alcGetError(device);
            LOGGER.info(
                "[FreestyleCompat] OpenAL Capture {} Hz: device opened; ALC error=0x{}",
                sampleRate,
                Integer.toHexString(openError)
            );

            ALC11.alcCaptureStart(device);
            int startError = ALC10.alcGetError(device);
            LOGGER.info(
                "[FreestyleCompat] OpenAL Capture {} Hz: capture start requested; ALC error=0x{}",
                sampleRate,
                Integer.toHexString(startError)
            );

            // Give the capture backend time to collect samples.
            Thread.sleep(1500L);

            int availableSamples = ALC10.alcGetInteger(device, ALC11.ALC_CAPTURE_SAMPLES);
            int queryError = ALC10.alcGetError(device);

            LOGGER.info(
                "[FreestyleCompat] OpenAL Capture {} Hz: availableSamples={}, ALC error=0x{}",
                sampleRate,
                availableSamples,
                Integer.toHexString(queryError)
            );

            if (availableSamples <= 0) {
                LOGGER.warn(
                    "[FreestyleCompat] OpenAL Capture {} Hz RESULT: NO SAMPLES AVAILABLE",
                    sampleRate
                );
                return;
            }

            int samplesToRead = Math.min(availableSamples, sampleRate);
            ByteBuffer audio = BufferUtils.createByteBuffer(samplesToRead * bytesPerSample);

            ALC11.alcCaptureSamples(device, audio, samplesToRead);
            int readError = ALC10.alcGetError(device);

            long sumSquares = 0L;
            int peak = 0;
            for (int i = 0; i + 1 < samplesToRead * bytesPerSample; i += 2) {
                int sample = (short) (
                    (audio.get(i) & 0xFF) | (audio.get(i + 1) << 8)
                );
                int absolute = Math.abs(sample);
                if (absolute > peak) {
                    peak = absolute;
                }
                sumSquares += (long) sample * sample;
            }

            double rms = samplesToRead > 0
                ? Math.sqrt((double) sumSquares / samplesToRead)
                : 0.0;

            LOGGER.info(
                "[FreestyleCompat] OpenAL Capture {} Hz RESULT: READ SUCCESS; samplesRead={}, peak={}, rms={}, ALC error=0x{}",
                sampleRate,
                samplesToRead,
                peak,
                rms,
                Integer.toHexString(readError)
            );
        } catch (Throwable error) {
            LOGGER.error(
                "[FreestyleCompat] OpenAL Capture {} Hz RESULT: FAILED; {}: {}",
                sampleRate,
                error.getClass().getName(),
                error.getMessage(),
                error
            );
        } finally {
            if (device != 0L) {
                try {
                    ALC11.alcCaptureStop(device);
                } catch (Throwable error) {
                    LOGGER.warn("[FreestyleCompat] OpenAL Capture {} Hz: stop failed",
                        sampleRate, error);
                }
                try {
                    boolean closed = ALC11.alcCaptureCloseDevice(device);
                    LOGGER.info(
                        "[FreestyleCompat] OpenAL Capture {} Hz: device closed={}",
                        sampleRate,
                        closed
                    );
                } catch (Throwable error) {
                    LOGGER.warn("[FreestyleCompat] OpenAL Capture {} Hz: close failed",
                        sampleRate, error);
                }
            }
        }
    }
}
