//! Thin JNI surface for the Android Compose shell.
//!
//! Only stable verbs cross this boundary. Heavy data travels as small DTOs or
//! file paths, never as an object graph or per-frame byte buffers over JNI.

use jni::JNIEnv;
use jni::objects::{JByteArray, JObject, JString};
use jni::sys::jstring;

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
    let json = payload
        .unwrap_or_else(|message| serde_json::json!({ "ok": false, "error": message }).to_string());
    java_string(&env, &json)
}

/// M2 versioned JSON command envelope entry.
#[unsafe(no_mangle)]
#[allow(non_snake_case)]
pub extern "system" fn Java_app_stackview_reader_core_NativeCore_invoke<'local>(
    mut env: JNIEnv<'local>,
    _instance: JObject<'local>,
    request: JString<'local>,
) -> jstring {
    let payload = match env.get_string(&request) {
        Ok(s) => {
            let req: String = s.into();
            stackview_core::command::global_invoke(&req)
        }
        Err(e) => serde_json::json!({
            "ok": false,
            "v": 1,
            "error": { "code": "BAD_ARGUMENT", "message": format!("JNI 请求字符串读取失败：{e}") }
        })
        .to_string(),
    };
    java_string(&env, &payload)
}
