package dev.freestylecompat.audio;

import dev.freestylecompat.config.CompatConfig;

import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.ALC11;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.Control;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Line;
import javax.sound.sampled.LineEvent;
import javax.sound.sampled.LineListener;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.TargetDataLine;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class OpenALMicLine implements InvocationHandler {
    private static final int SAMPLE_RATE = 16000;
    private static final int BUFFER_SAMPLES = 16000;
    private static final int BUFFER_BYTES = BUFFER_SAMPLES * 2;

    private static final AudioFormat FORMAT =
        new AudioFormat(16000f, 16, 1, true, false);

    private long device;
    private boolean running;
    private boolean open;
    private long framesRead;

    private OpenALMicLine() {
    }

    public static TargetDataLine create() throws Exception {
        OpenALMicLine handler = new OpenALMicLine();
        handler.openCapture();

        return (TargetDataLine) Proxy.newProxyInstance(
            OpenALMicLine.class.getClassLoader(),
            new Class<?>[] { TargetDataLine.class },
            handler
        );
    }

    private void openCapture() throws Exception {
        device = ALC11.alcCaptureOpenDevice(
            (ByteBuffer) null,
            SAMPLE_RATE,
            AL10.AL_FORMAT_MONO16,
            BUFFER_SAMPLES
        );

        if (device == 0L) {
            throw new LineUnavailableException(
                "OpenAL could not open the microphone capture device"
            );
        }

        open = true;

        System.out.println(
            "[FreestyleCompat] OpenAL microphone opened at "
                + SAMPLE_RATE + " Hz"
        );
    }

    private void startCapture() {
        if (!open || running) {
            return;
        }

        ALC11.alcCaptureStart(device);
        running = true;

        System.out.println("[FreestyleCompat] OpenAL microphone started");
    }

    private void stopCapture() {
        if (!open || !running) {
            return;
        }

        ALC11.alcCaptureStop(device);
        running = false;
    }

    private void closeCapture() {
        if (!open) {
            return;
        }

        stopCapture();
        ALC11.alcCaptureCloseDevice(device);

        device = 0L;
        open = false;

        System.out.println("[FreestyleCompat] OpenAL microphone closed");
    }

    private int availableBytes() {
        if (!open) {
            return 0;
        }

        int samples = ALC10.alcGetInteger(
            device,
            ALC11.ALC_CAPTURE_SAMPLES
        );

        return Math.max(0, samples * 2);
    }

    private int readPcm(byte[] destination, int offset, int length) {
        if (!open || !running || length <= 0) {
            return 0;
        }

        int bytes = length & ~1;
        int samplesNeeded = bytes / 2;

        while (running && availableBytes() < samplesNeeded) {
            try {
                Thread.sleep(1);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return 0;
            }
        }

        if (!running || !open) {
            return 0;
        }

        ByteBuffer buffer = ByteBuffer.allocateDirect(bytes)
            .order(ByteOrder.LITTLE_ENDIAN);

        ALC11.alcCaptureSamples(device, buffer, samplesNeeded);
        buffer.position(0);

        byte[] captured = new byte[bytes];
        buffer.get(captured);

        double gainDb = CompatConfig.MIC_GAIN_DB.get();
        double multiplier = Math.pow(10.0, gainDb / 20.0);

        if (gainDb != 0.0) {
            for (int i = 0; i + 1 < captured.length; i += 2) {
                int sample = (short) (
                    (captured[i] & 0xFF)
                        | (captured[i + 1] << 8)
                );

                int amplified = (int) Math.round(sample * multiplier);
                amplified = Math.max(-32768, Math.min(32767, amplified));

                captured[i] = (byte) amplified;
                captured[i + 1] = (byte) (amplified >> 8);
            }
        }

        System.arraycopy(captured, 0, destination, offset, bytes);
        framesRead += samplesNeeded;

        return bytes;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args)
        throws Throwable {

        String name = method.getName();

        switch (name) {
            case "start":
                startCapture();
                return null;

            case "stop":
                stopCapture();
                return null;

            case "close":
                closeCapture();
                return null;

            case "read":
                return readPcm(
                    (byte[]) args[0],
                    (Integer) args[1],
                    (Integer) args[2]
                );

            case "open":
                return null;

            case "isOpen":
                return open;

            case "isRunning":
            case "isActive":
                return running;

            case "available":
                return availableBytes();

            case "getFormat":
                return FORMAT;

            case "getBufferSize":
                return BUFFER_BYTES;

            case "getFramePosition":
                return (int) framesRead;

            case "getLongFramePosition":
                return framesRead;

            case "getMicrosecondPosition":
                return framesRead * 1_000_000L / SAMPLE_RATE;

            case "getLevel":
                return -1.0f;

            case "getLineInfo":
                return new DataLine.Info(TargetDataLine.class, FORMAT);

            case "getControls":
                return new Control[0];

            case "isControlSupported":
                return false;

            case "getControl":
                throw new IllegalArgumentException("No such control");

            case "addLineListener":
            case "removeLineListener":
            case "flush":
            case "drain":
                return null;

            case "toString":
                return "FreestyleCompat OpenAL TargetDataLine";

            case "hashCode":
                return System.identityHashCode(proxy);

            case "equals":
                return proxy == args[0];

            default:
                if (method.getReturnType() == boolean.class) {
                    return false;
                }
                if (method.getReturnType() == int.class) {
                    return 0;
                }
                if (method.getReturnType() == long.class) {
                    return 0L;
                }
                if (method.getReturnType() == float.class) {
                    return 0.0f;
                }
                if (method.getReturnType() == double.class) {
                    return 0.0;
                }
                return null;
        }
    }
}
