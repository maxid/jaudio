import io.github.maxid.jaudio.AudioData;
import io.github.maxid.jaudio.Jaudio;

import java.nio.file.Path;

/** Minimal standalone example: java -cp jaudio-4.4.0-all.jar:. Smoke song.ogg */
public final class Smoke {
    public static void main(String[] args) throws Exception {
        if (args.length != 1) {
            System.err.println("Usage: Smoke <audio-file>");
            System.exit(2);
        }
        AudioData audio = Jaudio.decode(Path.of(args[0]));
        System.out.printf("%s | %d Hz | %d channels | %d frames | %.3f s%n",
                audio.format(), audio.sampleRate(), audio.channelCount(),
                audio.frameCount(), audio.durationSeconds());
        float[] first = audio.channel(0);
        double peak = 0.0;
        for (float sample : first) {
            peak = Math.max(peak, Math.abs((double) sample));
        }
        System.out.printf("first channel peak: %.6f%n", peak);
    }
}
