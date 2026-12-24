//! StackView shared core.
//!
//! Platform-neutral domain types and reading primitives live here. Network,
//! persistence and source adapters are added in the next milestones; the
//! Windows and Android shells stay thin and never parse source payloads.

pub mod image_transform;
pub mod design_tokens;
pub mod library_model;
pub mod sources;
pub mod local_import;

/// The stable identifier of this application. Used by diagnostics and later
/// by the on-disk data directory layout.
pub const APP_ID: &str = "app.stackview.reader";

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn app_id_is_stable() {
        assert_eq!(APP_ID, "app.stackview.reader");
    }
}
