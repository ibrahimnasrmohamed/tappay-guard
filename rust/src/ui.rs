//! Full Rust-rendered UI Engine for Tap Pay Guard v4.0 (Rust Edition).
//! Generates the entire interactive Dark Glassmorphism UI (Bilingual AR RTL / EN LTR)
//! directly from compiled native Rust (`libtappay_rust.so`).

use crate::core::engine_banner;

pub fn render_app_html() -> String {
    let banner = engine_banner();
    HTML_TEMPLATE.replace("__RUST_ENGINE_BANNER__", &banner)
}

const HTML_TEMPLATE: &str = r##"<!DOCTYPE html>
<html lang="ar" dir="rtl">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
<title>Tap Pay Guard — Rust Edition</title>
<style>
  :root {
    --safe-top: 28px;
    --safe-bottom: 18px;
    --bg: #070B14;
    --card: rgba(15, 23, 42, 0.84);
    --card-border: rgba(148, 163, 184, 0.14);
    --surface: rgba(30, 41, 59, 0.72);
    --text: #F8FAFC;
    --muted: #94A3B8;
    --emerald: #10B981;
    --emerald-soft: rgba(16, 185, 129, 0.16);
    --amber: #F59E0B;
    --amber-soft: rgba(245, 158, 11, 0.16);
    --blue: #3B82F6;
    --blue-soft: rgba(59, 130, 246, 0.16);
    --rose: #F43F5E;
    --rust: #F97316;
  }

  * {
    box-sizing: border-box;
    -webkit-tap-highlight-color: transparent;
    user-select: none;
  }

  html, body {
    margin: 0;
    padding: 0;
    width: 100%;
    max-width: 100vw;
    background: var(--bg);
    color: var(--text);
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, "Noto Sans Arabic", sans-serif;
    min-height: 100vh;
    overflow-x: hidden;
  }

  body {
    background:
      radial-gradient(circle at 15% 0%, rgba(16, 185, 129, 0.14) 0%, transparent 45%),
      radial-gradient(circle at 88% 12%, rgba(249, 115, 22, 0.10) 0%, transparent 38%),
      #070B14;
    padding: calc(var(--safe-top) + 10px) 15px calc(var(--safe-bottom) + 22px);
  }

  .header {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
    margin-bottom: 12px;
  }

  .brand {
    display: flex;
    align-items: center;
    gap: 10px;
    min-width: 0;
  }

  .brand-icon {
    width: 42px;
    height: 42px;
    border-radius: 14px;
    background: linear-gradient(135deg, #10B981, #059669);
    display: flex;
    align-items: center;
    justify-content: center;
    box-shadow: 0 6px 20px rgba(16, 185, 129, 0.28);
    flex-shrink: 0;
  }

  .brand-text h1 {
    margin: 0;
    font-size: 18px;
    font-weight: 800;
    letter-spacing: -0.2px;
    line-height: 1.2;
  }

  .brand-sub {
    display: flex;
    align-items: center;
    gap: 6px;
    margin-top: 3px;
    font-size: 11px;
    color: var(--muted);
    flex-wrap: wrap;
  }

  .rust-badge {
    display: inline-flex;
    align-items: center;
    gap: 4px;
    padding: 2px 7px;
    border-radius: 999px;
    background: rgba(249, 115, 22, 0.15);
    border: 1px solid rgba(249, 115, 22, 0.35);
    color: #FDBA74;
    font-size: 10px;
    font-weight: 700;
    direction: ltr;
  }

  .lang-btn {
    border: 1px solid var(--card-border);
    background: var(--surface);
    color: var(--text);
    border-radius: 12px;
    padding: 8px 13px;
    font-size: 12.5px;
    font-weight: 800;
    cursor: pointer;
    flex-shrink: 0;
  }
  .lang-btn:active { transform: scale(0.95); }

  .top-nav {
    display: grid;
    grid-template-columns: repeat(4, minmax(0, 1fr));
    gap: 7px;
    margin-bottom: 14px;
  }

  .nav-pill {
    min-width: 0;
    width: 100%;
    border: 1px solid var(--card-border);
    background: var(--card);
    color: #E2E8F0;
    border-radius: 12px;
    padding: 9px 4px;
    font-size: 11.5px;
    font-weight: 700;
    text-align: center;
    cursor: pointer;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  .nav-pill:active { transform: scale(0.96); }
  .nav-pill.ok {
    background: var(--emerald-soft);
    border-color: rgba(16, 185, 129, 0.38);
    color: #A7F3D0;
  }
  .nav-pill.warn {
    background: var(--amber-soft);
    border-color: rgba(245, 158, 11, 0.45);
    color: #FDE68A;
  }

  .card {
    background: var(--card);
    border: 1px solid var(--card-border);
    border-radius: 20px;
    padding: 15px;
    margin-bottom: 13px;
    backdrop-filter: blur(12px);
  }

  .card-perm {
    border-color: rgba(245, 158, 11, 0.38);
    background: linear-gradient(180deg, rgba(245, 158, 11, 0.08), rgba(15, 23, 42, 0.88));
  }

  .card-hero {
    position: relative;
    overflow: hidden;
  }
  .card-hero.pay-active {
    border-color: rgba(16, 185, 129, 0.45);
    background: linear-gradient(180deg, rgba(16, 185, 129, 0.13), rgba(15, 23, 42, 0.90));
  }
  .card-hero.pay-drift {
    border-color: rgba(245, 158, 11, 0.50);
    background: linear-gradient(180deg, rgba(245, 158, 11, 0.12), rgba(15, 23, 42, 0.90));
  }

  .row-between {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 8px;
    flex-wrap: wrap;
  }

  .badge {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    padding: 5px 11px;
    border-radius: 999px;
    font-size: 12px;
    font-weight: 800;
  }
  .badge-blue { background: var(--blue-soft); color: #BFDBFE; border: 1px solid rgba(59,130,246,0.35); }
  .badge-ok { background: var(--emerald-soft); color: #A7F3D0; border: 1px solid rgba(16,185,129,0.40); }
  .badge-warn { background: var(--amber-soft); color: #FDE68A; border: 1px solid rgba(245,158,11,0.45); }
  .badge-click { cursor: pointer; }

  .dot {
    width: 8px;
    height: 8px;
    border-radius: 50%;
    background: currentColor;
  }

  .hero-desc {
    margin: 10px 0 12px;
    font-size: 13px;
    line-height: 1.55;
    color: #CBD5E1;
  }

  .timer-live {
    display: none;
    margin-bottom: 12px;
    padding: 9px 12px;
    border-radius: 12px;
    background: rgba(16, 185, 129, 0.12);
    border: 1px solid rgba(16, 185, 129, 0.30);
    color: #6EE7B7;
    font-size: 12.5px;
    font-weight: 700;
    text-align: center;
  }

  .btn {
    width: 100%;
    border: none;
    border-radius: 15px;
    padding: 14px 16px;
    font-size: 15px;
    font-weight: 800;
    cursor: pointer;
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 8px;
    transition: transform 0.1s ease;
  }
  .btn:active { transform: scale(0.98); }

  .btn-pay {
    background: linear-gradient(135deg, #10B981, #059669);
    color: #FFFFFF;
    box-shadow: 0 8px 22px rgba(16, 185, 129, 0.28);
  }
  .btn-restore {
    background: linear-gradient(135deg, #F59E0B, #D97706);
    color: #0B1120;
    box-shadow: 0 8px 22px rgba(245, 158, 11, 0.28);
  }
  .btn-warn {
    margin-top: 9px;
    background: rgba(244, 63, 94, 0.18);
    border: 1px solid rgba(244, 63, 94, 0.45);
    color: #FDA4AF;
    padding: 11px 14px;
    font-size: 13.5px;
  }
  .btn-soft {
    background: var(--surface);
    border: 1px solid var(--card-border);
    color: #E2E8F0;
    padding: 11px 12px;
    font-size: 13px;
    border-radius: 13px;
  }

  .btn-row {
    display: flex;
    gap: 8px;
    margin-top: 9px;
  }
  .btn-row > * { flex: 1; }

  .sec-title {
    margin: 0;
    font-size: 14.5px;
    font-weight: 800;
    color: var(--text);
  }
  .sec-sub {
    margin: 4px 0 11px;
    font-size: 12px;
    color: var(--muted);
    line-height: 1.45;
  }

  .link-btn {
    color: #34D399;
    font-size: 12.5px;
    font-weight: 800;
    background: rgba(16, 185, 129, 0.12);
    border: 1px solid rgba(16, 185, 129, 0.30);
    padding: 5px 10px;
    border-radius: 10px;
    cursor: pointer;
  }

  .banks-grid {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 8px;
    margin-bottom: 10px;
  }
  .bank-btn {
    min-width: 0;
    width: 100%;
    border: 1px solid rgba(59, 130, 246, 0.30);
    background: linear-gradient(135deg, rgba(30, 58, 138, 0.55), rgba(15, 23, 42, 0.85));
    color: #EFF6FF;
    border-radius: 13px;
    padding: 11px 10px;
    font-size: 12.5px;
    font-weight: 700;
    cursor: pointer;
    text-align: center;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
  .bank-btn:active { transform: scale(0.97); }

  .chips-grid {
    display: grid;
    grid-template-columns: repeat(4, minmax(0, 1fr));
    gap: 7px;
  }
  .chip {
    min-width: 0;
    width: 100%;
    border: 1px solid var(--card-border);
    background: var(--surface);
    color: #CBD5E1;
    border-radius: 12px;
    padding: 10px 4px;
    font-size: 12.5px;
    font-weight: 700;
    cursor: pointer;
    text-align: center;
  }
  .chip.active {
    background: linear-gradient(135deg, #10B981, #059669);
    border-color: #34D399;
    color: #FFFFFF;
  }

  .check-row {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
    padding: 10px 0;
    border-bottom: 1px solid rgba(148, 163, 184, 0.08);
  }
  .check-row:last-of-type { border-bottom: none; }

  .check-label {
    display: flex;
    align-items: center;
    gap: 10px;
    font-size: 13.5px;
    font-weight: 600;
    color: #E2E8F0;
    cursor: pointer;
    flex: 1;
  }
  .check-label input[type="checkbox"] {
    width: 19px;
    height: 19px;
    accent-color: #10B981;
    flex-shrink: 0;
  }

  .pill-state {
    font-size: 11px;
    font-weight: 800;
    padding: 4px 10px;
    border-radius: 999px;
    flex-shrink: 0;
  }
  .pill-on { background: rgba(59, 130, 246, 0.22); color: #93C5FD; border: 1px solid rgba(59,130,246,0.35); }
  .pill-off { background: rgba(16, 185, 129, 0.16); color: #6EE7B7; border: 1px solid rgba(16,185,129,0.35); }

  .saved-hint {
    margin-top: 8px;
    padding: 9px 11px;
    border-radius: 12px;
    background: rgba(148, 163, 184, 0.08);
    color: #CBD5E1;
    font-size: 12px;
    line-height: 1.5;
  }

  .adb-box {
    display: none;
    margin-top: 10px;
    padding: 10px;
    border-radius: 12px;
    background: #020617;
    border: 1px solid var(--card-border);
  }
  .adb-code {
    font-family: monospace;
    font-size: 11px;
    color: #6EE7B7;
    direction: ltr;
    word-break: break-all;
    margin-bottom: 8px;
    user-select: text;
  }

  .footer-engine {
    text-align: center;
    font-size: 11px;
    color: #64748B;
    margin-top: 6px;
    direction: ltr;
  }

  /* Bottom-sheet Modal */
  .modal-backdrop {
    position: fixed;
    inset: 0;
    background: rgba(2, 6, 23, 0.78);
    backdrop-filter: blur(6px);
    display: none;
    align-items: flex-end;
    justify-content: center;
    z-index: 99;
    padding: 12px 10px calc(var(--safe-bottom) + 10px);
  }
  .modal-backdrop.open { display: flex; }

  .modal-sheet {
    width: 100%;
    max-width: 520px;
    max-height: 86vh;
    background: #0F172A;
    border: 1px solid rgba(148, 163, 184, 0.20);
    border-radius: 24px;
    display: flex;
    flex-direction: column;
    overflow: hidden;
    box-shadow: 0 20px 50px rgba(0, 0, 0, 0.55);
  }
  .modal-head {
    padding: 15px 16px 12px;
    border-bottom: 1px solid rgba(148, 163, 184, 0.12);
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
  }
  .modal-title {
    margin: 0;
    font-size: 16px;
    font-weight: 800;
  }
  .modal-close {
    width: 32px;
    height: 32px;
    border-radius: 10px;
    border: 1px solid var(--card-border);
    background: var(--surface);
    color: #CBD5E1;
    font-size: 16px;
    cursor: pointer;
  }
  .modal-body {
    padding: 14px 16px 18px;
    overflow-y: auto;
    font-size: 13px;
    line-height: 1.6;
    color: #CBD5E1;
  }

  .step-card {
    background: rgba(2, 6, 23, 0.55);
    border: 1px solid var(--card-border);
    border-radius: 16px;
    padding: 12px;
    margin-bottom: 12px;
  }
  .step-head {
    font-size: 13.5px;
    font-weight: 800;
    color: #6EE7B7;
    margin-bottom: 5px;
  }
  .step-img {
    width: 100%;
    border-radius: 12px;
    margin-top: 8px;
    border: 1px solid rgba(148, 163, 184, 0.16);
    display: block;
  }

  .input-field {
    width: 100%;
    padding: 12px;
    border-radius: 12px;
    border: 1px solid rgba(148, 163, 184, 0.28);
    background: #020617;
    color: #F8FAFC;
    font-size: 15px;
    margin-top: 6px;
    margin-bottom: 12px;
    direction: ltr;
  }

  .log-box {
    background: #020617;
    border: 1px solid var(--card-border);
    border-radius: 14px;
    padding: 12px;
    font-family: monospace;
    font-size: 11.5px;
    color: #93C5FD;
    white-space: pre-wrap;
    word-break: break-word;
    max-height: 46vh;
    overflow-y: auto;
    user-select: text;
  }

  .bank-picker-item {
    display: flex;
    align-items: center;
    gap: 10px;
    padding: 10px 8px;
    border-bottom: 1px solid rgba(148, 163, 184, 0.08);
    cursor: pointer;
  }
  .bank-picker-item input { width: 19px; height: 19px; accent-color: #10B981; }
  .bank-picker-pkg { font-size: 11px; color: #64748B; direction: ltr; }
</style>
</head>
<body>

  <div class="header">
    <div class="brand">
      <div class="brand-icon">
        <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">
          <path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/>
          <path d="M9 12l2 2 4-4"/>
        </svg>
      </div>
      <div class="brand-text">
        <h1 id="appTitle">وضع الدفع السريع</h1>
        <div class="brand-sub">
          <span id="appSubtitle">v4.0 • NFC & Banking</span>
          <span class="rust-badge">🦀 Rust Native</span>
        </div>
      </div>
    </div>
    <button class="lang-btn" id="btnLang" onclick="callHost('toggleLang')">EN</button>
  </div>

  <div class="top-nav">
    <button class="nav-pill" id="navActivate" onclick="callHost('topActivate')">تفعيل</button>
    <button class="nav-pill" id="navBattery" onclick="openBatteryModal()">صحة البطارية</button>
    <button class="nav-pill" id="navGuide" onclick="openGuideModal()">التعليمات</button>
    <button class="nav-pill" id="navLog" onclick="openLogModal()">السجل</button>
  </div>

  <!-- One-time Activation Card -->
  <div class="card card-perm" id="cardPerm" style="display:none;">
    <div class="sec-title" id="permTitle" style="color:#FBBF24;"></div>
    <div class="sec-sub" id="permDesc" style="white-space:pre-line; color:#E2E8F0; margin-top:6px;"></div>
    <button class="btn btn-pay" id="btnWireless" onclick="callHost('startWireless')">⚡ تفعيل مباشر (التصحيح اللاسلكي)</button>
    <div class="btn-row">
      <button class="btn btn-soft" id="btnManualPair" onclick="openManualPairModal()">إدخال يدوي</button>
      <button class="btn btn-soft" id="btnShizuku" onclick="callHost('shizukuGrant')">عبر Shizuku</button>
      <button class="btn btn-soft" id="btnToggleAdb" onclick="toggleAdbBox()">كمبيوتر ▾</button>
    </div>
    <div class="adb-box" id="adbBox">
      <div class="adb-code">adb shell pm grant com.ibrahim.tappayguard android.permission.WRITE_SECURE_SETTINGS</div>
      <button class="btn btn-soft" id="btnCopyAdb" onclick="callHost('copyAdb')">نسخ أمر ADB</button>
    </div>
  </div>

  <!-- Main Pay Mode Card -->
  <div class="card card-hero" id="cardHero">
    <div class="row-between">
      <span class="badge badge-blue" id="modeBadge"><span class="dot"></span><span id="modeBadgeText">الوضع العادي</span></span>
      <span class="badge badge-ok badge-click" id="nfcBadge" onclick="callHost('openNfc')">NFC ✓</span>
    </div>
    <p class="hero-desc" id="modeDesc"></p>
    <div class="timer-live" id="timerLive"></div>
    <button class="btn btn-pay" id="btnMainToggle" onclick="callHost('togglePayMode')"></button>
    <button class="btn btn-warn" id="btnEnforce" style="display:none;" onclick="callHost('enforceLock')"></button>
  </div>

  <!-- Quick Banking Launcher -->
  <div class="card">
    <div class="row-between">
      <h2 class="sec-title" id="banksTitle"></h2>
      <button class="link-btn" id="btnManageBanks" onclick="openBankPickerModal()"></button>
    </div>
    <div class="sec-sub" id="banksSub"></div>
    <div class="banks-grid" id="banksGrid"></div>
    <div id="banksEmpty" style="display:none; font-size:12px; color:var(--muted); margin-bottom:10px;"></div>
    <label class="check-label" style="margin-top:4px;">
      <input type="checkbox" id="cbAutoLaunch" onchange="callHost('setOpt', 'opt_auto_launch:' + (this.checked?1:0))" />
      <span id="lblAutoLaunch"></span>
    </label>
  </div>

  <!-- Auto-Restore Timer -->
  <div class="card">
    <h2 class="sec-title" id="timerTitle"></h2>
    <div class="sec-sub" id="timerSub"></div>
    <div class="chips-grid">
      <button class="chip" id="t0" onclick="callHost('setTimer', '0')"></button>
      <button class="chip" id="t3" onclick="callHost('setTimer', '3')"></button>
      <button class="chip" id="t5" onclick="callHost('setTimer', '5')"></button>
      <button class="chip" id="t15" onclick="callHost('setTimer', '15')"></button>
    </div>
  </div>

  <!-- Settings & Live Readback -->
  <div class="card">
    <h2 class="sec-title" id="optsTitle" style="margin-bottom:6px;"></h2>

    <div class="check-row">
      <label class="check-label">
        <input type="checkbox" id="cbDev" onchange="callHost('setOpt', 'opt_dev:' + (this.checked?1:0))" />
        <span id="lblDev"></span>
      </label>
      <span class="pill-state" id="stDev"></span>
    </div>

    <div class="check-row">
      <label class="check-label">
        <input type="checkbox" id="cbAdb" onchange="callHost('setOpt', 'opt_adb:' + (this.checked?1:0))" />
        <span id="lblAdb"></span>
      </label>
      <span class="pill-state" id="stAdb"></span>
    </div>

    <div class="check-row">
      <label class="check-label">
        <input type="checkbox" id="cbAdbWifi" onchange="callHost('setOpt', 'opt_adb_wifi:' + (this.checked?1:0))" />
        <span id="lblAdbWifi"></span>
      </label>
      <span class="pill-state" id="stAdbWifi"></span>
    </div>

    <div class="check-row">
      <label class="check-label">
        <input type="checkbox" id="cbAcc" onchange="callHost('setOpt', 'opt_acc:' + (this.checked?1:0))" />
        <span id="lblAcc"></span>
      </label>
      <span class="pill-state" id="stAcc"></span>
    </div>

    <div class="saved-hint" id="savedHint" style="display:none;"></div>
  </div>

  <!-- Cube ACR & Helper Built-In Section -->
  <div class="card" id="cardCubeAcr">
    <div class="row-between">
      <h2 class="sec-title" id="cubeTitle">🎙️ Cube ACR — تسجيل المكالمات</h2>
      <span class="badge badge-blue" id="cubeStatusBadge">...</span>
    </div>
    <div class="sec-sub" id="cubeSub"></div>
    <div class="check-row" style="padding:7px 0;">
      <span style="font-size:13px; font-weight:700; color:#E2E8F0;" id="lblCubeMain">Cube ACR (التطبيق الأساسي)</span>
      <span class="pill-state" id="stCubeMain"></span>
    </div>
    <div class="check-row" style="padding:7px 0;">
      <span style="font-size:13px; font-weight:700; color:#E2E8F0;" id="lblCubeHelper">Cube ACR Helper (الأداة المساعدة)</span>
      <span class="pill-state" id="stCubeHelper"></span>
    </div>
    <div class="btn-row" style="margin-top:10px;">
      <button class="btn btn-pay" style="padding:11px 10px; font-size:12.5px;" id="btnCubeMain" onclick="callHost('downloadCubeAcr')"></button>
      <button class="btn btn-soft" style="padding:11px 10px; font-size:12.5px; border-color:rgba(16,185,129,0.40); color:#A7F3D0;" id="btnCubeHelper" onclick="callHost('downloadCubeHelper')"></button>
    </div>
    <div class="btn-row" style="margin-top:8px;">
      <button class="btn btn-soft" style="padding:9px 8px; font-size:12px;" id="btnCubeAcc" onclick="callHost('openAccSettings')"></button>
      <button class="btn btn-soft" style="padding:9px 8px; font-size:12px;" id="btnCubeOfficial" onclick="callHost('openCubeHelperPage')"></button>
    </div>
  </div>

  <button class="btn btn-soft" id="btnPinWidget" onclick="callHost('pinWidget')" style="margin-bottom:10px;"></button>
  <div class="footer-engine">🦀 Powered by __RUST_ENGINE_BANNER__</div>

  <!-- Universal Bottom-Sheet Modal -->
  <div class="modal-backdrop" id="modalBackdrop" onclick="if(event.target===this) closeModal()">
    <div class="modal-sheet">
      <div class="modal-head">
        <h3 class="modal-title" id="modalTitle"></h3>
        <button class="modal-close" onclick="closeModal()">✕</button>
      </div>
      <div class="modal-body" id="modalBody"></div>
    </div>
  </div>

<script>
let S = { en: false };
let adbBoxVisible = false;

function callHost(action, payload) {
  if (window.TapPayHost && window.TapPayHost.dispatch) {
    window.TapPayHost.dispatch(action, payload == null ? "" : String(payload));
  }
}

function setInsets(topDp, bottomDp) {
  document.documentElement.style.setProperty('--safe-top', Math.max(16, topDp) + 'px');
  document.documentElement.style.setProperty('--safe-bottom', Math.max(12, bottomDp) + 'px');
}

function toggleAdbBox() {
  adbBoxVisible = !adbBoxVisible;
  document.getElementById('adbBox').style.display = adbBoxVisible ? 'block' : 'none';
  document.getElementById('btnToggleAdb').textContent = S.en
    ? (adbBoxVisible ? 'PC ADB ▴' : 'PC ADB ▾')
    : (adbBoxVisible ? 'كمبيوتر ▴' : 'كمبيوتر ▾');
}

function openModal(title, html) {
  document.getElementById('modalTitle').textContent = title;
  document.getElementById('modalBody').innerHTML = html;
  document.getElementById('modalBackdrop').classList.add('open');
}

function closeModal() {
  document.getElementById('modalBackdrop').classList.remove('open');
}

function esc(str) {
  return String(str == null ? '' : str)
    .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
}

function applyState(state) {
  S = state;
  const en = !!state.en;
  document.documentElement.lang = en ? 'en' : 'ar';
  document.documentElement.dir = en ? 'ltr' : 'rtl';

  document.getElementById('appTitle').textContent = en ? 'Tap Pay Guard' : 'وضع الدفع السريع';
  document.getElementById('appSubtitle').textContent = en ? 'v4.2 • Rust Edition' : 'v4.2 • نسخة Rust';
  document.getElementById('btnLang').textContent = en ? 'عربي' : 'EN';

  const navAct = document.getElementById('navActivate');
  navAct.textContent = state.hasPerm ? (en ? 'Active ✓' : 'مفعّل ✓') : (en ? 'Setup ⚠' : 'تفعيل ⚠');
  navAct.className = 'nav-pill ' + (state.hasPerm ? 'ok' : 'warn');
  document.getElementById('navBattery').textContent = en ? 'Battery' : 'البطارية';
  document.getElementById('navGuide').textContent = en ? 'Guide' : 'التعليمات';
  document.getElementById('navLog').textContent = en ? 'Log' : 'السجل';

  // Perm card
  const showPerm = !state.hasPerm || !!state.manualShowPerm;
  document.getElementById('cardPerm').style.display = showPerm ? 'block' : 'none';
  const permTitle = document.getElementById('permTitle');
  permTitle.textContent = state.hasPerm
    ? (en ? 'App Activated & Ready ✓' : 'التطبيق مفعّل وجاهز ✓')
    : (en ? 'One-Time Activation (No PC, No Shizuku)' : 'تفعيل مباشر بدون Shizuku وبدون كمبيوتر');
  permTitle.style.color = state.hasPerm ? '#34D399' : '#FBBF24';
  document.getElementById('permDesc').textContent = state.hasPerm
    ? (en ? 'WRITE_SECURE_SETTINGS & WRITE_SETTINGS are active. Works completely offline forever.'
          : 'صلاحيتا WRITE_SECURE_SETTINGS وWRITE_SETTINGS مفعّلتان ويعمل التطبيق بدون إنترنت أو كمبيوتر للأبد.')
    : (en ? 'First-time setup (Android 11+):\n1) Tap "Direct Activation" below.\n2) Open Wireless Debugging → Pair with code, enter the 6 digits.\n3) Done forever!'
          : 'للمرة الأولى فقط (أندرويد 11+):\n1) دوس «تفعيل مباشر (التصحيح اللاسلكي)».\n2) افتح التصحيح اللاسلكي ← إقران بكود، واكتب الـ 6 أرقام في الإشعار.\n3) خلاص للأبد!');
  document.getElementById('btnWireless').style.display = state.hasPerm ? 'none' : 'flex';
  document.getElementById('btnWireless').textContent = en ? '⚡ Direct Activation (Wireless Debugging)' : '⚡ تفعيل مباشر (التصحيح اللاسلكي)';
  document.getElementById('btnManualPair').textContent = en ? 'Manual' : 'إدخال يدوي';
  document.getElementById('btnShizuku').style.display = state.hasPerm ? 'none' : 'flex';
  document.getElementById('btnShizuku').textContent = en ? 'Via Shizuku' : 'عبر Shizuku';
  document.getElementById('btnToggleAdb').textContent = en ? (adbBoxVisible ? 'PC ADB ▴' : 'PC ADB ▾') : (adbBoxVisible ? 'كمبيوتر ▴' : 'كمبيوتر ▾');
  document.getElementById('btnCopyAdb').textContent = en ? 'Copy ADB Command' : 'نسخ أمر ADB';

  // NFC badge
  const nfcEl = document.getElementById('nfcBadge');
  if (!state.nfcSupported) {
    nfcEl.style.display = 'none';
  } else {
    nfcEl.style.display = 'inline-flex';
    nfcEl.className = 'badge badge-click ' + (state.nfcEnabled ? 'badge-ok' : 'badge-warn');
    nfcEl.textContent = state.nfcEnabled ? (en ? 'NFC ON ✓' : 'NFC شغال ✓') : (en ? 'NFC OFF • Enable' : 'NFC مقفول • تشغيل');
  }

  // Hero card
  const hero = document.getElementById('cardHero');
  const mBadge = document.getElementById('modeBadge');
  const mText = document.getElementById('modeBadgeText');
  const mDesc = document.getElementById('modeDesc');
  const btnToggle = document.getElementById('btnMainToggle');
  const btnEnforce = document.getElementById('btnEnforce');

  if (state.payMode) {
    if (state.drifted && state.drifted.length > 0) {
      hero.className = 'card card-hero pay-drift';
      mBadge.className = 'badge badge-warn';
      mText.textContent = en ? 'Pay Mode — Drift Detected ⚠' : 'وضع الدفع — فيه حاجة شغالة ⚠';
      mDesc.textContent = (en ? 'Still ON: ' : 'لسه شغال: ') + state.drifted.join(' • ');
      btnEnforce.style.display = 'flex';
      btnEnforce.textContent = en ? ('Disable Remaining (' + state.drifted.length + ')') : ('اقفل الباقي الآن (' + state.drifted.length + ')');
    } else {
      hero.className = 'card card-hero pay-active';
      mBadge.className = 'badge badge-ok';
      mText.textContent = en ? 'Pay Mode Active ✓' : 'وضع الدفع شغال ✓';
      mDesc.textContent = en ? 'All selected settings are paused & verified — ready to pay safely.'
                             : 'كل الإعدادات اتقفلت واتأكدت منها — جاهز للدفع بأمان.';
      btnEnforce.style.display = 'none';
    }
    btnToggle.className = 'btn btn-restore';
    btnToggle.textContent = en ? '↩ Done — Restore All Settings' : '↩ خلّصت — رجّع كل الإعدادات';
  } else {
    hero.className = 'card card-hero';
    mBadge.className = 'badge badge-blue';
    mText.textContent = en ? 'Normal Mode' : 'الوضع العادي';
    mDesc.textContent = en ? 'Tap the button or pick a banking app below to pause settings temporarily.'
                           : 'دوس على الزرار أو اختار أي تطبيق بنكي تحت لقفل الإعدادات مؤقتاً.';
    btnToggle.className = 'btn btn-pay';
    btnToggle.textContent = en ? '🛡️ Enable Pay Mode (Disable All)' : '🛡️ فعّل وضع الدفع (اقفل الكل)';
    btnEnforce.style.display = 'none';
  }

  // Live timer text
  const tLive = document.getElementById('timerLive');
  if (state.timerLiveText) {
    tLive.style.display = 'block';
    tLive.textContent = '⏱ ' + state.timerLiveText;
  } else {
    tLive.style.display = 'none';
  }

  // Banks
  document.getElementById('banksTitle').textContent = en ? 'Quick Banking Launcher' : 'فتح سريع للتطبيقات البنكية';
  document.getElementById('banksSub').textContent = en ? 'Tap any bank app to disable settings & launch it immediately:'
                                                       : 'دوس على أي تطبيق بنكي — هيقفل كل الإعدادات ويفتحهولك مباشرة:';
  document.getElementById('btnManageBanks').textContent = en ? '+ Pick' : '+ اختيار';
  document.getElementById('lblAutoLaunch').textContent = en ? 'Auto-open first app when toggled from Widget'
                                                            : 'افتح أول تطبيق تلقائياً لما أضغط من الويدجت';
  document.getElementById('cbAutoLaunch').checked = !!state.optAutoLaunch;

  const grid = document.getElementById('banksGrid');
  const empty = document.getElementById('banksEmpty');
  grid.innerHTML = '';
  if (!state.banks || state.banks.length === 0) {
    empty.style.display = 'block';
    empty.textContent = en ? 'No banking apps selected — tap "+ Pick" to add Tap Pay or InstaPay.'
                           : 'مفيش تطبيقات بنكية مختارة — دوس «+ اختيار» عشان تضيف Tap Pay أو إنستاباي.';
  } else {
    empty.style.display = 'none';
    const pref = en ? 'Lock & Open ' : 'قفل وفتح ';
    state.banks.forEach(b => {
      const btn = document.createElement('button');
      btn.className = 'bank-btn';
      btn.textContent = pref + b.label;
      btn.onclick = () => callHost('launchBank', b.pkg);
      grid.appendChild(btn);
    });
  }

  // Timer chips
  document.getElementById('timerTitle').textContent = en ? 'Auto-Restore Timer' : 'مؤقّت الرجوع التلقائي';
  document.getElementById('timerSub').textContent = en ? 'Automatically restore settings if you forget after paying:'
                                                       : 'يرجّع وضع المطور وإمكانية الوصول تلقائياً لو نسيت:';
  document.getElementById('t0').textContent = en ? 'Off' : 'إيقاف';
  document.getElementById('t3').textContent = en ? '3 min' : '3 دقايق';
  document.getElementById('t5').textContent = en ? '5 min' : '5 دقايق';
  document.getElementById('t15').textContent = en ? '15 min' : '15 دقيقة';
  [0, 3, 5, 15].forEach(m => {
    document.getElementById('t' + m).className = 'chip' + (state.timerMinutes === m ? ' active' : '');
  });

  // Options & live statuses
  document.getElementById('optsTitle').textContent = en ? 'Settings to Pause & Restore' : 'إيه اللي يتقفل ويرجع؟';
  document.getElementById('lblDev').textContent = en ? 'Developer Options' : 'وضع المطور (Developer Options)';
  document.getElementById('lblAdb').textContent = en ? 'USB Debugging' : 'تصحيح أخطاء USB';
  document.getElementById('lblAdbWifi').textContent = en ? 'Wireless Debugging (ADB Wi-Fi)' : 'التصحيح اللاسلكي (Wireless ADB)';
  document.getElementById('lblAcc').textContent = en ? 'All Accessibility Services' : 'كل خدمات إمكانية الوصول';
  document.getElementById('cbDev').checked = !!state.optDev;
  document.getElementById('cbAdb').checked = !!state.optAdb;
  document.getElementById('cbAdbWifi').checked = !!state.optAdbWifi;
  document.getElementById('cbAcc').checked = !!state.optAcc;

  const onL = en ? 'ON' : 'شغال';
  const offL = en ? 'OFF' : 'مقفول';
  setPill('stDev', state.devOn, onL, offL);
  setPill('stAdb', state.adbOn, onL, offL);
  setPill('stAdbWifi', state.adbWifiOn, onL, offL);
  setPill('stAcc', state.accOn, state.accCount > 0 ? (state.accCount + ' ' + onL) : onL, offL);

  const hint = document.getElementById('savedHint');
  if (state.savedHint) {
    hint.style.display = 'block';
    hint.textContent = state.savedHint;
  } else {
    hint.style.display = 'none';
  }

  document.getElementById('btnPinWidget').textContent = en
    ? '➕ Add 1×1 Pay Mode Widget to Home Screen'
    : '➕ إضافة زرار «وضع الدفع» للشاشة الرئيسية (1×1)';

  // Cube ACR & Helper card
  const cubeMainOk = !!state.cubeAcrInstalled;
  const cubeHelperOk = !!state.cubeHelperInstalled;
  document.getElementById('cubeTitle').textContent = en ? '🎙️ Cube ACR — Call Recorder' : '🎙️ Cube ACR — تسجيل المكالمات';
  document.getElementById('cubeSub').textContent = en
    ? 'Direct official downloads for Cube ACR & Helper. Tap Pay Guard pauses & cleanly restores Helper automatically in Pay Mode.'
    : 'تحميل مباشر من الموقع الرسمي لـ Cube ACR والأداة المساعدة Helper — التطبيق بيقفل ويرجّع Helper تلقائياً مع وضع الدفع.';
  const cBadge = document.getElementById('cubeStatusBadge');
  if (cubeMainOk && cubeHelperOk) {
    cBadge.className = 'badge badge-ok';
    cBadge.textContent = en ? 'Ready ✓' : 'جاهز ✓';
  } else {
    cBadge.className = 'badge badge-warn';
    cBadge.textContent = en ? 'Install' : 'تحميل';
  }
  document.getElementById('lblCubeMain').textContent = en ? 'Cube ACR (Main App)' : 'Cube ACR (التطبيق الأساسي)';
  document.getElementById('lblCubeHelper').textContent = en ? 'Cube ACR Helper (Connector)' : 'Cube ACR Helper (الأداة المساعدة)';
  setPill('stCubeMain', !cubeMainOk, en ? 'Missing' : 'غير مثبّت', en ? 'Installed ✓' : 'مثبّت ✓');
  setPill('stCubeHelper', !cubeHelperOk, en ? 'Missing' : 'غير مثبّت', en ? 'Installed ✓' : 'مثبّت ✓');

  const btnMain = document.getElementById('btnCubeMain');
  if (cubeMainOk) {
    btnMain.textContent = en ? '▶ Open Cube ACR' : '▶ فتح Cube ACR';
    btnMain.onclick = () => callHost('openCubeAcr');
  } else {
    btnMain.textContent = en ? '⬇ Download Cube ACR' : '⬇ تحميل Cube ACR';
    btnMain.onclick = () => callHost('downloadCubeAcr');
  }
  document.getElementById('btnCubeHelper').textContent = en
    ? '⬇ Helper APK (Direct)'
    : '⬇ تحميل Helper (APK مباشر)';
  document.getElementById('btnCubeAcc').textContent = en
    ? 'Accessibility Settings'
    : 'إعدادات إمكانية الوصول';
  document.getElementById('btnCubeOfficial').textContent = en
    ? 'Official Guide'
    : 'صفحة Helper الرسمية';
}

function setPill(id, isOn, onTxt, offTxt) {
  const el = document.getElementById(id);
  el.textContent = isOn ? onTxt : offTxt;
  el.className = 'pill-state ' + (isOn ? 'pill-on' : 'pill-off');
}

function openGuideModal() {
  const en = !!S.en;
  const steps = en ? [
    ['1. Open App & Tap Direct Activation', 'Tap the green Direct Activation button and allow notifications.', 'img_step_1_en'],
    ['2. Enable Developer Options (×7)', 'Settings → About phone → tap Build number 7 times if not enabled yet.', 'img_step_2_en'],
    ['3. Turn On Wireless Debugging (Wi-Fi)', 'Connect to Wi-Fi → Developer options → enable Wireless debugging.', 'img_step_3_en'],
    ['4. Tap "Pair device with pairing code"', 'Inside Wireless debugging, tap Pair device with pairing code to show the 6 digits.', 'img_step_4_en'],
    ['5. Pull Down Notification & Enter 6 Digits', 'Stay on that screen, pull down the notification shade → tap Enter Code → type the 6 digits (or copy them & return to app).', 'img_step_5_en'],
    ['6. Ready Forever — No PC Needed ✓', 'Within 2 seconds permissions are granted permanently. Add the 1×1 widget and enjoy!', 'img_step_6_en']
  ] : [
    ['1. افتح التطبيق واضغط «تفعيل مباشر»', 'اضغط الزرار الأخضر ووافق على إذن الإشعارات.', 'img_step_1'],
    ['2. فعّل «خيارات المطور» (×7)', 'الإعدادات ← حول الهاتف ← اضغط 7 مرات على رقم الإصدار لو مش مفعّلة.', 'img_step_2'],
    ['3. شغّل «التصحيح اللاسلكي» (على Wi-Fi)', 'اتأكد إنك على Wi-Fi ← خيارات المطور ← شغّل التصحيح اللاسلكي.', 'img_step_3'],
    ['4. اضغط «إقران الجهاز برمز إقران»', 'ادخل جوه التصحيح اللاسلكي واضغط إقران الجهاز برمز إقران عشان يظهرلك الـ 6 أرقام.', 'img_step_4'],
    ['5. اسحب الإشعارات واكتب الـ 6 أرقام', 'وإنت على نفس الشاشة اسحب شريط الإشعارات ← أدخل الكود ← اكتب الـ 6 أرقام (أو انسخهم وارجع للتطبيق).', 'img_step_5'],
    ['6. جاهز للأبد بدون كمبيوتر ✓', 'خلال ثانيتين التطبيق بيتفعّل للأبد! تقدر تقفل التصحيح اللاسلكي وتضيف الويدجت (1×1).', 'img_step_6']
  ];

  let html = '';
  steps.forEach(([t, d, img]) => {
    html += `<div class="step-card">
      <div class="step-head">${esc(t)}</div>
      <div>${esc(d)}</div>
      <img class="step-img" src="https://tappay.local/res/${img}.png" loading="lazy" />
    </div>`;
  });
  html += `<button class="btn btn-pay" onclick="closeModal(); callHost('openDevSettings')">${en ? 'Open Developer Options' : 'فتح خيارات المطور'}</button>`;
  openModal(en ? '6-Step Visual Setup Guide' : 'دليل التفعيل المصوّر (6 خطوات)', html);
}

function openBatteryModal() {
  callHost('requestBatteryModal');
}

function showBatteryModalData(data) {
  const en = !!S.en;
  const html = `
    <div class="step-card" style="white-space:pre-line; color:#E2E8F0;">${esc(data.summary)}</div>
    <button class="btn btn-pay" onclick="callHost('enableBatteryHealth')">${en ? '🔋 Enable Battery Health Now' : '🔋 تفعيل صحة البطارية الآن'}</button>
    <div class="btn-row">
      <button class="btn btn-soft" onclick="callHost('openBatterySettings')">${en ? 'Open Battery Settings' : 'فتح إعدادات البطارية'}</button>
    </div>`;
  openModal(en ? 'Battery Health & Smart Charging' : 'صحة البطارية والشحن المتقدم', html);
}

function openLogModal() {
  callHost('requestLogModal');
}

function showLogModalData(logText) {
  const en = !!S.en;
  const html = `
    <div class="log-box">${esc(logText)}</div>
    <div class="btn-row">
      <button class="btn btn-soft" onclick="callHost('copyLog')">${en ? 'Copy Log' : 'نسخ السجل'}</button>
      <button class="btn btn-warn" style="margin-top:0;" onclick="callHost('clearLog')">${en ? 'Clear' : 'مسح السجل'}</button>
    </div>`;
  openModal(en ? 'Diagnostic Log (Rust Core)' : 'سجل العمليات التشخيصي', html);
}

function openManualPairModal(portOpt, codeOpt) {
  const en = !!S.en;
  const portVal = portOpt || S.detectedPort || '';
  const codeVal = codeOpt || '';
  const html = `
    <p style="margin-top:0;">${en ? 'Enter the pairing port and 6-digit code shown under Wireless Debugging → Pair with code:' : 'أدخل رقم البورت وكود الـ 6 أرقام الظاهرين في التصحيح اللاسلكي ← إقران برمز:'}</p>
    <label>${en ? 'Pairing Port (5 digits)' : 'رقم البورت (Port)'}</label>
    <input class="input-field" id="inPairPort" type="number" inputmode="numeric" value="${esc(portVal)}" placeholder="e.g. 37845" />
    <label>${en ? '6-Digit Pairing Code' : 'كود الإقران (6 أرقام)'}</label>
    <input class="input-field" id="inPairCode" type="number" inputmode="numeric" value="${esc(codeVal)}" placeholder="e.g. 482915" />
    <button class="btn btn-pay" onclick="submitManualPair()">${en ? 'Pair & Activate Now' : 'إقران وتفعيل الآن'}</button>`;
  openModal(en ? 'Manual Wireless Pairing' : 'إدخال كود الإقران يدوياً', html);
}

function submitManualPair() {
  const p = (document.getElementById('inPairPort').value || '').trim();
  const c = (document.getElementById('inPairCode').value || '').trim();
  if (!p || c.length !== 6) {
    callHost('toast', S.en ? 'Enter valid port and 6-digit code' : 'اكتب رقم البورت وكود من 6 أرقام');
    return;
  }
  closeModal();
  callHost('manualPair', p + ':' + c);
}

function openWirelessWizardModal() {
  const en = !!S.en;
  const html = `
    <p style="margin-top:0; white-space:pre-line;">${en
      ? 'Local listener is running ✓\n\n1. Tap "Open Developer Options" below.\n2. Enable Wireless Debugging (on Wi-Fi).\n3. Tap "Pair device with pairing code".\n4. Pull down the notification shade and type the 6 digits (or copy the code and return here).'
      : 'المستمع المحلي شغال ✓\n\n1. اضغط «فتح خيارات المطور» تحت.\n2. شغّل التصحيح اللاسلكي (على Wi-Fi).\n3. اضغط «إقران الجهاز برمز إقران».\n4. اسحب الإشعارات واكتب الـ 6 أرقام (أو انسخ الكود وارجع للتطبيق).'}</p>
    <button class="btn btn-pay" onclick="closeModal(); callHost('openDevSettings')">${en ? 'Open Developer Options' : 'فتح خيارات المطور'}</button>
    <div class="btn-row">
      <button class="btn btn-soft" onclick="openManualPairModal()">${en ? 'Enter Code Manually' : 'إدخال الكود يدوياً'}</button>
      <button class="btn btn-soft" onclick="openGuideModal()">${en ? '6-Step Photos' : 'شرح بالصور'}</button>
    </div>`;
  openModal(en ? 'Direct Wireless Activation' : 'التفعيل اللاسلكي المباشر', html);
}

let allAppsCache = [];
function openBankPickerModal() {
  callHost('requestBankPicker');
}

function showBankPickerData(apps) {
  allAppsCache = apps || [];
  const en = !!S.en;
  let html = `<input class="input-field" id="bankSearch" placeholder="${en ? 'Search apps...' : 'ابحث عن تطبيق...'}" oninput="filterBankList()" style="margin-top:0;" />`;
  html += `<div id="bankPickerList" style="max-height:45vh; overflow-y:auto;"></div>`;
  html += `<button class="btn btn-pay" style="margin-top:12px;" onclick="saveBankPicker()">${en ? 'Save Selected Apps' : 'حفظ التطبيقات المختارة'}</button>`;
  openModal(en ? 'Select Banking Apps' : 'اختيار التطبيقات البنكية', html);
  renderBankPickerItems('');
}

function filterBankList() {
  renderBankPickerItems((document.getElementById('bankSearch').value || '').toLowerCase());
}

function renderBankPickerItems(q) {
  const box = document.getElementById('bankPickerList');
  let h = '';
  allAppsCache.forEach((a, idx) => {
    if (q && !(a.label.toLowerCase().includes(q) || a.pkg.toLowerCase().includes(q))) return;
    h += `<label class="bank-picker-item">
      <input type="checkbox" ${a.checked ? 'checked' : ''} onchange="allAppsCache[${idx}].checked = this.checked" />
      <div style="min-width:0; flex:1;">
        <div style="font-weight:700; color:#F8FAFC;">${esc(a.label)}</div>
        <div class="bank-picker-pkg">${esc(a.pkg)}</div>
      </div>
    </label>`;
  });
  box.innerHTML = h;
}

function saveBankPicker() {
  const selected = allAppsCache.filter(a => a.checked).map(a => a.pkg + '|' + a.label.replace(/[\n|]/g, ' '));
  closeModal();
  callHost('saveBanks', selected.join('\n'));
}

// Signal host that Rust UI shell is mounted and ready
window.addEventListener('DOMContentLoaded', () => callHost('ready'));
</script>
</body>
</html>
"##;

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn renders_complete_rust_ui_shell() {
        let html = render_app_html();
        assert!(html.contains("Rust Native"));
        assert!(html.contains("applyState"));
        assert!(html.contains("img_step_1_en"));
        assert!(html.contains("img_step_6"));
        assert!(!html.contains("__RUST_ENGINE_BANNER__"));
    }
}
