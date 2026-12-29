//! Tap Pay Guard v4.0 — Native Rust Library (`libtappay_rust.so`).
//! Exports JNI entrypoints for:
//! - Full Rust UI shell rendering (`ui.rs`)
//! - BoringSSL-compatible SPAKE25519 wireless ADB pairing crypto (`spake2.rs`)
//! - Accessibility service state normalization, timer formatting & Battery Health rules (`core.rs`)

pub mod core;
pub mod jni_raw;
pub mod sha512;
pub mod spake2;
pub mod ui;

use std::collections::HashMap;
use std::sync::{Mutex, OnceLock};

use jni_raw::{jboolean, jbyteArray, jclass, jint, jlong, JNIEnv, JNI_FALSE, JNI_TRUE};
use spake2::Spake25519;

static SESSIONS: OnceLock<Mutex<HashMap<i64, Spake25519>>> = OnceLock::new();
static NEXT_ID: OnceLock<Mutex<i64>> = OnceLock::new();

fn sessions() -> &'static Mutex<HashMap<i64, Spake25519>> {
    SESSIONS.get_or_init(|| Mutex::new(HashMap::new()))
}

fn alloc_session_id() -> i64 {
    let lock = NEXT_ID.get_or_init(|| Mutex::new(1));
    let mut guard = lock.lock().unwrap();
    let id = *guard;
    *guard += 1;
    id
}

unsafe fn utf8_from_java(env: JNIEnv, arr: jbyteArray) -> String {
    let bytes = jni_raw::bytes_from_java(env, arr);
    String::from_utf8_lossy(&bytes).into_owned()
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_ibrahim_tappayguard_RustBridge_nativeGetEngineBanner(
    env: JNIEnv,
    _cls: jclass,
) -> jbyteArray {
    let s = core::engine_banner();
    jni_raw::bytes_to_java(env, s.as_bytes())
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_ibrahim_tappayguard_RustBridge_nativeRenderUiHtml(
    env: JNIEnv,
    _cls: jclass,
) -> jbyteArray {
    let html = ui::render_app_html();
    jni_raw::bytes_to_java(env, html.as_bytes())
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_ibrahim_tappayguard_RustBridge_nativeCountServices(
    env: JNIEnv,
    _cls: jclass,
    raw_utf8: jbyteArray,
) -> jint {
    let raw = utf8_from_java(env, raw_utf8);
    core::count_services(&raw)
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_ibrahim_tappayguard_RustBridge_nativeMergeServices(
    env: JNIEnv,
    _cls: jclass,
    current_utf8: jbyteArray,
    saved_utf8: jbyteArray,
) -> jbyteArray {
    let cur = utf8_from_java(env, current_utf8);
    let sav = utf8_from_java(env, saved_utf8);
    let merged = core::merge_services(&cur, &sav);
    jni_raw::bytes_to_java(env, merged.as_bytes())
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_ibrahim_tappayguard_RustBridge_nativeSummarizeServices(
    env: JNIEnv,
    _cls: jclass,
    raw_utf8: jbyteArray,
    is_en: jboolean,
) -> jbyteArray {
    let raw = utf8_from_java(env, raw_utf8);
    let summary = core::summarize_services(&raw, is_en != JNI_FALSE);
    jni_raw::bytes_to_java(env, summary.as_bytes())
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_ibrahim_tappayguard_RustBridge_nativeFormatCountdown(
    env: JNIEnv,
    _cls: jclass,
    remaining_ms: jlong,
    hhmm_utf8: jbyteArray,
    is_en: jboolean,
) -> jbyteArray {
    let hhmm = utf8_from_java(env, hhmm_utf8);
    let text = core::format_countdown(remaining_ms, &hhmm, is_en != JNI_FALSE);
    jni_raw::bytes_to_java(env, text.as_bytes())
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_ibrahim_tappayguard_RustBridge_nativeComputeBatteryTarget(
    _env: JNIEnv,
    _cls: jclass,
    existing_health: jint,
) -> jint {
    core::compute_battery_target(existing_health)
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_ibrahim_tappayguard_RustBridge_nativeEstimateBatteryHealthPct(
    _env: JNIEnv,
    _cls: jclass,
    charge_counter: jlong,
    level_pct: jint,
    design_mah: jint,
    existing_health: jint,
) -> jint {
    core::estimate_battery_health_pct(charge_counter, level_pct, design_mah, existing_health)
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_ibrahim_tappayguard_RustBridge_nativeSpakeSelfVerify(
    _env: JNIEnv,
    _cls: jclass,
) -> jboolean {
    if Spake25519::self_verify_constants() {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_ibrahim_tappayguard_RustBridge_nativeSpakeCreate(
    env: JNIEnv,
    _cls: jclass,
    is_alice: jboolean,
    my_name: jbyteArray,
    their_name: jbyteArray,
) -> jlong {
    let my_b = jni_raw::bytes_from_java(env, my_name);
    let their_b = jni_raw::bytes_from_java(env, their_name);
    let id = alloc_session_id();
    let spake = Spake25519::new(is_alice != JNI_FALSE, &my_b, &their_b);
    if let Ok(mut map) = sessions().lock() {
        map.insert(id, spake);
    }
    id
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_ibrahim_tappayguard_RustBridge_nativeSpakeGenerateMsg(
    env: JNIEnv,
    _cls: jclass,
    session_id: jlong,
    password: jbyteArray,
    rand64: jbyteArray,
) -> jbyteArray {
    let pw = jni_raw::bytes_from_java(env, password);
    let rnd = jni_raw::bytes_from_java(env, rand64);
    if rnd.len() != 64 {
        return std::ptr::null_mut();
    }
    let mut rnd_arr = [0u8; 64];
    rnd_arr.copy_from_slice(&rnd);

    let msg_opt = sessions()
        .lock()
        .ok()
        .and_then(|mut map| map.get_mut(&session_id).and_then(|s| s.generate_msg(&pw, &rnd_arr).ok()));

    match msg_opt {
        Some(msg) => jni_raw::bytes_to_java(env, &msg),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub unsafe extern "system" fn Java_com_ibrahim_tappayguard_RustBridge_nativeSpakeProcessMsg(
    env: JNIEnv,
    _cls: jclass,
    session_id: jlong,
    their_msg: jbyteArray,
) -> jbyteArray {
    let peer = jni_raw::bytes_from_java(env, their_msg);
    let key_opt = sessions()
        .lock()
        .ok()
        .and_then(|mut map| map.remove(&session_id).and_then(|s| s.process_msg(&peer).ok()));

    match key_opt {
        Some(key) => jni_raw::bytes_to_java(env, &key),
        None => std::ptr::null_mut(),
    }
}
