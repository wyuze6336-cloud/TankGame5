package com.wyz.tankgame5;

import javax.sound.sampled.*;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.InputStream;
import java.net.URL;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class GameAudio {
    private static final float SFX_SAMPLE_RATE = 22050f;
    private static final AudioFormat SFX_FORMAT = new AudioFormat(SFX_SAMPLE_RATE, 16, 1, true, false);
    private static final int MAX_CONCURRENT_SFX = 6;

    private static Clip bgmClip = null;
    private static boolean initialized = false;
    private static boolean sfxInitialized = false;
    private static boolean enabled = true;
    private static int volume = 80; // 0 ~ 100

    private static byte[] sfxShootHero;
    private static byte[] sfxShootEnemy;
    private static byte[] sfxExplosionTank;
    private static byte[] sfxExplosionBrick;
    private static byte[] sfxBulletClash;
    private static byte[] sfxHitArmor;
    private static byte[] sfxPowerUp;
    private static byte[] sfxVictory;
    private static byte[] sfxDefeat;

    private static final AtomicInteger activeSfxCount = new AtomicInteger(0);
    private static ExecutorService sfxExecutor = createSfxExecutor();

    private static ExecutorService createSfxExecutor() {
        return Executors.newFixedThreadPool(4, r -> {
            Thread t = new Thread(r, "GameAudio-SFX");
            t.setDaemon(true);
            return t;
        });
    }

    private static synchronized void ensureLoaded() {
        if (initialized) {
            return;
        }
        initialized = true;
        try {
            AudioInputStream ais = openAudioStream();
            if (ais == null) {
                return;
            }
            try (AudioInputStream stream = ais) {
                AudioFormat baseFormat = stream.getFormat();
                AudioFormat decodedFormat = new AudioFormat(
                        AudioFormat.Encoding.PCM_SIGNED,
                        baseFormat.getSampleRate(),
                        16,
                        baseFormat.getChannels(),
                        baseFormat.getChannels() * 2,
                        baseFormat.getSampleRate(),
                        false
                );
                try (AudioInputStream decodedStream = baseFormat.getEncoding() == AudioFormat.Encoding.PCM_SIGNED
                        && baseFormat.getSampleSizeInBits() == 16
                        ? stream
                        : AudioSystem.getAudioInputStream(decodedFormat, stream)) {
                    bgmClip = AudioSystem.getClip();
                    bgmClip.open(decodedStream);
                    applyVolumeToClip();
                }
            }
        } catch (Exception e) {
            // 音频设备不可用或加载失败时不阻塞游戏运行
            bgmClip = null;
        }
    }

    private static AudioInputStream openAudioStream() throws Exception {
        URL url = GameAudio.class.getResource("/111.wav");
        if (url != null) {
            InputStream raw = url.openStream();
            return AudioSystem.getAudioInputStream(new BufferedInputStream(raw));
        }
        File file = new File("src/111.wav");
        if (file.exists()) {
            return AudioSystem.getAudioInputStream(file);
        }
        return null;
    }

    private static void applyVolumeToClip() {
        if (bgmClip == null) {
            return;
        }
        try {
            if (bgmClip.isControlSupported(BooleanControl.Type.MUTE)) {
                BooleanControl muteCtrl = (BooleanControl) bgmClip.getControl(BooleanControl.Type.MUTE);
                muteCtrl.setValue(!enabled || volume <= 0);
            }
            if (bgmClip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                FloatControl gainCtrl = (FloatControl) bgmClip.getControl(FloatControl.Type.MASTER_GAIN);
                if (!enabled || volume <= 0) {
                    gainCtrl.setValue(gainCtrl.getMinimum());
                } else {
                    float min = gainCtrl.getMinimum();
                    float max = Math.min(0.0f, gainCtrl.getMaximum());
                    float dB = (float) (20.0 * Math.log10(volume / 100.0));
                    dB = Math.max(min, Math.min(max, dB));
                    gainCtrl.setValue(dB);
                }
            }
        } catch (Exception ignored) {
        }
    }

    public static synchronized boolean isEnabled() {
        return enabled;
    }

    public static synchronized void setEnabled(boolean isEnabled, boolean shouldPlayNow) {
        enabled = isEnabled;
        ensureLoaded();
        applyVolumeToClip();
        if (!enabled || volume <= 0) {
            if (bgmClip != null && bgmClip.isRunning()) {
                bgmClip.stop();
            }
        } else if (shouldPlayNow && bgmClip != null && !bgmClip.isRunning()) {
            bgmClip.loop(Clip.LOOP_CONTINUOUSLY);
        }
    }

    public static synchronized int getVolume() {
        return volume;
    }

    public static synchronized void setVolume(int newVolume, boolean shouldPlayNow) {
        volume = Math.max(0, Math.min(100, newVolume));
        ensureLoaded();
        applyVolumeToClip();
        if (!enabled || volume <= 0) {
            if (bgmClip != null && bgmClip.isRunning()) {
                bgmClip.stop();
            }
        } else if (shouldPlayNow && bgmClip != null && !bgmClip.isRunning()) {
            bgmClip.loop(Clip.LOOP_CONTINUOUSLY);
        }
    }

    public static synchronized void startMusicFromBeginning() {
        ensureLoaded();
        if (bgmClip == null) {
            return;
        }
        bgmClip.stop();
        bgmClip.setFramePosition(0);
        applyVolumeToClip();
        if (enabled && volume > 0) {
            bgmClip.loop(Clip.LOOP_CONTINUOUSLY);
        }
    }

    public static synchronized void pauseMusic() {
        if (bgmClip != null && bgmClip.isRunning()) {
            bgmClip.stop();
        }
    }

    public static synchronized void resumeMusic() {
        ensureLoaded();
        applyVolumeToClip();
        if (bgmClip != null && enabled && volume > 0 && !bgmClip.isRunning()) {
            bgmClip.loop(Clip.LOOP_CONTINUOUSLY);
        }
    }

    public static synchronized void stopMusic() {
        if (bgmClip != null) {
            bgmClip.stop();
            bgmClip.setFramePosition(0);
        }
    }

    public static synchronized void close() {
        if (bgmClip != null) {
            bgmClip.stop();
            bgmClip.close();
            bgmClip = null;
        }
        initialized = false;
        if (sfxExecutor != null) {
            sfxExecutor.shutdownNow();
            sfxExecutor = null;
        }
    }

    private static synchronized void ensureSfxGenerated() {
        if (sfxInitialized) {
            return;
        }
        sfxInitialized = true;
        sfxShootHero = buildSweepTone(720, 170, 95, 0.50, false);
        sfxShootEnemy = buildSweepTone(540, 140, 85, 0.34, false);
        sfxExplosionTank = buildExplosionNoise(280, 0.65);
        sfxExplosionBrick = buildExplosionNoise(140, 0.45);
        sfxBulletClash = buildSweepTone(1350, 520, 65, 0.35, true);
        sfxHitArmor = buildSweepTone(280, 95, 120, 0.52, true);
        sfxPowerUp = buildArpeggio(new double[]{523.25, 659.25, 783.99, 1046.50}, 55, 0.45);
        sfxVictory = buildArpeggio(new double[]{523.25, 659.25, 783.99, 1046.50, 1318.51}, 90, 0.50);
        sfxDefeat = buildArpeggio(new double[]{392.00, 329.63, 261.63, 196.00}, 115, 0.48);
    }

    private static byte[] buildSweepTone(double startHz, double endHz, int durationMs, double gain, boolean squareMix) {
        int samples = Math.max(1, (int) (SFX_SAMPLE_RATE * durationMs / 1000.0));
        byte[] buf = new byte[samples * 2];
        double phase = 0.0;
        for (int i = 0; i < samples; i++) {
            double progress = (double) i / samples;
            double freq = startHz + (endHz - startHz) * progress;
            phase += 2.0 * Math.PI * freq / SFX_SAMPLE_RATE;
            double env = Math.pow(1.0 - progress, 1.35);
            double wave = Math.sin(phase);
            if (squareMix) {
                wave = 0.65 * wave + 0.35 * (wave >= 0 ? 1.0 : -1.0);
            }
            short val = (short) Math.max(-32767, Math.min(32767, wave * env * gain * 32767.0));
            buf[i * 2] = (byte) (val & 0xFF);
            buf[i * 2 + 1] = (byte) ((val >> 8) & 0xFF);
        }
        return buf;
    }

    private static byte[] buildExplosionNoise(int durationMs, double gain) {
        int samples = Math.max(1, (int) (SFX_SAMPLE_RATE * durationMs / 1000.0));
        byte[] buf = new byte[samples * 2];
        Random rnd = new Random(1337L);
        double lowPass = 0.0;
        double subPhase = 0.0;
        for (int i = 0; i < samples; i++) {
            double progress = (double) i / samples;
            double white = rnd.nextDouble() * 2.0 - 1.0;
            lowPass = lowPass * 0.78 + white * 0.22;
            subPhase += 2.0 * Math.PI * (110.0 - 70.0 * progress) / SFX_SAMPLE_RATE;
            double env = Math.pow(1.0 - progress, 1.5);
            double mix = (0.7 * lowPass + 0.3 * Math.sin(subPhase)) * env * gain;
            short val = (short) Math.max(-32767, Math.min(32767, mix * 32767.0));
            buf[i * 2] = (byte) (val & 0xFF);
            buf[i * 2 + 1] = (byte) ((val >> 8) & 0xFF);
        }
        return buf;
    }

    private static byte[] buildArpeggio(double[] notesHz, int noteMs, double gain) {
        int noteSamples = Math.max(1, (int) (SFX_SAMPLE_RATE * noteMs / 1000.0));
        int totalSamples = noteSamples * notesHz.length;
        byte[] buf = new byte[totalSamples * 2];
        int idx = 0;
        for (double hz : notesHz) {
            for (int i = 0; i < noteSamples; i++) {
                double p = (double) i / noteSamples;
                double env = Math.sin(Math.min(1.0, p * 5.0) * Math.PI * 0.5) * Math.pow(1.0 - p, 0.85);
                double wave = Math.sin(2.0 * Math.PI * hz * i / SFX_SAMPLE_RATE);
                short val = (short) Math.max(-32767, Math.min(32767, wave * env * gain * 32767.0));
                buf[idx * 2] = (byte) (val & 0xFF);
                buf[idx * 2 + 1] = (byte) ((val >> 8) & 0xFF);
                idx++;
            }
        }
        return buf;
    }

    private static void playPcmAsync(byte[] rawPcm, double extraGain) {
        if (rawPcm == null || rawPcm.length == 0) {
            return;
        }
        boolean isSfxOn;
        int vol;
        ExecutorService exec;
        synchronized (GameAudio.class) {
            isSfxOn = enabled;
            vol = volume;
            if (!isSfxOn || vol <= 0) {
                return;
            }
            if (sfxExecutor == null || sfxExecutor.isShutdown()) {
                sfxExecutor = createSfxExecutor();
            }
            exec = sfxExecutor;
        }
        if (activeSfxCount.get() >= MAX_CONCURRENT_SFX) {
            return;
        }
        double scale = Math.max(0.0, Math.min(1.0, (vol / 100.0) * extraGain));
        activeSfxCount.incrementAndGet();
        exec.submit(() -> {
            try (SourceDataLine line = AudioSystem.getSourceDataLine(SFX_FORMAT)) {
                line.open(SFX_FORMAT, Math.min(rawPcm.length, 4096));
                line.start();
                byte[] scaled = new byte[rawPcm.length];
                for (int i = 0; i + 1 < rawPcm.length; i += 2) {
                    int lo = rawPcm[i] & 0xFF;
                    int hi = rawPcm[i + 1];
                    short sample = (short) ((hi << 8) | lo);
                    short out = (short) Math.max(-32767, Math.min(32767, Math.round(sample * scale)));
                    scaled[i] = (byte) (out & 0xFF);
                    scaled[i + 1] = (byte) ((out >> 8) & 0xFF);
                }
                line.write(scaled, 0, scaled.length);
                line.drain();
            } catch (Exception ignored) {
            } finally {
                activeSfxCount.decrementAndGet();
            }
        });
    }

    public static void playShootSound(boolean isHero) {
        ensureSfxGenerated();
        playPcmAsync(isHero ? sfxShootHero : sfxShootEnemy, isHero ? 0.85 : 0.65);
    }

    public static void playExplosionSound(boolean big) {
        ensureSfxGenerated();
        playPcmAsync(big ? sfxExplosionTank : sfxExplosionBrick, big ? 0.95 : 0.75);
    }

    public static void playBulletClashSound() {
        ensureSfxGenerated();
        playPcmAsync(sfxBulletClash, 0.75);
    }

    public static void playHitArmorSound() {
        ensureSfxGenerated();
        playPcmAsync(sfxHitArmor, 0.85);
    }

    public static void playPowerUpSound() {
        ensureSfxGenerated();
        playPcmAsync(sfxPowerUp, 0.85);
    }

    public static void playRoundEndSound(boolean victory) {
        ensureSfxGenerated();
        playPcmAsync(victory ? sfxVictory : sfxDefeat, 0.90);
    }
}
