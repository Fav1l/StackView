//! Native Win32 controls: EDIT with IME + BS_OWNERDRAW buttons (custom look, native UIA/Tab/Space).

use std::ffi::c_void;
use windows::Win32::Foundation::{COLORREF, HINSTANCE, HWND, LPARAM, RECT, WPARAM};
use windows::Win32::Graphics::Gdi::*;
use windows::Win32::UI::Controls::*;
use windows::Win32::UI::HiDpi::GetDpiForWindow;
use windows::Win32::UI::WindowsAndMessaging::*;
use windows::core::{PCWSTR, w};

#[allow(dead_code)]
pub fn scale_x(hwnd: HWND, dip: i32) -> i32 {
    let dpi = unsafe { GetDpiForWindow(hwnd) }.max(96) as f32;
    ((dip as f32) * dpi / 96.0).round() as i32
}

fn wide(s: &str) -> Vec<u16> {
    s.encode_utf16().chain(std::iter::once(0)).collect()
}

pub fn create_edit(parent: HWND, instance: HINSTANCE, id: u16, multiline: bool) -> HWND {
    let mut style = WS_CHILD.0 | WS_TABSTOP.0 | WS_BORDER.0 | ES_LEFT as u32;
    if multiline {
        style |= ES_MULTILINE as u32 | ES_AUTOVSCROLL as u32 | WS_VSCROLL.0;
    } else {
        style |= 128u32;
    }
    unsafe {
        CreateWindowExW(
            WINDOW_EX_STYLE(0),
            w!("EDIT"),
            w!(""),
            WINDOW_STYLE(style),
            20,
            20,
            240,
            34,
            Some(parent),
            Some(HMENU(id as usize as *mut c_void)),
            Some(instance),
            None,
        )
        .unwrap_or_default()
    }
}

pub fn set_cue_banner(hwnd: HWND, cue: &str) {
    if hwnd.0.is_null() {
        return;
    }
    let wide = wide(cue);
    unsafe {
        SendMessageW(
            hwnd,
            EM_SETCUEBANNER,
            Some(WPARAM(1)),
            Some(LPARAM(wide.as_ptr() as isize)),
        );
    }
}

pub fn set_hwnd_font(hwnd: HWND, font: HFONT) {
    if hwnd.0.is_null() || font.0.is_null() {
        return;
    }
    unsafe {
        SendMessageW(
            hwnd,
            WM_SETFONT,
            Some(WPARAM(font.0 as usize)),
            Some(LPARAM(1)),
        );
    }
}

pub fn create_ui_font(dpi: u32, pt_dip: i32) -> HFONT {
    let px = -((pt_dip * dpi as i32) / 72).max(12);
    unsafe {
        CreateFontW(
            px,
            0,
            0,
            0,
            400,
            0,
            0,
            0,
            DEFAULT_CHARSET,
            OUT_DEFAULT_PRECIS,
            CLIP_DEFAULT_PRECIS,
            CLEARTYPE_QUALITY,
            (DEFAULT_PITCH.0 as u32) | (FF_DONTCARE.0 as u32),
            w!("Microsoft YaHei UI"),
        )
    }
}

pub fn get_text(hwnd: HWND) -> String {
    if hwnd.0.is_null() {
        return String::new();
    }
    unsafe {
        let len = GetWindowTextLengthW(hwnd);
        if len <= 0 {
            return String::new();
        }
        let mut buf = vec![0u16; (len + 1) as usize];
        let copied = GetWindowTextW(hwnd, &mut buf);
        String::from_utf16_lossy(&buf[..copied.max(0) as usize])
    }
}

pub fn set_text(hwnd: HWND, text: &str) {
    if hwnd.0.is_null() {
        return;
    }
    let wide = wide(text);
    unsafe {
        SetWindowTextW(hwnd, PCWSTR(wide.as_ptr())).ok();
    }
}

pub fn set_pos(hwnd: HWND, x: i32, y: i32, w: i32, h: i32, visible: bool) {
    if hwnd.0.is_null() {
        return;
    }
    unsafe {
        let flags = SWP_NOZORDER | SWP_NOACTIVATE;
        SetWindowPos(hwnd, None, x, y, w, h, flags).ok();
        let _ = ShowWindow(hwnd, if visible { SW_SHOW } else { SW_HIDE });
    }
}

pub fn create_owner_button(
    parent: HWND,
    instance: HINSTANCE,
    id: u16,
    text: &str,
    font: HFONT,
) -> HWND {
    let hwnd = unsafe {
        CreateWindowExW(
            WINDOW_EX_STYLE(0),
            w!("BUTTON"),
            PCWSTR(wide(text).as_ptr()),
            WINDOW_STYLE(WS_CHILD.0 | WS_TABSTOP.0 | (BS_OWNERDRAW as u32)),
            10,
            10,
            120,
            36,
            Some(parent),
            Some(HMENU(id as usize as *mut c_void)),
            Some(instance),
            None,
        )
        .unwrap_or_default()
    };
    set_hwnd_font(hwnd, font);
    hwnd
}

pub fn draw_owner_button(dis: &DRAWITEMSTRUCT, accent: bool) {
    unsafe {
        let hdc = dis.hDC;
        let rc = dis.rcItem;
        let _w = rc.right - rc.left;
        let h = rc.bottom - rc.top;
        let bg = colorref(0xB54725);
        let bg_idle = colorref(0xEFEEEA);
        let border = colorref(if accent { 0xB54725 } else { 0xD8D6D0 });
        let pressed = (dis.itemState.0 & ODS_SELECTED.0) != 0;
        let bg_use = if pressed {
            colorref(if accent { 0x9B3D1E } else { 0xE2E1DC })
        } else if accent {
            bg
        } else {
            bg_idle
        };

        let brush = CreateSolidBrush(bg_use);
        let pen = CreatePen(PS_SOLID, 1, border);
        let old_brush = SelectObject(hdc, HGDIOBJ(brush.0));
        let old_pen = SelectObject(hdc, HGDIOBJ(pen.0));
        let _ = RoundRect(hdc, rc.left, rc.top, rc.right, rc.bottom, h / 2, h / 2);
        SelectObject(hdc, old_pen);
        SelectObject(hdc, old_brush);
        let _ = DeleteObject(HGDIOBJ(pen.0));
        let _ = DeleteObject(HGDIOBJ(brush.0));

        let mut label = vec![0u16; 128];
        let n = GetWindowTextW(dis.hwndItem, &mut label);
        let len = n.max(0) as usize;
        SetBkMode(hdc, TRANSPARENT);
        SetTextColor(hdc, colorref(if accent { 0xFFFFFF } else { 0x2B2A28 }));
        let mut text_rc = RECT {
            left: rc.left,
            top: rc.top,
            right: rc.right,
            bottom: rc.bottom,
        };
        let mut slice: Vec<u16> = label[..len].to_vec();
        DrawTextW(
            hdc,
            &mut slice,
            &mut text_rc,
            DT_CENTER | DT_VCENTER | DT_SINGLELINE | DT_NOPREFIX,
        );

        if (dis.itemState.0 & ODS_FOCUS.0) != 0 {
            let focus_rc = RECT {
                left: rc.left + 3,
                top: rc.top + 3,
                right: rc.right - 3,
                bottom: rc.bottom - 3,
            };
            let _ = DrawFocusRect(hdc, &focus_rc);
        }
    }
}

fn colorref(rgb: u32) -> COLORREF {
    COLORREF(((rgb & 0xFF) << 16) | (rgb & 0xFF00) | ((rgb >> 16) & 0xFF))
}
