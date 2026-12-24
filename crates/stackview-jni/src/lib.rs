//! Thin JNI surface for the Android Compose shell.
//!
//! Only a handful of stable verbs cross this boundary.  Heavy data (page
//! lists, cached file paths, image bytes) will later travel as DTOs or paths,
//! never as an object graph owned by Rust.

use jni::objects::{JByteArray, JObject, JString};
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
pub extern "system" fn Java_app_stackview_reader_core_NativeCore_appId<'local>(
    env: JNIEnv<'local>,
    _instance: JObject<'local>,
) -> jstring {
    java_string(&env, stackview_core::APP_ID)
}

#[unsafe(no_mangle)]
#[allow(non_snake_case)]
pub extern "system" fn Java_app_stackview_reader_core_NativeCore_coreVersion<'local>(
    env: JNIEnv<'local>,
    _instance: JObject<'local>,
) -> jstring {
    java_string(&env, env!("CARGO_PKG_VERSION"))
}

/// Parse a user-picked TXT file. Returns TxtImport JSON with `ok: true`, or
/// `{ok:false,error}`. All parsing happens in Rust; Kotlin only renders the DTO.
#[unsafe(no_mangle)]
#[allow(non_snake_case)]
pub extern "system" fn Java_app_stackview_reader_core_NativeCore_importTxt<'local>(
    mut env: JNIEnv<'local>,
    _instance: JObject<'local>,
    filename: JString<'local>,
    bytes: JByteArray<'local>,
) -> jstring {
    let payload = (|| -> Result<String, String> {
        let filename: String = env
            .get_string(&filename)
            .map_err(|e| format!("文件名读取失败：{e}"))?
            .into();
        let bytes = env
            .convert_byte_array(&bytes)
            .map_err(|e| format!("文件字节读取失败：{e}"))?;
        let imported = stackview_core::local_import::import_txt(&filename, &bytes)
            .map_err(|e| e.to_string())?;
        serde_json::to_string(&imported).map_err(|e| e.to_string())
    })();
    let json = payload.unwrap_or_else(|message| {
        serde_json::json!({ "ok": false, "error": message }).to_string()
    });
    java_string(&env, &json)
}
