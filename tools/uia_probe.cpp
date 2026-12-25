// Raw COM IUIAutomation probe for Gate W0-1 (ADR-0005).
//
// Why this exists: the .NET UIAutomationClient wrapper reported an empty tree for
// every Win32 window on this machine, including a plain EDIT/BUTTON window. That
// makes the wrapper useless for deciding whether WE are missing an accessibility
// provider. This probe talks to IUIAutomation through raw COM, so:
//   - if standard Win32 controls resolve to Edit/Button here, the environment is
//     fine and the earlier empty tree was a wrapper problem;
//   - if they still resolve to Pane with no children, the machine itself cannot
//     expose MSAA to UIA and provider work must be verified another way.
//
// Output is line oriented plain text so there is nothing to escape.
//
// Usage:
//   uia_probe.exe <hwnd-decimal>   dump an existing window
//   uia_probe.exe --std            create an EDIT+BUTTON window and dump it

#include <windows.h>
#include <UIAutomation.h>
#include <stdio.h>
#include <stdlib.h>

static void to_utf8(const wchar_t* src, char* dst, int cap)
{
    dst[0] = 0;
    if (!src || cap <= 1) return;
    int n = WideCharToMultiByte(CP_UTF8, 0, src, -1, dst, cap - 1, NULL, NULL);
    if (n <= 0) dst[0] = 0;
}

static const char* ct_name(CONTROLTYPEID ct)
{
    switch (ct)
    {
    case UIA_ButtonControlTypeId: return "Button";
    case UIA_EditControlTypeId: return "Edit";
    case UIA_TextControlTypeId: return "Text";
    case UIA_WindowControlTypeId: return "Window";
    case UIA_PaneControlTypeId: return "Pane";
    case UIA_DocumentControlTypeId: return "Document";
    case UIA_ListControlTypeId: return "List";
    case UIA_ListItemControlTypeId: return "ListItem";
    case UIA_ImageControlTypeId: return "Image";
    case UIA_GroupControlTypeId: return "Group";
    case UIA_CustomControlTypeId: return "Custom";
    default: return "Other";
    }
}

static int node_value = 0;
static int node_invoke = 0;

static void dump_one(IUIAutomationElement* el, int depth)
{
    CONTROLTYPEID ct = UIA_CustomControlTypeId;
    el->get_CurrentControlType(&ct);
    BSTR name = NULL;
    BSTR cls = NULL;
    el->get_CurrentName(&name);
    el->get_CurrentClassName(&cls);
    BOOL focus = FALSE;
    el->get_CurrentIsKeyboardFocusable(&focus);
    RECT rc = { 0, 0, 0, 0 };
    el->get_CurrentBoundingRectangle(&rc);

    void* pv = NULL;
    void* pi = NULL;
    HRESULT hv = el->GetCurrentPatternAs(UIA_ValuePatternId, __uuidof(IUIAutomationValuePattern), &pv);
    HRESULT hi = el->GetCurrentPatternAs(UIA_InvokePatternId, __uuidof(IUIAutomationInvokePattern), &pi);
    node_value = (SUCCEEDED(hv) && pv) ? 1 : 0;
    node_invoke = (SUCCEEDED(hi) && pi) ? 1 : 0;

    char nb[512];
    char cb[256];
    to_utf8(name, nb, (int)sizeof(nb));
    to_utf8(cls, cb, (int)sizeof(cb));
    printf("%*sNODE depth=%d ct=%s name=[%s] class=[%s] focus=%d value=%d invoke=%d rect=%ld,%ld,%ld,%ld\n",
           depth * 2, "", depth, ct_name(ct), nb, cb, focus ? 1 : 0, node_value, node_invoke,
           (long)rc.left, (long)rc.top, (long)rc.right, (long)rc.bottom);

    if (pv) ((IUIAutomationValuePattern*)pv)->Release();
    if (pi) ((IUIAutomationInvokePattern*)pi)->Release();
    if (name) SysFreeString(name);
    if (cls) SysFreeString(cls);
}

static int probe(HWND hwnd)
{
    HRESULT hr = CoInitializeEx(NULL, COINIT_MULTITHREADED);
    if (FAILED(hr) && hr != RPC_E_CHANGED_MODE)
    {
        printf("FAIL coinit=0x%08lx\n", (unsigned long)hr);
        return 2;
    }
    IUIAutomation* uia = NULL;
    hr = CoCreateInstance(__uuidof(CUIAutomation), NULL, CLSCTX_INPROC_SERVER,
                          __uuidof(IUIAutomation), (void**)&uia);
    if (FAILED(hr) || !uia)
    {
        printf("FAIL cocreate=0x%08lx\n", (unsigned long)hr);
        return 2;
    }
    IUIAutomationElement* root = NULL;
    hr = uia->ElementFromHandle(hwnd, &root);
    if (FAILED(hr) || !root)
    {
        printf("FAIL elementfromhandle=0x%08lx\n", (unsigned long)hr);
        uia->Release();
        return 2;
    }
    printf("OK hwnd=%lld\n", (long long)(intptr_t)hwnd);
    dump_one(root, 0);

    IUIAutomationCondition* cond = NULL;
    uia->CreateTrueCondition(&cond);
    IUIAutomationElementArray* arr = NULL;
    int count = 0;
    if (cond && SUCCEEDED(root->FindAll(TreeScope_Descendants, cond, &arr)) && arr)
    {
        arr->get_Length(&count);
    }
    printf("DESC n=%d\n", count);

    int edits = 0;
    int buttons = 0;
    int roundtrip = 0;
    for (int i = 0; i < count; i++)
    {
        IUIAutomationElement* el = NULL;
        if (FAILED(arr->GetElement(i, &el)) || !el) continue;
        dump_one(el, 1);
        if (node_value) edits++;
        if (node_invoke) buttons++;
        if (node_value && !roundtrip)
        {
            void* pv = NULL;
            if (SUCCEEDED(el->GetCurrentPatternAs(UIA_ValuePatternId, __uuidof(IUIAutomationValuePattern), &pv)) && pv)
            {
                IUIAutomationValuePattern* vpat = (IUIAutomationValuePattern*)pv;
                if (SUCCEEDED(vpat->SetValue(L"UIA-RAW-OK")))
                {
                    BSTR v = NULL;
                    if (SUCCEEDED(vpat->get_CurrentValue(&v)) && v)
                    {
                        char vb[128];
                        to_utf8(v, vb, (int)sizeof(vb));
                        printf("ROUNDTRIP value=[%s]\n", vb);
                        if (wcscmp(v, L"UIA-RAW-OK") == 0) roundtrip = 1;
                        SysFreeString(v);
                    }
                }
                vpat->Release();
            }
        }
        el->Release();
    }

    printf("SUMMARY descendants=%d edits=%d buttons=%d value_roundtrip=%d\n", count, edits, buttons, roundtrip);
    if (arr) arr->Release();
    if (cond) cond->Release();
    root->Release();
    uia->Release();
    CoUninitialize();
    return count > 0 ? 0 : 1;
}

static LRESULT CALLBACK std_proc(HWND h, UINT m, WPARAM w, LPARAM l)
{
    if (m == WM_CREATE)
    {
        CreateWindowExW(0, L"EDIT", L"std edit",
                        WS_CHILD | WS_VISIBLE | WS_BORDER | ES_LEFT,
                        20, 20, 320, 28, h, (HMENU)1, NULL, NULL);
        CreateWindowExW(0, L"BUTTON", L"standard button",
                        WS_CHILD | WS_VISIBLE | BS_PUSHBUTTON,
                        20, 60, 180, 32, h, (HMENU)2, NULL, NULL);
        return 0;
    }
    if (m == WM_CLOSE) { DestroyWindow(h); return 0; }
    if (m == WM_DESTROY) { PostQuitMessage(0); return 0; }
    return DefWindowProcW(h, m, w, l);
}

static HWND g_hwnd = NULL;

static DWORD WINAPI probe_thread(LPVOID p)
{
    (void)p;
    Sleep(1400);
    printf("STD pid=%lu\n", (unsigned long)GetCurrentProcessId());
    int rc = probe(g_hwnd);
    printf("STD rc=%d\n", rc);
    PostMessageW(g_hwnd, WM_CLOSE, 0, 0);
    return 0;
}

static int run_std()
{
    WNDCLASSW wc = { 0 };
    wc.lpfnWndProc = std_proc;
    wc.hInstance = GetModuleHandleW(NULL);
    wc.lpszClassName = L"StackViewUiaStdProbe";
    wc.hbrBackground = (HBRUSH)(COLOR_WINDOW + 1);
    RegisterClassW(&wc);
    g_hwnd = CreateWindowExW(WS_EX_NOACTIVATE | WS_EX_TOOLWINDOW, L"StackViewUiaStdProbe",
                             L"UIA standard control probe", WS_OVERLAPPEDWINDOW,
                             80, 80, 520, 240, NULL, NULL, wc.hInstance, NULL);
    if (!g_hwnd)
    {
        printf("FAIL createwindow\n");
        return 2;
    }
    ShowWindow(g_hwnd, SW_SHOWNOACTIVATE);
    UpdateWindow(g_hwnd);
    HANDLE t = CreateThread(NULL, 0, probe_thread, NULL, 0, NULL);
    MSG msg;
    while (GetMessageW(&msg, NULL, 0, 0) > 0)
    {
        TranslateMessage(&msg);
        DispatchMessageW(&msg);
    }
    if (t) { WaitForSingleObject(t, 20000); CloseHandle(t); }
    return 0;
}

int main(int argc, char** argv)
{
    SetProcessDpiAwarenessContext(DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2);
    if (argc >= 2 && strcmp(argv[1], "--std") == 0) return run_std();
    if (argc < 2)
    {
        printf("usage: uia_probe.exe <hwnd-decimal> | --std\n");
        return 2;
    }
    HWND hwnd = (HWND)(intptr_t)_strtoi64(argv[1], NULL, 10);
    if (!IsWindow(hwnd))
    {
        printf("FAIL not-a-window\n");
        return 2;
    }
    return probe(hwnd);
}
