//! Minimal UI Automation provider bridge (Gate W0-1).
//!
//! The window is fully self-drawn (Win32 + D2D), so UIA previously saw an empty
//! tree. This module exposes:
//!   * a server-side root provider (Window control type, name "StackView") that
//!     chains to the host hwnd provider so native EDIT/BUTTON children keep
//!     working, and
//!   * one live Text child whose Name mirrors the current screen summary (shelf
//!     counts / reader position), updated by the app on state change.
//!
//! Verification: tools/uia_probe.exe <hwnd> must report the root Window node plus
//! a non-empty Text child instead of an empty tree.
use std::sync::Mutex;
use windows::Win32::Foundation::{HWND, LPARAM, LRESULT, WPARAM};
use windows::Win32::System::Com::SAFEARRAY;
use windows::Win32::System::Variant::{VARIANT, VARIANT_0_0, VARIANT_0_0_0, VT_BSTR, VT_I4};
use windows::Win32::UI::Accessibility::{
    self as uia, IRawElementProviderFragment, IRawElementProviderFragment_Impl,
    IRawElementProviderFragmentRoot, IRawElementProviderFragmentRoot_Impl,
    IRawElementProviderSimple, IRawElementProviderSimple_Impl, NavigateDirection,
    NavigateDirection_FirstChild, NavigateDirection_LastChild, NavigateDirection_Parent,
    ProviderOptions, ProviderOptions_ServerSideProvider, UIA_ControlTypePropertyId,
    UIA_IsContentElementPropertyId, UIA_NamePropertyId, UIA_ProviderDescriptionPropertyId,
    UIA_TextControlTypeId, UIA_WindowControlTypeId, UiaHostProviderFromHwnd,
    UiaReturnRawElementProvider,
};
use windows::Win32::UI::WindowsAndMessaging::GetWindowRect;
use windows::core::{BSTR, IUnknown, implement};
use windows_core as wcore;

/// Shared snapshot the App updates so UIA reads live state without borrowing App.
pub struct UiaSnapshot {
    pub root_name: String,
    pub screen_summary: String,
}

static SNAP: Mutex<UiaSnapshot> = Mutex::new(UiaSnapshot {
    root_name: String::new(),
    screen_summary: String::new(),
});

static HOST_HWND: Mutex<Option<isize>> = Mutex::new(None);

pub fn set_host_hwnd(v: isize) {
    *HOST_HWND.lock().unwrap_or_else(|e| e.into_inner()) = Some(v);
}

pub fn set_snapshot(root_name: &str, screen_summary: &str) {
    let mut g = SNAP.lock().unwrap_or_else(|e| e.into_inner());
    g.root_name = root_name.to_string();
    g.screen_summary = screen_summary.to_string();
}

fn variant_bstr(v: &str) -> VARIANT {
    let mut out = VARIANT::default();
    out.Anonymous.Anonymous = core::mem::ManuallyDrop::new(VARIANT_0_0 {
        vt: VT_BSTR,
        wReserved1: 0,
        wReserved2: 0,
        wReserved3: 0,
        Anonymous: VARIANT_0_0_0 {
            bstrVal: core::mem::ManuallyDrop::new(BSTR::from(v)),
        },
    });
    out
}

fn variant_i4(v: i32) -> VARIANT {
    let mut out = VARIANT::default();
    out.Anonymous.Anonymous = core::mem::ManuallyDrop::new(VARIANT_0_0 {
        vt: VT_I4,
        wReserved1: 0,
        wReserved2: 0,
        wReserved3: 0,
        Anonymous: VARIANT_0_0_0 { lVal: v },
    });
    out
}

#[implement(
    IRawElementProviderSimple,
    IRawElementProviderFragment,
    IRawElementProviderFragmentRoot
)]
struct RootProvider {}

impl IRawElementProviderSimple_Impl for RootProvider_Impl {
    fn ProviderOptions(&self) -> wcore::Result<ProviderOptions> {
        Ok(ProviderOptions_ServerSideProvider)
    }

    fn GetPatternProvider(&self, _patternid: uia::UIA_PATTERN_ID) -> wcore::Result<IUnknown> {
        Err(windows::core::Error::empty())
    }

    fn GetPropertyValue(&self, propertyid: uia::UIA_PROPERTY_ID) -> wcore::Result<VARIANT> {
        let g = SNAP.lock().unwrap_or_else(|e| e.into_inner());
        if propertyid == UIA_NamePropertyId {
            Ok(variant_bstr(&g.root_name))
        } else if propertyid == UIA_ControlTypePropertyId {
            Ok(variant_i4(UIA_WindowControlTypeId.0))
        } else if propertyid == UIA_ProviderDescriptionPropertyId {
            Ok(variant_bstr("StackView self-drawn UIA provider"))
        } else {
            Err(windows::core::Error::empty())
        }
    }

    fn HostRawElementProvider(&self) -> wcore::Result<IRawElementProviderSimple> {
        // Chain to the hwnd host provider so native EDIT/BUTTON children stay visible.
        let v = HOST_HWND
            .lock()
            .unwrap_or_else(|e| e.into_inner())
            .unwrap_or_default();
        let hwnd = HWND(v as *mut core::ffi::c_void);
        unsafe { UiaHostProviderFromHwnd(hwnd) }
    }
}

impl IRawElementProviderFragment_Impl for RootProvider_Impl {
    fn Navigate(&self, direction: NavigateDirection) -> wcore::Result<IRawElementProviderFragment> {
        if direction == NavigateDirection_FirstChild || direction == NavigateDirection_LastChild {
            let child: IRawElementProviderFragment = ScreenTextProvider {}.into();
            Ok(child)
        } else {
            Err(windows::core::Error::empty())
        }
    }

    fn GetRuntimeId(&self) -> wcore::Result<*mut SAFEARRAY> {
        Err(windows::core::Error::empty())
    }

    fn BoundingRectangle(&self) -> wcore::Result<uia::UiaRect> {
        Err(windows::core::Error::empty())
    }

    fn GetEmbeddedFragmentRoots(&self) -> wcore::Result<*mut SAFEARRAY> {
        Err(windows::core::Error::empty())
    }

    fn SetFocus(&self) -> wcore::Result<()> {
        Ok(())
    }

    fn FragmentRoot(&self) -> wcore::Result<IRawElementProviderFragmentRoot> {
        let r: IRawElementProviderFragmentRoot = RootProvider {}.into();
        Ok(r)
    }
}

// FragmentRoot requires ElementProviderFromPoint + GetFocus.
impl IRawElementProviderFragmentRoot_Impl for RootProvider_Impl {
    fn ElementProviderFromPoint(
        &self,
        _x: f64,
        _y: f64,
    ) -> wcore::Result<IRawElementProviderFragment> {
        let child: IRawElementProviderFragment = ScreenTextProvider {}.into();
        Ok(child)
    }

    fn GetFocus(&self) -> wcore::Result<IRawElementProviderFragment> {
        Err(windows::core::Error::empty())
    }
}

#[implement(IRawElementProviderSimple, IRawElementProviderFragment)]
struct ScreenTextProvider {}

impl IRawElementProviderSimple_Impl for ScreenTextProvider_Impl {
    fn ProviderOptions(&self) -> wcore::Result<ProviderOptions> {
        Ok(ProviderOptions_ServerSideProvider)
    }

    fn GetPatternProvider(&self, _patternid: uia::UIA_PATTERN_ID) -> wcore::Result<IUnknown> {
        Err(windows::core::Error::empty())
    }

    fn GetPropertyValue(&self, propertyid: uia::UIA_PROPERTY_ID) -> wcore::Result<VARIANT> {
        let g = SNAP.lock().unwrap_or_else(|e| e.into_inner());
        if propertyid == UIA_NamePropertyId {
            Ok(variant_bstr(&g.screen_summary))
        } else if propertyid == UIA_ControlTypePropertyId {
            Ok(variant_i4(UIA_TextControlTypeId.0))
        } else if propertyid == UIA_IsContentElementPropertyId {
            Ok(variant_i4(1))
        } else {
            Err(windows::core::Error::empty())
        }
    }

    fn HostRawElementProvider(&self) -> wcore::Result<IRawElementProviderSimple> {
        Err(windows::core::Error::empty())
    }
}

impl IRawElementProviderFragment_Impl for ScreenTextProvider_Impl {
    fn Navigate(&self, direction: NavigateDirection) -> wcore::Result<IRawElementProviderFragment> {
        if direction == NavigateDirection_Parent {
            let root: IRawElementProviderFragment = RootProvider {}.into();
            Ok(root)
        } else {
            Err(windows::core::Error::empty())
        }
    }

    fn GetRuntimeId(&self) -> wcore::Result<*mut SAFEARRAY> {
        Err(windows::core::Error::empty())
    }

    fn BoundingRectangle(&self) -> wcore::Result<uia::UiaRect> {
        // Full client area of the host window; keeps probe assertions simple.
        let hwnd = HOST_HWND
            .lock()
            .unwrap_or_else(|e| e.into_inner())
            .unwrap_or_default();
        let hwnd = HWND(hwnd as *mut core::ffi::c_void);
        let mut rc = windows::Win32::Foundation::RECT::default();
        unsafe {
            let _ = GetWindowRect(hwnd, &mut rc);
        }
        Ok(uia::UiaRect {
            left: rc.left as f64,
            top: rc.top as f64,
            width: (rc.right - rc.left) as f64,
            height: (rc.bottom - rc.top) as f64,
        })
    }

    fn GetEmbeddedFragmentRoots(&self) -> wcore::Result<*mut SAFEARRAY> {
        Err(windows::core::Error::empty())
    }

    fn SetFocus(&self) -> wcore::Result<()> {
        Ok(())
    }

    fn FragmentRoot(&self) -> wcore::Result<IRawElementProviderFragmentRoot> {
        let root: IRawElementProviderFragmentRoot = RootProvider {}.into();
        Ok(root)
    }
}

/// Call from the window proc on WM_GETOBJECT. Returns Some(lresult) when handled.
pub unsafe fn handle_wm_getobject(hwnd: HWND, wparam: WPARAM, lparam: LPARAM) -> Option<LRESULT> {
    let _ = (wparam, lparam);
    set_host_hwnd(hwnd.0 as isize);
    let root: IRawElementProviderSimple = RootProvider {}.into();
    Some(unsafe { UiaReturnRawElementProvider(hwnd, wparam, lparam, &root) })
}
