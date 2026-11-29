package com.freestyle.mod.voice;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.TargetDataLine;
import java.util.List;

public final class Mic {
    public static final AudioFormat FORMAT =
        new AudioFormat(16000f, 16, 1, true, false);

    public static List<String> devices() {
        return null;
    }

    public static TargetDataLine open(String selectedDevice)
        throws Exception {
        return null;
    }
}
