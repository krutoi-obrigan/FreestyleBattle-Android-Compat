
package dev.freestylecompat;

import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.InvocationTargetException;

@Mod.EventBusSubscriber(
    modid = "freestyle_android_compat",
    value = Dist.CLIENT,
    bus = Mod.EventBusSubscriber.Bus.FORGE
)
public final class MicDiagnostic {

    private MicDiagnostic() {
    }

    @SubscribeEvent
    public static void registerCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(
            Commands.literal("freestylecompat_mic_test")
                .executes(context -> {
                    context.getSource().sendSuccess(
                        () -> Component.literal(
                            "[Compat] Testing Android microphone for 3 seconds..."
                        ),
                        false
                    );

                    Thread testThread = new Thread(
                        MicDiagnostic::runTest,
                        "FreestyleCompat-MicTest"
                    );

                    testThread.setDaemon(true);
                    testThread.start();

                    return 1;
                })
        );
    }

    private static void runTest() {
        Object recorder = null;
        String result;

        try {
            System.out.println("[FreestyleCompat] java.vm.name="
    + System.getProperty("java.vm.name"));

System.out.println("[FreestyleCompat] java.runtime.name="
    + System.getProperty("java.runtime.name"));

System.out.println("[FreestyleCompat] java.class.path="
    + System.getProperty("java.class.path"));

System.out.println("[FreestyleCompat] Current classloader="
    + MicDiagnostic.class.getClassLoader());

System.out.println("[FreestyleCompat] Context classloader="
    + Thread.currentThread().getContextClassLoader());

System.out.println("[FreestyleCompat] System classloader="
    + ClassLoader.getSystemClassLoader());

ClassLoader loader = MicDiagnostic.class.getClassLoader();

while (loader != null) {
    System.out.println("[FreestyleCompat] Parent loader=" + loader);
    loader = loader.getParent();
}

Class<?> audioRecordClass =
    Class.forName("android.media.AudioRecord");

            System.out.println(
                "[FreestyleCompat] AudioRecord class found"
            );

            Method minBufferMethod = audioRecordClass.getMethod(
                "getMinBufferSize",
                int.class,
                int.class,
                int.class
            );

            // 16000 Hz, mono, PCM 16-bit
            int minBuffer = (int) minBufferMethod.invoke(
                null,
                16000,
                16,
                2
            );

            System.out.println(
                "[FreestyleCompat] Minimum buffer: " + minBuffer
            );

            if (minBuffer <= 0) {
                throw new IllegalStateException(
                    "Unsupported AudioRecord buffer size: " + minBuffer
                );
            }

            int bufferSize = Math.max(minBuffer * 2, 6400);

            Constructor<?> constructor =
                audioRecordClass.getConstructor(
                    int.class,
                    int.class,
                    int.class,
                    int.class,
                    int.class
                );

            // MIC = 1, 16000 Hz, CHANNEL_IN_MONO = 16,
            // ENCODING_PCM_16BIT = 2
            recorder = constructor.newInstance(
                1,
                16000,
                16,
                2,
                bufferSize
            );

            Method getState = audioRecordClass.getMethod("getState");

            int state = (int) getState.invoke(recorder);

            System.out.println(
                "[FreestyleCompat] AudioRecord state: " + state
            );

            if (state != 1) {
                throw new IllegalStateException(
                    "AudioRecord is not initialized. State: " + state
                );
            }

            Method startRecording =
                audioRecordClass.getMethod("startRecording");

            Method getRecordingState =
                audioRecordClass.getMethod("getRecordingState");

            Method read = audioRecordClass.getMethod(
                "read",
                byte[].class,
                int.class,
                int.class
            );

            startRecording.invoke(recorder);

            int recordingState =
                (int) getRecordingState.invoke(recorder);

            System.out.println(
                "[FreestyleCompat] Recording state: " + recordingState
            );

            if (recordingState != 3) {
                throw new IllegalStateException(
                    "AudioRecord did not enter recording state"
                );
            }

            byte[] buffer = new byte[3200];

            long endTime = System.nanoTime()
                + 3_000_000_000L;

            long sampleCount = 0;
            long sumSquares = 0;

            int peak = 0;
            int successfulReads = 0;
            int zeroReads = 0;

            while (System.nanoTime() < endTime) {
                int count = (int) read.invoke(
                    recorder,
                    buffer,
                    0,
                    buffer.length
                );

                if (count < 0) {
                    throw new IllegalStateException(
                        "AudioRecord.read() error: " + count
                    );
                }

                if (count == 0) {
                    zeroReads++;
                    continue;
                }

                successfulReads++;

                // Проверяем только амплитуду, не сохраняем звук.
                for (int i = 0; i + 1 < count; i += 2) {
                    int sample =
                        (short) (
                            (buffer[i] & 0xFF)
                            | (buffer[i + 1] << 8)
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

            result =
                "AudioRecord TEST FINISHED\n"
                + "Reads: " + successfulReads + "\n"
                + "Zero reads: " + zeroReads + "\n"
                + "Samples: " + sampleCount + "\n"
                + "Peak: " + peak + "\n"
                + "RMS: " + String.format("%.2f", rms);

            System.out.println(
                "[FreestyleCompat] " + result.replace("\n", " | ")
            );

        } catch (Throwable error) {
            Throwable cause = error;

            while (cause instanceof InvocationTargetException
                    && ((InvocationTargetException) cause)
                        .getTargetException() != null) {
                cause = ((InvocationTargetException) cause)
                    .getTargetException();
            }

            result = "AudioRecord TEST FAILED: "
                + cause.getClass().getName()
                + ": " + cause.getMessage();

            System.err.println("[FreestyleCompat] " + result);
            cause.printStackTrace();

        } finally {
            if (recorder != null) {
                try {
                    Method stop = recorder.getClass()
                        .getMethod("stop");
                    stop.invoke(recorder);
                } catch (Throwable ignored) {
                }

                try {
                    Method release = recorder.getClass()
                        .getMethod("release");
                    release.invoke(recorder);
                } catch (Throwable ignored) {
                }
            }
        }

        final String finalResult = result;

        Minecraft.getInstance().execute(() -> {
            if (Minecraft.getInstance().player != null) {
                Minecraft.getInstance().player.displayClientMessage(
                    Component.literal(
                        "[FreestyleCompat] " + finalResult
                    ),
                    false
                );
            }
        });
    }
}
