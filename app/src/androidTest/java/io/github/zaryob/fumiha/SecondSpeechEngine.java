package io.github.zaryob.fumiha;

import android.media.AudioFormat;
import android.speech.tts.SynthesisCallback;
import android.speech.tts.SynthesisRequest;
import android.speech.tts.TextToSpeech;
import android.speech.tts.TextToSpeechService;
import android.speech.tts.Voice;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Another app's speech engine, for the tests: it has one Turkish voice and says everything in silence.
 * It runs in the test package's own process, where there is no Kotlin library, and so is Java.
 */
public final class SecondSpeechEngine extends TextToSpeechService {
    static final String VOICE = "second-tr";

    @Override protected int onIsLanguageAvailable(String language, String country, String variant) {
        return "tur".equals(language) ? TextToSpeech.LANG_COUNTRY_AVAILABLE : TextToSpeech.LANG_NOT_SUPPORTED;
    }

    @Override protected String[] onGetLanguage() {
        return new String[] {"tur", "TUR", ""};
    }

    @Override protected int onLoadLanguage(String language, String country, String variant) {
        return onIsLanguageAvailable(language, country, variant);
    }

    @Override public List<Voice> onGetVoices() {
        return Collections.singletonList(new Voice(VOICE, Locale.forLanguageTag("tr-TR"), Voice.QUALITY_NORMAL,
            Voice.LATENCY_NORMAL, false, Collections.emptySet()));
    }

    @Override public int onIsValidVoiceName(String name) {
        return VOICE.equals(name) ? TextToSpeech.SUCCESS : TextToSpeech.ERROR;
    }

    @Override public int onLoadVoice(String name) {
        return onIsValidVoiceName(name);
    }

    @Override public String onGetDefaultVoiceNameFor(String language, String country, String variant) {
        return "tur".equals(language) ? VOICE : null;
    }

    @Override protected void onStop() {}

    @Override protected void onSynthesizeText(SynthesisRequest request, SynthesisCallback callback) {
        callback.start(16_000, AudioFormat.ENCODING_PCM_16BIT, 1);
        byte[] silence = new byte[3_200];
        for (int i = 0; i < 5; i++) callback.audioAvailable(silence, 0, silence.length);
        callback.done();
    }
}
