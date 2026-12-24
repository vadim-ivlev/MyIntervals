package ru.interval.timer;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeMap;

/** Owns the TTS engine and the user's persistent announcement preferences. */
public final class SpeechSettings {
    private final SharedPreferences preferences;
    private final Runnable changed;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextToSpeech speech;
    private final List<Voice> voices = new ArrayList<>();
    private boolean initialized, ready, closed;
    private String status = "Подготовка голоса…";
    private String languageTag, voiceName;

    public SpeechSettings(Context context, Runnable changed) {
        this.changed = changed;
        preferences = context.getSharedPreferences("speech_settings", Context.MODE_PRIVATE);
        languageTag = preferences.getString("language", "ru-RU");
        voiceName = preferences.getString("voice", "");
        // Post initialization so even an immediate callback cannot access an unassigned engine.
        speech = new TextToSpeech(context, result -> handler.post(() -> {
            if (closed) return;
            initialized = result == TextToSpeech.SUCCESS;
            if (initialized) {
                speech.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
                refresh();
            } else {
                status = "Синтез речи недоступен. Проверьте настройки голоса Android.";
                changed.run();
            }
        }));
        speech.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) {}
            @Override public void onDone(String id) {}
            @Override public void onError(String id) { reportError(); }
            @Override public void onError(String id, int code) { reportError(); }
        });
    }

    public String status() { return status; }
    public String languageTag() { return languageTag; }
    public String voiceName() { return voiceName; }
    public String languageLabel() { return Locale.forLanguageTag(languageTag).getDisplayName(Locale.forLanguageTag("ru")); }

    public List<Locale> languages() {
        TreeMap<String, Locale> unique = new TreeMap<>();
        for (Voice voice : voices) unique.put(voice.getLocale().toLanguageTag(), voice.getLocale());
        List<Locale> result = new ArrayList<>(unique.values());
        result.sort(Comparator.comparing(locale -> locale.getDisplayName(Locale.forLanguageTag("ru"))));
        return result;
    }

    public List<Voice> voicesForLanguage() {
        List<Voice> result = new ArrayList<>();
        for (Voice voice : voices) {
            if (voice.getLocale().toLanguageTag().equals(languageTag)) result.add(voice);
        }
        return result;
    }

    public void chooseLanguage(String tag) {
        languageTag = tag;
        voiceName = "";
        preferences.edit().putString("language", tag).remove("voice").apply();
        refresh();
        preview();
    }

    public void chooseVoice(String name) {
        // Only accept a currently installed voice belonging to the selected locale.
        for (Voice voice : voicesForLanguage()) {
            if (voice.getName().equals(name)) {
                voiceName = name;
                preferences.edit().putString("voice", name).apply();
                refresh();
                preview();
                return;
            }
        }
    }

    public void refresh() {
        if (!initialized || closed) return;
        voices.clear();
        Set<Voice> available = speech.getVoices();
        if (available != null) {
            for (Voice voice : available) {
                Set<String> features = voice.getFeatures();
                if (!voice.isNetworkConnectionRequired()
                        && (features == null || !features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))) {
                    voices.add(voice);
                }
            }
        }
        voices.sort(Comparator.comparingInt(Voice::getQuality).reversed().thenComparing(Voice::getName));
        List<Voice> candidates = voicesForLanguage();
        Voice selected = null;
        for (Voice candidate : candidates) if (candidate.getName().equals(voiceName)) selected = candidate;
        // Preserve an explicitly selected voice if it disappears; never silently replace it.
        if (selected == null && voiceName.isEmpty() && !candidates.isEmpty()) selected = candidates.get(0);
        ready = selected != null && speech.setVoice(selected) == TextToSpeech.SUCCESS;
        if (ready) {
            voiceName = selected.getName();
            preferences.edit().putString("voice", voiceName).apply();
            status = "Офлайн-голос · громкость мультимедиа";
        } else {
            status = "Выбранный офлайн-голос недоступен. Выберите другой или установите голос в настройках Android.";
        }
        changed.run();
    }

    public void announce(long number) {
        if (!ready || closed) return;
        // Only the completed interval number, in the selected voice's language.
        if (speech.speak(Long.toString(number), TextToSpeech.QUEUE_FLUSH, null, "interval-" + number) == TextToSpeech.ERROR) reportError();
    }

    private void preview() {
        if (!ready || closed) return;
        String language = Locale.forLanguageTag(languageTag).getLanguage();
        String text;
        switch (language) {
            case "ru": text = "Это мой голос."; break;
            case "en": text = "This is my voice."; break;
            default: text = "1, 2, 3."; break;
        }
        if (speech.speak(text, TextToSpeech.QUEUE_FLUSH, null, "voice-preview") == TextToSpeech.ERROR) reportError();
    }

    private void reportError() {
        handler.post(() -> {
            if (closed) return;
            status = "Не удалось произнести номер. Проверьте выбранный голос в настройках Android.";
            changed.run();
        });
    }

    public void stop() { speech.stop(); }
    public void close() {
        closed = true;
        handler.removeCallbacksAndMessages(null);
        speech.stop();
        speech.shutdown();
    }
}
