package com.liskovsoft.smartyoutubetv2.common.utils;

import android.content.Context;
import android.media.MediaExtractor;
import android.media.MediaCodec;
import android.media.MediaFormat;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class LocalWhisper {
    private static final int SECONDS = 30;
    private static final boolean AVAILABLE;
    static {
        boolean loaded = false;
        try { System.loadLibrary("english_whisper"); loaded = true; }
        catch (LinkageError error) { android.util.Log.e("EnglishWhisper", "Native library unavailable", error); }
        AVAILABLE = loaded;
    }
    private static native float detectEnglish(String model, float[] pcm);
    private LocalWhisper() {}
    public static boolean isEnglish(Context c, String url, String key) {
        if (!AVAILABLE || android.os.Build.VERSION.SDK_INT < 21) { android.util.Log.w("EnglishWhisper", "Unsupported device or missing native library"); return false; }
        android.content.SharedPreferences cache = c.getSharedPreferences("english_whisper_v1", 0);
        if (cache.getBoolean(key, false)) return true;
        try {
            File model = new File(c.getFilesDir(), "ggml-tiny-q5_1.bin");
            if (!model.isFile()) {
                File tmp = new File(c.getFilesDir(), model.getName() + ".tmp");
                try (InputStream in = c.getAssets().open(model.getName()); FileOutputStream out = new FileOutputStream(tmp)) {
                    byte[] b = new byte[65536]; int n;
                    while ((n = in.read(b)) != -1) out.write(b, 0, n);
                }
                if (!tmp.renameTo(model)) return false;
            }
            float[] pcm = decode(url);
            if (pcm == null || pcm.length < 16000 * 8) { android.util.Log.w("EnglishWhisper", "Insufficient decoded audio: " + (pcm == null ? 0 : pcm.length)); return false; }
            android.util.Log.i("EnglishWhisper", "Decoded seconds: " + pcm.length / 16000f);
            float score = detectEnglish(model.getAbsolutePath(), pcm);
            android.util.Log.i("EnglishWhisper", "English confidence: " + score);
            if (score >= .90f) { cache.edit().putBoolean(key, true).apply(); return true; }
        } catch (Exception | LinkageError error) { android.util.Log.w("EnglishWhisper", "Audio analysis failed: " + error.getClass().getSimpleName()); }
        return false;
    }
    private static float[] decode(String url) throws Exception {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec codec = null;
        try {
            extractor.setDataSource(url, java.util.Collections.emptyMap());
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat candidate = extractor.getTrackFormat(i);
                String mime = candidate.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) { extractor.selectTrack(i); format = candidate; break; }
            }
            if (format == null) return null;
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
            codec.configure(format, null, null, 0);
            codec.start();
            int rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
            int channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            float[] pcm = new float[16000 * SECONDS];
            int count = 0;
            long sourceFrames = 0;
            long deadline = android.os.SystemClock.elapsedRealtime() + 45000;
            boolean eos = false;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            while (count < pcm.length && android.os.SystemClock.elapsedRealtime() < deadline) {
                if (!eos) {
                    int input = codec.dequeueInputBuffer(10000);
                    if (input >= 0) {
                        ByteBuffer b = codec.getInputBuffer(input);
                        if (b == null) return null;
                        b.clear();
                        int size = extractor.readSampleData(b, 0);
                        if (size < 0 || extractor.getSampleTime() > SECONDS * 1000000L) {
                            codec.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            eos = true;
                        } else {
                            codec.queueInputBuffer(input, 0, size, extractor.getSampleTime(), 0);
                            extractor.advance();
                        }
                    }
                }
                int output = codec.dequeueOutputBuffer(info, 10000);
                if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat decoded = codec.getOutputFormat();
                    rate = decoded.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    channels = decoded.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    if (decoded.containsKey("pcm-encoding") && decoded.getInteger("pcm-encoding") != 2) return null;
                    if (rate < 16000 || channels < 1) return null;
                } else if (output >= 0) {
                    ByteBuffer b = codec.getOutputBuffer(output);
                    if (b != null && info.size > 0) {
                        b.order(ByteOrder.LITTLE_ENDIAN);
                        b.position(info.offset);
                        b.limit(info.offset + info.size);
                        while (b.remaining() >= channels * 2 && count < pcm.length) {
                            float sum = 0;
                            for (int ch = 0; ch < channels; ch++) sum += b.getShort() / 32768f;
                            if ((sourceFrames * 16000 / rate) >= count) pcm[count++] = sum / channels;
                            sourceFrames++;
                        }
                    }
                    codec.releaseOutputBuffer(output, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
                }
            }
            return java.util.Arrays.copyOf(pcm, count);
        } finally {
            if (codec != null) { try { codec.stop(); } catch (Exception ignored) {} codec.release(); }
            extractor.release();
        }
    }
}
