#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod paint;

use std::ffi::c_void;

use windows::core::{w, PCWSTR};
use windows::Win32::Foundation::{HINSTANCE, HWND, LPARAM, LRESULT, RECT, WPARAM};
use windows::Win32::Graphics::Direct2D::Common::{
    D2D1_ALPHA_MODE_PREMULTIPLIED, D2D1_PIXEL_FORMAT, D2D_SIZE_U,
};
use windows::Win32::Graphics::Direct2D::{
    D2D1CreateFactory, ID2D1Factory, ID2D1HwndRenderTarget,
    D2D1_FACTORY_TYPE_SINGLE_THREADED, D2D1_FEATURE_LEVEL_DEFAULT,
    D2D1_HWND_RENDER_TARGET_PROPERTIES, D2D1_PRESENT_OPTIONS_NONE,
    D2D1_RENDER_TARGET_PROPERTIES, D2D1_RENDER_TARGET_TYPE_DEFAULT, D2D1_RENDER_TARGET_USAGE_NONE,
};
use windows::Win32::Graphics::DirectWrite::{
    DWriteCreateFactory, IDWriteFactory, DWRITE_FACTORY_TYPE_SHARED,
};
use windows::Win32::Graphics::Dxgi::Common::DXGI_FORMAT_B8G8R8A8_UNORM;
use windows::Win32::Graphics::Gdi::{
    BeginPaint, EndPaint, InvalidateRect, UpdateWindow, PAINTSTRUCT,
};
use windows::Win32::System::Com::{CoInitializeEx, COINIT_APARTMENTTHREADED};
use windows::Win32::System::LibraryLoader::GetModuleHandleW;
use windows::Win32::UI::HiDpi::{
    GetDpiForWindow, SetProcessDpiAwarenessContext,
    DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2,
};
use windows::Win32::UI::WindowsAndMessaging::{
    CreateWindowExW, DefWindowProcW, DispatchMessageW, GetMessageW, GetSystemMetrics,
    LoadCursorW, PostQuitMessage, RegisterClassExW, ShowWindow, TranslateMessage,
    CREATESTRUCTW, GWLP_USERDATA, IDC_ARROW, MSG, SM_CXSCREEN, SM_CYSCREEN, SW_SHOW,
    SWP_NOACTIVATE, SWP_NOZORDER, SetWindowPos, WINDOW_EX_STYLE, WM_DPICHANGED, WM_DESTROY,
    WM_ERASEBKGND, WM_KEYDOWN, WM_LBUTTONDOWN, WM_MOUSEWHEEL, WM_NCCREATE, WM_PAINT,
    WM_SIZE, WNDCLASSEXW, WS_OVERLAPPEDWINDOW,
};

const WINDOW_CLASS: PCWSTR = w!("StackViewMainWindow");

struct AppState {
    factory: ID2D1Factory,
    _dwrite: IDWriteFactory,
    fonts: paint::Fonts,
    prototype: paint::PrototypeState,
    target: Option<ID2D1HwndRenderTarget>,
    dpi: f32,
}

impl AppState {
    fn new() -> windows::core::Result<Self> {
        let factory: ID2D1Factory = unsafe {
            D2D1CreateFactory(D2D1_FACTORY_TYPE_SINGLE_THREADED, None)?
        };
        let dwrite: IDWriteFactory = unsafe { DWriteCreateFactory(DWRITE_FACTORY_TYPE_SHARED)? };
        let fonts = paint::Fonts::new(&dwrite)?;
        Ok(Self {
            factory,
            _dwrite: dwrite,
            fonts,
            prototype: paint::PrototypeState {
                screen: paint::Screen::Library,
                selected_book: 0,
                reader_chapter: 1,
                reader_chrome: false,
                reader_toc: false,
                reader_night: false,
                reader_brightness: 0,
                reader_font: 0,
            },
            target: None,
            dpi: 96.0,
        })
    }

    fn ensure_target(&mut self, hwnd: HWND) -> windows::core::Result<()> {
        let (width, height) = client_size(hwnd)?;
        if width <= 0 || height <= 0 {
            return Ok(());
        }
        let dpi = unsafe { GetDpiForWindow(hwnd) }.max(96) as f32;
        if let Some(target) = &self.target {
            if (dpi - self.dpi).abs() > 0.5 {
                unsafe { target.SetDpi(dpi, dpi) };
                self.dpi = dpi;
            }
            let _ = unsafe { target.Resize(&D2D_SIZE_U { width: width as u32, height: height as u32 }) };
            return Ok(());
        }
        let properties = D2D1_RENDER_TARGET_PROPERTIES {
            r#type: D2D1_RENDER_TARGET_TYPE_DEFAULT,
            pixelFormat: D2D1_PIXEL_FORMAT {
                alphaMode: D2D1_ALPHA_MODE_PREMULTIPLIED,
                format: DXGI_FORMAT_B8G8R8A8_UNORM,
            },
            dpiX: dpi,
            dpiY: dpi,
            usage: D2D1_RENDER_TARGET_USAGE_NONE,
            minLevel: D2D1_FEATURE_LEVEL_DEFAULT,
        };
        let hwnd_properties = D2D1_HWND_RENDER_TARGET_PROPERTIES {
            hwnd,
            pixelSize: D2D_SIZE_U { width: width as u32, height: height as u32 },
            presentOptions: D2D1_PRESENT_OPTIONS_NONE,
        };
        let target = unsafe {
            self.factory
                .CreateHwndRenderTarget(&properties, &hwnd_properties)?
        };
        self.target = Some(target);
        self.dpi = dpi;
        Ok(())
    }

    fn paint(&mut self, hwnd: HWND) -> windows::core::Result<()> {
        self.ensure_target(hwnd)?;
        if let Some(target) = &self.target {
            let (pixel_width, pixel_height) = client_size(hwnd)?;
            if pixel_width <= 0 || pixel_height <= 0 {
                return Ok(());
            }
            let dpi = unsafe { GetDpiForWindow(hwnd) }.max(96) as f32;
            let width_dip = pixel_width as f32 * 96.0 / dpi;
            let height_dip = pixel_height as f32 * 96.0 / dpi;
            paint::draw(target, &self.fonts, &self.prototype, width_dip, height_dip)?;
        }
        Ok(())
    }

    fn on_size(&mut self, hwnd: HWND) {
        if self.target.is_some() {
            if let Err(error) = self.ensure_target(hwnd) {
                eprintln!("StackView resize failed: {error:?}");
            }
        }
        unsafe {
            let _ = InvalidateRect(Some(hwnd), None, false);
        }
    }

    fn on_dpi_changed(&mut self, hwnd: HWND) {
        if let Err(error) = self.ensure_target(hwnd) {
            eprintln!("StackView DPI change failed: {error:?}");
        }
        unsafe {
            let _ = InvalidateRect(Some(hwnd), None, false);
        }
    }
}

fn client_size(hwnd: HWND) -> windows::core::Result<(i32, i32)> {
    let mut rect = RECT::default();
    unsafe { windows::Win32::UI::WindowsAndMessaging::GetClientRect(hwnd, &mut rect)? };
    Ok((rect.right - rect.left, rect.bottom - rect.top))
}

unsafe extern "system" fn wnd_proc(
    hwnd: HWND,
    message: u32,
    wparam: WPARAM,
    lparam: LPARAM,
) -> LRESULT {
    if message == WM_NCCREATE {
        let create = unsafe { &*(lparam.0 as *const CREATESTRUCTW) };
        unsafe {
            windows::Win32::UI::WindowsAndMessaging::SetWindowLongPtrW(
                hwnd,
                GWLP_USERDATA,
                create.lpCreateParams as isize,
            );
        }
    }

    let state = unsafe {
        windows::Win32::UI::WindowsAndMessaging::GetWindowLongPtrW(hwnd, GWLP_USERDATA)
            as *mut AppState
    };

    match message {
        WM_ERASEBKGND => return LRESULT(1),
        WM_PAINT => {
            let mut paint = PAINTSTRUCT::default();
            let _ = unsafe { BeginPaint(hwnd, &mut paint) };
            if !state.is_null() {
                let result = unsafe { (&mut *state).paint(hwnd) };
                if let Err(error) = result {
                    eprintln!("StackView paint failed: {error:?}");
                }
            }
            let _ = unsafe { EndPaint(hwnd, &paint) };
            return LRESULT(0);
        }
        WM_SIZE => {
            if !state.is_null() {
                unsafe { (&mut *state).on_size(hwnd) };
            }
            return LRESULT(0);
        }
        WM_DPICHANGED => {
            if !state.is_null() {
                unsafe { (&mut *state).on_dpi_changed(hwnd) };
            }
            return LRESULT(0);
        }
        WM_LBUTTONDOWN => {
            if !state.is_null() {
                unsafe {
                    let state = &mut *state;
                    let (cw, ch) = client_size(hwnd).unwrap_or((0, 0));
                    let dpi = GetDpiForWindow(hwnd).max(96) as f32;
                    let x = (lparam.0 & 0xFFFF) as f32 * 96.0 / dpi;
                    let y = ((lparam.0 >> 16) & 0xFFFF) as f32 * 96.0 / dpi;
                    let w = cw as f32 * 96.0 / dpi;
                    let h = ch as f32 * 96.0 / dpi;
                    let mut changed = false;
                    if state.prototype.screen == paint::Screen::Library {
                        if let Some(hit) = paint::hit_library(x, y, w, h) {
                            let book = match hit {
                                paint::LibraryHit::Continue => 0,
                                paint::LibraryHit::Book(index) => index,
                            };
                            state.prototype.screen = paint::Screen::Reader;
                            state.prototype.selected_book = book;
                            // 灯下客 keeps its stored chapter-2 progress; other books open at chapter 1.
                            state.prototype.reader_chapter = if book == 0 { 1 } else { 0 };
                            state.prototype.reader_chrome = false;
                            state.prototype.reader_toc = false;
                            changed = true;
                        }
                    } else if let Some(action) = paint::hit_reader(x, y, w, h, &state.prototype) {
                        paint::apply_reader_action(&mut state.prototype, action);
                        changed = true;
                    }
                    if changed {
                        let _ = InvalidateRect(Some(hwnd), None, false);
                    }
                }
            }
            return LRESULT(0);
        }
        WM_MOUSEWHEEL => {
            if !state.is_null() {
                unsafe {
                    let state = &mut *state;
                    if state.prototype.screen == paint::Screen::Reader {
                        let delta = ((wparam.0 >> 16) & 0xFFFF) as u16 as i16;
                        if delta != 0 {
                            let action = if delta < 0 {
                                paint::ReaderAction::NextPage
                            } else {
                                paint::ReaderAction::PrevPage
                            };
                            paint::apply_reader_action(&mut state.prototype, action);
                            let _ = InvalidateRect(Some(hwnd), None, false);
                        }
                    }
                }
            }
            return LRESULT(0);
        }
        WM_KEYDOWN => {
            if !state.is_null() {
                unsafe {
                    let state = &mut *state;
                    let mut handled = true;
                    if state.prototype.screen == paint::Screen::Reader {
                        let action = match wparam.0 as u32 {
                            0x25 | 0x26 | 0x21 => Some(paint::ReaderAction::PrevPage),
                            0x27 | 0x28 | 0x22 | 0x20 => Some(paint::ReaderAction::NextPage),
                            0x1B => Some(if state.prototype.reader_chrome {
                                if state.prototype.reader_toc {
                                    paint::ReaderAction::ToggleToc
                                } else {
                                    paint::ReaderAction::ToggleChrome
                                }
                            } else {
                                paint::ReaderAction::Back
                            }),
                            0x54 => Some(paint::ReaderAction::ToggleChrome), // T
                            0x4E => Some(paint::ReaderAction::ToggleNight), // N
                            0x42 => Some(paint::ReaderAction::CycleBrightness), // B
                            0x46 => Some(paint::ReaderAction::CycleFont), // F
                            _ => None,
                        };
                        if let Some(action) = action {
                            paint::apply_reader_action(&mut state.prototype, action);
                        } else {
                            handled = false;
                        }
                    } else if wparam.0 as u32 == 0x0D {
                        // Enter opens the continue-reading card on the library.
                        state.prototype.screen = paint::Screen::Reader;
                        state.prototype.selected_book = 0;
                        state.prototype.reader_chapter = 1;
                        state.prototype.reader_chrome = false;
                        state.prototype.reader_toc = false;
                    } else {
                        handled = false;
                    }
                    if handled {
                        let _ = InvalidateRect(Some(hwnd), None, false);
                        return LRESULT(0);
                    }
                }
            }
            return unsafe { DefWindowProcW(hwnd, message, wparam, lparam) };
        }
        WM_DESTROY => {
            unsafe { PostQuitMessage(0) };
            return LRESULT(0);
        }
        _ => {}
    }

    unsafe { DefWindowProcW(hwnd, message, wparam, lparam) }
}

fn main() -> Result<(), Box<dyn std::error::Error>> {
    let _ = stackview_core::APP_ID;
    unsafe {
        let _ = SetProcessDpiAwarenessContext(DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2);
        let _ = CoInitializeEx(None, COINIT_APARTMENTTHREADED);

        let module = GetModuleHandleW(None)?;
        let instance = HINSTANCE(module.0);

        let class = WNDCLASSEXW {
            cbSize: std::mem::size_of::<WNDCLASSEXW>() as u32,
            lpfnWndProc: Some(wnd_proc),
            hInstance: instance,
            hCursor: LoadCursorW(None, IDC_ARROW)?,
            lpszClassName: WINDOW_CLASS,
            ..Default::default()
        };
        if RegisterClassExW(&class) == 0 {
            return Err("RegisterClassExW failed".into());
        }

        let state = Box::into_raw(Box::new(AppState::new()?));
        let hwnd = CreateWindowExW(
            WINDOW_EX_STYLE(0),
            WINDOW_CLASS,
            w!("栈View StackView"),
            WS_OVERLAPPEDWINDOW,
            100,
            80,
            1200,
            800,
            None,
            None,
            Some(instance),
            Some(state as *const c_void),
        )?;

        // Create first, then size in real pixels for the monitor's DPI.  This
        // avoids relying on GetDpiForSystem(), which is unreliable for a
        // per-monitor-v2 process and previously left the 1200-DIP layout
        // clipped on a 150% display.
        let dpi_scale = (GetDpiForWindow(hwnd).max(96) as f32) / 96.0;
        let screen_w = GetSystemMetrics(SM_CXSCREEN);
        let screen_h = GetSystemMetrics(SM_CYSCREEN);
        let width = ((1200.0 * dpi_scale) as i32).min((screen_w - 80).max(1000));
        let height = ((800.0 * dpi_scale) as i32).min((screen_h - 100).max(700));
        let x = ((screen_w - width) / 2).max(20);
        let y = ((screen_h - height) / 2).max(20);
        SetWindowPos(
            hwnd,
            None,
            x,
            y,
            width,
            height,
            SWP_NOZORDER | SWP_NOACTIVATE,
        )?;

        let _ = ShowWindow(hwnd, SW_SHOW);
        let _ = UpdateWindow(hwnd);
        let _ = InvalidateRect(Some(hwnd), None, true);

        let mut message = MSG::default();
        loop {
            let result = GetMessageW(&mut message, None, 0, 0);
            if result.0 <= 0 {
                break;
            }
            let _ = TranslateMessage(&message);
            DispatchMessageW(&message);
        }
    }
    Ok(())
}
