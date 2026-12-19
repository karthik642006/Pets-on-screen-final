# PetBrain Global v0.2 — offline multilingual pet intent model

A trained, custom multilingual text classifier and local response/command engine for Pets on Screen. No API key, server, downloadable LLM, or neural inference SDK is needed. This is NOT an open-ended generative LLM or speech model.

## Artifacts

- `android/app/src/main/assets/petbrain/model.json`: actual trained multiclass linear classifier, quantized integer weights, feature vocabulary, and inference thresholds.
- `companion.json` in the same directory: actions, exact aliases, sample response bank, sample character profiles.
- `PetBrain.kt`: native Android inference and response routing, no additional Gradle dependency (uses Android org.json).
- `dataset.tsv`: original handwritten synthetic training phrases and separately listed holdout phrases, English/Tamil/Tanglish.
- `train.py`, `runtime.py`, `build_assets.py`, `demo.py`, `test_runtime.py`: reproducible training, inference, assets and tests.
- `evaluation.json`: raw model evaluation, including errors.

## Integrate into existing Kotlin app

Copy the contents of `android/app/src/main/assets/petbrain/` to your existing app module's assets/petbrain/ and copy PetBrain.kt into the source tree (adjust package/import if desired).
Instantiate PetBrain with application context on Dispatchers.Default and call respond() off the UI thread. On Android 24+ Java code-point APIs are available (your project has minSdk 26).

Example (adapt to actual overlay, entitlement, animation and voice classes; not a stand-alone app):

```kotlin
val brain = withContext(Dispatchers.Default) { PetBrain(applicationContext) }
val turn = withContext(Dispatchers.Default) {
    brain.respond(transcribedText, petName = "Sheru Bhai", userName = savedUserName, language = "en")
}
// Always validate action type/id against the active character's manifest and entitlement.
// If requiresConfirmation, display confirm/cancel buttons; only dispatch after an explicit confirm.
// Otherwise, dispatch only if a registered action is supported and unlocked.
// On success speak an acknowledgement; on failure accurately explain why.
// If action is null, speak turn.reply.
// For confirmation, speak the proposed action and await a positive tap.
```

Action names are proposed placeholders. Map them to your **actual** engine's IDs. Do not bypass premium/locked emotes. Do not pass arbitrary commands to Android or launch apps. Bind STOP to your session cancellation and pet behavior stop where appropriate. If a model-only action is proposed, require a separate affirmative tap; do not treat subsequent random recognized text as authorization.

## Voice pipeline

The classifier consumes **transcribed text**, not audio. To keep the bundled assets tiny, integrate Android SpeechRecognizer and TextToSpeech on the actual device. Android's standard recognizer may use online services; for verified offline operation select the on-device recognizer if available (API 31+), offline TTS voices, and handle unsupported languages or unavailable recognition by showing text input. Neither a microphone session nor speech assets are included in this package. Request microphone permission; start recording only after an explicit user gesture and an eligible visible activity; pause recognition during TTS; stop/release when the conversation ends.

## Train and test

Python 3.10+; install numpy and scikit-learn using requirements.txt. Then:

```sh
python extend_data.py
python train.py
python build_assets.py
python localize_assets.py
python -m unittest -v test_runtime.py test_global.py
python demo.py es "hola" "trae el coche dorado"
```

The raw classifier uses binary character 2–4-grams, word and adjacent-word features, L2 normalization, multiclass logistic regression and quantized weight export. The model does not learn on-device. Add realistic speech transcripts and retrain periodically.

### Validation limits

Initial model tested on synthetic held-out text only; the holdout is not a real-world ASR benchmark. No Android compile/device tests were run; package contains integration source, not APK. Multilingual responses are limited prewritten samples rather than open-ended language capability. Tanglish is a mixed-language style, not a speech locale; Tamil is suggested as a starting recognizer locale and device behavior must be tested. The local response engine retrieves prewritten replies, not new general answers. Confidence values are classifier scores, not calibrated probabilities of real-world success. Unknown commands can be misclassified: only exact action aliases can auto-dispatch; require confirmation for every ML-only proposed action. Never claim success before the host action succeeds. For production, collect opt-in representative test utterances, evaluate by language, expand negative examples, and test microphone and battery behavior on target devices.

## Global locale support

13 modes: English (en), Tamil (ta), Tanglish (tanglish), Hindi (hi), Spanish (es), French (fr), German (de), Portuguese (pt), Arabic (ar), Japanese (ja), Simplified Chinese (zh), Korean (ko), Indonesian (id). These are 12 languages plus Tanglish. All 10 new languages have one curated canonical utterance for each of 31 intents (310 canonical examples), localized sample replies, acknowledgement/confirmation templates, and a speech locale tag. The classifier generalizes to some new wording, but support is not comprehensive. Use native-speaker review and broaden coverage before a global release.

Use Android's preferred language as a default; let users explicitly choose language and regional voice, and store the selected code in DataStore. In the host speech UI, configure the actual recognizer with the selected BCP 47 speech locale tag and the TTS engine with the corresponding Locale. PetBrain.speechLocaleTag(language) returns a suggested tag; allow the user to override regional variants such as es-MX or en-IN. PetBrain.respond(text, language = selectedMode) returns the selected localized sample reply. For unsupported speech locales, show a clear message and offer typed commands; never silently claim offline speech works. A locale tag does not mean speech recognition/voice is installed. Do not use online services unless user explicitly opts in. Localize all menu strings, permission prompts, RTL layouts and Play Store descriptions separately.

Training data consists of authored synthetic translations and command templates, not native-speaker-reviewed user speech. Raw held-out text: 121/137 correct (88.3%); new locale subset: 33/40 (82.5%). All 310 canonical locale phrases passed the Python reference router; these are known phrases, not an independent model benchmark. Seven Python test groups passed, including a guard that unseen new-locale action candidates require confirmation. No Android compile/device validation.

Measured model.json: 1,335,307 bytes (~1.34 MB decimal). All runtime asset bytes are reported in the delivery summary. No speech models are bundled. For release: collect representative speech samples with consent, evaluate per language, review translations with native speakers, test using Android devices and add more locale packs incrementally. The current model is not production-certified.
