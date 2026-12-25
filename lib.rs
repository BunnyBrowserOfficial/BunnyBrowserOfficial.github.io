use jni::JNIEnv;
use jni::objects::{JClass, JString};
use jni::sys::jstring;

fn normalize(raw: &str) -> String {
    let trimmed = raw.trim();
    if trimmed.starts_with("http://") || trimmed.starts_with("https://") {
        return trimmed.to_string();
    }
    if trimmed.contains('.') && !trimmed.contains(' ') {
        return format!("https://{}", trimmed);
    }
    format!("https://www.google.com/search?q={}", trimmed.replace(' ', "+"))
}

fn is_blocked(host: &str) -> bool {
    let block_list = ["doubleclick.net", "googlesyndication.com", "adservice.google.com"];
    block_list.iter().any(|b| host.contains(b))
}

#[no_mangle]
pub extern "system" fn Java_com_bunnybrowser_app_BunnyCore_normalizeUrl(
    mut env: JNIEnv,
    _class: JClass,
    input: JString,
) -> jstring {
    let raw: String = env.get_string(&input).map(|s| s.into()).unwrap_or_default();
    let result = normalize(&raw);
    env.new_string(result).unwrap_or_default().into_raw()
}

#[no_mangle]
pub extern "system" fn Java_com_bunnybrowser_app_BunnyCore_isBlocked(
    mut env: JNIEnv,
    _class: JClass,
    host: JString,
) -> jni::sys::jboolean {
    let raw: String = env.get_string(&host).map(|s| s.into()).unwrap_or_default();
    if is_blocked(&raw) { 1 } else { 0 }
}
