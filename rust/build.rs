use std::process::Command;

fn main() {
    let target = std::env::var("TARGET").unwrap_or_else(|_| "unknown".to_string());
    let rustc_ver = Command::new(std::env::var("RUSTC").unwrap_or_else(|_| "rustc".to_string()))
        .arg("--version")
        .output()
        .ok()
        .and_then(|o| String::from_utf8(o.stdout).ok())
        .map(|s| {
            s.split_whitespace()
                .nth(1)
                .unwrap_or("1.x")
                .to_string()
        })
        .unwrap_or_else(|| "1.x".to_string());

    println!("cargo:rustc-env=TAPPAY_RUST_TARGET={}", target);
    println!("cargo:rustc-env=TAPPAY_RUSTC_VERSION={}", rustc_ver);
    println!("cargo:rerun-if-changed=build.rs");
}
