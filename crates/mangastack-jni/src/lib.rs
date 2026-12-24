//! Thin JNI surface for the Android Compose shell.
//!
//! Only a handful of stable verbs cross this boundary.  Heavy data (page
//! lists, cached file paths, image bytes) will later travel as DTOs or paths,
//! never as an object graph owned by Rust.

use jni::objects::JObject;
use jni::sys::jstring;
use jni::JNIEnv;

fn java_string(env: &JNIEnv<'_>, value: &str) -> jstring {
    match env.new_string(value) {
        Ok(string) => string.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[unsafe(no_mangle)]
#[allow(non_snake_case)]
pub extern "system" fn Java_app_mangastack_reader_core_NativeCore_appId<'local>(
    env: JNIEnv<'local>,
    _instance: JObject<'local>,
) -> jstring {
    java_string(&env, mangastack_core::APP_ID)
}

#[unsafe(no_mangle)]
#[allow(non_snake_case)]
pub extern "system" fn Java_app_mangastack_reader_core_NativeCore_coreVersion<'local>(
    env: JNIEnv<'local>,
    _instance: JObject<'local>,
) -> jstring {
    java_string(&env, env!("CARGO_PKG_VERSION"))
}
