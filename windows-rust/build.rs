#[cfg(windows)]fn main(){println!("cargo:rerun-if-changed=assets/bunny_browser.ico");let _=embed_resource::compile("assets/bunny_browser.ico",embed_resource::NONE);}
