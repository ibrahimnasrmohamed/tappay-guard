//! Minimal, zero-dependency JNI C ABI bindings for Android (`aarch64` & `armv7a`).
#![allow(non_camel_case_types, non_snake_case, dead_code)]

use std::ffi::{c_char, c_void, CStr, CString};

pub type jint = i32;
pub type jlong = i64;
pub type jboolean = u8;
pub type jbyte = i8;
pub type jsize = jint;

pub type jobject = *mut c_void;
pub type jclass = jobject;
pub type jstring = jobject;
pub type jbyteArray = jobject;

pub const JNI_FALSE: jboolean = 0;
pub const JNI_TRUE: jboolean = 1;

// JNIEnv is a pointer to a pointer to JNINativeInterface function table.
// Offsets are standardized across all JVM & Android ART versions (JNI 1.1+).
pub type JNIEnv = *const *const *const c_void;

// Standard JNI function table indices (from jni.h):
const IDX_NEW_STRING_UTF: usize = 167;
const IDX_GET_STRING_UTF_CHARS: usize = 169;
const IDX_RELEASE_STRING_UTF_CHARS: usize = 170;
const IDX_GET_ARRAY_LENGTH: usize = 171;
const IDX_NEW_BYTE_ARRAY: usize = 176;
const IDX_GET_BYTE_ARRAY_REGION: usize = 200;
const IDX_SET_BYTE_ARRAY_REGION: usize = 208;

#[inline]
unsafe fn jni_fn<F: Copy>(env: JNIEnv, idx: usize) -> F {
    let table = *env;
    let ptr = *table.add(idx);
    std::mem::transmute_copy(&ptr)
}

pub unsafe fn string_from_java(env: JNIEnv, s: jstring) -> String {
    if s.is_null() {
        return String::new();
    }
    let get_chars: extern "system" fn(JNIEnv, jstring, *mut jboolean) -> *const c_char =
        jni_fn(env, IDX_GET_STRING_UTF_CHARS);
    let release_chars: extern "system" fn(JNIEnv, jstring, *const c_char) =
        jni_fn(env, IDX_RELEASE_STRING_UTF_CHARS);

    let ptr = get_chars(env, s, std::ptr::null_mut());
    if ptr.is_null() {
        return String::new();
    }
    let out = CStr::from_ptr(ptr).to_string_lossy().into_owned();
    release_chars(env, s, ptr);
    out
}

pub unsafe fn string_to_java(env: JNIEnv, s: &str) -> jstring {
    let new_utf: extern "system" fn(JNIEnv, *const c_char) -> jstring =
        jni_fn(env, IDX_NEW_STRING_UTF);
    // Replace any embedded NUL to keep CString valid
    let clean = if s.as_bytes().contains(&0) {
        s.replace('\0', "")
    } else {
        s.to_string()
    };
    match CString::new(clean) {
        Ok(cs) => new_utf(env, cs.as_ptr()),
        Err(_) => {
            let empty = CString::new("").unwrap();
            new_utf(env, empty.as_ptr())
        }
    }
}

pub unsafe fn bytes_from_java(env: JNIEnv, arr: jbyteArray) -> Vec<u8> {
    if arr.is_null() {
        return Vec::new();
    }
    let get_len: extern "system" fn(JNIEnv, jbyteArray) -> jsize =
        jni_fn(env, IDX_GET_ARRAY_LENGTH);
    let get_region: extern "system" fn(JNIEnv, jbyteArray, jsize, jsize, *mut jbyte) =
        jni_fn(env, IDX_GET_BYTE_ARRAY_REGION);

    let len = get_len(env, arr);
    if len <= 0 {
        return Vec::new();
    }
    let mut buf = vec![0u8; len as usize];
    get_region(env, arr, 0, len, buf.as_mut_ptr() as *mut jbyte);
    buf
}

pub unsafe fn bytes_to_java(env: JNIEnv, data: &[u8]) -> jbyteArray {
    let new_arr: extern "system" fn(JNIEnv, jsize) -> jbyteArray =
        jni_fn(env, IDX_NEW_BYTE_ARRAY);
    let set_region: extern "system" fn(JNIEnv, jbyteArray, jsize, jsize, *const jbyte) =
        jni_fn(env, IDX_SET_BYTE_ARRAY_REGION);

    let arr = new_arr(env, data.len() as jsize);
    if !arr.is_null() && !data.is_empty() {
        set_region(env, arr, 0, data.len() as jsize, data.as_ptr() as *const jbyte);
    }
    arr
}
