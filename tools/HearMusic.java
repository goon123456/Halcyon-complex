import com.halcyon.client.Curdle;
import java.io.*;
import java.nio.*;

/**
 * What client/Curdle.java makes of a piece of music, without starting the game. Needs ffmpeg and a built mod:
 * java -cp build/classes/java/main tools/HearMusic.java in.ogg out.wav TONIC maj|min [seconds]      TONIC is 0 (C) to 11, or NaN
 */
public class HearMusic {
    public static void main(String[] a) throws Exception {
        Process in = new ProcessBuilder("ffmpeg", "-v", "error", "-i", a[0], "-f", "f32le", "-ac", "2", "-ar", "44100", "-").redirectError(ProcessBuilder.Redirect.INHERIT).start();
        Process out = new ProcessBuilder("ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ac", "2", "-ar", "44100", "-i", "-", a[1]).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        DataInputStream from = new DataInputStream(new BufferedInputStream(in.getInputStream(), 1 << 16));
        OutputStream to = new BufferedOutputStream(out.getOutputStream(), 1 << 16);
        Curdle c = new Curdle((l, r, n) -> {
            byte[] b = from.readNBytes(n * 8);
            FloatBuffer f = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
            for (int i = 0; i < b.length / 8; i++) {
                l[i] = f.get();
                r[i] = f.get();
            }
            return b.length / 8;
        }, 44100, Double.parseDouble(a[2]), a[3].equals("maj"), 7);
        float[] l = new float[4410], r = new float[4410];
        long left = a.length > 4 ? Long.parseLong(a[4]) * 44100 : Long.MAX_VALUE, total = 0, time = System.nanoTime();
        for (int n; left > 0 && (n = c.read(l, r, 4410)) > 0; left -= n, total += n) {
            ByteBuffer b = ByteBuffer.allocate(n * 8).order(ByteOrder.LITTLE_ENDIAN);
            for (int i = 0; i < n; i++) b.putFloat(l[i]).putFloat(r[i]);
            to.write(b.array());
        }
        time = System.nanoTime() - time;
        in.destroy();
        to.close();
        out.waitFor();
        System.out.printf("%s: %.0f s of music in %.1f s%n", a[1], total / 44100.0, time / 1e9);
    }
}
