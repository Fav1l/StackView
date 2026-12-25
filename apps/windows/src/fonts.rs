//! App-bundled LXGW WenKai Lite (OFL 1.1) for DirectWrite via custom font collection,
//! plus process-private GDI registration for native EDIT controls.

use std::path::{Path, PathBuf};
use std::sync::Mutex;
use windows::Win32::Foundation::HANDLE;
use windows::Win32::Graphics::DirectWrite::*;
use windows::Win32::Graphics::Gdi::{AddFontMemResourceEx, RemoveFontMemResourceEx};
use windows::core::{PCWSTR, Ref, implement};

const WENKAI_TTF_BYTES: &[u8] =
    include_bytes!("../../android/app/src/main/res/font/lxgw_wenkai_lite_regular.ttf");

#[implement(IDWriteFontCollectionLoader)]
struct WenKaiCollectionLoader {
    file_path_wide: Vec<u16>,
}

impl IDWriteFontCollectionLoader_Impl for WenKaiCollectionLoader_Impl {
    fn CreateEnumeratorFromKey(
        &self,
        factory: Ref<'_, IDWriteFactory>,
        _collectionkey: *const core::ffi::c_void,
        _collectionkeysize: u32,
    ) -> windows::core::Result<IDWriteFontFileEnumerator> {
        let f = factory.ok()?;
        let file_ref =
            unsafe { f.CreateFontFileReference(PCWSTR(self.file_path_wide.as_ptr()), None)? };
        Ok(FontFileEnumerator {
            file: file_ref,
            pos: Mutex::new(-1),
        }
        .into())
    }
}

#[implement(IDWriteFontFileEnumerator)]
struct FontFileEnumerator {
    file: IDWriteFontFile,
    pos: Mutex<i32>,
}

impl IDWriteFontFileEnumerator_Impl for FontFileEnumerator_Impl {
    fn MoveNext(&self) -> windows::core::Result<windows::core::BOOL> {
        let mut p = self.pos.lock().unwrap_or_else(|e| e.into_inner());
        *p += 1;
        Ok(windows::core::BOOL::from(*p == 0))
    }

    fn GetCurrentFontFile(&self) -> windows::core::Result<IDWriteFontFile> {
        let p = *self.pos.lock().unwrap_or_else(|e| e.into_inner());
        if p != 0 {
            return Err(windows::core::Error::from_hresult(windows::core::HRESULT(
                0x80004005u32 as i32,
            )));
        }
        Ok(self.file.clone())
    }
}

/// Optional font pack: extracted on disk, but DWrite collection + GDI registration
/// happen only when the user actually selects WenKai (Gate W0-3: 13.3 MB must not be
/// pinned into every process by default; default reader/UI font is the system one).
pub struct WenKaiFontPack {
    pub wenkai_collection: Option<IDWriteFontCollection>,
    pub family_name: String,
    font_file_path: PathBuf,
    gdi_handle: HANDLE,
    loader_registered: bool,
}

impl WenKaiFontPack {
    /// Extract bundled TTF (atomic) into app storage, create custom DWrite font collection
    /// and also register in GDI font table for native EDIT controls. Verifies family name.
    pub fn load(_dwrite: &IDWriteFactory, storage_root: &Path) -> Result<Self, String> {
        let font_dir = storage_root.join("fonts");
        std::fs::create_dir_all(&font_dir).map_err(|e| e.to_string())?;
        let font_path = font_dir.join("lxgw_wenkai_lite_regular.ttf");
        let needs_write = match std::fs::metadata(&font_path) {
            Ok(m) => m.len() != WENKAI_TTF_BYTES.len() as u64,
            Err(_) => true,
        };
        if needs_write {
            let tmp = font_dir.join("lxgw_wenkai_lite_regular.ttf.tmp");
            std::fs::write(&tmp, WENKAI_TTF_BYTES).map_err(|e| e.to_string())?;
            std::fs::rename(&tmp, &font_path).map_err(|e| e.to_string())?;
        }

        // Lazy: nothing is pinned into the process here. The DWrite custom collection
        // and the GDI mem-font registration are built on first ensure_loaded() call.
        Ok(Self {
            wenkai_collection: None,
            family_name: "LXGW WenKai Lite".to_string(),
            font_file_path: font_path,
            gdi_handle: HANDLE(std::ptr::null_mut()),
            loader_registered: false,
        })
    }

    /// Build the custom collection + register the GDI mem font on first use.
    /// Idempotent; safe to call on every font rebuild.
    pub fn ensure_loaded(&mut self, dwrite: &IDWriteFactory) -> Result<(), String> {
        if let Some(_c) = &self.wenkai_collection {
            return Ok(());
        }
        unsafe {
            let num_fonts: u32 = 0;
            let gdi_handle = AddFontMemResourceEx(
                WENKAI_TTF_BYTES.as_ptr() as *const core::ffi::c_void,
                WENKAI_TTF_BYTES.len() as u32,
                None,
                &num_fonts,
            );
            if gdi_handle.is_invalid() {
                return Err("AddFontMemResourceEx 注册文楷失败".to_string());
            }
            self.gdi_handle = gdi_handle;

            let path_str = self.font_file_path.to_string_lossy().to_string();
            let loader = WenKaiCollectionLoader {
                file_path_wide: path_str.encode_utf16().chain(std::iter::once(0)).collect(),
            };
            let loader_iface: IDWriteFontCollectionLoader = loader.into();
            if !self.loader_registered {
                dwrite
                    .RegisterFontCollectionLoader(&loader_iface)
                    .map_err(|e| "注册文楷加载器失败：".to_string() + &e.to_string())?;
                self.loader_registered = true;
            }
            let collection = dwrite
                .CreateCustomFontCollection(
                    &loader_iface,
                    b"stackview-wenkai-lite-v1".as_ptr() as *const core::ffi::c_void,
                    b"stackview-wenkai-lite-v1".len() as u32,
                )
                .map_err(|e| "创建文楷字库失败：".to_string() + &e.to_string())?;

            // Verify WenKai family name inside our custom collection.
            let family_name = {
                let count = collection.GetFontFamilyCount();
                if count == 0 {
                    return Err("文楷字库内没有字体族".to_string());
                }
                let family = collection.GetFontFamily(0).map_err(|e| e.to_string())?;
                let names = family.GetFamilyNames().map_err(|e| e.to_string())?;
                let n = names.GetCount();
                let mut picked = None;
                for i in 0..n {
                    let len = names.GetStringLength(i).map_err(|e| e.to_string())? as usize;
                    let mut buf = vec![0u16; len + 1];
                    if names.GetString(i, &mut buf).is_ok() {
                        let s = String::from_utf16_lossy(&buf[..len]);
                        if s.to_lowercase().contains("lxgw")
                            || s.contains("霞鹜")
                            || s.contains("霞鶩")
                        {
                            picked = Some(s);
                            break;
                        }
                        if picked.is_none() {
                            picked = Some(s);
                        }
                    }
                }
                picked.unwrap_or_else(|| "LXGW WenKai Lite".to_string())
            };

            self.family_name = family_name;
            self.wenkai_collection = Some(collection);
        }
        Ok(())
    }

    pub fn gdi_registered(&self) -> bool {
        !self.gdi_handle.0.is_null()
    }

    pub fn font_file(&self) -> &Path {
        &self.font_file_path
    }
}

impl Drop for WenKaiFontPack {
    fn drop(&mut self) {
        if !self.gdi_handle.0.is_null() {
            unsafe {
                let _ = RemoveFontMemResourceEx(self.gdi_handle);
            }
            self.gdi_handle = HANDLE(std::ptr::null_mut());
        }
    }
}
