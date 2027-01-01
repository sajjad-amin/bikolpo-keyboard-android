mod corrector;
mod english_words;
mod hindi_phonetic;
mod phonetic_skeleton;
mod punct_engine;
mod punct_tokenizer;
mod typing;
mod urdu_phonetic;
mod voice;

use std::sync::Mutex;

use jni::objects::{JClass, JFloatArray, JIntArray, JString};
use jni::sys::{jboolean, jint, jlong, jstring, JNI_TRUE};
use jni::JNIEnv;

use crate::punct_engine::PunctEngine;
use crate::punct_tokenizer::PunctTokenizer;
use crate::typing::BanglaTypingEngine;
use crate::voice::{VoiceEngineHolder, VoiceSessionHolder};

fn throw_runtime(env: &mut JNIEnv, msg: &str) {
    let _ = env.throw_new("java/lang/RuntimeException", msg);
}

// --- Voice Engine JNI ---

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeVoiceLoad(
    mut env: JNIEnv,
    _class: JClass,
    voice_pack_path: JString,
    vad_path: JString,
    threads: jint,
) -> jlong {
    let pack_str: String = match env.get_string(&voice_pack_path) {
        Ok(s) => s.into(),
        Err(e) => {
            throw_runtime(&mut env, &format!("Invalid voicePackPath: {e}"));
            return 0;
        }
    };
    let vad_str: String = match env.get_string(&vad_path) {
        Ok(s) => s.into(),
        Err(e) => {
            throw_runtime(&mut env, &format!("Invalid vadPath: {e}"));
            return 0;
        }
    };

    match VoiceEngineHolder::load(&pack_str, &vad_str, threads) {
        Ok(holder) => Box::into_raw(Box::new(holder)) as jlong,
        Err(msg) => {
            throw_runtime(&mut env, &msg);
            0
        }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeVoiceFree(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    if handle != 0 {
        unsafe {
            drop(Box::from_raw(handle as *mut VoiceEngineHolder));
        }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeVoiceSetIsolationMode(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
    mode: jint,
) {
    if handle != 0 {
        let holder = unsafe { &*(handle as *const VoiceEngineHolder) };
        holder.set_isolation_mode(mode);
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeVoiceSessionNew(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    language: JString,
    beam_size: jint,
) -> jlong {
    if handle == 0 {
        throw_runtime(&mut env, "Voice engine handle is null");
        return 0;
    }
    let lang_str: String = match env.get_string(&language) {
        Ok(s) => s.into(),
        Err(e) => {
            throw_runtime(&mut env, &format!("Invalid language string: {e}"));
            return 0;
        }
    };

    let holder = unsafe { &*(handle as *const VoiceEngineHolder) };
    match holder.new_session(&lang_str, beam_size) {
        Ok(session) => Box::into_raw(Box::new(session)) as jlong,
        Err(msg) => {
            throw_runtime(&mut env, &msg);
            0
        }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeVoiceSessionPush(
    mut env: JNIEnv,
    _class: JClass,
    session_handle: jlong,
    pcm: JFloatArray,
    len: jint,
) -> jstring {
    if session_handle == 0 || len <= 0 {
        return env
            .new_string("")
            .map(|s| s.into_raw())
            .unwrap_or(std::ptr::null_mut());
    }

    let count = len as usize;
    let mut buf = vec![0.0f32; count];
    if let Err(e) = env.get_float_array_region(&pcm, 0, &mut buf) {
        throw_runtime(&mut env, &format!("Failed to read PCM float array: {e}"));
        return std::ptr::null_mut();
    }

    let holder = unsafe { &mut *(session_handle as *mut VoiceSessionHolder) };
    let json = holder.push(&buf);
    env.new_string(json)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeVoiceSessionFinish(
    env: JNIEnv,
    _class: JClass,
    session_handle: jlong,
) -> jstring {
    if session_handle == 0 {
        return env
            .new_string("")
            .map(|s| s.into_raw())
            .unwrap_or(std::ptr::null_mut());
    }

    let holder = unsafe { &mut *(session_handle as *mut VoiceSessionHolder) };
    let json = holder.finish();
    env.new_string(json)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeVoiceSessionFree(
    _env: JNIEnv,
    _class: JClass,
    session_handle: jlong,
) {
    if session_handle != 0 {
        unsafe {
            drop(Box::from_raw(session_handle as *mut VoiceSessionHolder));
        }
    }
}

// --- Bangla Typing Engine JNI ---

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeTypingCreate(
    mut env: JNIEnv,
    _class: JClass,
    data_dir: JString,
) -> jlong {
    let dir_str: String = env.get_string(&data_dir).map(Into::into).unwrap_or_default();
    let engine = Mutex::new(BanglaTypingEngine::new(&dir_str));
    Box::into_raw(Box::new(engine)) as jlong
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeTypingSuggest(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    ascii_input: JString,
) -> jstring {
    if handle == 0 {
        return env
            .new_string("[]")
            .map(|s| s.into_raw())
            .unwrap_or(std::ptr::null_mut());
    }

    let input: String = match env.get_string(&ascii_input) {
        Ok(s) => s.into(),
        Err(_) => {
            return env
                .new_string("[]")
                .map(|s| s.into_raw())
                .unwrap_or(std::ptr::null_mut());
        }
    };

    let engine = unsafe { &*(handle as *const Mutex<BanglaTypingEngine>) };
    let json = match engine.lock() {
        Ok(mut guard) => guard.suggest_json(&input),
        Err(poisoned) => poisoned.into_inner().suggest_json(&input),
    };

    env.new_string(json)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeTypingPredictBangla(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    bangla_prefix: JString,
) -> jstring {
    if handle == 0 {
        return env
            .new_string("[]")
            .map(|s| s.into_raw())
            .unwrap_or(std::ptr::null_mut());
    }

    let prefix: String = match env.get_string(&bangla_prefix) {
        Ok(s) => s.into(),
        Err(_) => {
            return env
                .new_string("[]")
                .map(|s| s.into_raw())
                .unwrap_or(std::ptr::null_mut());
        }
    };

    let engine = unsafe { &*(handle as *const Mutex<BanglaTypingEngine>) };
    let json = match engine.lock() {
        Ok(guard) => guard.predict_bangla_json(&prefix),
        Err(poisoned) => poisoned.into_inner().predict_bangla_json(&prefix),
    };

    env.new_string(json)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeTypingPredictNext(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    prev3: JString,
    prev2: JString,
    prev1: JString,
    language: JString,
) -> jstring {
    if handle == 0 {
        return env
            .new_string("[]")
            .map(|s| s.into_raw())
            .unwrap_or(std::ptr::null_mut());
    }

    let p3: String = env.get_string(&prev3).map(Into::into).unwrap_or_default();
    let p2: String = env.get_string(&prev2).map(Into::into).unwrap_or_default();
    let p1: String = env.get_string(&prev1).map(Into::into).unwrap_or_default();
    let lang: String = env.get_string(&language).map(Into::into).unwrap_or_default();

    let engine = unsafe { &*(handle as *const Mutex<BanglaTypingEngine>) };
    let json = match engine.lock() {
        Ok(mut guard) => guard.predict_next_json(&p3, &p2, &p1, &lang),
        Err(poisoned) => poisoned.into_inner().predict_next_json(&p3, &p2, &p1, &lang),
    };

    env.new_string(json)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeTypingLearnSequence(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    prev3: JString,
    prev2: JString,
    prev1: JString,
    next_word: JString,
    language: JString,
) {
    if handle == 0 {
        return;
    }
    let p3: String = env.get_string(&prev3).map(Into::into).unwrap_or_default();
    let p2: String = env.get_string(&prev2).map(Into::into).unwrap_or_default();
    let p1: String = env.get_string(&prev1).map(Into::into).unwrap_or_default();
    let Ok(next) = env.get_string(&next_word).map(String::from) else {
        return;
    };
    let lang: String = env.get_string(&language).map(Into::into).unwrap_or_default();

    let engine = unsafe { &*(handle as *const Mutex<BanglaTypingEngine>) };
    match engine.lock() {
        Ok(mut guard) => guard.learn_sequence(&p3, &p2, &p1, &next, &lang),
        Err(poisoned) => poisoned.into_inner().learn_sequence(&p3, &p2, &p1, &next, &lang),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeTypingFlush(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    if handle == 0 {
        return;
    }
    let engine = unsafe { &*(handle as *const Mutex<BanglaTypingEngine>) };
    match engine.lock() {
        Ok(mut guard) => guard.flush(),
        Err(poisoned) => poisoned.into_inner().flush(),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeTypingExportProfile(
    env: JNIEnv,
    _class: JClass,
    handle: jlong,
) -> jstring {
    if handle == 0 {
        return env
            .new_string("{}")
            .map(|s| s.into_raw())
            .unwrap_or(std::ptr::null_mut());
    }
    let engine = unsafe { &*(handle as *const Mutex<BanglaTypingEngine>) };
    let exported = match engine.lock() {
        Ok(mut guard) => guard.export_profile(),
        Err(poisoned) => poisoned.into_inner().export_profile(),
    };
    env.new_string(exported)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeTypingImportProfile(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    payload: JString,
    merge: jni::sys::jboolean,
) -> jstring {
    if handle == 0 {
        return env
            .new_string(r#"{"ok":false,"error":"Unavailable"}"#)
            .map(|s| s.into_raw())
            .unwrap_or(std::ptr::null_mut());
    }
    let payload_str: String = match env.get_string(&payload) {
        Ok(s) => s.into(),
        Err(_) => {
            return env
                .new_string(r#"{"ok":false,"error":"Invalid file content"}"#)
                .map(|s| s.into_raw())
                .unwrap_or(std::ptr::null_mut());
        }
    };

    let engine = unsafe { &*(handle as *const Mutex<BanglaTypingEngine>) };
    let result = match engine.lock() {
        Ok(mut guard) => guard.import_profile(&payload_str, merge != 0),
        Err(poisoned) => poisoned.into_inner().import_profile(&payload_str, merge != 0),
    };

    let json = match result {
        Ok(stats) => serde_json::json!({
            "ok": true,
            "typing_prefs_count": stats.typing_prefs_count,
            "next_word_contexts_count": stats.next_word_contexts_count,
        })
        .to_string(),
        Err(err) => serde_json::json!({
            "ok": false,
            "error": err,
        })
        .to_string(),
    };

    env.new_string(json)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeTypingReloadLearned(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    if handle == 0 {
        return;
    }
    let engine = unsafe { &*(handle as *const Mutex<BanglaTypingEngine>) };
    match engine.lock() {
        Ok(mut guard) => guard.reload_from_disk(),
        Err(poisoned) => poisoned.into_inner().reload_from_disk(),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeTypingClearLearned(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    if handle == 0 {
        return;
    }
    let engine = unsafe { &*(handle as *const Mutex<BanglaTypingEngine>) };
    match engine.lock() {
        Ok(mut guard) => guard.clear_learned(),
        Err(poisoned) => poisoned.into_inner().clear_learned(),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeTypingLearn(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    ascii_input: JString,
    chosen_word: JString,
) {
    if handle == 0 {
        return;
    }
    let Ok(input) = env.get_string(&ascii_input).map(String::from) else {
        return;
    };
    let Ok(chosen) = env.get_string(&chosen_word).map(String::from) else {
        return;
    };
    let engine = unsafe { &*(handle as *const Mutex<BanglaTypingEngine>) };
    match engine.lock() {
        Ok(mut guard) => guard.learn(&input, &chosen),
        Err(poisoned) => poisoned.into_inner().learn(&input, &chosen),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeTypingSuggestHindi(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    ascii_input: JString,
) -> jstring {
    if handle == 0 {
        return env
            .new_string("[]")
            .map(|s| s.into_raw())
            .unwrap_or(std::ptr::null_mut());
    }
    let input: String = match env.get_string(&ascii_input) {
        Ok(s) => s.into(),
        Err(_) => {
            return env
                .new_string("[]")
                .map(|s| s.into_raw())
                .unwrap_or(std::ptr::null_mut());
        }
    };
    let engine = unsafe { &*(handle as *const Mutex<BanglaTypingEngine>) };
    let json = match engine.lock() {
        Ok(guard) => guard.suggest_hindi_json(&input),
        Err(poisoned) => poisoned.into_inner().suggest_hindi_json(&input),
    };
    env.new_string(json)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeTypingLearnHindi(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    ascii_input: JString,
    chosen_word: JString,
) {
    if handle == 0 {
        return;
    }
    let Ok(input) = env.get_string(&ascii_input).map(String::from) else {
        return;
    };
    let Ok(chosen) = env.get_string(&chosen_word).map(String::from) else {
        return;
    };
    let engine = unsafe { &*(handle as *const Mutex<BanglaTypingEngine>) };
    match engine.lock() {
        Ok(mut guard) => guard.learn_hindi(&input, &chosen),
        Err(poisoned) => poisoned.into_inner().learn_hindi(&input, &chosen),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeTypingSuggestUrdu(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    ascii_input: JString,
) -> jstring {
    if handle == 0 {
        return env
            .new_string("[]")
            .map(|s| s.into_raw())
            .unwrap_or(std::ptr::null_mut());
    }
    let input: String = match env.get_string(&ascii_input) {
        Ok(s) => s.into(),
        Err(_) => {
            return env
                .new_string("[]")
                .map(|s| s.into_raw())
                .unwrap_or(std::ptr::null_mut());
        }
    };
    let engine = unsafe { &*(handle as *const Mutex<BanglaTypingEngine>) };
    let json = match engine.lock() {
        Ok(guard) => guard.suggest_urdu_json(&input),
        Err(poisoned) => poisoned.into_inner().suggest_urdu_json(&input),
    };
    env.new_string(json)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeTypingLearnUrdu(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    ascii_input: JString,
    chosen_word: JString,
) {
    if handle == 0 {
        return;
    }
    let Ok(input) = env.get_string(&ascii_input).map(String::from) else {
        return;
    };
    let Ok(chosen) = env.get_string(&chosen_word).map(String::from) else {
        return;
    };
    let engine = unsafe { &*(handle as *const Mutex<BanglaTypingEngine>) };
    match engine.lock() {
        Ok(mut guard) => guard.learn_urdu(&input, &chosen),
        Err(poisoned) => poisoned.into_inner().learn_urdu(&input, &chosen),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeTypingSuggestEnglish(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    current_word: JString,
    prev_words_json: JString,
) -> jstring {
    if handle == 0 {
        return env
            .new_string("[]")
            .map(|s| s.into_raw())
            .unwrap_or(std::ptr::null_mut());
    }
    let word: String = env.get_string(&current_word).map(Into::into).unwrap_or_default();
    let prev_json: String = env.get_string(&prev_words_json).map(Into::into).unwrap_or_default();
    let engine = unsafe { &*(handle as *const Mutex<BanglaTypingEngine>) };
    let json = match engine.lock() {
        Ok(mut guard) => guard.suggest_english_json(&word, &prev_json),
        Err(poisoned) => poisoned.into_inner().suggest_english_json(&word, &prev_json),
    };
    env.new_string(json)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeTypingCorrectWord(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    word: JString,
    prev3: JString,
    prev2: JString,
    prev1: JString,
    language: JString,
) -> jstring {
    if handle == 0 {
        return env
            .new_string("[]")
            .map(|s| s.into_raw())
            .unwrap_or(std::ptr::null_mut());
    }
    let Ok(w) = env.get_string(&word).map(String::from) else {
        return env
            .new_string("[]")
            .map(|s| s.into_raw())
            .unwrap_or(std::ptr::null_mut());
    };
    let p3 = env.get_string(&prev3).map(String::from).unwrap_or_default();
    let p2 = env.get_string(&prev2).map(String::from).unwrap_or_default();
    let p1 = env.get_string(&prev1).map(String::from).unwrap_or_default();
    let lang = env.get_string(&language).map(String::from).unwrap_or_else(|_| "bn".to_string());

    let engine = unsafe { &*(handle as *const Mutex<BanglaTypingEngine>) };
    let json = match engine.lock() {
        Ok(mut guard) => guard.correct_word_json(&w, &p3, &p2, &p1, &lang),
        Err(poisoned) => poisoned.into_inner().correct_word_json(&w, &p3, &p2, &p1, &lang),
    };
    match env.new_string(json) {
        Ok(s) => s.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeTypingLearnCorrection(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    original_word: JString,
    chosen_word: JString,
    prev3: JString,
    prev2: JString,
    prev1: JString,
    language: JString,
) {
    if handle == 0 {
        return;
    }
    let Ok(orig) = env.get_string(&original_word).map(String::from) else {
        return;
    };
    let Ok(chosen) = env.get_string(&chosen_word).map(String::from) else {
        return;
    };
    let p3 = env.get_string(&prev3).map(String::from).unwrap_or_default();
    let p2 = env.get_string(&prev2).map(String::from).unwrap_or_default();
    let p1 = env.get_string(&prev1).map(String::from).unwrap_or_default();
    let lang = env.get_string(&language).map(String::from).unwrap_or_else(|_| "bn".to_string());

    let engine = unsafe { &*(handle as *const Mutex<BanglaTypingEngine>) };
    match engine.lock() {
        Ok(mut guard) => guard.learn_correction(&orig, &chosen, &p3, &p2, &p1, &lang),
        Err(poisoned) => poisoned.into_inner().learn_correction(&orig, &chosen, &p3, &p2, &p1, &lang),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativeTypingFree(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    if handle != 0 {
        unsafe {
            drop(Box::from_raw(handle as *mut Mutex<BanglaTypingEngine>));
        }
    }
}

// --- Auto-Punctuation SentencePiece Tokenizer JNI ---

fn empty_jint_array(env: &JNIEnv) -> jni::sys::jintArray {
    env.new_int_array(0)
        .map(JIntArray::into_raw)
        .unwrap_or(std::ptr::null_mut())
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativePunctTokenizerLoad(
    mut env: JNIEnv,
    _class: JClass,
    model_path: JString,
) -> jlong {
    let Ok(path) = env.get_string(&model_path).map(String::from) else {
        return 0;
    };
    match PunctTokenizer::from_file(&path) {
        Ok(tok) => Box::into_raw(Box::new(tok)) as jlong,
        Err(_) => 0,
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativePunctTokenizerEncode(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    text: JString,
) -> jni::sys::jintArray {
    if handle == 0 {
        return empty_jint_array(&env);
    }
    let Ok(input) = env.get_string(&text).map(String::from) else {
        return empty_jint_array(&env);
    };
    let tok = unsafe { &*(handle as *const PunctTokenizer) };
    let ids = tok.encode(&input);
    let Ok(arr) = env.new_int_array(ids.len() as i32) else {
        return std::ptr::null_mut();
    };
    if env.set_int_array_region(&arr, 0, &ids).is_err() {
        return std::ptr::null_mut();
    }
    arr.into_raw()
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativePunctTokenizerEncodeWithSpans(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    text: JString,
) -> jni::sys::jintArray {
    if handle == 0 {
        return empty_jint_array(&env);
    }
    let Ok(input) = env.get_string(&text).map(String::from) else {
        return empty_jint_array(&env);
    };
    let tok = unsafe { &*(handle as *const PunctTokenizer) };
    let packed = tok.encode_packed_for_onnx(&input);
    let Ok(arr) = env.new_int_array(packed.len() as i32) else {
        return std::ptr::null_mut();
    };
    if env.set_int_array_region(&arr, 0, &packed).is_err() {
        return std::ptr::null_mut();
    }
    arr.into_raw()
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativePunctTokenizerClose(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    if handle != 0 {
        unsafe {
            drop(Box::from_raw(handle as *mut PunctTokenizer));
        }
    }
}

// --- Unified Pure-Rust Auto-Punctuation Engine JNI ---

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativePunctLoad(
    mut env: JNIEnv,
    _class: JClass,
    model_path: JString,
    spm_path: JString,
) -> jlong {
    let Ok(onnx) = env.get_string(&model_path).map(String::from) else {
        return 0;
    };
    let Ok(spm) = env.get_string(&spm_path).map(String::from) else {
        return 0;
    };
    match PunctEngine::load(&onnx, &spm) {
        Ok(engine) => Box::into_raw(Box::new(engine)) as jlong,
        Err(_) => 0,
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativePunctRun(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    text: JString,
    lang: JString,
    auto_end_sentence: jboolean,
    is_final_stop_or_pause: jboolean,
    starts_at_sentence_boundary: jboolean,
) -> jstring {
    let Ok(input) = env.get_string(&text).map(String::from) else {
        return std::ptr::null_mut();
    };
    if handle == 0 {
        return env
            .new_string(&input)
            .map(JString::into_raw)
            .unwrap_or(std::ptr::null_mut());
    }
    let Ok(lang_str) = env.get_string(&lang).map(String::from) else {
        return env
            .new_string(&input)
            .map(JString::into_raw)
            .unwrap_or(std::ptr::null_mut());
    };
    let engine = unsafe { &*(handle as *const PunctEngine) };
    let restored = engine.punctuate(
        &input,
        &lang_str,
        auto_end_sentence == JNI_TRUE,
        is_final_stop_or_pause == JNI_TRUE,
        starts_at_sentence_boundary == JNI_TRUE,
    );
    env.new_string(&restored)
        .map(JString::into_raw)
        .unwrap_or(std::ptr::null_mut())
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_sajjadamin_bikolpo_core_nativebridge_BikolpoNativeBridge_nativePunctClose(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    if handle != 0 {
        unsafe {
            drop(Box::from_raw(handle as *mut PunctEngine));
        }
    }
}
