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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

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
                            Component.literal("[Compat] Mic test is already running.")
                        );
                        return 0;
                    }

                    context.getSource().sendSuccess(
                        () -> Component.literal(
                            "[Compat] Testing Java Sound mic at 48 kHz and 16 kHz. Check latest.log."
                        ),
                        false
                    );

                    Thread testThread = new Thread(() -> {
                        try {
                            runTests();
                        } finally {
                            TEST_RUNNING.set(false);
                        }
                    }, "FreestyleCompat-MicTest");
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
                        "[FreestyleCompat] Mic test finished. Check latest.log for both sample rates."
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
        try {
            LOGGER.info("[FreestyleCompat] Java Sound mic test: trying {} Hz, 16-bit, mono",
                sampleRate);

            line = AudioSystem.getTargetDataLine(format);
            line.open(format, 4096);
            LOGGER.info("[FreestyleCompat] {} Hz: OPEN SUCCESS; lineInfo={}, bufferSize={}, available={}",
                sampleRate, line.getLineInfo(), line.getBufferSize(), line.available());

            line.start();
            boolean running = line.isRunning();
            LOGGER.info("[FreestyleCompat] {} Hz: after start: isOpen={}, isRunning={}, available={}",
                sampleRate, line.isOpen(), running, line.available());

            if (!running) {
                LOGGER.warn("[FreestyleCompat] {} Hz: NOT RUNNING after start; skipping read to avoid a blocked test",
                    sampleRate);
                return;
            }

            CountDownLatch finished = new CountDownLatch(1);
            AtomicLong bytesRead = new AtomicLong(0);
            AtomicLong samplesRead = new AtomicLong(0);
            AtomicLong sumSquares = new AtomicLong(0);
            AtomicLong peak = new AtomicLong(0);
            AtomicLong zeroReads = new AtomicLong(0);

            TargetDataLine activeLine = line;
            Thread reader = new Thread(() -> {
                try {
                    byte[] buffer = new byte[2048];
                    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
                    while (System.nanoTime() < deadline && activeLine.isOpen()) {
                        int count = activeLine.read(buffer, 0, buffer.length);
                        if (count < 0) {
                            break;
                        }
                        if (count == 0) {
                            zeroReads.incrementAndGet();
                            continue;
                        }

                        bytesRead.addAndGet(count);
                        for (int i = 0; i + 1 < count; i += 2) {
                            int sample = (short) (
                                (buffer[i] & 0xFF) | (buffer[i + 1] << 8)
                            );
                            long absolute = Math.abs((long) sample);
                            peak.accumulateAndGet(absolute, Math::max);
                            sumSquares.addAndGet((long) sample * sample);
                            samplesRead.incrementAndGet();
                        }
                    }
                } catch (Throwable error) {
                    LOGGER.warn("[FreestyleCompat] {} Hz: reader thread failed: {}",
                        sampleRate, error.toString());
                } finally {
                    finished.countDown();
                }
            }, "FreestyleCompat-MicReader-" + sampleRate);
            reader.setDaemon(true);
            reader.start();

            boolean completed = finished.await(3, TimeUnit.SECONDS);
            if (!completed) {
                LOGGER.warn("[FreestyleCompat] {} Hz: READ TIMEOUT after 3 seconds; closing line",
                    sampleRate);
                try {
                    line.close();
                } catch (Throwable ignored) {
                }
                finished.await(1, TimeUnit.SECONDS);
            }

            long samples = samplesRead.get();
            double rms = samples > 0
                ? Math.sqrt((double) sumSquares.get() / samples)
                : 0.0;

            LOGGER.info(
                "[FreestyleCompat] Java Sound mic test {} Hz RESULT: opened=true, running={}, readCompleted={}, bytes={}, samples={}, zeroReads={}, peak={}, rms={}",
                sampleRate, running, completed, bytesRead.get(), samples, zeroReads.get(),
                peak.get(), rms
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
