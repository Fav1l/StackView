//! StackView shared core.
//!
//! Platform-neutral domain types and reading primitives live here. Both content
//! tracks (Text novel and Image comic) share domain, SQLite storage and import
//! pipelines; Windows and Android shells stay thin and never parse source payloads.

pub mod command;
pub mod design_tokens;
pub mod domain;
pub mod image_transform;
pub mod library_model;
pub mod local_comic;
pub mod local_import;
pub mod platforms;
pub mod sources;
pub mod storage;

pub const APP_ID: &str = "app.stackview.reader";

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn app_id_is_stable() {
        assert_eq!(APP_ID, "app.stackview.reader");
    }
}

#[cfg(test)]
pub(crate) mod test_util {
    use std::path::{Path, PathBuf};
    use std::sync::atomic::{AtomicU64, Ordering};

    static COUNTER: AtomicU64 = AtomicU64::new(1);

    pub(crate) struct TempDirGuard(pub PathBuf);

    impl TempDirGuard {
        pub fn new(tag: &str) -> Self {
            let n = COUNTER.fetch_add(1, Ordering::Relaxed);
            let p = std::env::temp_dir().join(format!(
                "stackview-test-{}-{}-{}",
                std::process::id(),
                tag,
                n
            ));
            let _ = std::fs::remove_dir_all(&p);
            std::fs::create_dir_all(&p).unwrap();
            Self(p)
        }
        pub fn path(&self) -> &Path {
            &self.0
        }
    }

    impl Drop for TempDirGuard {
        fn drop(&mut self) {
            let _ = std::fs::remove_dir_all(&self.0);
        }
    }
}
