pub mod dsp;
pub mod lyrics;
pub mod search;

uniffi::setup_scaffolding!();

#[uniffi::export]
pub fn rust_core_version() -> String {
    env!("CARGO_PKG_VERSION").to_string()
}
