package dev.freestylecompat;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.TargetDataLine;

@Mod.EventBusSubscriber(
    modid = "freestyle_android_compat",
    value = Dist.CLIENT,
    bus = Mod.EventBusSubscriber.Bus.FORGE
)
public final class MicDiagnostic {
    private static final Logger LOGGER = LogUtils.getLogger();

    private MicDiagnostic() {
    }

    @SubscribeEvent
    public static void registerCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(
            Commands.literal("freestylecompat_mic_test")
                .executes(context -> {
                    context.getSource().sendSuccess(
                        () -> Component.literal(
                            "[Compat] Testing Java Sound microphone: 48 kHz, then 16 kHz. Check latest.log."
                        ),
                        false
                    );

                    Thread testThread = new Thread(
                        MicDiagnostic::runTests,
                        "FreestyleCompat-MicTest"
                    );
                    testThread.setDaemon(true);
                    testThread.start();
                    return 1;
                })
        );
    }

    private static void runTests() {
        LOGGER.info("[FreestyleCompat] ===== Java Sound microphone test started =====");
        LOGGER.info("[FreestyleCompat] os.name={}, os.arch={}, java.version={}",
            System.getProperty("os.name"),
            System.getProperty("os.arch"),
            System.getProperty("java.version"));

        testFormat(48000);
        testFormat(16000);

        LOGGER.info("[FreestyleCompat] ===== Java Sound microphone test finished =====");

        Minecraft.getInstance().execute(() -> {
            if (Minecraft.getInstance().player != null) {
                Minecraft.getInstance().player.displayClientMessage(
                    Component.literal(
                        "[FreestyleCompat] Mic test finished. Open latest.log and find 'Java Sound mic test'."
                    ),
                    false
                );
            }
        });
    }

    private static void testFormat(int sampleRate) {
        AudioFormat format = new AudioFormat(
            AudioFormat.Encoding.PCM_SIGNED,
            sampleRate,
            16,
            1,
            2,
            sampleRate,
            false
        );

        TargetDataLine line = null;
        long sampleCount = 0;
        long sumSquares = 0;
        int peak = 0;
        int successfulReads = 0;
        int zeroReads = 0;
        int totalBytes = 0;

        LOGGER.info("[FreestyleCompat] Java Sound mic test: trying {} Hz, 16-bit, mono",
            sampleRate);

        try {
            line = AudioSystem.getTargetDataLine(format);
            line.open(format, 4096);
            LOGGER.info("[FreestyleCompat] {} Hz: line opened; lineInfo={}, bufferSize={}",
                sampleRate, line.getLineInfo(), line.getBufferSize());

            line.start();
            LOGGER.info("[FreestyleCompat] {} Hz: line started; isOpen={}, isRunning={}",
                sampleRate, line.isOpen(), line.isRunning());

            byte[] buffer = new byte[2048];
            long endTime = System.nanoTime() + 2_000_000_000L;

            while (System.nanoTime() < endTime) {
                int count = line.read(buffer, 0, buffer.length);

                if (count < 0) {
                    throw new IllegalStateException("TargetDataLine.read returned " + count);
                }
                if (count == 0) {
                    zeroReads++;
                    continue;
                }

                successfulReads++;
                totalBytes += count;

                // PCM_SIGNED, 16-bit, little-endian. Audio is measured, never saved.
                for (int i = 0; i + 1 < count; i += 2) {
                    int sample = (short) (
                        (buffer[i] & 0xFF) | (buffer[i + 1] << 8)
                    );
                    int absolute = Math.abs(sample);
                    if (absolute > peak) {
                        peak = absolute;
                    }
                    sumSquares += (long) sample * sample;
                    sampleCount++;
                }
            }

            double rms = sampleCount > 0
                ? Math.sqrt((double) sumSquares / sampleCount)
                : 0.0;

            LOGGER.info(
                "[FreestyleCompat] Java Sound mic test {} Hz RESULT: SUCCESS; reads={}, zeroReads={}, bytes={}, samples={}, peak={}, rms={}",
                sampleRate, successfulReads, zeroReads, totalBytes, sampleCount, peak, rms
            );
        } catch (Throwable error) {
            LOGGER.error(
                "[FreestyleCompat] Java Sound mic test {} Hz RESULT: FAILED; {}: {}",
                sampleRate,
                error.getClass().getName(),
                error.getMessage(),
                error
            );
        } finally {
            if (line != null) {
                try {
                    if (line.isRunning()) {
                        line.stop();
                    }
                } catch (Throwable error) {
                    LOGGER.warn("[FreestyleCompat] {} Hz: error while stopping mic line",
                        sampleRate, error);
                }
                try {
                    if (line.isOpen()) {
                        line.close();
                    }
                } catch (Throwable error) {
                    LOGGER.warn("[FreestyleCompat] {} Hz: error while closing mic line",
                        sampleRate, error);
                }
            }
        }
    }
}
