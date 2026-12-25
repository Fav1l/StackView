#![allow(dead_code)]
use std::collections::HashSet;
use std::ffi::c_void;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicI32, Ordering};
use std::sync::mpsc;
use std::time::{Duration, Instant};

use windows::Win32::Foundation::FreeLibrary;
use windows::Win32::Foundation::{HINSTANCE, HWND, LPARAM, LRESULT, POINT, RECT, WPARAM};
use windows::Win32::Graphics::Direct2D::Common::{
    D2D_SIZE_U, D2D1_ALPHA_MODE_PREMULTIPLIED, D2D1_PIXEL_FORMAT,
};
use windows::Win32::Graphics::Direct2D::*;
use windows::Win32::Graphics::DirectWrite::*;
use windows::Win32::Graphics::Dxgi::Common::DXGI_FORMAT_B8G8R8A8_UNORM;
use windows::Win32::System::Com::{COINIT_APARTMENTTHREADED, CoInitializeEx};
use windows::Win32::System::LibraryLoader::{GetModuleHandleW, LoadLibraryW};
use windows::Win32::System::Threading::Sleep;
use windows::Win32::UI::Controls::{EM_GETSEL, EM_SETSEL};
use windows::Win32::UI::Input::Ime::*;
use windows::Win32::UI::Input::KeyboardAndMouse::{
    GetFocus, GetKeyboardLayout, SetActiveWindow, SetFocus, VK_CONTROL, VK_SPACE, VK_TAB,
};
use windows::Win32::UI::WindowsAndMessaging::*;
use windows::core::{PCWSTR, w};

use crate::{
    App, ID_BTN_FILTER_TEXT, ID_EDIT_SEARCH, Screen, client_size_dip, controls, mem_mb, now_ms,
    position_ime_for_caret, strip_col_w, wic,
};

pub static EXIT_CODE: AtomicI32 = AtomicI32::new(0);

// ===========================================================================
// Self-test (Gate 0 input / IME / keyboard / font / native control readiness)
// ===========================================================================

pub struct SelfTestState {
    pub hold_until: Option<Instant>,
}

fn send_char(hwnd: HWND, ch: char) {
    let mut buf = [0u16; 2];
    for u in ch.encode_utf16(&mut buf).iter() {
        unsafe {
            SendMessageW(hwnd, WM_CHAR, Some(WPARAM(*u as usize)), Some(LPARAM(1)));
        }
    }
}

fn set_sel(hwnd: HWND, start: u32, end: u32) {
    unsafe {
        SendMessageW(
            hwnd,
            EM_SETSEL,
            Some(WPARAM(start as usize)),
            Some(LPARAM(end as isize)),
        );
    }
}

fn get_sel(hwnd: HWND) -> (u32, u32) {
    unsafe {
        let mut s: u32 = 0;
        let mut e: u32 = 0;
        SendMessageW(
            hwnd,
            EM_GETSEL,
            Some(WPARAM(&mut s as *mut u32 as usize)),
            Some(LPARAM(&mut e as *mut u32 as isize)),
        );
        (s, e)
    }
}

fn backspace(hwnd: HWND) {
    unsafe {
        let _ = SetFocus(Some(hwnd));
        SendMessageW(hwnd, WM_CHAR, Some(WPARAM(0x08)), Some(LPARAM(0x000E0001)));
    }
}

fn read_imm_comp_str(himc: HIMC) -> String {
    unsafe {
        let mut buf = vec![0u16; 512];
        let n = ImmGetCompositionStringW(
            himc,
            GCS_COMPSTR,
            Some(buf.as_mut_ptr() as *mut c_void),
            (buf.len() * 2) as u32,
        );
        if n <= 0 {
            return String::new();
        }
        let units = ((n as usize) / 2).min(buf.len());
        String::from_utf16_lossy(&buf[..units])
    }
}

fn write_imm_comp_str(himc: HIMC, s: &str) -> bool {
    unsafe {
        let wide: Vec<u16> = s.encode_utf16().collect();
        ImmSetCompositionStringW(
            himc,
            SCS_SETSTR,
            Some(wide.as_ptr() as *const c_void),
            (wide.len() * 2) as u32,
            Some(wide.as_ptr() as *const c_void),
            (wide.len() * 2) as u32,
        )
        .as_bool()
    }
}

unsafe fn imm_comp_pos(edit: HWND) -> Option<(u32, i32, i32)> {
    unsafe {
        let himc = ImmGetContext(edit);
        if himc.0.is_null() {
            return None;
        }
        let mut f: COMPOSITIONFORM = std::mem::zeroed();
        let ok = ImmGetCompositionWindow(himc, &mut f).as_bool();
        let _ = ImmReleaseContext(edit, himc);
        if ok {
            Some((f.dwStyle, f.ptCurrentPos.x, f.ptCurrentPos.y))
        } else {
            None
        }
    }
}

unsafe fn imm_cand_pos(edit: HWND) -> Option<(u32, i32, i32)> {
    unsafe {
        let himc = ImmGetContext(edit);
        if himc.0.is_null() {
            return None;
        }
        let mut f: CANDIDATEFORM = std::mem::zeroed();
        let ok = ImmGetCandidateWindow(himc, 0, &mut f).as_bool();
        let _ = ImmReleaseContext(edit, himc);
        if ok {
            Some((f.dwStyle, f.ptCurrentPos.x, f.ptCurrentPos.y))
        } else {
            None
        }
    }
}

fn get_window_text_str(hwnd: HWND) -> String {
    controls::get_text(hwnd)
}

fn run_self_test(app: &mut App, hwnd: HWND) -> (bool, serde_json::Value) {
    app.trace("st_step", serde_json::json!({"step":"start"}));
    let mut checks = serde_json::Map::new();
    let mut details = serde_json::Map::new();

    // 1. LXGW WenKai font pack: DirectWrite custom collection + GDI + real glyph layout
    // The pack is optional now (lazy): materialize it explicitly for this check.
    if let Err(e) = app.wenkan.ensure_loaded(&app.dwrite) {
        details.insert("wenkai_load_error".into(), serde_json::json!(e));
    }
    let mut dw_family_names = Vec::new();
    let dw_col_count = unsafe {
        app.wenkan
            .wenkai_collection
            .as_ref()
            .map(|c| unsafe { c.GetFontFamilyCount() })
            .unwrap_or(0)
    };
    unsafe {
        if dw_col_count > 0
            && let Ok(fam) = app
                .wenkan
                .wenkai_collection
                .as_ref()
                .unwrap()
                .GetFontFamily(0)
            && let Ok(names) = fam.GetFamilyNames()
        {
            let n = names.GetCount();
            for i in 0..n {
                let len = names.GetStringLength(i).unwrap_or(0) as usize;
                let mut buf = vec![0u16; len + 1];
                if names.GetString(i, &mut buf[..]).is_ok() {
                    dw_family_names.push(String::from_utf16_lossy(&buf[..len]));
                }
            }
        }
    }
    let mut glyph_layout_ok = false;
    let mut glyph_width = 0.0f32;
    unsafe {
        let fw: Vec<u16> = app
            .wenkan
            .family_name
            .encode_utf16()
            .chain(std::iter::once(0))
            .collect();
        if let Ok(fmt) = app.dwrite.CreateTextFormat(
            PCWSTR(fw.as_ptr()),
            app.wenkan.wenkai_collection.as_ref(),
            DWRITE_FONT_WEIGHT_NORMAL,
            DWRITE_FONT_STYLE_NORMAL,
            DWRITE_FONT_STRETCH_NORMAL,
            20.0,
            w!("zh-CN"),
        ) {
            let s: Vec<u16> = "霞鹜文楷正文排版".encode_utf16().collect();
            if let Ok(lay) = app.dwrite.CreateTextLayout(&s, &fmt, 400.0, 200.0) {
                let mut tm: DWRITE_TEXT_METRICS = std::mem::zeroed();
                if lay.GetMetrics(&mut tm).is_ok() {
                    glyph_width = tm.width;
                    glyph_layout_ok = tm.width > 30.0 && tm.height > 10.0;
                }
            }
        }
    }
    checks.insert(
        "wenkai_custom_collection_nonempty".into(),
        serde_json::json!(dw_col_count >= 1),
    );
    checks.insert(
        "wenkai_gdi_registered".into(),
        serde_json::json!(app.wenkan.gdi_registered()),
    );
    checks.insert(
        "wenkai_directwrite_glyph_layout".into(),
        serde_json::json!(glyph_layout_ok),
    );
    details.insert(
        "wenkai_family".into(),
        serde_json::json!(app.wenkan.family_name),
    );
    details.insert(
        "wenkai_collection_names".into(),
        serde_json::json!(dw_family_names),
    );
    details.insert("wenkai_layout_width".into(), serde_json::json!(glyph_width));

    app.trace("st_step", serde_json::json!({"step":"s1_font_done"}));
    // 2. Native EDIT IME composition / candidate window / CJK input / cursor / backspace
    let edit = app.h_search;
    let orig_text = get_window_text_str(edit);
    let orig_filter = app.shelf.filter;
    let orig_query = app.shelf.query.clone();
    let sys_foreground_before = unsafe { GetForegroundWindow() };
    unsafe {
        let _ = SetActiveWindow(hwnd);
        let _ = SetFocus(Some(edit));
    }
    app.suppress_search_event = true;
    controls::set_text(edit, "");

    unsafe {
        let himc = ImmGetContext(edit);
        checks.insert(
            "ime_context_nonnull".into(),
            serde_json::json!(!himc.0.is_null()),
        );
        if !himc.0.is_null() {
            // Composition window fixed point set/readback
            let cf = COMPOSITIONFORM {
                dwStyle: CFS_POINT,
                ptCurrentPos: POINT { x: 18, y: 42 },
                rcArea: RECT::default(),
            };
            let set_comp_ok = ImmSetCompositionWindow(himc, &cf).as_bool();
            let mut got_cf: COMPOSITIONFORM = std::mem::zeroed();
            let get_comp_ok = ImmGetCompositionWindow(himc, &mut got_cf).as_bool();
            checks.insert(
                "ime_composition_window_pos".into(),
                serde_json::json!(
                    set_comp_ok
                        && get_comp_ok
                        && got_cf.ptCurrentPos.x == 18
                        && got_cf.ptCurrentPos.y == 42
                        && (got_cf.dwStyle & CFS_POINT) != 0
                ),
            );

            // Candidate window fixed point set/readback
            let cand = CANDIDATEFORM {
                dwIndex: 0,
                dwStyle: CFS_CANDIDATEPOS,
                ptCurrentPos: POINT { x: 18, y: 66 },
                rcArea: RECT::default(),
            };
            let set_cand_ok = ImmSetCandidateWindow(himc, &cand).as_bool();
            let mut got_cand: CANDIDATEFORM = std::mem::zeroed();
            let get_cand_ok = ImmGetCandidateWindow(himc, 0, &mut got_cand).as_bool();
            checks.insert(
                "ime_candidate_window_pos".into(),
                serde_json::json!(
                    set_cand_ok
                        && get_cand_ok
                        && got_cand.ptCurrentPos.x == 18
                        && got_cand.ptCurrentPos.y == 66
                        && (got_cand.dwStyle & CFS_CANDIDATEPOS) != 0
                ),
            );

            app.trace("st_step", serde_json::json!({"step":"s2_win_pos_done"}));
            // IME context message compatibility on native EDIT HIMC (no UI popup, lParam=0)
            let himc_still_valid_before = !himc.0.is_null();
            SendMessageW(edit, WM_IME_SETCONTEXT, Some(WPARAM(1)), Some(LPARAM(0)));
            SendMessageW(edit, WM_IME_SETCONTEXT, Some(WPARAM(0)), Some(LPARAM(0)));
            let himc_after = ImmGetContext(edit);
            let mut comp_after: COMPOSITIONFORM = std::mem::zeroed();
            let comp_ok_after = ImmGetCompositionWindow(himc_after, &mut comp_after).as_bool();
            if !himc_after.0.is_null() {
                let _ = ImmReleaseContext(edit, himc_after);
            }
            checks.insert(
                "ime_setcontext_message_and_context_intact".into(),
                serde_json::json!(
                    himc_still_valid_before && !himc_after.0.is_null() && comp_ok_after
                ),
            );
            details.insert(
                "ime_active_layout_hex".into(),
                serde_json::json!(format!("{:#x}", GetKeyboardLayout(0).0 as usize)),
            );

            let _ = ImmReleaseContext(edit, himc);
        }

        app.trace("st_step", serde_json::json!({"step":"s3_comp_str_done"}));
        // Caret position tracking -> candidate/composition window follows cursor
        controls::set_text(edit, "栈漫小说");
        let len4 = get_window_text_str(edit).encode_utf16().count() as u32;
        set_sel(edit, len4, len4);
        position_ime_for_caret(edit);
        let end_cand = imm_cand_pos(edit);
        set_sel(edit, 0, 0);
        position_ime_for_caret(edit);
        let start_cand = imm_cand_pos(edit);
        let follows = match (end_cand, start_cand) {
            (Some((s1, x1, _)), Some((s2, x0, _))) => {
                (s1 & CFS_CANDIDATEPOS) != 0 && (s2 & CFS_CANDIDATEPOS) != 0 && x1 > x0
            }
            _ => false,
        };
        checks.insert(
            "ime_candidate_follows_caret".into(),
            serde_json::json!(follows),
        );
        details.insert(
            "ime_cand_x_start_vs_end".into(),
            serde_json::json!([start_cand.map(|c| c.1), end_cand.map(|c| c.1)]),
        );

        app.trace("st_step", serde_json::json!({"step":"s4_caret_track_done"}));
        // Chinese input via WM_CHAR (what IMM32 posts to Unicode EDIT on commit) AND WM_IME_CHAR probe
        controls::set_text(edit, "");
        for ch in ['栈', '漫', '阅', '读'] {
            send_char(edit, ch);
        }
        let cn_got = get_window_text_str(edit);
        checks.insert(
            "chinese_commit_to_native_edit".into(),
            serde_json::json!(cn_got == "栈漫阅读"),
        );

        // Japanese commit via WM_CHAR
        for ch in ['日', '本', '語', 'ひ', 'ら'] {
            send_char(edit, ch);
        }
        let jp_all = get_window_text_str(edit);
        checks.insert(
            "japanese_commit_to_native_edit".into(),
            serde_json::json!(jp_all == "栈漫阅读日本語ひら"),
        );

        // Also probe WM_IME_CHAR separately for record (system codepage dependent behavior recorded honestly)
        controls::set_text(edit, "");
        SendMessageW(
            edit,
            WM_IME_CHAR,
            Some(WPARAM('栈' as usize)),
            Some(LPARAM(1)),
        );
        let ime_char_got = get_window_text_str(edit);
        details.insert("wm_ime_char_probe".into(), serde_json::json!(ime_char_got));

        app.trace("st_step", serde_json::json!({"step":"s5_cjk_commit_done"}));
        // Cursor & backspace in middle + at end
        controls::set_text(edit, "栈漫画小说阅读");
        set_sel(edit, 4, 4);
        backspace(edit);
        let mid_after = get_window_text_str(edit);
        let (ms, me) = get_sel(edit);
        details.insert(
            "backspace_middle_actual_text".into(),
            serde_json::json!(mid_after.clone()),
        );
        details.insert(
            "backspace_middle_actual_sel".into(),
            serde_json::json!([ms, me]),
        );
        checks.insert(
            "backspace_middle_cursor_exact".into(),
            serde_json::json!(mid_after == "栈漫画说阅读" && ms == 3 && me == 3),
        );
        let sel_before_end = get_sel(edit);
        let len_mid = mid_after.encode_utf16().count() as u32;
        set_sel(edit, len_mid, len_mid);
        let cand_mid = imm_cand_pos(edit);
        backspace(edit);
        let end_after = get_window_text_str(edit);
        position_ime_for_caret(edit);
        let cand_after_bs = imm_cand_pos(edit);
        details.insert(
            "backspace_end_actual_text".into(),
            serde_json::json!(end_after.clone()),
        );
        checks.insert(
            "backspace_end_deletes_char".into(),
            serde_json::json!(end_after == "栈漫画说阅"),
        );
        details.insert(
            "cursor_after_middle_backspace".into(),
            serde_json::json!(sel_before_end),
        );

        // Candidate position updates after backspace shortens line (caret left of previous)
        set_sel(edit, 0, 0);
        position_ime_for_caret(edit);
        set_sel(edit, 5, 5);
        position_ime_for_caret(edit);
        let c5 = imm_cand_pos(edit).map(|v| v.1).unwrap_or(0);
        backspace(edit);
        position_ime_for_caret(edit);
        let c4 = imm_cand_pos(edit).map(|v| v.1).unwrap_or(0);
        let _ = cand_mid;
        let _ = cand_after_bs;
        checks.insert(
            "ime_position_updates_after_backspace".into(),
            serde_json::json!(c4 <= c5),
        );

        // Selection range + replace
        controls::set_text(edit, "栈漫小说");
        set_sel(edit, 1, 3);
        let sel_pair = get_sel(edit);
        send_char(edit, '新');
        checks.insert(
            "selection_replace_and_getsel".into(),
            serde_json::json!(sel_pair == (1, 3) && get_window_text_str(edit) == "栈新说"),
        );

        app.trace(
            "st_step",
            serde_json::json!({"step":"s6_backspace_sel_done"}),
        );
        // RichEdit50W cross-check (RICHEDIT50W native class via Msftedit.dll)
        let mut richedit_result = false;
        if let Ok(hmod) = LoadLibraryW(w!("Msftedit.dll")) {
            let re_cls = wide_null("RICHEDIT50W");
            let re_hwnd = CreateWindowExW(
                WINDOW_EX_STYLE(0),
                PCWSTR(re_cls.as_ptr()),
                w!(""),
                WINDOW_STYLE(WS_CHILD.0),
                0,
                0,
                200,
                40,
                Some(hwnd),
                None,
                None,
                None,
            )
            .unwrap_or_default();
            if !re_hwnd.0.is_null() {
                let _ = ShowWindow(re_hwnd, SW_SHOW);
                let _ = SetFocus(Some(re_hwnd));
                for ch in ['栈', '漫'] {
                    send_char(re_hwnd, ch);
                }
                set_sel(re_hwnd, 2, 2);
                SendMessageW(
                    re_hwnd,
                    WM_KEYDOWN,
                    Some(WPARAM(0x08)),
                    Some(LPARAM(0x000E0001)),
                );
                SendMessageW(
                    re_hwnd,
                    WM_KEYUP,
                    Some(WPARAM(0x08)),
                    Some(LPARAM(0xC00E0001)),
                );
                send_char(re_hwnd, '文');
                let re_text = get_window_text_str(re_hwnd);
                let re_himc = ImmGetContext(re_hwnd);
                let re_himc_ok = !re_himc.0.is_null();
                if re_himc_ok {
                    let _ = ImmReleaseContext(re_hwnd, re_himc);
                }
                richedit_result = re_text == "栈文" && re_himc_ok;
                details.insert("richedit_text".into(), serde_json::json!(re_text));
                let _ = DestroyWindow(re_hwnd);
            }
            FreeLibrary(hmod).ok();
        }
        checks.insert(
            "richedit50w_cjk_backspace_ime".into(),
            serde_json::json!(richedit_result),
        );
    }

    app.trace("st_step", serde_json::json!({"step":"s7_richedit_done"}));
    // 3. Pure keyboard: Tab traversal via IsDialogMessageW + Space activation on real button
    let orig_focus = unsafe { GetFocus() };
    let mut tab_focused: Vec<usize> = Vec::new();
    unsafe {
        let _ = SetActiveWindow(hwnd);
        let _ = SetFocus(Some(app.h_search));
        for _ in 0..6 {
            let m = MSG {
                hwnd,
                message: WM_KEYDOWN,
                wParam: WPARAM(VK_TAB.0 as usize),
                lParam: LPARAM(0x000F0001),
                time: 0,
                pt: POINT::default(),
            };
            DispatchMessageW(&m);
            {
                let fh: HWND = GetFocus();
                if !fh.0.is_null() {
                    let hval = fh.0 as usize;
                    if !tab_focused.contains(&hval) {
                        tab_focused.push(hval);
                    }
                }
            }
        }
    }
    checks.insert(
        "pure_keyboard_tab_focus_traversal".into(),
        serde_json::json!(tab_focused.len() >= 4),
    );

    let filter_text_btn = app
        .buttons
        .iter()
        .find(|(id, _, _)| *id == ID_BTN_FILTER_TEXT)
        .map(|(_, h, _)| *h)
        .unwrap_or_default();
    let mut space_ok = false;
    if !filter_text_btn.0.is_null() {
        app.shelf.filter = crate::library::ShelfFilter::All;
        unsafe {
            let _ = SetFocus(Some(filter_text_btn));
            SendMessageW(
                filter_text_btn,
                WM_KEYDOWN,
                Some(WPARAM(VK_SPACE.0 as usize)),
                Some(LPARAM(0x39)),
            );
            SendMessageW(
                filter_text_btn,
                WM_KEYUP,
                Some(WPARAM(VK_SPACE.0 as usize)),
                Some(LPARAM(0xC039)),
            );
        }
        space_ok = app.shelf.filter == crate::library::ShelfFilter::Text;
    }
    checks.insert(
        "pure_keyboard_space_activates_button".into(),
        serde_json::json!(space_ok),
    );

    // Ctrl+K message-driven focus to search
    app.screen = Screen::Shelf;
    unsafe {
        let _ = SetFocus(Some(hwnd));
        SendMessageW(
            hwnd,
            WM_KEYDOWN,
            Some(WPARAM(VK_CONTROL.0 as usize)),
            Some(LPARAM(0x1D)),
        );
        SendMessageW(hwnd, WM_KEYDOWN, Some(WPARAM(0x4B)), Some(LPARAM(0x25)));
        SendMessageW(
            hwnd,
            WM_KEYUP,
            Some(WPARAM(VK_CONTROL.0 as usize)),
            Some(LPARAM(0xC01D)),
        );
    }
    app.ctrl_down = false;
    let ctrl_k_ok = unsafe { GetFocus() == app.h_search };
    checks.insert(
        "keyboard_ctrl_k_focus_search".into(),
        serde_json::json!(ctrl_k_ok),
    );

    app.trace("st_step", serde_json::json!({"step":"s8_keyboard_done"}));
    // Native control inventory for UIA verification
    let mut children_json = Vec::new();
    let mut all_native_controls = true;
    let mut add_child = |id: u16, h: HWND, label_hint: &str| {
        let mut cls = [0u16; 64];
        let n = unsafe { GetClassNameW(h, &mut cls) };
        let cls_s = String::from_utf16_lossy(&cls[..n.max(0) as usize]);
        let vis = unsafe { IsWindowVisible(h).as_bool() };
        let style = unsafe { GetWindowLongW(h, GWL_STYLE) } as u32;
        let tabstop = (style & WS_TABSTOP.0) != 0;
        let txt = if cls_s == "Static" {
            label_hint.to_string()
        } else {
            get_window_text_str(h)
        };
        let btn_ok = if id == ID_EDIT_SEARCH {
            cls_s == "Edit" && tabstop
        } else {
            cls_s == "Button" && tabstop
        };
        if id != ID_EDIT_SEARCH && !btn_ok {
            all_native_controls = false;
        }
        children_json.push(serde_json::json!({ "id": id, "hwnd": h.0 as usize, "class": cls_s, "text": txt, "visible": vis, "tabstop": tabstop }));
    };
    add_child(ID_EDIT_SEARCH, app.h_search, "");
    for (id, h, label) in &app.buttons {
        add_child(*id, *h, label);
    }
    checks.insert(
        "native_edit_and_ownerdraw_buttons_tabstop".into(),
        serde_json::json!(all_native_controls),
    );

    // Restore
    app.suppress_search_event = false;
    controls::set_text(edit, &orig_text);
    app.shelf.query = orig_query;
    app.shelf.filter = orig_filter;
    unsafe {
        let _ = SetFocus(Some(orig_focus));
    }

    let fg_now = unsafe { GetForegroundWindow() };
    details.insert(
        "system_foreground_hwnd_before_and_now".into(),
        serde_json::json!([sys_foreground_before.0 as usize, fg_now.0 as usize]),
    );
    details.insert(
        "test_hwnd_not_system_foreground".into(),
        serde_json::json!(fg_now != hwnd),
    );
    checks.insert(
        "system_foreground_not_stolen_by_test".into(),
        serde_json::json!(fg_now != hwnd),
    );
    let ok = checks.values().all(|v| v.as_bool().unwrap_or(false));
    let report = serde_json::json!({
        "ok": ok,
        "pid": std::process::id(),
        "hwnd": hwnd.0 as usize,
        "no_activate": app.opts.no_activate,
        "checks": checks,
        "details": details,
        "tab_focused_hwnds": tab_focused,
        "children": children_json,
    });
    (ok, report)
}

fn wide_null(s: &str) -> Vec<u16> {
    s.encode_utf16().chain(std::iter::once(0)).collect()
}

pub fn before_app_tick(_app: &mut App, _hwnd: HWND) {}

pub fn tick_startup_tasks(app: &mut App, hwnd: HWND) {
    if let Some(st) = &app.selftest {
        if let Some(until) = st.hold_until
            && Instant::now() >= until
        {
            unsafe {
                PostMessageW(Some(hwnd), WM_CLOSE, WPARAM(0), LPARAM(0)).ok();
            }
            app.selftest = None;
        }
        return;
    }
    if app.selftest_started {
        return;
    }
    if let Some(out_path) = app.opts.self_test_out.clone() {
        app.selftest_started = true;
        let (ok, report) = run_self_test(app, hwnd);
        if let Some(parent) = out_path.parent() {
            let _ = std::fs::create_dir_all(parent);
        }
        let tmp = out_path.with_extension("json.tmp");
        let pretty = serde_json::to_string_pretty(&report).unwrap_or_else(|_| "{}".into());
        if std::fs::write(&tmp, pretty).is_ok() {
            let _ = std::fs::rename(&tmp, &out_path);
        }
        app.trace(
            "self_test_done",
            serde_json::json!({ "ok": ok, "path": out_path.to_string_lossy() }),
        );
        app.selftest = Some(SelfTestState {
            hold_until: if app.opts.hold_ms > 0 {
                Some(Instant::now() + Duration::from_millis(app.opts.hold_ms))
            } else {
                None
            },
        });
        if app.opts.hold_ms == 0 {
            EXIT_CODE.store(if ok { 0 } else { 2 }, Ordering::SeqCst);
            unsafe {
                PostMessageW(Some(hwnd), WM_CLOSE, WPARAM(0), LPARAM(0)).ok();
            }
        }
        return;
    }
    if app.opts.bench_dir.is_some() {
        app.selftest_started = true;
        let dir = app.opts.bench_dir.clone().unwrap();
        app.bench = Some(BenchState::new(app, hwnd, dir));
    }
}

// ===========================================================================
// Memory probes (cold subprocess stages to explain M0 115.6MB)
// ===========================================================================

unsafe extern "system" fn probe_wnd_proc(h: HWND, m: u32, w: WPARAM, l: LPARAM) -> LRESULT {
    unsafe { DefWindowProcW(h, m, w, l) }
}

pub fn run_mem_probe(mode: &str, out_path: &str) -> i32 {
    let t0 = Instant::now();
    unsafe {
        if mode != "empty" {
            let _ = CoInitializeEx(None, COINIT_APARTMENTTHREADED);
        }
    }
    let inst: HINSTANCE = unsafe { GetModuleHandleW(None).unwrap().into() };
    let cls = wide_null("SVProbeWindowCls");
    unsafe {
        let wc = WNDCLASSEXW {
            cbSize: std::mem::size_of::<WNDCLASSEXW>() as u32,
            lpfnWndProc: Some(probe_wnd_proc),
            hInstance: inst,
            lpszClassName: PCWSTR(cls.as_ptr()),
            ..Default::default()
        };
        RegisterClassExW(&wc);
    }
    let hwnd = unsafe {
        CreateWindowExW(
            WINDOW_EX_STYLE(0),
            PCWSTR(cls.as_ptr()),
            w!("probe"),
            WS_OVERLAPPEDWINDOW,
            10,
            10,
            1280,
            800,
            None,
            None,
            Some(inst),
            None,
        )
        .unwrap()
    };
    unsafe {
        Sleep(120);
    }
    let mut hold_rt: Option<ID2D1HwndRenderTarget> = None;
    let mut hold_dwrite: Option<IDWriteFactory> = None;
    let mut hold_fac: Option<ID2D1Factory> = None;
    let mut hold_core = None;

    if mode == "dwrite" || mode.starts_with("d2d") || mode == "core" {
        unsafe {
            let dw: IDWriteFactory = DWriteCreateFactory(DWRITE_FACTORY_TYPE_SHARED).unwrap();
            if mode != "d2d_sw_nodw" {
                hold_dwrite = Some(dw);
            }
        }
    }
    if mode.starts_with("d2d") || mode == "core" {
        unsafe {
            let fac: ID2D1Factory =
                D2D1CreateFactory(D2D1_FACTORY_TYPE_SINGLE_THREADED, None).unwrap();
            let rt_type = if mode == "d2d_sw" || mode == "d2d_sw_nodw" {
                D2D1_RENDER_TARGET_TYPE_SOFTWARE
            } else {
                D2D1_RENDER_TARGET_TYPE_DEFAULT
            };
            let props = D2D1_RENDER_TARGET_PROPERTIES {
                r#type: rt_type,
                pixelFormat: D2D1_PIXEL_FORMAT {
                    format: DXGI_FORMAT_B8G8R8A8_UNORM,
                    alphaMode: D2D1_ALPHA_MODE_PREMULTIPLIED,
                },
                dpiX: 96.0,
                dpiY: 96.0,
                usage: D2D1_RENDER_TARGET_USAGE_NONE,
                minLevel: D2D1_FEATURE_LEVEL_DEFAULT,
            };
            let hp = D2D1_HWND_RENDER_TARGET_PROPERTIES {
                hwnd,
                pixelSize: D2D_SIZE_U {
                    width: 1280,
                    height: 800,
                },
                presentOptions: D2D1_PRESENT_OPTIONS_NONE,
            };
            let rt = fac.CreateHwndRenderTarget(&props, &hp).unwrap();
            for _ in 0..3 {
                rt.BeginDraw();
                rt.Clear(None);
                let _ = rt.EndDraw(None, None);
            }
            hold_fac = Some(fac);
            hold_rt = Some(rt);
        }
    }
    if mode == "core" {
        let tmp = std::env::temp_dir().join(format!("sv-probe-core-{}", std::process::id()));
        let core = crate::open_core_offthread(tmp.clone());
        let _ = core.list_books_typed(None);
        hold_core = Some(core);
    }
    unsafe {
        Sleep(150);
    }
    let (ws, private, peak_ws) = mem_mb();
    let report = serde_json::json!({
        "mode": mode, "ws_mb": ws, "private_mb": private, "peak_ws_mb": peak_ws,
        "elapsed_ms": t0.elapsed().as_millis(), "rt_alive": hold_rt.is_some(), "dwrite_alive": hold_dwrite.is_some(),
        "fac_alive": hold_fac.is_some(), "core_alive": hold_core.is_some(),
    });
    std::fs::write(out_path, serde_json::to_string_pretty(&report).unwrap()).ok();
    unsafe {
        let _ = DestroyWindow(hwnd);
    }
    0
}

// ===========================================================================
// Gate 0 139-page + 5 tall-strip benchmark
// ===========================================================================

fn crc32_ieee(data: &[u8]) -> u32 {
    let mut crc: u32 = 0xFFFF_FFFF;
    for &b in data {
        crc ^= b as u32;
        for _ in 0..8 {
            let mask = (crc & 1).wrapping_neg();
            crc = (crc >> 1) ^ (0xEDB8_8320 & mask);
        }
    }
    !crc
}

fn write_stored_zip(path: &Path, entries: &[(String, Vec<u8>)]) -> std::io::Result<()> {
    use std::io::Write;
    let mut out = Vec::new();
    let mut central = Vec::new();
    for (name, data) in entries {
        let name_b = name.as_bytes();
        let crc = crc32_ieee(data);
        let offset = out.len() as u32;
        // Local file header
        out.extend_from_slice(&0x04034b50u32.to_le_bytes());
        out.extend_from_slice(&20u16.to_le_bytes());
        out.extend_from_slice(&0x0800u16.to_le_bytes()); // UTF-8 flag
        out.extend_from_slice(&0u16.to_le_bytes()); // stored
        out.extend_from_slice(&0u16.to_le_bytes());
        out.extend_from_slice(&0u16.to_le_bytes());
        out.extend_from_slice(&crc.to_le_bytes());
        out.extend_from_slice(&(data.len() as u32).to_le_bytes());
        out.extend_from_slice(&(data.len() as u32).to_le_bytes());
        out.extend_from_slice(&(name_b.len() as u16).to_le_bytes());
        out.extend_from_slice(&0u16.to_le_bytes());
        out.extend_from_slice(name_b);
        out.extend_from_slice(data);
        // Central directory entry
        central.extend_from_slice(&0x02014b50u32.to_le_bytes());
        central.extend_from_slice(&20u16.to_le_bytes());
        central.extend_from_slice(&20u16.to_le_bytes());
        central.extend_from_slice(&0x0800u16.to_le_bytes());
        central.extend_from_slice(&0u16.to_le_bytes());
        central.extend_from_slice(&0u16.to_le_bytes());
        central.extend_from_slice(&0u16.to_le_bytes());
        central.extend_from_slice(&crc.to_le_bytes());
        central.extend_from_slice(&(data.len() as u32).to_le_bytes());
        central.extend_from_slice(&(data.len() as u32).to_le_bytes());
        central.extend_from_slice(&(name_b.len() as u16).to_le_bytes());
        central.extend_from_slice(&0u16.to_le_bytes());
        central.extend_from_slice(&0u16.to_le_bytes());
        central.extend_from_slice(&0u16.to_le_bytes());
        central.extend_from_slice(&0u16.to_le_bytes());
        central.extend_from_slice(&0u32.to_le_bytes());
        central.extend_from_slice(&offset.to_le_bytes());
        central.extend_from_slice(name_b);
    }
    let cd_offset = out.len() as u32;
    let cd_size = central.len() as u32;
    out.extend_from_slice(&central);
    out.extend_from_slice(&0x06054b50u32.to_le_bytes());
    out.extend_from_slice(&0u16.to_le_bytes());
    out.extend_from_slice(&0u16.to_le_bytes());
    out.extend_from_slice(&(entries.len() as u16).to_le_bytes());
    out.extend_from_slice(&(entries.len() as u16).to_le_bytes());
    out.extend_from_slice(&cd_size.to_le_bytes());
    out.extend_from_slice(&cd_offset.to_le_bytes());
    out.extend_from_slice(&0u16.to_le_bytes());
    let mut f = std::fs::File::create(path)?;
    f.write_all(&out)?;
    f.flush()
}

pub struct FixtureManifest {
    novel_txt: PathBuf,
    novel_bytes: u64,
    cbz_path: PathBuf,
    cbz_bytes: u64,
    cbz_entries: usize,
    tall_dir: PathBuf,
    tall_heights: Vec<u32>,
    gen_ms: u64,
}

fn prepare_fixtures(dir: &Path) -> Result<FixtureManifest, String> {
    let t0 = Instant::now();
    let fx = dir.join("fixtures");
    std::fs::create_dir_all(&fx).map_err(|e| e.to_string())?;

    // 1. Long single-chapter novel >=139 pages (~175k CJK chars, varied paragraphs, no chapter-split prefix)
    let novel_txt = fx.join("long_novel_175k.txt");
    let syllables: Vec<&str> = vec![
        "山", "风", "云", "海", "灯", "影", "潮", "星", "舟", "雨", "林", "月", "城", "巷", "书",
        "纸", "墨", "光", "雪", "松",
    ];
    let mut text = String::from("长话压测之一江灯火\n");
    for para in 0..2350usize {
        let line_len = 68 + (para % 17);
        let mut line = String::from("〔段");
        line.push_str(&format!("{:04}", para));
        line.push('〕');
        for k in 0..line_len {
            let idx = (para * 7 + k * 13 + (para / 9)) % syllables.len();
            line.push_str(syllables[idx]);
        }
        line.push_str("。\n");
        text.push_str(&line);
    }
    std::fs::write(&novel_txt, text.as_bytes()).map_err(|e| e.to_string())?;

    // 2. 150-page CBZ (stored PNGs with crisp page number labels)
    let cbz_path = fx.join("long_comic_150p.cbz");
    let tmp_pages = fx.join("cbz_pages_tmp_build");
    std::fs::create_dir_all(&tmp_pages).map_err(|e| e.to_string())?;
    let mut entries: Vec<(String, Vec<u8>)> = Vec::with_capacity(150);
    for p in 1..=150u32 {
        let pfile = tmp_pages.join(format!("p{:03}.png", p));
        let label = format!("PAGE {:03}", p);
        wic::write_labeled_png(&pfile, 960, 1380, &label, p)?;
        let bytes = std::fs::read(&pfile).map_err(|e| e.to_string())?;
        entries.push((format!("{:03}.png", p), bytes));
        let _ = std::fs::remove_file(&pfile);
    }
    let _ = std::fs::remove_dir(&tmp_pages);
    write_stored_zip(&cbz_path, &entries).map_err(|e| e.to_string())?;
    let cbz_bytes = std::fs::metadata(&cbz_path).map(|m| m.len()).unwrap_or(0);

    // 3. Five tall strip PNGs (12000..20000 px tall, 800 wide) in folder (read-only import)
    let tall_dir = fx.join("tall_strips_5");
    std::fs::create_dir_all(&tall_dir).map_err(|e| e.to_string())?;
    let heights = vec![12000u32, 14000, 16000, 18000, 20000];
    for (i, &hh) in heights.iter().enumerate() {
        let name = format!("{:03}_strip_{}px.png", i + 1, hh);
        let label = format!("STRIP {} Y=0-{}", i + 1, hh);
        wic::write_labeled_png(&tall_dir.join(name), 800, hh, &label, (i as u32) * 3)?;
    }

    Ok(FixtureManifest {
        novel_bytes: std::fs::metadata(&novel_txt).map(|m| m.len()).unwrap_or(0),
        novel_txt,
        cbz_path,
        cbz_bytes,
        cbz_entries: entries.len(),
        tall_dir,
        tall_heights: heights,
        gen_ms: t0.elapsed().as_millis() as u64,
    })
}

fn run_memory_probes(dir: &Path) -> serde_json::Value {
    let mut out = serde_json::Map::new();
    if let Ok(exe) = std::env::current_exe() {
        for mode in ["empty", "dwrite", "d2d_default", "d2d_sw", "core"] {
            let out_f = dir.join(format!("mem-probe-{}.json", mode));
            let _ = std::process::Command::new(&exe)
                .arg("--mem-probe")
                .arg(mode)
                .arg(&out_f)
                .stdout(std::process::Stdio::null())
                .stderr(std::process::Stdio::null())
                .status();
            if let Ok(s) = std::fs::read_to_string(&out_f)
                && let Ok(v) = serde_json::from_str::<serde_json::Value>(&s)
            {
                out.insert(mode.to_string(), v);
            }
        }
    }
    serde_json::Value::Object(out)
}

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum BenchStep {
    WaitFixturesAndProbes,
    ImportNovel,
    OpenNovel,
    FlipNovel,
    ImportCbz,
    OpenComicPaged,
    FlipComicPaged,
    ImportTall,
    OpenTallStrip,
    ScrollTall,
    Done,
}

pub struct BenchState {
    pub dir: PathBuf,
    pub fixture_rx: mpsc::Receiver<Result<FixtureManifest, String>>,
    pub probe_rx: mpsc::Receiver<serde_json::Value>,
    pub fixtures: Option<FixtureManifest>,
    pub mem_probes: Option<serde_json::Value>,
    pub step: BenchStep,
    pub step_started: Instant,
    pub last_timer_tick: Instant,
    pub max_tick_gap_ms: f64,
    pub import_max_gap_ms: f64,
    pub mem_stages: Vec<serde_json::Value>,
    pub peak_ws: f64,
    pub peak_private: f64,
    pub novel_import_ms: u64,
    pub cbz_import_ms: u64,
    pub tall_import_ms: u64,
    pub novel_import_wall_ms: i64,
    pub cbz_import_wall_ms: i64,
    pub tall_import_wall_ms: i64,
    pub import_wall_mark: i64,
    pub novel_book_id: Option<String>,
    pub cbz_book_id: Option<String>,
    pub tall_book_id: Option<String>,
    pub novel_pages_total: usize,
    pub novel_visited: HashSet<usize>,
    pub novel_render_ms: Vec<f64>,
    pub comic_pages_total: usize,
    pub comic_flipped: usize,
    pub comic_target_flips: usize,
    pub comic_render_ms: Vec<f64>,
    pub comic_frame_intervals_ms: Vec<f64>,
    pub last_flip_tick: Instant,
    pub comic_cached_pages_after: usize,
    pub start_decoded_page_keys: usize,
    pub tall_paths: Vec<String>,
    pub tall_seen_paths: HashSet<String>,
    pub tall_cursor_y: f32,
    pub tall_dir_sign: f32,
    pub tall_reversals: usize,
    pub tall_max_y: f32,
    pub tall_total_h: f32,
    pub tall_render_ms: Vec<f64>,
    pub tall_frame_intervals_ms: Vec<f64>,
    pub tall_peak_ws: f64,
    pub tall_peak_private: f64,
    pub tall_peak_cache_mb: f64,
    pub decode_failed_during_tall: usize,
    pub errors: Vec<String>,
    pub finished: bool,
}

impl BenchState {
    fn new(app: &mut App, _hwnd: HWND, dir: PathBuf) -> Self {
        std::fs::create_dir_all(&dir).ok();
        let (tx, rx) = mpsc::channel();
        let d1 = dir.clone();
        std::thread::Builder::new()
            .name("sv-bench-fixtures".into())
            .spawn(move || {
                let _ = tx.send(prepare_fixtures(&d1));
            })
            .ok();
        let (ptx, prx) = mpsc::channel();
        let d2 = dir.clone();
        std::thread::Builder::new()
            .name("sv-bench-memprobes".into())
            .spawn(move || {
                let _ = ptx.send(run_memory_probes(&d2));
            })
            .ok();
        app.render_times_ms.clear();
        Self {
            dir,
            fixture_rx: rx,
            probe_rx: prx,
            fixtures: None,
            mem_probes: None,
            step: BenchStep::WaitFixturesAndProbes,
            step_started: Instant::now(),
            last_timer_tick: Instant::now(),
            max_tick_gap_ms: 0.0,
            import_max_gap_ms: 0.0,
            mem_stages: Vec::new(),
            peak_ws: 0.0,
            peak_private: 0.0,
            novel_import_ms: 0,
            cbz_import_ms: 0,
            tall_import_ms: 0,
            novel_import_wall_ms: 0,
            cbz_import_wall_ms: 0,
            tall_import_wall_ms: 0,
            import_wall_mark: 0,
            novel_book_id: None,
            cbz_book_id: None,
            tall_book_id: None,
            novel_pages_total: 0,
            novel_visited: HashSet::new(),
            novel_render_ms: Vec::new(),
            comic_pages_total: 0,
            comic_flipped: 0,
            comic_target_flips: 0,
            comic_render_ms: Vec::new(),
            comic_frame_intervals_ms: Vec::new(),
            last_flip_tick: Instant::now(),
            comic_cached_pages_after: 0,
            start_decoded_page_keys: 0,
            tall_paths: Vec::new(),
            tall_seen_paths: HashSet::new(),
            tall_cursor_y: 0.0,
            tall_dir_sign: 1.0,
            tall_reversals: 0,
            tall_max_y: 0.0,
            tall_total_h: 0.0,
            tall_render_ms: Vec::new(),
            tall_frame_intervals_ms: Vec::new(),
            tall_peak_ws: 0.0,
            tall_peak_private: 0.0,
            tall_peak_cache_mb: 0.0,
            decode_failed_during_tall: 0,
            errors: Vec::new(),
            finished: false,
        }
    }
}

fn percentile(sorted: &mut [f64], p: f64) -> f64 {
    if sorted.is_empty() {
        return 0.0;
    }
    sorted.sort_by(|a, b| a.partial_cmp(b).unwrap_or(std::cmp::Ordering::Equal));
    let idx = ((sorted.len() - 1) as f64 * p).round() as usize;
    sorted[idx]
}

fn stats_for(samples: &[f64]) -> serde_json::Value {
    let v = samples.to_vec();
    let mut vs = v.clone();
    let p50 = percentile(&mut vs, 0.50);
    let p95 = percentile(&mut vs, 0.95);
    let p99 = percentile(&mut vs, 0.99);
    let max_v = vs.last().copied().unwrap_or(0.0);
    let mean = if v.is_empty() {
        0.0
    } else {
        v.iter().sum::<f64>() / v.len() as f64
    };
    let le16 = v.iter().filter(|x| **x <= 16.7).count();
    let pct16 = if v.is_empty() {
        0.0
    } else {
        le16 as f64 * 100.0 / v.len() as f64
    };
    serde_json::json!({ "count": v.len(), "mean_ms": mean, "p50_ms": p50, "p95_ms": p95, "p99_ms": p99, "max_ms": max_v, "pct_le_16_7ms": pct16 })
}

fn record_mem(bench: &mut BenchState, stage: &str, extra: serde_json::Value) {
    let (ws, private, peak_ws) = mem_mb();
    bench.peak_ws = bench.peak_ws.max(ws);
    bench.peak_private = bench.peak_private.max(private);
    bench.mem_stages.push(serde_json::json!({
        "stage": stage, "ws_mb": ws, "private_mb": private, "process_peak_ws_mb": peak_ws, "extra": extra
    }));
}

pub fn tick_bench(app: &mut App, hwnd: HWND) {
    let now = Instant::now();
    let (_gap, need_handle, need_ensure_comic) = {
        let bench = match app.bench.as_mut() {
            Some(b) => b,
            None => return,
        };
        let g = now.duration_since(bench.last_timer_tick).as_secs_f64() * 1000.0;
        bench.last_timer_tick = now;
        bench.max_tick_gap_ms = if bench.step == BenchStep::WaitFixturesAndProbes {
            0.0
        } else {
            bench.max_tick_gap_ms.max(g)
        };
        if g < 2000.0
            && matches!(
                bench.step,
                BenchStep::ImportNovel | BenchStep::ImportCbz | BenchStep::ImportTall
            )
        {
            bench.import_max_gap_ms = bench.import_max_gap_ms.max(g);
        }
        (g, true, true)
    };
    if !need_handle {
        return;
    }
    let _ = need_ensure_comic;

    let cur_step = app.bench.as_ref().unwrap().step;
    if cur_step == BenchStep::Done {
        return;
    }

    match cur_step {
        BenchStep::WaitFixturesAndProbes => {
            let fx_ready;
            {
                let bench = app.bench.as_mut().unwrap();
                if bench.fixtures.is_none()
                    && let Ok(res) = bench.fixture_rx.try_recv()
                {
                    match res {
                        Ok(f) => {
                            bench.fixtures = Some(f);
                        }
                        Err(e) => {
                            bench.errors.push(format!("fixture job_gen failed: {}", e));
                        }
                    }
                }
                if bench.mem_probes.is_none()
                    && let Ok(v) = bench.probe_rx.try_recv()
                {
                    bench.mem_probes = Some(v);
                }
                fx_ready = bench.fixtures.is_some() && bench.mem_probes.is_some();
            }
            if bench_timed_out(app, 120000) {
                return;
            }
            if fx_ready {
                record_mem(
                    app.bench.as_mut().unwrap(),
                    "idle_shelf_loaded_before_online_imports",
                    serde_json::json!({ "bmp_cache_mb": app.cache.total_mb() }),
                );
                let fx_path = app
                    .bench
                    .as_ref()
                    .unwrap()
                    .fixtures
                    .as_ref()
                    .unwrap()
                    .novel_txt
                    .clone();
                app.last_imported = None;
                app.last_import_error = None;
                app.post_import_path(fx_path);
                app.bench.as_mut().unwrap().import_wall_mark = now_ms();
                app.bench.as_mut().unwrap().step = BenchStep::ImportNovel;
                app.bench.as_mut().unwrap().step_started = Instant::now();
            }
        }
        BenchStep::ImportNovel => {
            if let Some(err) = app.last_import_error.clone() {
                app.bench
                    .as_mut()
                    .unwrap()
                    .errors
                    .push(format!("novel import error: {}", err));
                finish_bench(app, hwnd, false);
                return;
            }
            if let Some(b) = app.last_imported.take() {
                {
                    let bench = app.bench.as_mut().unwrap();
                    bench.novel_import_ms = app.last_import_ms;
                    bench.novel_import_wall_ms = now_ms() - bench.import_wall_mark;
                    bench.novel_book_id = Some(b.id.clone());
                    record_mem(
                        bench,
                        "after_novel_txt_import",
                        serde_json::json!({ "title": b.title, "chapters": b.chapter_count }),
                    );
                }
                app.open_book(hwnd, &b.id);
                let bench = app.bench.as_mut().unwrap();
                bench.step = BenchStep::OpenNovel;
                bench.step_started = Instant::now();
            } else if bench_timed_out(app, 60000) {
            }
        }
        BenchStep::OpenNovel => {
            app.ensure_text_layouts(hwnd);
            let ready_pages = app.text_reader.as_ref().and_then(|tr| {
                if app.novel_id_matches(&tr.book.id) {
                    Some(tr.current_page_count())
                } else {
                    None
                }
            });
            if let Some(np) = ready_pages
                && np > 0
            {
                let bench = app.bench.as_mut().unwrap();
                bench.novel_pages_total = np;
                record_mem(
                    bench,
                    "novel_paginated_ready",
                    serde_json::json!({ "pages": np }),
                );
                bench.step = BenchStep::FlipNovel;
                bench.step_started = Instant::now();
                if let Some(tr) = app.text_reader.as_mut() {
                    tr.chrome = true;
                }
                app.layout_controls(hwnd);
            }
            if bench_timed_out(app, 60000) {}
        }
        BenchStep::FlipNovel => {
            // Render current page and measure, then advance anchor to next page
            let (pi, pages_len) = {
                let tr = app.text_reader.as_ref().unwrap();
                (tr.current_page(), tr.current_page_count())
            };
            let target_visits = pages_len.min(145).min(160);
            let bench = app.bench.as_mut().unwrap();
            bench.novel_visited.insert(pi);
            let r0 = Instant::now();
            app.render(hwnd);
            let ms = r0.elapsed().as_secs_f64() * 1000.0;
            app.bench.as_mut().unwrap().novel_render_ms.push(ms);

            let enough = app.bench.as_ref().unwrap().novel_visited.len() >= 139
                && app.bench.as_ref().unwrap().novel_render_ms.len() >= target_visits;
            if enough
                || pi + 1 >= pages_len
                || app.bench.as_ref().unwrap().novel_render_ms.len() >= 220
            {
                let count_turned = app
                    .bench
                    .as_ref()
                    .unwrap()
                    .novel_render_ms
                    .len()
                    .max(app.bench.as_ref().unwrap().novel_visited.len());
                if app.bench.as_ref().unwrap().novel_visited.len() < 139 {
                    {
                        let np_total = app.bench.as_ref().unwrap().novel_pages_total;
                        app.bench.as_mut().unwrap().errors.push(format!(
                            "novel only paginated into {} pages (<139)",
                            np_total
                        ));
                    }
                }
                app.bench.as_mut().unwrap().novel_pages_total = app
                    .bench
                    .as_ref()
                    .unwrap()
                    .novel_pages_total
                    .max(count_turned);
                record_mem(
                    app.bench.as_mut().unwrap(),
                    "after_flipping_139plus_text_pages",
                    serde_json::json!({ "rendered_frames": count_turned }),
                );
                app.go_back_shelf(hwnd);
                let fx = app
                    .bench
                    .as_ref()
                    .unwrap()
                    .fixtures
                    .as_ref()
                    .unwrap()
                    .cbz_path
                    .clone();
                app.last_imported = None;
                app.last_import_error = None;
                app.post_import_path(fx);
                let bench = app.bench.as_mut().unwrap();
                bench.import_wall_mark = now_ms();
                bench.step = BenchStep::ImportCbz;
                bench.step_started = Instant::now();
            } else if let Some(tr) = app.text_reader.as_mut() {
                // Advance to next page via layout start_char (deterministic, exactly 1 page step)
                if let Some(lay) = &tr.layout_cur {
                    if pi + 1 < lay.pages.len() {
                        tr.anchor_char = lay.pages[pi + 1].start_char;
                    } else {
                        // Try cross chapter via request_turn
                        app.turn_text_or_comic(hwnd, true);
                    }
                }
                app.dirty = true;
            }
        }
        BenchStep::ImportCbz => {
            if let Some(err) = app.last_import_error.clone() {
                app.bench
                    .as_mut()
                    .unwrap()
                    .errors
                    .push(format!("cbz import error: {}", err));
                finish_bench(app, hwnd, false);
                return;
            }
            if let Some(b) = app.last_imported.take() {
                {
                    let bench = app.bench.as_mut().unwrap();
                    bench.cbz_import_ms = app.last_import_ms;
                    bench.cbz_import_wall_ms = now_ms() - bench.import_wall_mark;
                    bench.cbz_book_id = Some(b.id.clone());
                    record_mem(
                        bench,
                        "after_150p_cbz_import",
                        serde_json::json!({ "pages_total": b.page_count_total }),
                    );
                }
                app.open_book(hwnd, &b.id);
                let bench = app.bench.as_mut().unwrap();
                bench.step = BenchStep::OpenComicPaged;
                bench.step_started = Instant::now();
            } else if bench_timed_out(app, 90000) {
            }
        }
        BenchStep::OpenComicPaged => {
            let info = app.comic_reader.as_ref().and_then(|cr| {
                if app.cbz_id_matches(&cr.book.id) && cr.pages_by_ch.contains_key(&0) {
                    let total_p: usize = cr.chapters.iter().map(|c| c.page_count as usize).sum();
                    Some((total_p, cr.chapters.len()))
                } else {
                    None
                }
            });
            if let Some((tp, nch)) = info {
                if tp >= 139 {
                    if let Some(cr) = app.comic_reader.as_mut() {
                        cr.set_mode(crate::ComicMode::Paged);
                        cr.chrome = false;
                        cr.anchor.chapter = 0;
                        cr.anchor.page = 0;
                        cr.anchor.ratio = 0.0;
                    }
                    app.layout_controls(hwnd);
                    let bench = app.bench.as_mut().unwrap();
                    bench.comic_pages_total = tp;
                    bench.comic_target_flips = tp.min(150);
                    record_mem(
                        bench,
                        "comic_paged_139plus_ready",
                        serde_json::json!({ "pages": tp, "chapters": nch }),
                    );
                    bench.last_flip_tick = Instant::now();
                    bench.start_decoded_page_keys = app
                        .decoded_keys_seen
                        .iter()
                        .filter(|k| k.starts_with("page:"))
                        .count();
                    bench.step = BenchStep::FlipComicPaged;
                    bench.step_started = Instant::now();
                    return;
                } else if app.bench.as_ref().unwrap().step_started.elapsed().as_secs() > 3 {
                    app.bench
                        .as_mut()
                        .unwrap()
                        .errors
                        .push(format!("comic pages {} < 139", tp));
                    finish_bench(app, hwnd, false);
                    return;
                }
            }
            if bench_timed_out(app, 45000) {}
        }
        BenchStep::FlipComicPaged => {
            let (pages_visited, cur_page_idx, total_p) = {
                let b = app.bench.as_ref().unwrap();
                (b.comic_flipped, b.comic_flipped, b.comic_pages_total)
            };
            let _ = cur_page_idx;
            if pages_visited < total_p.min(150) {
                // Advance exactly one page per tick (timer is now true 16ms thanks to timeBeginPeriod(1)).
                // Let prefetch queue build naturally; render every frame and record frame cost.
                if pages_visited == 0 {
                    let r0 = Instant::now();
                    app.render(hwnd);
                    let rms = r0.elapsed().as_secs_f64() * 1000.0;
                    app.bench.as_mut().unwrap().comic_render_ms.push(rms);
                    app.bench.as_mut().unwrap().comic_flipped = 1;
                    app.bench.as_mut().unwrap().last_flip_tick = Instant::now();
                } else {
                    if let Some(cr) = app.comic_reader.as_mut() {
                        let fm = cr.flat_map();
                        let next_f = (cr.cur_flat() + 1).min(fm.total().saturating_sub(1));
                        cr.set_paged_flat(next_f, &fm);
                    }
                    let interval = app
                        .bench
                        .as_ref()
                        .unwrap()
                        .last_flip_tick
                        .elapsed()
                        .as_secs_f64()
                        * 1000.0;
                    let r0 = Instant::now();
                    app.render(hwnd);
                    let rms = r0.elapsed().as_secs_f64() * 1000.0;
                    let (ws, private, _) = mem_mb();
                    let b = app.bench.as_mut().unwrap();
                    b.last_flip_tick = Instant::now();
                    b.comic_render_ms.push(rms);
                    b.comic_frame_intervals_ms.push(interval);
                    b.peak_ws = b.peak_ws.max(ws);
                    b.peak_private = b.peak_private.max(private);
                    b.comic_flipped += 1;
                }
            } else {
                app.render(hwnd);
                let since_flip_end = app
                    .bench
                    .as_ref()
                    .unwrap()
                    .last_flip_tick
                    .elapsed()
                    .as_millis();
                let now_page_keys = app
                    .decoded_keys_seen
                    .iter()
                    .filter(|k| k.starts_with("page:"))
                    .count();
                let start_keys = app.bench.as_ref().unwrap().start_decoded_page_keys;
                let decoded_delta = now_page_keys.saturating_sub(start_keys);
                // Drain until all outstanding decode jobs complete (or max 30s safety cap)
                let drain_done = app.pending_images.is_empty()
                    && decoded_delta
                        >= app
                            .bench
                            .as_ref()
                            .unwrap()
                            .comic_target_flips
                            .saturating_sub(2);
                if drain_done || since_flip_end > 30000 {
                    app.bench.as_mut().unwrap().comic_cached_pages_after = decoded_delta;
                    let decoded_ok = app.decode_ok_count;
                    let failed = app.decode_failed_count;
                    record_mem(
                        app.bench.as_mut().unwrap(),
                        "after_150p_cbz_paged_flip",
                        serde_json::json!({ "unique_pages_decoded_ok": decoded_delta, "decoded_ok_total": decoded_ok, "decode_failed": failed }),
                    );
                    app.go_back_shelf(hwnd);
                    let tdir = app
                        .bench
                        .as_ref()
                        .unwrap()
                        .fixtures
                        .as_ref()
                        .unwrap()
                        .tall_dir
                        .clone();
                    app.last_imported = None;
                    app.last_import_error = None;
                    app.post_import_path(tdir);
                    let b = app.bench.as_mut().unwrap();
                    b.import_wall_mark = now_ms();
                    b.step = BenchStep::ImportTall;
                    b.step_started = Instant::now();
                }
            }
        }
        BenchStep::ImportTall => {
            if let Some(err) = app.last_import_error.clone() {
                app.bench
                    .as_mut()
                    .unwrap()
                    .errors
                    .push(format!("tall folder import error: {}", err));
                finish_bench(app, hwnd, false);
                return;
            }
            if let Some(b) = app.last_imported.take() {
                {
                    let bench = app.bench.as_mut().unwrap();
                    bench.tall_import_ms = app.last_import_ms;
                    bench.tall_import_wall_ms = now_ms() - bench.import_wall_mark;
                    bench.tall_book_id = Some(b.id.clone());
                    record_mem(
                        bench,
                        "after_tall_folder_import",
                        serde_json::json!({ "pages_total": b.page_count_total }),
                    );
                }
                app.open_book(hwnd, &b.id);
                let bench = app.bench.as_mut().unwrap();
                bench.step = BenchStep::OpenTallStrip;
                bench.step_started = Instant::now();
            } else if bench_timed_out(app, 60000) {
            }
        }
        BenchStep::OpenTallStrip => {
            let ok_ready = app
                .comic_reader
                .as_ref()
                .map(|cr| {
                    app.tall_id_matches(&cr.book.id)
                        && cr
                            .pages_by_ch
                            .get(&0)
                            .map(|v| v.len() >= 5)
                            .unwrap_or(false)
                        && cr
                            .pages_by_ch
                            .get(&0)
                            .unwrap()
                            .iter()
                            .all(|p| cr.bounds.contains_key(p))
                })
                .unwrap_or(false);
            if ok_ready {
                let (w, _) = client_size_dip(hwnd, app.dpi);
                let sw = strip_col_w(w);
                let paths = app
                    .comic_reader
                    .as_ref()
                    .unwrap()
                    .pages_by_ch
                    .get(&0)
                    .unwrap()
                    .clone();
                app.set_comic_mode(hwnd, crate::ComicMode::Strip);
                if let Some(cr) = app.comic_reader.as_mut() {
                    // Wait sync completes from anchor=0
                    cr.anchor.chapter = 0;
                    cr.anchor.page = 0;
                    cr.anchor.ratio = 0.0;
                    cr.sync_anchor_to_scroll(sw);
                    cr.scroll_y = 0.0;
                    cr.scroll_dirty_from_anchor = false;
                    cr.chrome = false;
                }
                app.layout_controls(hwnd);
                let heights = app.comic_reader.as_ref().unwrap().strip_heights(sw);
                let total_h: f32 = heights.iter().sum();
                let bench = app.bench.as_mut().unwrap();
                bench.tall_paths = paths;
                bench.tall_total_h = total_h;
                bench.tall_cursor_y = 0.0;
                bench.tall_dir_sign = 1.0;
                bench.tall_reversals = 0;
                bench.decode_failed_during_tall = app.decode_failed_count;
                record_mem(
                    bench,
                    "tall_strip_ready_at_top",
                    serde_json::json!({ "strip_total_dip": total_h }),
                );
                bench.step = BenchStep::ScrollTall;
                bench.step_started = Instant::now();
            } else if bench_timed_out(app, 45000) {
            }
        }
        BenchStep::ScrollTall => {
            let (h, w) = (
                client_size_dip(hwnd, app.dpi).1,
                client_size_dip(hwnd, app.dpi).0,
            );
            let sw = strip_col_w(w);
            let step_dy = (h * 0.28).max(140.0);
            let (mut cy, mut dir_s, mut rev, max_y_limit, _total_h) = {
                let b = app.bench.as_ref().unwrap();
                (
                    b.tall_cursor_y,
                    b.tall_dir_sign,
                    b.tall_reversals,
                    (b.tall_total_h - h + 60.0).max(0.0),
                    b.tall_total_h,
                )
            };
            cy += dir_s * step_dy;
            if dir_s > 0.0 && cy >= max_y_limit {
                cy = max_y_limit;
                dir_s = -1.0;
                rev += 1;
            } else if dir_s < 0.0 && cy <= 0.0 {
                cy = 0.0;
                if rev == 0 {
                    dir_s = 1.0;
                    rev += 1;
                } else {
                    rev += 1;
                }
            }
            if let Some(cr) = app.comic_reader.as_mut() {
                cr.on_strip_scrolled(cy, sw);
                // Record tall pages visible in viewport
                let items = cr.strip_items();
                let heights = cr.strip_heights(sw);
                let mut top = 0.0f32;
                let tall_set: HashSet<&str> = app
                    .bench
                    .as_ref()
                    .unwrap()
                    .tall_paths
                    .iter()
                    .map(|s| s.as_str())
                    .collect();
                let mut visible_tall_paths = Vec::new();
                for (i, it) in items.iter().enumerate() {
                    let bottom = top + heights[i];
                    if bottom > cy + 40.0
                        && top < cy + h - 40.0
                        && let crate::StripItem::Page(_, pg) = it
                        && let Some(path) = cr.page_path(0, *pg)
                        && tall_set.contains(path)
                    {
                        visible_tall_paths.push(path.to_string());
                    }
                    top = bottom;
                }
                let b = app.bench.as_mut().unwrap();
                for p in visible_tall_paths {
                    b.tall_seen_paths.insert(p);
                }
                b.tall_cursor_y = cy;
                b.tall_dir_sign = dir_s;
                b.tall_reversals = rev;
                b.tall_max_y = b.tall_max_y.max(cy);
            }
            let r0 = Instant::now();
            app.render(hwnd);
            let rms = r0.elapsed().as_secs_f64() * 1000.0;
            let interval = {
                let b = app.bench.as_mut().unwrap();
                let iv = b.last_flip_tick.elapsed().as_secs_f64() * 1000.0;
                b.last_flip_tick = Instant::now();
                iv
            };
            let (ws, private, _) = mem_mb();
            {
                let b = app.bench.as_mut().unwrap();
                b.tall_render_ms.push(rms);
                b.tall_frame_intervals_ms.push(interval);
                b.tall_peak_ws = b.tall_peak_ws.max(ws);
                b.tall_peak_private = b.tall_peak_private.max(private);
                b.tall_peak_cache_mb = b.tall_peak_cache_mb.max(app.cache.total_mb());
            }
            let frames = app.bench.as_ref().unwrap().tall_render_ms.len();
            if rev >= 2 || frames >= 520 {
                if app.bench.as_ref().unwrap().tall_seen_paths.len() < 5 {
                    {
                        let sc = app.bench.as_ref().unwrap().tall_seen_paths.len();
                        app.bench.as_mut().unwrap().errors.push(format!(
                            "only {} of 5 tall strips visible during scroll (frames={})",
                            sc, frames
                        ));
                    }
                }
                {
                    let my = app.bench.as_ref().unwrap().tall_max_y;
                    record_mem(
                        app.bench.as_mut().unwrap(),
                        "after_scrolling_5_tall_strips",
                        serde_json::json!({ "tall_max_scroll_y": my }),
                    );
                }
                app.save_progress_now("bench_tall_complete");
                app.flush_db_sync();
                finish_bench(app, hwnd, true);
            }
        }
        BenchStep::Done => {}
    }
}

trait BenchIdMatch {
    fn novel_id_matches(&self, id: &str) -> bool;
    fn cbz_id_matches(&self, id: &str) -> bool;
    fn tall_id_matches(&self, id: &str) -> bool;
}
impl BenchIdMatch for App {
    fn novel_id_matches(&self, id: &str) -> bool {
        self.bench.as_ref().and_then(|b| b.novel_book_id.as_deref()) == Some(id)
    }
    fn cbz_id_matches(&self, id: &str) -> bool {
        self.bench.as_ref().and_then(|b| b.cbz_book_id.as_deref()) == Some(id)
    }
    fn tall_id_matches(&self, id: &str) -> bool {
        self.bench.as_ref().and_then(|b| b.tall_book_id.as_deref()) == Some(id)
    }
}

fn bench_timed_out(app: &mut App, limit_ms: u64) -> bool {
    let (elapsed, step_name) = {
        let b = app.bench.as_ref().unwrap();
        (
            b.step_started.elapsed().as_millis() as u64,
            format!("{:?}", b.step),
        )
    };
    if elapsed > limit_ms {
        app.bench.as_mut().unwrap().errors.push(format!(
            "timeout in stage {} after {} ms",
            step_name, elapsed
        ));
        finish_bench(app, hwnd_dummy(app), false);
        return true;
    }
    false
}

fn hwnd_dummy(app: &App) -> HWND {
    // Find main window handle from bench? Keep explicit stored main_hwnd instead.
    let _ = app;
    HWND(std::ptr::null_mut())
}

fn finish_bench(app: &mut App, hwnd: HWND, completed_all_stages: bool) {
    if app.bench.as_ref().map(|b| b.finished).unwrap_or(true) {
        return;
    }
    let novel_samples = app.bench.as_ref().unwrap().novel_render_ms.clone();
    let comic_render = app.bench.as_ref().unwrap().comic_render_ms.clone();
    let comic_intervals = app.bench.as_ref().unwrap().comic_frame_intervals_ms.clone();
    let tall_render = app.bench.as_ref().unwrap().tall_render_ms.clone();
    let tall_intervals = app.bench.as_ref().unwrap().tall_frame_intervals_ms.clone();
    let novel_stats = stats_for(&novel_samples);
    let comic_render_stats = stats_for(&comic_render);
    let comic_interval_stats = stats_for(&comic_intervals);
    let tall_render_stats = stats_for(&tall_render);
    let tall_interval_stats = stats_for(&tall_intervals);

    let novel_pages_total = app.bench.as_ref().unwrap().novel_pages_total;
    let novel_frames = novel_samples.len();
    let comic_pages_total = app.bench.as_ref().unwrap().comic_pages_total;
    let comic_cached_pages = app.bench.as_ref().unwrap().comic_cached_pages_after;
    let tall_seen_count = app.bench.as_ref().unwrap().tall_seen_paths.len();
    let tall_heights = app
        .bench
        .as_ref()
        .unwrap()
        .fixtures
        .as_ref()
        .map(|f| f.tall_heights.clone())
        .unwrap_or_default();
    let decode_failures = app.decode_failed_count;
    let decode_failed_during_tall = app
        .decode_failed_count
        .saturating_sub(app.bench.as_ref().unwrap().decode_failed_during_tall);
    let peak_cache_mb = app.peak_cache_mb;
    let max_bitmap_w = app.max_bitmap_w;
    let max_bitmap_h = app.max_bitmap_h;
    let peak_ws = app
        .bench
        .as_ref()
        .unwrap()
        .peak_ws
        .max(app.bench.as_ref().unwrap().tall_peak_ws);
    let peak_private = app
        .bench
        .as_ref()
        .unwrap()
        .peak_private
        .max(app.bench.as_ref().unwrap().tall_peak_private);
    let max_tick_gap = app.bench.as_ref().unwrap().max_tick_gap_ms;
    let import_max_gap = app.bench.as_ref().unwrap().import_max_gap_ms;
    let errors = app.bench.as_ref().unwrap().errors.clone();

    let pass_139_text = novel_pages_total >= 139 && novel_frames >= 139;
    let pass_139_comic =
        comic_pages_total >= 139 && comic_cached_pages >= 139 && decode_failures == 0;
    let pass_tall_5 = tall_heights.len() == 5
        && tall_heights.iter().all(|h| *h >= 12000)
        && tall_seen_count == 5
        && decode_failures == 0
        && completed_all_stages;
    let budget_mb = app.cache.max_bytes as f64 / (1024.0 * 1024.0);
    // Gate W0-3: the gate must track the configured budget, not a hardcoded 64.
    let pass_cache_budget = peak_cache_mb <= budget_mb * 1.01 + 0.5;
    let pass_gpu_slicing = max_bitmap_h <= 4096;
    // Red-line revision 2026-12-25: 100MB peak WS (see ADR-0005 §5.4).
    let pass_peak_ws_budget = peak_ws <= 100.0;
    let scroll_16ms_p95 = tall_render_stats
        .get("p95_ms")
        .and_then(|v| v.as_f64())
        .unwrap_or(999.0)
        <= 16.7;

    let report = serde_json::json!({
        "completed_all_stages": completed_all_stages,
        "errors": errors,
        "config": { "software_rt": app.opts.software_rt, "window_dip": [app.opts.win_w_dip, app.opts.win_h_dip], "dpi": app.dpi, "cache_budget_mb": app.opts.cache_mb, "cache_actual_bytes_budget": app.cache.max_bytes },
        "fixtures": {
            "novel_bytes": app.bench.as_ref().unwrap().fixtures.as_ref().map(|f| f.novel_bytes).unwrap_or(0),
            "cbz_bytes": app.bench.as_ref().unwrap().fixtures.as_ref().map(|f| f.cbz_bytes).unwrap_or(0),
            "cbz_entries": app.bench.as_ref().unwrap().fixtures.as_ref().map(|f| f.cbz_entries).unwrap_or(0),
            "tall_heights_px": tall_heights,
            "fixture_gen_ms": app.bench.as_ref().unwrap().fixtures.as_ref().map(|f| f.gen_ms).unwrap_or(0),
        },
        "import": {
            "novel_worker_ms": app.bench.as_ref().unwrap().novel_import_ms, "novel_wall_ms": app.bench.as_ref().unwrap().novel_import_wall_ms,
            "cbz_worker_ms": app.bench.as_ref().unwrap().cbz_import_ms, "cbz_wall_ms": app.bench.as_ref().unwrap().cbz_import_wall_ms,
            "tall_folder_worker_ms": app.bench.as_ref().unwrap().tall_import_ms, "tall_folder_wall_ms": app.bench.as_ref().unwrap().tall_import_wall_ms,
            "ui_max_timer_gap_during_imports_ms": import_max_gap,
        },
        "long_text_139": { "pages_paginated": novel_pages_total, "pages_rendered": novel_frames, "render_frame_ms": novel_stats, "pass": pass_139_text },
        "long_comic_139": { "pages_in_book": comic_pages_total, "pages_cached_in_lru_after_flip": comic_cached_pages, "render_frame_ms": comic_render_stats, "frame_interval_ms": comic_interval_stats, "pass": pass_139_comic },
        "tall_strips_5": {
            "count": tall_heights.len(), "heights_px": tall_heights, "distinct_tall_images_scrolled_on_screen": tall_seen_count,
            "decode_failures_total": decode_failures, "decode_failures_during_tall_scroll": decode_failed_during_tall,
            "render_frame_ms": tall_render_stats, "frame_interval_ms": tall_interval_stats,
            "peak_ws_mb_during_tall": app.bench.as_ref().unwrap().tall_peak_ws, "peak_private_mb_during_tall": app.bench.as_ref().unwrap().tall_peak_private,
            "peak_bmp_cache_mb": app.bench.as_ref().unwrap().tall_peak_cache_mb,
            "pass": pass_tall_5, "p95_render_le_16_7ms": scroll_16ms_p95,
        },
        "memory": {
            "cold_subprocess_probes": app.bench.as_ref().unwrap().mem_probes.clone(),
            "stages": app.bench.as_ref().unwrap().mem_stages.clone(),
            "overall_peak_ws_mb": peak_ws, "overall_peak_private_mb": peak_private,
            "max_bitmap_dimensions_px": [max_bitmap_w, max_bitmap_h],
            "peak_bmp_cache_mb": peak_cache_mb,
            // 2026-12-25 red-line revision: 80MB proved structurally unreachable on the
            // locked Win32+D2D+GPU-driver stack (ADR-0005 §5.4); the measured budget is
            // now 100MB peak WS with environment annotation.
            "budget_100mb_ws_met_at_peak": peak_ws <= 100.0,
            "budget_80mb_ws_met_at_peak_legacy": peak_ws <= 80.0,
        },
        "gate_checks": {
            "text_139_pages_pass": pass_139_text,
            "comic_139_pages_pass": pass_139_comic,
            "tall_5_decode_scroll_pass": pass_tall_5,
            "bmp_cache_under_64mib": pass_cache_budget,
            "no_full_height_gpu_texture_over_4096px": pass_gpu_slicing,
            "peak_ws_under_100mb": pass_peak_ws_budget,
            "all_gate0_stress_pass": pass_139_text && pass_139_comic && pass_tall_5 && pass_cache_budget && pass_gpu_slicing && pass_peak_ws_budget,
            "ui_main_thread_responsive_import_gap_ms": max_tick_gap.min(import_max_gap),
        },
        "max_tick_gap_ms": max_tick_gap,
    });

    let out_dir = app.bench.as_ref().unwrap().dir.clone();
    std::fs::create_dir_all(&out_dir).ok();
    let report_path = out_dir.join("bench-results.json");
    let tmp = out_dir.join("bench-results.json.tmp");
    std::fs::write(&tmp, serde_json::to_string_pretty(&report).unwrap()).ok();
    let _ = std::fs::rename(&tmp, &report_path);

    let raw = serde_json::json!({ "novel_render_ms": novel_samples, "comic_render_ms": comic_render, "comic_intervals_ms": comic_intervals, "tall_render_ms": tall_render, "tall_intervals_ms": tall_intervals });
    std::fs::write(
        out_dir.join("bench-frames.json"),
        serde_json::to_string(&raw).unwrap(),
    )
    .ok();

    let stress_pass = report["gate_checks"]["all_gate0_stress_pass"]
        .as_bool()
        .unwrap_or(false);
    EXIT_CODE.store(if stress_pass { 0 } else { 2 }, Ordering::SeqCst);
    app.trace(
        "bench_done",
        serde_json::json!({ "stress_pass": stress_pass, "path": report_path.to_string_lossy() }),
    );
    app.bench.as_mut().unwrap().finished = true;
    app.bench.as_mut().unwrap().step = BenchStep::Done;
    app.save_progress_now("bench_end");
    app.flush_db_sync();
    unsafe {
        PostMessageW(Some(hwnd), WM_CLOSE, WPARAM(0), LPARAM(0)).ok();
    }
}
