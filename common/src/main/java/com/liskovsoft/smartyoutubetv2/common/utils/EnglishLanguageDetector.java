package com.liskovsoft.smartyoutubetv2.common.utils;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import com.liskovsoft.mediaserviceinterfaces.data.MediaFormat;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.mediaserviceinterfaces.data.MediaSubtitle;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public final class EnglishLanguageDetector {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private EnglishLanguageDetector() {}
    // Inference is allowed only for a single unlabelled original audio identity.
    public static void inspect(Context c, MediaItemFormatInfo info, Runnable refresh) {
        final String id = info.getVideoId();
        final long ticket = EnglishLanguageLock.begin(id);
        List<MediaFormat> formats = info.getAdaptiveFormats();
        if (formats == null || info.isLive() || info.isLiveContent()) { android.util.Log.i("EnglishWhisper", "Skipped: no adaptive formats or live stream"); return; }
        MediaFormat sample = null;
        String identity = null;
        boolean seen = false;
        boolean explicitEnglish = false, explicitForeign = false, unknown = false, ambiguous = false;
        for (MediaFormat f : formats) {
            if (f == null || f.getMimeType() == null || !f.getMimeType().startsWith("audio/")) continue;
            android.util.Log.i("EnglishWhisper", "Audio metadata: language=" + f.getLanguage() + ", mime=" + f.getMimeType());
            if (EnglishLanguageLock.isEnglish(f.getLanguage())) explicitEnglish = true;
            if (!EnglishLanguageLock.isUnknown(f.getLanguage()) && !EnglishLanguageLock.isEnglish(f.getLanguage())) explicitForeign = true;
            if (EnglishLanguageLock.isUnknown(f.getLanguage())) unknown = true;
            String track = f.getAudioTrackId();
            if (seen && !java.util.Objects.equals(identity, track)) ambiguous = true;
            seen = true;
            identity = track;
            if (f.getUrl() != null && f.getUrl().startsWith("https://")
                    && (f.getMimeType().contains("mp4") || (sample == null && f.getMimeType().contains("webm")))) sample = f;
        }
        if (!seen) return;
        if (explicitEnglish) { EnglishContentFilter.record(id, true); return; }
        if (explicitForeign && !unknown) { EnglishContentFilter.record(id, false); return; }
        if (explicitForeign || ambiguous) return;
        boolean englishAsr = false, foreignAsr = false;
        List<MediaSubtitle> captions = info.getSubtitles();
        if (captions != null) for (MediaSubtitle sub : captions) {
            if (sub == null || !"asr".equals(sub.getType()) || sub.getBaseUrl() == null) continue;
            Uri uri = Uri.parse(sub.getBaseUrl());
            if (uri.getQueryParameter("tlang") != null || uri.getQueryParameter("variant") != null) continue;
            if (EnglishLanguageLock.isEnglish(sub.getLanguageCode())) englishAsr = true;
            else foreignAsr = true;
        }
        if (englishAsr && !foreignAsr) {
            if (EnglishLanguageLock.confirm(ticket, id)) { EnglishContentFilter.record(id, true); MessageHelpers.showMessage(c, "English detected from original captions"); }
            return;
        }
        if (foreignAsr && !englishAsr) EnglishContentFilter.record(id, false);
        if (foreignAsr || sample == null) {
            android.util.Log.i("EnglishWhisper", "Skipped: foreign captions=" + foreignAsr + ", direct audio available=" + (sample != null));
            MessageHelpers.showMessage(c, "Language unknown or non-English - parent password required");
            return;
        }
        final String url = sample.getUrl();
        final String key = id + ":" + sample.getITag() + ":" + identity;
        final Context app = c.getApplicationContext();
        MessageHelpers.showMessage(c, "Detecting language locally...");
        WORKER.execute(() -> {
            if (!EnglishLanguageLock.current(ticket)) return;
            boolean english = LocalWhisper.isEnglish(app, url, key);
            new Handler(Looper.getMainLooper()).post(() -> {
                if (!EnglishLanguageLock.current(ticket)) return;
                if (english && EnglishLanguageLock.confirm(ticket, id)) {
                    EnglishContentFilter.record(id, true);
                    MessageHelpers.showMessage(c, "English detected by local Whisper");
                    refresh.run();
                } else {
                    MessageHelpers.showMessage(c, "Language unknown - parent password required");
                }
            });
        });
    }
}
