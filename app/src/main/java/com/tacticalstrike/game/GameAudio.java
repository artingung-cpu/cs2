package com.tacticalstrike.game;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import java.util.Random;

/** Lightweight synthesized sound effects; no downloaded audio assets or extra permissions. */
public final class GameAudio {
    private static final int RATE = 22050;
    private final Random noise = new Random();

    public void playShot() { play(0); }
    public void playReload() { play(1); }
    public void playHit() { play(2); }
    public void playDamage() { play(3); }
    public void playPlant() { play(4); }
    public void playExplosion() { play(5); }

    private void play(final int type) {
        final short[] pcm = synth(type);
        Thread worker = new Thread(() -> {
            AudioTrack track = null;
            try {
                track = new AudioTrack(AudioManager.STREAM_MUSIC, RATE,
                        AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
                        pcm.length * 2, AudioTrack.MODE_STATIC);
                track.write(pcm, 0, pcm.length);
                track.setStereoVolume(0.78f, 0.78f);
                track.play();
                Thread.sleep(pcm.length * 1000L / RATE + 80L);
            } catch (Exception ignored) {
                // Audio is optional; gameplay must continue if a device cannot play a sound.
            } finally {
                if (track != null) {
                    try { if (track.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) track.stop(); }
                    catch (Exception ignored) { }
                    track.release();
                }
            }
        }, "tactical-audio");
        worker.setDaemon(true);
        worker.start();
    }

    private short[] synth(int type) {
        final float seconds = type == 5 ? .85f : type == 1 ? .34f : type == 0 ? .17f : type == 4 ? .30f : .12f;
        int count = (int) (RATE * seconds);
        short[] out = new short[count];
        float phase = 0f;
        float phase2 = 0f;
        Random r = new Random(noise.nextLong());
        for (int i = 0; i < count; i++) {
            float t = i / (float) RATE;
            float x = t / seconds;
            float env;
            float sample;
            switch (type) {
                case 0: // punchy rifle report
                    env = (float) Math.exp(-t * 22f);
                    phase += (float) (2 * Math.PI * (115 - 65 * x) / RATE);
                    phase2 += (float) (2 * Math.PI * 920 / RATE);
                    sample = (float) ((r.nextFloat() * 2 - 1) * .72f + Math.sin(phase) * .65f
                            + Math.sin(phase2) * .18f) * env;
                    break;
                case 1: // two mechanical clicks and a short metallic slide
                    float clickA = pulse(t, .035f, .012f) + pulse(t, .205f, .018f);
                    float scrape = (float) Math.sin(2 * Math.PI * (430 + 500 * x) * t) * .12f
                            * (float) Math.sin(Math.PI * Math.min(1f, x));
                    sample = (r.nextFloat() * 2 - 1) * clickA * .7f + scrape;
                    break;
                case 2: // hit confirmation
                    env = (float) Math.exp(-t * 38f);
                    phase += (float) (2 * Math.PI * (780 - 260 * x) / RATE);
                    sample = (float) Math.sin(phase) * env * .55f;
                    break;
                case 3: // low damage thud
                    env = (float) Math.exp(-t * 16f);
                    phase += (float) (2 * Math.PI * (105 - 45 * x) / RATE);
                    sample = ((float) Math.sin(phase) * .8f + (r.nextFloat() * 2 - 1) * .2f) * env;
                    break;
                case 4: // bomb arming confirmation
                    phase += (float) (2 * Math.PI * (420 + 780 * x) / RATE);
                    sample = (float) Math.sin(phase) * (float) Math.sin(Math.PI * x) * .42f;
                    break;
                default: // distant low explosion
                    env = (float) Math.exp(-t * 4.8f);
                    phase += (float) (2 * Math.PI * (75 - 38 * x) / RATE);
                    sample = ((r.nextFloat() * 2 - 1) * .78f + (float) Math.sin(phase) * .75f) * env;
                    break;
            }
            sample = Math.max(-1f, Math.min(1f, sample * .72f));
            out[i] = (short) (sample * 32767);
        }
        return out;
    }

    private float pulse(float t, float center, float width) {
        float d = Math.abs(t - center) / width;
        return d >= 1f ? 0f : 1f - d;
    }
}
