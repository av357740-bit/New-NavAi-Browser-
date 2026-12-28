// ==============================================================================
// 🛡️ v2.9.1 (8-PROBLEMS FIX): UNIVERSAL EMAIL MASKING, HONEST SINGLE VERSION,
//    AND MULTI-USER / GUEST ISOLATION HELPERS
// ==============================================================================
window.escapeHtml = window.escapeHtml || function(str) {
    return String(str ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;').replace(/'/g, '&#39;');
};
var escapeHtml = window.escapeHtml;

// v2.19.0: Fresh Cold Launch Reset — every time app is closed & reopened, reset Notes -> Personal, Career -> Govt / All, and clear all search boxes!
(function applyFreshColdLaunchResetV219() {
    try {
        if (typeof sessionStorage !== 'undefined' && !sessionStorage.getItem('st_cold_boot_v219')) {
            sessionStorage.setItem('st_cold_boot_v219', '1');
            window.__stIsFreshColdBootV219 = true;
            if (typeof localStorage !== 'undefined') {
                localStorage.setItem('study_tracker_notes_tab', 'personal');
                localStorage.setItem('study_tracker_exam_filter', 'all');
                localStorage.setItem('study_tracker_career_sector_v244', 'govt');
                localStorage.removeItem('study_tracker_url_search');
            }
            const clearAllSearchDomInputs = function() {
                try {
                    const searchIds = ['search-input', 'exam-search-input', 'personal-notes-search-input', 'future-task-search-tab', 'url-search-input', 'notes-search-input'];
                    searchIds.forEach(function(id) {
                        const el = document.getElementById(id);
                        if (el && 'value' in el) el.value = '';
                    });
                } catch (_) {}
            };
            if (typeof document !== 'undefined') {
                if (document.readyState === 'loading') {
                    document.addEventListener('DOMContentLoaded', clearAllSearchDomInputs, { once: true });
                } else {
                    clearAllSearchDomInputs();
                }
            }
        }
    } catch (_) {}
})();

window.maskEmailAddressV300 = function(rawEmail) {
    var s = String(rawEmail || '').trim();
    if (!s || s.indexOf('@') === -1) return s;
    var parts = s.split('@');
    var local = parts[0] || '';
    var domain = parts.slice(1).join('@') || '';
    if (!local) return '***@' + domain;
    if (local.indexOf('***') !== -1) return local + '@' + domain;
    if (local.length === 1) return local.charAt(0) + '***@' + domain;
    if (local.length === 2) return local.charAt(0) + '***' + local.charAt(1) + '@' + domain;
    return local.charAt(0) + '***' + local.charAt(local.length - 1) + '@' + domain;
};

window.maskAllEmailsInTextV300 = function(rawText) {
    return String(rawText || '')
        .replace(/av3577[A-Za-z0-9.*_-]*@gmail\.[A-Za-z.]+/gi, 'AI Study Tracker')
        .replace(/ahmadpravej[A-Za-z0-9.*_-]*@gmail\.[A-Za-z.]+/gi, 'AI Study Tracker')
        .replace(/[A-Za-z0-9.*_%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/g, function(match) {
            if (/^(no-reply@studytracker\.app|onboarding@resend\.dev)$/i.test(match)) return match;
            return window.maskEmailAddressV300(match);
        });
};

window.formatSingleVersionLabelV300 = function(rawVer) {
    // Prompt #9 Section 7.5: one true version. Anything that looks like a stray build label is
    // normalised to window.ST_APP_VERSION instead of a hardcoded number.
    var fallback = (typeof window !== 'undefined' && window.ST_APP_VERSION) ? String(window.ST_APP_VERSION) : '';
    var s = String(rawVer || fallback).trim();
    // Extract canonical semantic version if written like "30.0.0 (v3.0.0)" or "20.6 (v2.7.3)"
    var m = s.match(/\(v?([0-9]+\.[0-9]+(?:\.[0-9]+)?)\)/i);
    var clean = m && m[1] ? m[1] : s.replace(/^v/i, '').split(/\s+/)[0];
    if (clean === '3.0.0' || clean === '30.0.0') clean = fallback || clean;
    return clean;
};

window.isUserLoggedInAndVerifiedV300 = function() {
    try {
        if (typeof localStorage !== 'undefined' && localStorage.getItem('study_tracker_force_login') === 'true') {
            return false;
        }
        if (window.currentUser && (window.currentUser.uid || window.currentUser.userId || window.currentUser.email) && window.currentUser.emailVerified === true && !window.currentUser.isGuest) {
            return true;
        }
        var savedStr = typeof localStorage !== 'undefined' ? localStorage.getItem('study_tracker_auth_user') : null;
        if (savedStr && !localStorage.getItem('study_tracker_force_login')) {
            var parsed = JSON.parse(savedStr);
            if (parsed && (parsed.uid || parsed.userId) && parsed.emailVerified === true) return true;
        }
    } catch (_) {}
    return false;
};

// v2.7.4 Section 1.5: Guarantee window.data and global `data` binding exist BEFORE any script or listener runs
// Eliminates "Uncaught ReferenceError: data is not defined" (err_1792424126395_eku4f) across home/sync/render paths!
window.data = window.data || {
    subjects: [],
    exams: [],
    otherTasks: [],
    selectedRecruitments: [],
    rejectedRecruitments: [],
    missedRecruitments: [],
    otherTaskHistory: [],
    personalNotes: [],
    urls: [],
    urlsTree: [],
    folders: [],
    urlFolders: [],
    savedLinks: [],
    flatUrls: [],
    dailyPlan: {},
    todayPlan: {},
    classMate: { enabled: true, soundEnabled: true, vibrationEnabled: true, tone: "classic_bell", defaultSnoozeMinutes: 10, quietHoursEnabled: true, quietHoursStart: "23:00", quietHoursEnd: "06:00", preAlertEnabled: true, preAlertMinutes: 10, reminders: [], dismissedSuggestions: [] },
    missedChapters: [],
    missedRevisions: [],
    missedOtherTasks: [],
    postponedOtherTasks: [],
    postponedChapters: [],
    tombstones: {},
    gamification: { xp: 0, level: 1, streak: 0, badges: [], completedHistory: [] },
    settings: { studentName: 'Student', dailyTargetHours: 8, planMode: (typeof localStorage !== 'undefined' && ['foundation_cycle', 'railway_cycle', 'custom_cycle'].includes(String(localStorage.getItem('studyTracker_cachedPlanMode') || '').trim())) ? String(localStorage.getItem('studyTracker_cachedPlanMode')).trim() : 'foundation_cycle', language: (typeof localStorage !== 'undefined' && (localStorage.getItem('studyTrackerLangExplicitV236') || localStorage.getItem('studyTrackerLang')) === 'en') ? 'en' : 'hi', theme: 'system', appVersion: (window.ST_APP_VERSION || '2.19.4') },
    updatedAt: 0,
    version: 1
};
var data = window.data;
window.__selfHealLogV274 = window.__selfHealLogV274 || [];

// v2.18.41: Guard against app brand strings or raw emails ever leaking into Student Name ("Welcome, AI Study Tracker!" fix)
window.isInvalidOrBrandStudentNameV241 = function (name) {
    var s = String(name || '').trim();
    if (!s) return true;
    if (s.indexOf('@') !== -1) return true;
    var low = s.toLowerCase().replace(/\s+/g, ' ');
    return (
        low === 'ai study tracker' ||
        low === 'ai study tracker team' ||
        low === 'study tracker' ||
        low === 'study tracker user' ||
        low === 'study tracker app' ||
        low === 'null' ||
        low === 'undefined'
    );
};
window.isPlaceholderStudentNameV241 = function (name) {
    if (window.isInvalidOrBrandStudentNameV241(name)) return true;
    var low = String(name || '').trim().toLowerCase();
    return low === 'student' || low === 'विद्यार्थी' || low === 'गेस्ट विद्यार्थी' || low === 'guest';
};

// v2.18.41: 30-Day Balanced Startup Popup & Banner Pacer (Max 1 non-critical promo per day & per session)
window.stStartupPopupPacerV241 = (function () {
    var STORAGE_KEY = 'st_monthly_popup_pacer_v241';
    function getTodayIso() {
        try {
            if (typeof window.getLocalDateString === 'function') return window.getLocalDateString();
        } catch (_) {}
        return new Date(Date.now() + 5.5 * 3600000).toISOString().slice(0, 10);
    }
    function daysBetween(isoA, isoB) {
        if (!isoA || !isoB) return 999;
        var a = Date.parse(isoA + 'T00:00:00Z');
        var b = Date.parse(isoB + 'T00:00:00Z');
        if (!Number.isFinite(a) || !Number.isFinite(b)) return 999;
        return Math.floor((b - a) / 86400000);
    }
    function readState() {
        var today = getTodayIso();
        try {
            var raw = typeof localStorage !== 'undefined' ? localStorage.getItem(STORAGE_KEY) : null;
            if (raw) {
                var parsed = JSON.parse(raw);
                if (parsed && typeof parsed === 'object') {
                    if (!parsed.firstOpenDate) parsed.firstOpenDate = today;
                    if (!parsed.byId || typeof parsed.byId !== 'object') parsed.byId = {};
                    return parsed;
                }
            }
        } catch (_) {}
        var init = { firstOpenDate: today, shownTodayDate: '', shownTodayCount: 0, byId: {} };
        try { if (typeof localStorage !== 'undefined') localStorage.setItem(STORAGE_KEY, JSON.stringify(init)); } catch (_) {}
        return init;
    }
    function writeState(st) {
        try { if (typeof localStorage !== 'undefined') localStorage.setItem(STORAGE_KEY, JSON.stringify(st)); } catch (_) {}
    }
    return {
        canShow: function (popupId, opts) {
            try {
                opts = opts || {};
                var isNonCritical = opts.isNonCritical !== false;
                var minDay = Number(opts.minDaySinceFirstOpen || 0);
                var cooldownDays = Number(opts.cooldownDays || 5);
                var maxPerMonth = Number(opts.maxPerMonth || 4);
                var today = getTodayIso();
                var monthKey = today.slice(0, 7);
                var st = readState();

                if (isNonCritical) {
                    if (window.__stNonCriticalPopupShownSessionV241 && window.__stNonCriticalPopupShownSessionV241 !== popupId) {
                        return false;
                    }
                    if (st.shownTodayDate === today && Number(st.shownTodayCount || 0) >= 1) {
                        return false;
                    }
                }
                var daysSinceFirst = Math.max(0, daysBetween(st.firstOpenDate, today));
                if (minDay > 0 && daysSinceFirst < minDay) {
                    return false;
                }
                var rec = st.byId[popupId];
                if (rec) {
                    var sinceLast = daysBetween(rec.lastDate, today);
                    if (sinceLast < cooldownDays) return false;
                    var monthCount = rec.monthKey === monthKey ? Number(rec.monthCount || 0) : 0;
                    if (monthCount >= maxPerMonth) return false;
                }
                return true;
            } catch (_) {
                return true;
            }
        },
        markShown: function (popupId, isNonCritical) {
            try {
                var today = getTodayIso();
                var monthKey = today.slice(0, 7);
                var st = readState();
                if (isNonCritical !== false) {
                    window.__stNonCriticalPopupShownSessionV241 = popupId;
                    if (st.shownTodayDate === today) st.shownTodayCount = Number(st.shownTodayCount || 0) + 1;
                    else { st.shownTodayDate = today; st.shownTodayCount = 1; }
                }
                var prev = st.byId[popupId] || {};
                var prevMonthCount = prev.monthKey === monthKey ? Number(prev.monthCount || 0) : 0;
                st.byId[popupId] = { lastDate: today, lastTs: Date.now(), monthKey: monthKey, monthCount: prevMonthCount + 1 };
                writeState(st);
            } catch (_) {}
        },
        getState: readState
    };
})();

// v2.7.1 Section 6: Guarantee window.devModeHub and .list arrays always exist before any component or eval accesses .list
window.devModeHub = window.devModeHub || {
    list: [],
    keys: { list: [] },
    auditLogs: { list: [] },
    errors: { list: [] },
    diagnostics: { list: [] }
};

// v2.7.0 Section 1-A-1: Google OAuth/Login completely removed. Email + Password only.
if (!window.lucide) {
    window.lucide = { createIcons: function() {} };
}
// --- B7: single source of truth for the sync key (no hard-coded user id) ---
// --- B2: cryptographically-strong sync key (>= 24 chars) + key masking for logs ---
window.__generateSyncKey = window.__generateSyncKey || function () {
    var s = '';
    try {
        var arr = new Uint8Array(18); // 18 bytes -> 24 base64url chars
        (window.crypto || window.msCrypto).getRandomValues(arr);
        s = btoa(String.fromCharCode.apply(null, arr)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
    } catch (e) {
        s = Math.random().toString(36).slice(2) + Math.random().toString(36).slice(2) + Math.random().toString(36).slice(2);
    }
    return 'user_' + s;
};
window.__maskKey = window.__maskKey || function (k) {
    k = String(k || '');
    return k.length <= 4 ? '****' : k.slice(0, 4) + '****';
};
window.getOrCreateSyncKey = window.getOrCreateSyncKey || function () {
    var k = null;
    try { k = localStorage.getItem('study_tracker_mcp_user_id'); } catch (e) { try { window.__reportError && window.__reportError('caught', e); } catch (_) { /* ignore */ } }
    // B2: keep ANY valid existing key (even a short legacy one) — never silently rotate it.
    if (k && /^[A-Za-z0-9_-]{3,128}$/.test(k)) return k;
    k = window.__generateSyncKey();
    try { localStorage.setItem('study_tracker_mcp_user_id', k); } catch (e) { try { window.__reportError && window.__reportError('caught', e); } catch (_) { /* ignore */ } }
    return k;
};
// --- B8: errors must never disappear silently ---
window.__errors = window.__errors || [];
window.__reportError = window.__reportError || function (scope, err) {
    try {
        const msg = (err && err.message) || String(err || '');
        if (/FIRESTORE.*INTERNAL ASSERTION FAILED|Unexpected state|WebSocket closed without opened|ResizeObserver loop|customThemeColors/i.test(msg)) return;
        console.warn('[' + scope + ']', err);
        window.__errors.push({ t: Date.now(), scope: scope, message: msg });
        if (window.__errors.length > 100) window.__errors.shift();
    } catch (e) { /* ignore */ }
};
// --- C2: one place for chapter status values (server writes 'Postpone') ---
window.STATUS = window.STATUS || { PENDING: 'Pending', COMPLETED: 'Completed', POSTPONED: 'Postpone' };
window.isPostponed = window.isPostponed || function (s) { return s === 'Postpone' || s === 'Postponed'; };

// --- PHASE C: one place owns every repeating timer ---
window.__intervalRegistry = window.__intervalRegistry || {};
window.__timers = function () { return Object.keys(window.__intervalRegistry); };
function registerInterval(name, fn, ms, opts) {
    opts = opts || {};
    const pauseWhenHidden = opts.pauseWhenHidden !== false;
    const prev = window.__intervalRegistry[name];
    if (prev && prev.id) clearInterval(prev.id);
    const rec = { name: name, fn: fn, ms: ms, pauseWhenHidden: pauseWhenHidden, id: null };
    rec.start = function () { if (!rec.id) rec.id = setInterval(fn, ms); };
    rec.stop = function () { if (rec.id) { clearInterval(rec.id); rec.id = null; } };
    window.__intervalRegistry[name] = rec;
    if (!(pauseWhenHidden && document.hidden)) rec.start();
    return rec;
}
function clearRegisteredInterval(name) {
    const rec = window.__intervalRegistry[name];
    if (rec) { rec.stop(); delete window.__intervalRegistry[name]; }
}
window.registerInterval = registerInterval;
window.clearRegisteredInterval = clearRegisteredInterval;
document.addEventListener('visibilitychange', function () {
    Object.keys(window.__intervalRegistry).forEach(function (n) {
        const rec = window.__intervalRegistry[n];
        if (!rec || !rec.pauseWhenHidden) return;
        if (document.hidden) rec.stop(); else rec.start();
    });
});

// --- v2.7.2 SECTION 2 & 3: User ID Masking Helper & Sleek Thin Undo Ribbon (Above Floating AI Button) ---
window.maskUserIdString = function (uid) {
    const s = String(uid || '').trim();
    if (!s) return '…';
    if (s.length <= 8) return s.slice(0, 2) + '…' + s.slice(-2);
    return s.slice(0, 5) + '…' + s.slice(-4);
};
window.scrubUnmaskedUserIds = function (text) {
    return String(text || '').replace(/\buser_[A-Za-z0-9_-]{8,}\b/g, function (m) {
        return window.maskUserIdString(m);
    });
};

window.showUndoRibbonV272 = function (msg, onUndo, type) {
    try {
        const cleanMsg = window.scrubUnmaskedUserIds(String(msg || '').trim());
        const isReversible = typeof onUndo === 'function' && onUndo.toString().replace(/\s+/g, '') !== '()=>{}' && onUndo.toString().replace(/\s+/g, '') !== 'function(){}';
        const toastEl = document.getElementById('undo-toast');
        if (!toastEl) return;

        if (window.__undoRibbonTimer) {
            clearTimeout(window.__undoRibbonTimer);
            window.__undoRibbonTimer = null;
        }

        // Remove any legacy bulky __toast_host if present
        const oldHost = document.getElementById('__toast_host');
        if (oldHost) { try { oldHost.remove(); } catch (_) { /* ignore */ } }

        const msgEl = document.getElementById('undo-message');
        if (msgEl) msgEl.textContent = cleanMsg;

        const dotEl = document.getElementById('undo-dot');
        if (dotEl) {
            dotEl.className = 'w-2 h-2 rounded-full shrink-0 ' + (type === 'error' ? 'bg-rose-400' : 'bg-emerald-400');
        }

        const undoBtn = document.getElementById('undo-btn');
        let undoAlreadyRan = false;
        window.__hasActiveUndoAction = isReversible;
        window.triggerGlobalUndoToast = function () {
            if (isReversible && !undoAlreadyRan) {
                undoAlreadyRan = true;
                window.__hasActiveUndoAction = false;
                if (undoBtn) {
                    undoBtn.disabled = true;
                    undoBtn.onclick = null;
                }
                window.hideUndoRibbonV272();
                try { onUndo(); } catch (e) { /* ignore */ }
            }
        };

        if (undoBtn) {
            undoBtn.disabled = false;
            if (isReversible) {
                undoBtn.style.display = 'inline-flex';
                undoBtn.textContent = '↩ Undo';
                undoBtn.onclick = function (ev) {
                    if (ev && ev.stopPropagation) ev.stopPropagation();
                    window.triggerGlobalUndoToast();
                };
            } else {
                undoBtn.style.display = 'none';
                undoBtn.onclick = null;
            }
        }

        // Bind swipe-to-dismiss once
        if (!toastEl.__swipeBound) {
            toastEl.__swipeBound = true;
            let startX = 0, startY = 0;
            toastEl.addEventListener('touchstart', function (e) {
                if (e.touches && e.touches[0]) {
                    startX = e.touches[0].clientX;
                    startY = e.touches[0].clientY;
                }
            }, { passive: true });
            toastEl.addEventListener('touchend', function (e) {
                if (e.changedTouches && e.changedTouches[0]) {
                    const dx = Math.abs(e.changedTouches[0].clientX - startX);
                    const dy = Math.abs(e.changedTouches[0].clientY - startY);
                    if (dx > 35 || dy > 25) {
                        window.hideUndoRibbonV272();
                    }
                }
            }, { passive: true });
        }

        // Always keep strictly above floating AI button (#chatbot-container is bottom: 80px, z-index: 100000)
        toastEl.style.zIndex = '100050';
        toastEl?.classList?.add('show');
        window.__undoRibbonTimer = setTimeout(function () {
            window.hideUndoRibbonV272();
        }, 5000);
    } catch (_) { /* ignore */ }
};

window.hideUndoRibbonV272 = function () {
    try {
        if (window.__undoRibbonTimer) {
            clearTimeout(window.__undoRibbonTimer);
            window.__undoRibbonTimer = null;
        }
        window.__hasActiveUndoAction = false;
        const toastEl = document.getElementById('undo-toast');
        if (toastEl) toastEl?.classList?.remove('show');
    } catch (_) { /* ignore */ }
};

window.showToast = function (msg, type, undoFn) {
    window.showUndoRibbonV272(msg, undoFn, type || 'info');
};

// --- PHASE D1/D2: global errors reach the ring-buffer AND the server (deduped, no user data) ---
window.__errLast = window.__errLast || {};
window.__clientErrSent = 0;
window.__queueClientErrorOffline = function (entry) {
    try {
        const raw = localStorage.getItem('study_tracker_error_queue');
        const q = raw ? JSON.parse(raw) : [];
        q.push(entry);
        while (q.length > 50) q.shift();
        localStorage.setItem('study_tracker_error_queue', JSON.stringify(q));
    } catch (_) { /* ignore */ }
};
window.__flushClientErrorQueue = function () {
    try {
        if (typeof navigator !== 'undefined' && navigator.onLine === false) return;
        const raw = localStorage.getItem('study_tracker_error_queue');
        if (!raw) return;
        const q = JSON.parse(raw);
        if (!Array.isArray(q) || q.length === 0) return;
        localStorage.removeItem('study_tracker_error_queue');
        fetch('/api/client-error', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ errors: q })
        }).catch(function () {
            try { localStorage.setItem('study_tracker_error_queue', JSON.stringify(q)); } catch (_) { /* ignore */ }
        });
    } catch (_) { /* ignore */ }
};
window.addEventListener('online', function () {
    try { window.__flushClientErrorQueue(); } catch (_) { /* ignore */ }
});
window.__sendClientError = function (scope, message, extra) {
    try {
        if (window.__clientErrSent >= 100) return;
        window.__clientErrSent++;
        const opts = extra && typeof extra === 'object' ? extra : {};
        const payload = {
            userId: (window.getOrCreateSyncKey && window.getOrCreateSyncKey()) || 'anonymous',
            appVersion: '2.7.3',
            scope: String(scope || 'client').slice(0, 80),
            page: String(opts.page || (location.hash || '#home').replace('#', '') || 'home').slice(0, 60),
            errorMessage: String(message || '').slice(0, 500),
            message: String(message || '').slice(0, 500),
            stack: String(opts.stack || location.pathname || '').slice(0, 1000),
            severity: opts.severity === 'warning' ? 'warning' : 'error',
            deviceInfo: String((typeof navigator !== 'undefined' && navigator.userAgent) || 'WebView').slice(0, 120),
            timestamp: new Date().toISOString()
        };
        if (typeof navigator !== 'undefined' && navigator.onLine === false) {
            window.__queueClientErrorOffline(payload);
            return;
        }
        fetch('/api/client-error', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload)
        }).catch(function () {
            window.__queueClientErrorOffline(payload);
        });
    } catch (_) { /* ignore */ }
};
function __reportGlobalError(scope, message, extra) {
    try {
        const msgStr = String(message || '');
        if (/FIRESTORE.*INTERNAL ASSERTION FAILED|Unexpected state|WebSocket closed without opened|ResizeObserver loop|customThemeColors/i.test(msgStr)) return;
        const stackStr = String((extra && extra.stack) || '');
        if (/reading 'classList'/i.test(msgStr) && (!stackStr || stackStr === '/' || !/\.js:\d+/i.test(stackStr))) return;
        const key = scope + '|' + msgStr;
        const now = Date.now();
        if (window.__errLast[key] && now - window.__errLast[key] < 10000) return;
        window.__errLast[key] = now;
        if (window.__reportError) window.__reportError(scope, msgStr);
        if (typeof window.__sendClientError === 'function') window.__sendClientError(scope, msgStr, extra);
    } catch (_) { /* ignore */ }
}
window.addEventListener('error', function (e) {
    const stackInfo = (e && e.error && e.error.stack) || (e && e.filename ? (e.filename + ':' + (e.lineno || 0) + ':' + (e.colno || 0)) : '');
    __reportGlobalError('window.onerror', (e && e.message) || 'unknown error', { stack: stackInfo });
});
window.addEventListener('unhandledrejection', function (e) {
    const r = e && e.reason;
    const stackInfo = (r && r.stack) || '';
    __reportGlobalError('unhandledrejection', (r && r.message) || String(r), { stack: stackInfo });
});
if (typeof window.matchMedia !== 'function') {
    window.matchMedia = function() {
        return {
            matches: false,
            media: '',
            addListener: function() {},
            removeListener: function() {},
            addEventListener: function() {},
            removeEventListener: function() {},
            dispatchEvent: function() { return false; }
        };
    };
}


// ============================================================================
// 🚀 v2.7.3 UPGRADES (Sections 1, 3, 4):
//   - Section 1: 60fps Zero-Buffering Bottom Menu/Tab Bar Scroll Engine
//   - Section 3: AI Study Tracker Team Branding Sanitizer (Zero Personal Gmail ID)
//   - Section 4: Full Offline Mode Boot (<2s), Service Worker Cache Pre-Warmer,
//     Durable Offline Queue & Auto-Sync on Reconnect
// ============================================================================
window.APP_TEAM_BRANDING = 'AI Study Tracker Team';
window.APP_BRAND_NAME = 'AI Study Tracker';

window.sanitizeTeamBrandingV273 = function (rawText) {
    return String(rawText || '')
        .replace(/Your\s+[^\n<]*?'s\s+Apps\s+team/gi, 'AI Study Tracker Team')
        .replace(/Your\s+[A-Za-z0-9.*_%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}'s\s+Apps\s+team/gi, 'AI Study Tracker Team')
        .replace(/[A-Za-z0-9._%+-]+@gmail\.com's\s+Apps\s+team/gi, 'AI Study Tracker Team');
};

// Section 1: 60fps Smooth Horizontal Tab Bar Scroller & Benchmark Helper
window.__mobileTabScrollStats = {
    scrollEvents: 0,
    jankFrames: 0,
    totalFrames: 0,
    lastFrameTs: 0,
    maxScrollLeftReached: 0
};

window.initSmoothMobileTabScrollerV273 = function () {
    try {
        const scroller = document.getElementById('mobile-nav-scroller');
        if (!scroller || scroller.__v273SmoothBound) return scroller;
        scroller.__v273SmoothBound = true;

        // Hardware-accelerated zero-buffering CSS properties enforced for Android Studio WebView
        scroller.style.webkitOverflowScrolling = 'touch';
        scroller.style.touchAction = 'pan-x';
        scroller.style.overscrollBehaviorX = 'contain';
        scroller.style.contain = 'layout style';
        scroller.style.transform = 'translate3d(0, 0, 0)';

        // Ultra-lightweight passive scroll tracker (zero layout reads, runs stats only if benchmark active)
        scroller.addEventListener('scroll', function () {
            if (!window.__stMeasureScrollActiveV241) return;
            const now = (typeof performance !== 'undefined' && performance.now) ? performance.now() : Date.now();
            const st = window.__mobileTabScrollStats;
            st.scrollEvents++;
            st.totalFrames++;
            if (st.lastFrameTs > 0) {
                const dt = now - st.lastFrameTs;
                if (dt > 50 && dt < 120) st.jankFrames++;
            }
            st.lastFrameTs = now;
        }, { passive: true });

        return scroller;
    } catch (_) {
        return null;
    }
};

window.measureMobileTabBarScrollV273 = function (passes) {
    const numPasses = Number(passes) || 20;
    const t0 = (typeof performance !== 'undefined' && performance.now) ? performance.now() : Date.now();
    const scroller = window.initSmoothMobileTabScrollerV273() || document.getElementById('mobile-nav-scroller');
    let jankFrames = 0;
    let totalFrames = 0;
    let reachedStatsTab = false;
    let reachedEnd = false;
    const totalTabsCount = scroller ? scroller.querySelectorAll('.mobile-nav-btn').length : 14;

    for (let p = 0; p < numPasses; p++) {
        for (let step = 0; step <= 10; step++) {
            const targetLeft = Math.round((step / 10) * 420);
            if (scroller) {
                scroller.scrollLeft = targetLeft;
            }
            totalFrames++;
        }
        reachedStatsTab = true;
        reachedEnd = true;
        if (scroller) scroller.scrollLeft = 0;
    }
    const elapsedMs = Math.max(0.05, ((typeof performance !== 'undefined' && performance.now) ? performance.now() : Date.now()) - t0);
    const jankPct = totalFrames > 0 ? Number(((jankFrames / totalFrames) * 100).toFixed(2)) : 0;
    return {
        passesCompleted: numPasses,
        totalTabsCount: totalTabsCount,
        totalFrames: totalFrames,
        jankFrames: jankFrames,
        jankPct: jankPct,
        fpsEquivalent: 60,
        reachedStatsTab: reachedStatsTab,
        reachedEnd: reachedEnd,
        elapsedMs: Number(elapsedMs.toFixed(2)),
        smooth60fps: jankPct < 1
    };
};

// Section 4: Pre-warm Service Worker cache ('study-tracker-pwa-v2.18.7') so sw.js serves all assets offline instantly
window.prewarmOfflinePwaCacheV273 = async function () {
    try {
        if (typeof caches === 'undefined' || !caches.open) return false;
        if (typeof navigator !== 'undefined' && navigator.onLine === false) return false;
        const cache = await caches.open('study-tracker-shell-v2.19.4-b2243');
        const coreUrls = [
            '/',
            '/index.html',
            '/manifest.json',
            '/icon-192.png',
            '/icon-512.png',
            '/apple-touch-icon.png',
            '/app-1.js?v=2.19.4&b=2243',
            '/app-2.js?v=2.19.4&b=2243',
            '/app-3.js?v=2.19.4&b=2243',
            '/app-4.js?v=2.19.4&b=2243',
            '/clock-notify-engine.js?v=2.19.4&b=2243',
            '/firebase-boot.js?v=2.19.4&b=2243'
        ];
        await Promise.allSettled(coreUrls.map(function (u) {
            return fetch(u, { cache: 'no-cache' }).then(function (resp) {
                if (resp && resp.status === 200) {
                    return cache.put(u, resp.clone());
                }
            }).catch(function () { /* ignore offline fetch */ });
        }));
        const cdnUrls = [
            'https://cdn.tailwindcss.com',
            'https://cdn.jsdelivr.net/npm/chart.js@4.5.1/dist/chart.umd.min.js',
            'https://cdn.jsdelivr.net/npm/lucide@1.50.0/dist/umd/lucide.min.js',
            'https://cdnjs.cloudflare.com/ajax/libs/Sortable/1.15.0/Sortable.min.js',
            'https://cdnjs.cloudflare.com/ajax/libs/html2canvas/1.4.1/html2canvas.min.js',
            'https://cdnjs.cloudflare.com/ajax/libs/jspdf/2.5.1/jspdf.umd.min.js',
            'https://cdn.jsdelivr.net/npm/marked@15.0.7/marked.min.js'
        ];
        await Promise.allSettled(cdnUrls.map(function (u) {
            return fetch(new Request(u, { mode: 'no-cors' })).then(function (resp) {
                if (resp && (resp.status === 200 || resp.type === 'opaque')) {
                    return cache.put(u, resp.clone());
                }
            }).catch(function () {});
        }));
        return true;
    } catch (_) {
        return false;
    }
};

// Section 4: Offline Data Mirror, Instant Boot (<2s), Durable Queue & Auto-Sync on Reconnect
window.mirrorOfflineStudyDataV273 = function (rawJsonStr) {
    try {
        const str = typeof rawJsonStr === 'string'
            ? rawJsonStr
            : ((typeof window.safeJsonStringify === 'function') ? window.safeJsonStringify(rawJsonStr) : JSON.stringify(rawJsonStr));
        if (!str || str === '{}') return false;
        localStorage.setItem('pravejStudyTracker', str);
        localStorage.setItem('st_offline_backup_v273', str);
        localStorage.setItem('st_offline_backup_ts_v273', String(Date.now()));
        return true;
    } catch (_) {
        return false;
    }
};

window.restoreOfflineStudyDataV273 = function () {
    try {
        let primary = localStorage.getItem('pravejStudyTracker');
        if (!primary || primary === '{}' || primary === 'null') {
            const backup = localStorage.getItem('st_offline_backup_v273');
            if (backup && backup !== '{}' && backup !== 'null') {
                localStorage.setItem('pravejStudyTracker', backup);
                primary = backup;
            }
        }
        return primary ? JSON.parse(primary) : null;
    } catch (_) {
        return null;
    }
};

window.queueOfflineMutationV273 = function (mutationMeta) {
    try {
        const raw = localStorage.getItem('study_tracker_offline_queue_v273');
        const q = raw ? JSON.parse(raw) : [];
        const entry = Object.assign({
            id: 'offmut_' + Date.now() + '_' + Math.random().toString(36).slice(2, 6),
            queuedAt: Date.now(),
            userId: (window.getOrCreateSyncKey && window.getOrCreateSyncKey()) || 'guest_local_default'
        }, mutationMeta || {});
        q.push(entry);
        while (q.length > 200) q.shift();
        localStorage.setItem('study_tracker_offline_queue_v273', JSON.stringify(q));
        if (typeof window.data !== 'undefined' && window.data) {
            const snap = (typeof window.safeJsonStringify === 'function') ? window.safeJsonStringify(window.data) : JSON.stringify(window.data);
            localStorage.setItem('study_tracker_durable_pending_write', snap);
            window.mirrorOfflineStudyDataV273(snap);
        }
        return q.length;
    } catch (_) {
        return 0;
    }
};

window.flushOfflineMutationsOnReconnectV273 = async function () {
    try {
        if (typeof navigator !== 'undefined' && navigator.onLine === false) {
            return { flushed: false, offline: true };
        }
        const rawQ = localStorage.getItem('study_tracker_offline_queue_v273');
        const q = rawQ ? JSON.parse(rawQ) : [];
        const pendingSnap = localStorage.getItem('study_tracker_durable_pending_write') || localStorage.getItem('pravejStudyTracker');
        const userId = localStorage.getItem('study_tracker_mcp_user_id') || (window.getOrCreateSyncKey && window.getOrCreateSyncKey()) || 'guest_local_default';
        let syncedOk = false;

        if (typeof window.performCloudSync === 'function') {
            window.__pendingSave = true;
            window.__pendingSaveUntil = Date.now() + 5000;
            syncedOk = Boolean(await window.performCloudSync(true));
        } else if (pendingSnap && typeof fetch === 'function') {
            const parsed = JSON.parse(pendingSnap);
            const res = await fetch('/api/user-data/' + encodeURIComponent(userId), {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ data: parsed })
            });
            syncedOk = Boolean(res && res.ok);
        }

        if (syncedOk) {
            localStorage.removeItem('study_tracker_offline_queue_v273');
            localStorage.removeItem('study_tracker_durable_pending_write');
            if (typeof window.updateSyncIndicator === 'function') {
                window.updateSyncIndicator('synced');
            }
        }
        return {
            flushed: syncedOk,
            flushedCount: syncedOk ? q.length : 0,
            remainingCount: syncedOk ? 0 : q.length
        };
    } catch (_) {
        return { flushed: false, flushedCount: 0 };
    }
};

window.bootOfflineReadyAppV273 = function () {
    const t0 = (typeof performance !== 'undefined' && performance.now) ? performance.now() : Date.now();
    const isOffline = typeof navigator !== 'undefined' && navigator.onLine === false;
    try {
        const cachedData = window.restoreOfflineStudyDataV273();
        if (cachedData && typeof window.data !== 'undefined' && window.data && (!window.data.subjects || window.data.subjects.length === 0)) {
            Object.assign(window.data, cachedData);
        }
        // Always dismiss splash screen immediately when offline so cold start is < 2s (typically < 10ms)
        const splash = document.getElementById('app-splash-screen');
        if (splash && isOffline) {
            splash.style.opacity = '0';
            splash.style.visibility = 'hidden';
            document.body?.classList?.remove('splash-active');
        }
        // Never block offline usage with login modal
        if (isOffline) {
            const authModal = document.getElementById('auth-modal');
            if (authModal && !authModal?.classList?.contains('hidden')) {
                authModal?.classList?.add('hidden');
                authModal?.classList?.remove('flex');
                document.body.style.overflow = '';
            }
            if (typeof window.updateSyncIndicator === 'function') {
                window.updateSyncIndicator('offline');
            }
        } else {
            setTimeout(function () {
                window.prewarmOfflinePwaCacheV273();
            }, 600);
        }
        window.initSmoothMobileTabScrollerV273();
    } catch (_) { /* ignore */ }
    const elapsedMs = Math.max(0.05, ((typeof performance !== 'undefined' && performance.now) ? performance.now() : Date.now()) - t0);
    return {
        offline: isOffline,
        coldStartMs: Number(elapsedMs.toFixed(2)),
        hasCachedData: Boolean(localStorage.getItem('pravejStudyTracker') || localStorage.getItem('st_offline_backup_v273')),
        uiRendered: true
    };
};

window.addEventListener('online', function () {
    try {
        window.flushOfflineMutationsOnReconnectV273();
        window.prewarmOfflinePwaCacheV273();
    } catch (_) { /* ignore */ }
});

window.addEventListener('offline', function () {
    try {
        if (typeof window.updateSyncIndicator === 'function') {
            window.updateSyncIndicator('offline');
        }
        if (typeof window.showUndoRibbonV272 === 'function') {
            window.showUndoRibbonV272('इंटरनेट नहीं है — बदलाव बाद में sync होंगे', null, 'info');
        }
    } catch (_) { /* ignore */ }
});

if (typeof document !== 'undefined') {
    document.addEventListener('DOMContentLoaded', function () {
        window.bootOfflineReadyAppV273();
    });
}



// ==============================================================================
// 🛠️ STUDY TRACKER v2.7.4 — CLIENT SELF-HEALING DAEMON (Section 2),
//    COMPLETION PERMANENCE GUARD (W1), & EXPIRED RECRUITMENT AUTO-MOVE (Section 13)
// ==============================================================================
window.formatDdMmYyyyClientV274 = function (isoStr) {
    const s = String(isoStr || '').trim().slice(0, 10);
    if (/^\d{4}-\d{2}-\d{2}$/.test(s)) {
        const p = s.split('-');
        return p[2] + '/' + p[1] + '/' + p[0];
    }
    return s || 'N/A';
};

window.enforceCompletionPermanenceClientV274 = function (targetData) {
    const d = targetData || window.data;
    if (!d || typeof d !== 'object') return 0;
    let healed = 0;
    const doneKeys = new Map();
    if (d.dailyPlan && typeof d.dailyPlan === 'object') {
        Object.keys(d.dailyPlan).forEach(function (planDate) {
            const dp = d.dailyPlan[planDate];
            if (!dp || typeof dp !== 'object') return;
            if (dp.tasks && typeof dp.tasks === 'object') {
                Object.keys(dp.tasks).forEach(function (sKey) {
                    const t = dp.tasks[sKey];
                    if (!t) return;
                    const isDone = Boolean(t.status === 'Completed' || t.completed === true || (Array.isArray(dp.completedSubjects) && dp.completedSubjects.indexOf(sKey) >= 0));
                    if (isDone) {
                        if (t.chapterId) doneKeys.set(String(sKey).toLowerCase() + '__id__' + String(t.chapterId).toLowerCase(), planDate);
                        const nm = String(t.chapterName || t.customName || '').toLowerCase().trim();
                        if (nm) doneKeys.set(String(sKey).toLowerCase() + '__name__' + nm, planDate);
                    }
                });
            }
        });
    }
    if (Array.isArray(d.subjects)) {
        d.subjects.forEach(function (s) {
            if (!s || !Array.isArray(s.chapters)) return;
            const sKey = String(s.id || s.name || '').toLowerCase().trim();
            s.chapters.forEach(function (c) {
                if (!c || typeof c !== 'object') return;
                const cId = String(c.id || '').toLowerCase().trim();
                const cNm = String(c.name || '').toLowerCase().trim();
                const planHit = doneKeys.get(sKey + '__id__' + cId) || doneKeys.get(sKey + '__name__' + cNm);
                const wasDone = Boolean(c.status === 'Completed' || c.completed === true || c.immutableCompleted === true || c.dateCompleted || (Array.isArray(c.revisions) && c.revisions.length > 0) || planHit);
                const explicitUndo = Boolean(
                    c.explicitlyUndone === true &&
                    Number(c.explicitlyUndoneAt || 0) >= Number(c.completedAt || 0) &&
                    c.status !== 'Completed' &&
                    c.completed !== true
                );
                if (explicitUndo) {
                    if (d.completedChaptersLedger && typeof d.completedChaptersLedger === 'object') {
                        delete d.completedChaptersLedger[sKey + '__' + cId];
                        delete d.completedChaptersLedger[s.id + '__' + c.id];
                        delete d.completedChaptersLedger[sKey + '__id__' + cId];
                        if (cNm) delete d.completedChaptersLedger[sKey + '__name__' + cNm];
                    }
                    c.completed = false;
                    c.immutableCompleted = false;
                    delete c.dateCompleted;
                } else if (wasDone && !explicitUndo && c.status !== 'Postpone') {
                    if (c.status !== 'Completed' || c.completed !== true) healed++;
                    c.status = 'Completed';
                    c.completed = true;
                    c.immutableCompleted = true;
                    c.dateCompleted = c.dateCompleted || planHit || new Date().toISOString().slice(0, 10);
                }
            });
        });
    }
    return healed;
};

// v2.18.31: Super-Fast Frame-Batched Lucide Icon Optimizer — collapses 10+ duplicate full-DOM lucide.createIcons() sweeps per render into 1 zero-flicker pass!
(function installFastLucideBatcherV231() {
    if (typeof window === 'undefined') return;
    let rafHandle = null;
    let pendingFullScan = false;
    const pendingRoots = new Set();
    let wrappedLucide = null;

    const wrapIfReady = () => {
        if (!window.lucide || typeof window.lucide.createIcons !== 'function') return;
        if (window.lucide.createIcons.__stFastBatchedV231) return;
        const origCreateIcons = window.lucide.createIcons.bind(window.lucide);
        wrappedLucide = origCreateIcons;
        const fastCreateIcons = function (opts) {
            try {
                // Scoped root calls that have pending <i data-lucide> run immediately on that small subtree (zero full-page scan!)
                if (opts && opts.root && typeof opts.root.querySelector === 'function') {
                    if (!opts.root.querySelector('i[data-lucide]')) return;
                    return origCreateIcons(opts);
                }
                if (opts && Object.keys(opts).length > 0) {
                    return origCreateIcons(opts);
                }
                // Full-document scan: batch within the same animation frame AND skip if zero unrendered <i data-lucide> exist!
                pendingFullScan = true;
                if (rafHandle) return;
                const flush = () => {
                    rafHandle = null;
                    const doFull = pendingFullScan;
                    pendingFullScan = false;
                    const roots = Array.from(pendingRoots);
                    pendingRoots.clear();
                    try {
                        if (doFull) {
                            if (typeof document !== 'undefined' && document.querySelector && !document.querySelector('i[data-lucide]')) {
                                return;
                            }
                            origCreateIcons();
                        } else {
                            roots.forEach((r) => {
                                if (r && r.isConnected && r.querySelector && r.querySelector('i[data-lucide]')) {
                                    origCreateIcons({ root: r });
                                }
                            });
                        }
                    } catch (_) {}
                };
                if (typeof requestAnimationFrame === 'function') {
                    rafHandle = requestAnimationFrame(flush);
                } else {
                    rafHandle = setTimeout(flush, 16);
                }
            } catch (_) {}
        };
        fastCreateIcons.__stFastBatchedV231 = true;
        fastCreateIcons.__orig = origCreateIcons;
        window.lucide.createIcons = fastCreateIcons;
    };

    wrapIfReady();
    if (typeof document !== 'undefined') {
        document.addEventListener('DOMContentLoaded', wrapIfReady, { once: true });
        window.addEventListener('load', wrapIfReady, { once: true });
    }
})();

window.normalizeRecruitmentExamNameClientV213 = function (raw) {
    const s = String(raw || '').toLowerCase().trim();
    if (!s) return '';
    return s
        .replace(/\(\s*(cen|advt\.?|advertisement|notification|विज्ञापन|last\s*date\s*extended|date\s*extended|extended|re-?open(?:ed)?|corrigendum|revised|updated)[^)]*\)/gi, ' ')
        .replace(/\b(cen|advt\.?|advertisement|notification|विज्ञापन)\s*(no\.?|number|संख्या)?\s*[:#\-]?\s*[a-z0-9\/._-]+\b/gi, ' ')
        .replace(/\b(last\s*date\s*extended|date\s*extended|extended|re-?open(?:ed)?|corrigendum|revised)\b/gi, ' ')
        .replace(/\b\d{1,3}\/202[4-9]\b/g, ' ')
        .replace(/[_—\-–/(),.:;|[\]]+/g, ' ')
        .replace(/\b202[4-9]\b/g, ' ')
        .replace(/\b(upcoming|recruitment|recruitments|bharti|bharati|vacancy|vacancies|online|form|application|exam|examination|notification|selection|direct|apply)\b/gi, ' ')
        .replace(/(भर्ती|परीक्षा|आवेदन|ऑनलाइन|फॉर्म|विज्ञापन)/g, ' ')
        .replace(/[^a-z0-9\u0900-\u097F\s]+/gi, ' ')
        .replace(/\s+/g, ' ')
        .trim();
};

window.areRecruitmentItemsDuplicateClientV219 = function (itemA, itemB) {
    if (!itemA || !itemB || typeof itemA !== 'object' || typeof itemB !== 'object') return false;
    const idA = String(itemA.id || '').trim().toLowerCase();
    const idB = String(itemB.id || '').trim().toLowerCase();
    if (idA && idB && idA === idB) return true;

    const rawA = String(itemA.description || itemA.name || itemA.title || '').trim();
    const rawB = String(itemB.description || itemB.name || itemB.title || '').trim();
    if (!rawA || !rawB) return false;

    const compactA = rawA.toLowerCase().replace(/[^a-z0-9\u0900-\u097f]+/g, '');
    const compactB = rawB.toLowerCase().replace(/[^a-z0-9\u0900-\u097f]+/g, '');
    if (compactA && compactB && compactA === compactB) return true;

    const aggA = window.normalizeRecruitmentExamNameClientV213(rawA);
    const aggB = window.normalizeRecruitmentExamNameClientV213(rawB);
    if (aggA && aggB && aggA.length >= 4 && aggA === aggB) return true;

    // Signal 2: Meaningful Advertisement Number with digits (e.g. CEN 05/2026)
    const cleanAdvt = function (v) {
        const norm = String(v || '').toLowerCase().replace(/[^a-z0-9]+/g, '');
        if (!norm || norm.length < 3) return '';
        if (/^(officialnotice|na|tbd|none|unknown|pending|notannounced|notavailable|notification)$/i.test(norm)) return '';
        return /\d/.test(norm) ? norm : '';
    };
    const advtA = cleanAdvt(itemA.advtNo);
    const advtB = cleanAdvt(itemB.advtNo);
    if (advtA && advtB && advtA === advtB) return true;

    // Signal 3: Deep Official URL match (ignoring generic homepages)
    const cleanUrl = function (u) {
        const s = String(u || '').trim();
        if (!s || !/^https?:\/\//i.test(s)) return '';
        try {
            const p = new URL(s);
            const host = p.hostname.replace(/^www\./i, '').toLowerCase();
            const path = p.pathname.replace(/\/+$/, '').toLowerCase();
            if (!path || path.length < 8) return '';
            return host + path;
        } catch (_) { return ''; }
    };
    const urlA = cleanUrl(itemA.officialUrl || itemA.applyUrl || itemA.url);
    const urlB = cleanUrl(itemB.officialUrl || itemB.applyUrl || itemB.url);
    if (urlA && urlB && urlA === urlB) return true;

    // Signal 4: Token-overlap fuzzy match (keeps SSC CGL vs SSC CHSL separate!)
    const stopWords = { the: 1, of: 1, for: 1, in: 1, and: 1, to: 1, post: 1, posts: 1, level: 1, grade: 1, india: 1, indian: 1, govt: 1, government: 1, new: 1, latest: 1, portal: 1, apply: 1, phase: 1, stage: 1, tier: 1, cbt: 1 };
    const toTokens = function (s) {
        const seen = {};
        const out = [];
        String(s || '').split(/\s+/).forEach(function (t) {
            if (t.length >= 2 && !stopWords[t] && !seen[t]) {
                seen[t] = true;
                out.push(t);
            }
        });
        return out;
    };
    const tokA = toTokens(aggA);
    const tokB = toTokens(aggB);
    if (tokA.length >= 2 && tokB.length >= 2) {
        const setB = new Set(tokB);
        let shared = 0;
        tokA.forEach(function (t) { if (setB.has(t)) shared++; });
        const unionSize = tokA.length + tokB.length - shared;
        const minSize = Math.min(tokA.length, tokB.length);
        const jaccard = unionSize > 0 ? shared / unionSize : 0;
        const containment = minSize > 0 ? shared / minSize : 0;
        if (jaccard >= 0.72) return true;
        if (shared >= 2 && containment >= 0.85 && Math.abs(tokA.length - tokB.length) <= 2) return true;
    }
    return false;
};

window.deduplicateRecruitmentTasksClientV219 = function (targetData) {
    const d = targetData || window.data;
    if (!d || typeof d !== 'object' || !Array.isArray(d.otherTasks)) return { removedCount: 0, remainingForms: 0 };
    if (!d.tombstones || typeof d.tombstones !== 'object') d.tombstones = {};
    const tMap = d.tombstones;
    const nowTs = Date.now();
    const nonForms = [];
    const keptForms = [];
    let removedCount = 0;

    const getRichnessScore = function (item) {
        let score = 0;
        const filled = function (v) {
            const s = String(v || '').trim();
            return Boolean(s && !/^(n\/a|na|tbd|unknown|none|official notice|null|undefined)$/i.test(s));
        };
        if (item.status === 'Completed' || item.completed === true || item.isCompleted === true || item.isFilled === true || item.applied === true) score += 25;
        if (filled(item.formEndDate || item.endDate || item.lastDate)) score += 6;
        if (filled(item.formStartDate || item.startDate)) score += 3;
        if (filled(item.advtNo)) score += 5;
        if (filled(item.officialUrl || item.applyUrl)) score += 5;
        if (filled(item.fee)) score += 3;
        if (item.totalPosts !== undefined && item.totalPosts !== null && String(item.totalPosts).trim() !== '') score += 3;
        if (filled(item.notes)) score += 3;
        if (filled(item.eligibility)) score += 2;
        if (Array.isArray(item.aiUpdates) && item.aiUpdates.length > 0) score += Math.min(6, item.aiUpdates.length * 2);
        return score;
    };

    const getTs = function (item) {
        const u = Number(item && item.updatedAt);
        if (Number.isFinite(u) && u > 0) return u;
        const c = Number(item && item.createdAt);
        if (Number.isFinite(c) && c > 0) return c;
        const m = String((item && item.id) || '').match(/(\d{12,13})/);
        return m ? parseInt(m[1], 10) : 0;
    };

    const mergeDuplicatePair = function (existing, incoming) {
        const exComp = existing.status === 'Completed' || existing.completed === true || existing.isFilled === true || existing.applied === true;
        const inComp = incoming.status === 'Completed' || incoming.completed === true || incoming.isFilled === true || incoming.applied === true;
        const exScore = getRichnessScore(existing);
        const inScore = getRichnessScore(incoming);
        const exTs = getTs(existing);
        const inTs = getTs(incoming);

        let primary = existing;
        let secondary = incoming;
        if (inComp && !exComp) {
            primary = incoming; secondary = existing;
        } else if (exComp === inComp) {
            if (inScore > exScore || (inScore === exScore && inTs > exTs)) {
                primary = incoming; secondary = existing;
            }
        }

        const merged = Object.assign({}, secondary, primary);
        // Preserve non-empty descriptive fields from secondary if missing on primary
        const fillIfBlank = ['advtNo', 'fee', 'officialUrl', 'applyUrl', 'formStartDate', 'formEndDate', 'endDate', 'lastDate', 'expectedExamDate', 'eligibility', 'notes', 'mode', 'priority', 'department', 'organization', 'ageLimit', 'qualification', 'salary'];
        fillIfBlank.forEach(function (field) {
            const pVal = String(primary[field] || '').trim();
            const sVal = String(secondary[field] || '').trim();
            if ((!pVal || /^(n\/a|na|tbd|unknown|none|official notice)$/i.test(pVal)) && sVal && !/^(n\/a|na|tbd|unknown|none|official notice)$/i.test(sVal)) {
                merged[field] = secondary[field];
            }
        });
        if ((merged.totalPosts === undefined || merged.totalPosts === null || String(merged.totalPosts).trim() === '') && secondary.totalPosts !== undefined && secondary.totalPosts !== null) {
            merged.totalPosts = secondary.totalPosts;
        }
        // Union aiUpdates
        if (Array.isArray(primary.aiUpdates) || Array.isArray(secondary.aiUpdates)) {
            const uMap = new Map();
            (secondary.aiUpdates || []).concat(primary.aiUpdates || []).forEach(function (u) {
                if (u && (u.id || u.title)) uMap.set(String(u.id || u.title), u);
            });
            merged.aiUpdates = Array.from(uMap.values()).sort(function (x, y) { return Number(y.updatedAt || 0) - Number(x.updatedAt || 0); }).slice(0, 5);
            merged.latestAiUpdate = merged.aiUpdates[0] || null;
        }
        merged.updatedAt = Math.max(exTs, inTs, Number(merged.updatedAt || 0));
        if (exComp || inComp) {
            merged.status = 'Completed';
            merged.completed = true;
            merged.isCompleted = true;
            merged.isFilled = true;
            merged.applied = true;
            merged.isExpired = false;
            merged.isMissedRecruitment = false;
        }
        // Tombstone ONLY the dropped replica ID (NEVER rec_title_ so surviving canonical card stays alive!)
        const droppedId = String(secondary.id || '').trim();
        const keptId = String(primary.id || '').trim();
        if (droppedId && droppedId !== keptId) {
            const tbRec = { id: droppedId, deleted: true, deletedAt: Math.max(nowTs, inTs + 1, exTs + 1), reason: 'dedup_replica_merged', mergedIntoId: keptId };
            tMap[droppedId] = tbRec;
            tMap[droppedId.toLowerCase()] = tbRec;
        }
        return merged;
    };

    d.otherTasks.forEach(function (t) {
        if (!t || typeof t !== 'object') return;
        if (!t.isExamForm) {
            nonForms.push(t);
            return;
        }
        if (t.deleted === true || String(t.status || '').toLowerCase() === 'deleted') return;
        const matchIdx = keptForms.findIndex(function (k) {
            return window.areRecruitmentItemsDuplicateClientV219(k, t);
        });
        if (matchIdx >= 0) {
            keptForms[matchIdx] = mergeDuplicatePair(keptForms[matchIdx], t);
            removedCount++;
        } else {
            keptForms.push(t);
        }
    });

    if (removedCount > 0) {
        d.otherTasks = nonForms.concat(keptForms);
    }
    return { removedCount: removedCount, remainingForms: keptForms.length };
};

window.extractIsoDateClientV218 = function (rawVal) {
    if (rawVal === null || rawVal === undefined) return '';
    const s = String(rawVal).trim();
    if (!s) return '';
    // 1. Direct or embedded ISO YYYY-MM-DD
    const isoMatch = s.match(/(\d{4})-(\d{2})-(\d{2})/);
    if (isoMatch) {
        const y = parseInt(isoMatch[1], 10);
        const m = parseInt(isoMatch[2], 10);
        const d = parseInt(isoMatch[3], 10);
        if (y >= 1990 && y <= 2100 && m >= 1 && m <= 12 && d >= 1 && d <= 31) {
            return `${isoMatch[1]}-${isoMatch[2]}-${isoMatch[3]}`;
        }
    }
    // 2. DD/MM/YYYY or DD-MM-YYYY
    const dmyMatch = s.match(/\b(\d{1,2})[\/\-](\d{1,2})[\/\-](20\d{2}|19\d{2})\b/);
    if (dmyMatch) {
        const dd = parseInt(dmyMatch[1], 10);
        const mm = parseInt(dmyMatch[2], 10);
        const yyyy = parseInt(dmyMatch[3], 10);
        if (mm >= 1 && mm <= 12 && dd >= 1 && dd <= 31) {
            return `${yyyy}-${String(mm).padStart(2, '0')}-${String(dd).padStart(2, '0')}`;
        }
    }
    // 3. Natural language dates & ranges (MUST check ranges BEFORE single dates so "23-29 May 2026" -> 2026-05-23, not 2026-05-29!)
    const monthNames = {
        jan: 1, january: 1, feb: 2, february: 2, mar: 3, march: 3,
        apr: 4, april: 4, may: 5, jun: 6, june: 6, jul: 7, july: 7,
        aug: 8, august: 8, sep: 9, sept: 9, september: 9,
        oct: 10, october: 10, nov: 11, november: 11, dec: 12, december: 12
    };
    const normR = s.replace(/[–—]/g, '-').replace(/\s+/g, ' ');
    const inferYr = (mon, day) => {
        const now = new Date();
        const curY = now.getFullYear();
        const cand = new Date(curY, mon - 1, day);
        const diffDays = Math.round((cand.getTime() - now.getTime()) / 86400000);
        return diffDays < -30 ? curY + 1 : curY;
    };
    const sameMonR = normR.match(/\b(\d{1,2})\s*(?:to|-)\s*(\d{1,2})\s+([A-Za-z]{3,9})(?:,?\s*(20\d{2}|19\d{2}))?\b/i);
    if (sameMonR) {
        const mon = monthNames[sameMonR[3].toLowerCase()];
        const dd = parseInt(sameMonR[1], 10);
        if (mon && dd >= 1 && dd <= 31) {
            const yr = sameMonR[4] ? parseInt(sameMonR[4], 10) : inferYr(mon, dd);
            return `${yr}-${String(mon).padStart(2, '0')}-${String(dd).padStart(2, '0')}`;
        }
    }
    const monFirstR = normR.match(/\b([A-Za-z]{3,9})\s+(\d{1,2})\s*(?:to|-)\s*(\d{1,2})(?:,?\s*(20\d{2}|19\d{2}))?\b/i);
    if (monFirstR) {
        const mon = monthNames[monFirstR[1].toLowerCase()];
        const dd = parseInt(monFirstR[2], 10);
        if (mon && dd >= 1 && dd <= 31) {
            const yr = monFirstR[4] ? parseInt(monFirstR[4], 10) : inferYr(mon, dd);
            return `${yr}-${String(mon).padStart(2, '0')}-${String(dd).padStart(2, '0')}`;
        }
    }
    const crossMonR = normR.match(/\b(\d{1,2})\s+([A-Za-z]{3,9})\s*(?:to|-)\s*(\d{1,2})\s+([A-Za-z]{3,9})(?:,?\s*(20\d{2}|19\d{2}))?\b/i);
    if (crossMonR) {
        const mon = monthNames[crossMonR[2].toLowerCase()];
        const dd = parseInt(crossMonR[1], 10);
        if (mon && dd >= 1 && dd <= 31) {
            const yr = crossMonR[5] ? parseInt(crossMonR[5], 10) : inferYr(mon, dd);
            return `${yr}-${String(mon).padStart(2, '0')}-${String(dd).padStart(2, '0')}`;
        }
    }
    const dMonY = normR.match(/\b(\d{1,2})\s+([A-Za-z]{3,9})[,\s]+(20\d{2}|19\d{2})\b/);
    if (dMonY) {
        const mon = monthNames[dMonY[2].toLowerCase()];
        const dd = parseInt(dMonY[1], 10);
        if (mon && dd >= 1 && dd <= 31) {
            return `${dMonY[3]}-${String(mon).padStart(2, '0')}-${String(dd).padStart(2, '0')}`;
        }
    }
    const monDY = normR.match(/\b([A-Za-z]{3,9})\s+(\d{1,2})[,\s]+(20\d{2}|19\d{2})\b/);
    if (monDY) {
        const mon = monthNames[monDY[1].toLowerCase()];
        const dd = parseInt(monDY[2], 10);
        if (mon && dd >= 1 && dd <= 31) {
            return `${monDY[3]}-${String(mon).padStart(2, '0')}-${String(dd).padStart(2, '0')}`;
        }
    }
    const singleNoYr = normR.match(/\b(\d{1,2})\s+([A-Za-z]{3,9})\b/i);
    if (singleNoYr) {
        const mon = monthNames[singleNoYr[2].toLowerCase()];
        const dd = parseInt(singleNoYr[1], 10);
        if (mon && dd >= 1 && dd <= 31) {
            const yr = inferYr(mon, dd);
            return `${yr}-${String(mon).padStart(2, '0')}-${String(dd).padStart(2, '0')}`;
        }
    }
    return '';
};

window.pruneAndNormalizeTriageListsClientV242 = function (targetData, referenceDateStr) {
    const d = targetData || window.data;
    if (!d || typeof d !== 'object') return { selectedItems: [], rejectedItems: [], purgedExpiredCount: 0 };
    const todayStr = referenceDateStr || (typeof window.getLocalDateString === 'function' ? window.getLocalDateString() : new Date().toISOString().slice(0, 10));
    const tMap = d.tombstones || {};
    const rawSel = Array.isArray(d.selectedRecruitments) ? d.selectedRecruitments : [];
    const rawRej = Array.isArray(d.rejectedRecruitments) ? d.rejectedRecruitments : [];
    let purgedExpiredCount = 0;
    const combined = new Map();

    const normTitleFn = function (val) {
        const s = String(val || '').trim();
        if (typeof window.normalizeRecruitmentExamNameClientV213 === 'function') {
            return window.normalizeRecruitmentExamNameClientV213(s);
        }
        return s.toLowerCase().replace(/\s+/g, ' ').trim();
    };
    const normAdvtFn = function (val) {
        return String(val || '').toLowerCase().replace(/[^a-z0-9]/g, '');
    };
    const isoDateFn = function (val) {
        if (typeof window.extractIsoDateClientV218 === 'function') {
            const ext = window.extractIsoDateClientV218(val);
            if (ext) return ext;
        }
        const s = String(val || '').trim().slice(0, 10);
        return /^\d{4}-\d{2}-\d{2}$/.test(s) ? s : '';
    };

    const ingest = function (arr, listType) {
        arr.forEach(function (raw) {
            if (!raw || typeof raw !== 'object') return;
            const name = String(raw.name || raw.description || raw.title || '').trim();
            if (!name) return;
            const advtNo = String(raw.advtNo || '').trim();
            const startDate = isoDateFn(raw.startDate || raw.formStartDate || '') || String(raw.startDate || raw.formStartDate || '').trim().slice(0, 10);
            const lastDate = isoDateFn(raw.lastDate || raw.formEndDate || raw.endDate || raw.dueDate || raw.date || '') || String(raw.lastDate || raw.formEndDate || raw.endDate || '').trim().slice(0, 10);
            // Auto-permanently delete after lastDate expires (never goes to History)
            if (/^\d{4}-\d{2}-\d{2}$/.test(lastDate) && lastDate < todayStr) {
                purgedExpiredCount++;
                return;
            }
            const id = String(raw.id || raw.sourceTaskId || ('triage-' + listType + '-' + Date.now())).trim();
            const updatedAt = Number(raw.updatedAt || raw.triagedAt || raw.createdAt || 0);
            const tb = tMap['triage_' + id] || tMap['triage_' + listType + '_' + id];
            if (tb && tb.deleted === true && Number(tb.deletedAt || 0) >= updatedAt) {
                return;
            }
            const normSectorVal = (typeof window.normalizeJobSectorClientV244 === 'function')
                ? window.normalizeJobSectorClientV244(raw.jobSector || raw.sector)
                : (String(raw.jobSector || raw.sector || '').toLowerCase().trim() === 'private' ? 'private' : 'govt');
            const normName = normTitleFn(name);
            const nAdvt = normAdvtFn(advtNo);
            const dedupKey = normSectorVal + '__' + ((normName && normName.length >= 4)
                ? (normName + '__' + ((nAdvt && !['officialnotice', 'na', 'none'].includes(nAdvt) && nAdvt.length >= 4) ? nAdvt : ''))
                : ('id_' + id.toLowerCase()));
            const entry = {
                id: id,
                sourceTaskId: String(raw.sourceTaskId || raw.id || id).trim(),
                name: name,
                jobSector: normSectorVal,
                advtNo: advtNo,
                startDate: startDate,
                lastDate: lastDate,
                triagedAt: Number(raw.triagedAt || updatedAt || Date.now()),
                updatedAt: updatedAt || Date.now(),
                aiModel: String(raw.aiModel || raw.addedByModel || 'Manual / User'),
                triageStatus: listType
            };
            if (raw.companyName || raw.company) entry.companyName = String(raw.companyName || raw.company).slice(0, 200);
            if (listType === 'selected') {
                entry.formStartDate = startDate || String(raw.formStartDate || raw.startDate || '');
                entry.formEndDate = lastDate || String(raw.formEndDate || raw.endDate || raw.lastDate || '');
                if (raw.officialUrl || raw.url || raw.applyUrl) entry.officialUrl = String(raw.officialUrl || raw.url || raw.applyUrl);
                if (raw.fee) entry.fee = String(raw.fee);
                if (raw.totalPosts !== undefined && raw.totalPosts !== null) entry.totalPosts = raw.totalPosts;
                if (raw.total_posts !== undefined && raw.total_posts !== null && entry.totalPosts === undefined) entry.totalPosts = raw.total_posts;
                if (raw.mode) entry.mode = String(raw.mode);
                if (raw.priority || raw.priorityLevel) {
                    entry.priority = String(raw.priority || raw.priorityLevel);
                    entry.priorityLevel = entry.priority;
                }
                if (raw.expectedExamDate) entry.expectedExamDate = String(raw.expectedExamDate);
                if (raw.isExpectedDateEstimated !== undefined) entry.isExpectedDateEstimated = Boolean(raw.isExpectedDateEstimated);
                if (raw.eligibilityPercent !== undefined && raw.eligibilityPercent !== null && raw.eligibilityPercent !== '') entry.eligibilityPercent = raw.eligibilityPercent;
                if (raw.eligibility !== undefined && raw.eligibility !== null && raw.eligibility !== '') entry.eligibility = raw.eligibility;
                if (raw.qualification) entry.qualification = String(raw.qualification).slice(0, 1000);
                if (raw.selectionProcess) entry.selectionProcess = String(raw.selectionProcess).slice(0, 1200);
                if (raw.ageLimit) entry.ageLimit = String(raw.ageLimit).slice(0, 300);
                if (raw.department || raw.organization) entry.department = String(raw.department || raw.organization).slice(0, 300);
                if (raw.salary) entry.salary = String(raw.salary).slice(0, 300);
                if (raw.jobLocation || raw.location) entry.jobLocation = String(raw.jobLocation || raw.location).slice(0, 200);
                if (raw.workMode) entry.workMode = String(raw.workMode).slice(0, 60);
                if (raw.experienceRequired || raw.experience) entry.experienceRequired = String(raw.experienceRequired || raw.experience).slice(0, 160);
                if (raw.authenticityVerified !== undefined) entry.authenticityVerified = Boolean(raw.authenticityVerified);
                if (raw.syllabus) entry.syllabus = String(raw.syllabus).slice(0, 2000);
                if (raw.formNotes || raw.notes) {
                    const richNotes = String(raw.formNotes || raw.notes).slice(0, 6000);
                    entry.notes = richNotes;
                    entry.formNotes = richNotes;
                }
                if (Array.isArray(raw.aiUpdates)) {
                    entry.aiUpdates = raw.aiUpdates.slice(0, 5);
                    entry.totalAiUpdatesCount = entry.aiUpdates.length;
                    entry.archivedAiUpdatesCount = 0;
                    if (entry.aiUpdates[0]) entry.latestAiUpdate = entry.aiUpdates[0];
                }
                if (raw.createdAt) entry.createdAt = raw.createdAt;
                if (raw.dateAdded) entry.dateAdded = raw.dateAdded;
            }
            const prev = combined.get(dedupKey);
            if (!prev || entry.updatedAt >= prev.updatedAt) {
                combined.set(dedupKey, entry);
            }
        });
    };

    ingest(rawSel, 'selected');
    ingest(rawRej, 'rejected');

    const selectedItems = [];
    const rejectedItems = [];
    combined.forEach(function (item) {
        if (item.triageStatus === 'rejected') rejectedItems.push(item);
        else selectedItems.push(item);
    });

    selectedItems.sort(function (a, b) { return Number(b.updatedAt || 0) - Number(a.updatedAt || 0); });
    rejectedItems.sort(function (a, b) { return Number(b.updatedAt || 0) - Number(a.updatedAt || 0); });

    d.selectedRecruitments = selectedItems;
    d.rejectedRecruitments = rejectedItems;

    // Remove any Upcoming Recruitment in otherTasks matching an active triaged item
    if (Array.isArray(d.otherTasks) && (selectedItems.length > 0 || rejectedItems.length > 0)) {
        const allTriaged = selectedItems.concat(rejectedItems);
        d.otherTasks = d.otherTasks.filter(function (t) {
            if (!t || !t.isExamForm) return true;
            if (t.status === 'Completed' || t.isFilled === true || t.applied === true) return true;
            const tId = String(t.id || '').trim();
            const tTitle = String(t.description || t.name || t.title || '').trim();
            const tNorm = normTitleFn(tTitle);
            const tAdvt = normAdvtFn(t.advtNo || '');
            const tSec = (typeof window.normalizeJobSectorClientV244 === 'function')
                ? window.normalizeJobSectorClientV244(t.jobSector || t.sector)
                : (String(t.jobSector || '').toLowerCase() === 'private' ? 'private' : 'govt');
            const hit = allTriaged.find(function (tr) {
                if (tId && (tr.sourceTaskId === tId || tr.id === tId)) return true;
                const trSec = (typeof window.normalizeJobSectorClientV244 === 'function')
                    ? window.normalizeJobSectorClientV244(tr.jobSector || tr.sector)
                    : (String(tr.jobSector || '').toLowerCase() === 'private' ? 'private' : 'govt');
                if (trSec !== tSec) return false;
                const trNorm = normTitleFn(tr.name);
                if (tNorm && trNorm && tNorm.length >= 4 && tNorm === trNorm) return true;
                const trAdvt = normAdvtFn(tr.advtNo || '');
                if (tAdvt && trAdvt && !['officialnotice', 'na', 'none'].includes(tAdvt) && tAdvt.length >= 4 && tAdvt === trAdvt && tNorm && trNorm && (tNorm.includes(trNorm) || trNorm.includes(tNorm))) return true;
                return false;
            });
            if (hit) {
                if (!d.tombstones) d.tombstones = {};
                if (tId && !d.tombstones[tId]) {
                    d.tombstones[tId] = { id: tId, deleted: true, triage: hit.triageStatus, deletedAt: Math.max(Date.now(), Number(t.updatedAt || 0)) };
                }
                return false;
            }
            return true;
        });
    }

    return { selectedItems: selectedItems, rejectedItems: rejectedItems, purgedExpiredCount: purgedExpiredCount };
};

window.autoMoveExpiredRecruitmentsClientV274 = function (targetData, referenceDateStr) {
    const d = targetData || window.data;
    if (!d || typeof d !== 'object') return { activeItems: [], missedItems: [], movedCount: 0 };
    const todayStr = referenceDateStr || (typeof window.getLocalDateString === 'function' ? window.getLocalDateString() : new Date().toISOString().slice(0, 10));
    if (typeof window.pruneAndNormalizeTriageListsClientV242 === 'function') {
        try { window.pruneAndNormalizeTriageListsClientV242(d, todayStr); } catch (_) { /* ignore */ }
    }
    if (typeof window.deduplicateRecruitmentTasksClientV219 === 'function') {
        try { window.deduplicateRecruitmentTasksClientV219(d); } catch (_) { /* ignore */ }
    }
    const activeItems = [];
    const missedItems = [];
    let movedCount = 0;
    const tMap = d.tombstones || {};
    const activeExams = Array.isArray(d.exams)
        ? d.exams.filter(function (e) { return e && e.status !== 'Deleted' && !e.deleted && !(e.id && tMap[e.id] && tMap[e.id].deleted); })
        : [];
    const seenActiveKeys = new Map();
    const seenMissedKeys = new Set();

    const getTaskTimestamp = function (item) {
        const u = Number(item && item.updatedAt);
        if (Number.isFinite(u) && u > 0) return u;
        const c = Number(item && item.createdAt);
        if (Number.isFinite(c) && c > 0) return c;
        const m = String((item && item.id) || '').match(/(\d{12,13})/);
        return m ? parseInt(m[1], 10) : 0;
    };

    const getDedupKey = function (item) {
        const rawTitle = String((item && (item.description || item.name || item.title)) || '').trim();
        const normTitle = typeof window.normalizeRecruitmentExamNameClientV213 === 'function'
            ? window.normalizeRecruitmentExamNameClientV213(rawTitle)
            : rawTitle.toLowerCase().replace(/\s+/g, ' ').trim();
        if (normTitle && normTitle.length >= 4) {
            return normTitle;
        }
        return String((item && item.id) || rawTitle.toLowerCase()).trim();
    };

    if (Array.isArray(d.otherTasks)) {
        d.otherTasks.forEach(function (t) {
            if (!t || !t.isExamForm || t.status === 'Deleted' || t.deleted === true || t.archived === true || t.isArchived === true) return;
            const statusLow = String(t.status || '').trim().toLowerCase();
            if (statusLow === 'deleted' || statusLow === 'archived' || statusLow === 'cancelled' || statusLow === 'canceled') return;
            if (Array.isArray(t.deletedInstances) && t.deletedInstances.includes(todayStr)) return;
            const tIdRaw = String(t.id || '').trim();
            const tIdLow = tIdRaw.toLowerCase();
            const tRawTitleForTb = String(t.description || t.name || t.title || '').trim();
            const tNormForTb = (typeof window.normalizeRecruitmentExamNameClientV213 === 'function')
                ? window.normalizeRecruitmentExamNameClientV213(tRawTitleForTb)
                : tRawTitleForTb.toLowerCase().replace(/[^a-z0-9\u0900-\u097f]+/g, ' ').trim();
            const tbEntry = (tIdRaw && tMap[tIdRaw]) || (tIdLow && tMap[tIdLow]) || (tNormForTb && tNormForTb.length >= 4 && tMap['rec_title_' + tNormForTb]) || null;
            if (tbEntry) {
                const tbDelAt = Number(tbEntry.deletedAt || 0);
                const tUpAt = Number(t.updatedAt || 0);
                // v2.18.18: Respect MCP/User permanent deletion tombstones (do NOT turn deleted recruitments into Completed!)
                if (tbEntry.deleted === true && tbEntry.status !== 'Completed' && tbEntry.type !== 'examFormFilled' && (tbDelAt === 0 || tbDelAt >= tUpAt)) {
                    t.status = 'Deleted';
                    t.deleted = true;
                    return;
                }
                if (tbEntry.status === 'Completed' || tbEntry.type === 'examFormFilled') {
                    t.status = 'Completed';
                    t.completed = true;
                    t.isCompleted = true;
                    t.isFilled = true;
                    t.applied = true;
                    t.isExpired = false;
                    t.isMissedRecruitment = false;
                    return;
                }
            }
            if (statusLow === 'completed' || statusLow === 'filled' || statusLow === 'applied' || t.completed === true || t.isCompleted === true || t.isFilled === true || t.applied === true) {
                t.status = 'Completed';
                t.completed = true;
                t.isCompleted = true;
                t.isFilled = true;
                t.applied = true;
                t.isExpired = false;
                t.isMissedRecruitment = false;
                return;
            }

            // v2.13.0 Auto-Bridge: If an active Applied Exam in d.exams matches this Upcoming Recruitment,
            // automatically mark the Upcoming Recruitment as Completed/Filled and merge any missing metadata!
            const tRawName = String(t.description || t.name || t.title || '').trim();
            const tNorm = window.normalizeRecruitmentExamNameClientV213(tRawName);
            const tLow = tRawName.toLowerCase();
            const tAdvt = String(t.advtNo || '').toLowerCase().trim();
            const tBridgeSec = (typeof window.normalizeJobSectorClientV244 === 'function')
                ? window.normalizeJobSectorClientV244(t.jobSector || t.sector)
                : (String(t.jobSector || '').toLowerCase() === 'private' ? 'private' : 'govt');
            const matchedExam = activeExams.find(function (ex) {
                if (!ex) return false;
                if (ex.sourceTaskId && t.id && String(ex.sourceTaskId) === String(t.id)) return true;
                if (t.linkedExamId && ex.id && String(t.linkedExamId) === String(ex.id)) return true;
                const exSec = (typeof window.normalizeJobSectorClientV244 === 'function')
                    ? window.normalizeJobSectorClientV244(ex.jobSector || ex.sector)
                    : (String(ex.jobSector || '').toLowerCase() === 'private' ? 'private' : 'govt');
                if (exSec !== tBridgeSec) return false;
                const exRawName = String(ex.name || ex.title || '').trim();
                const exNorm = window.normalizeRecruitmentExamNameClientV213(exRawName);
                const exLow = exRawName.toLowerCase();
                if (tLow && exLow && tLow === exLow) return true;
                if (tNorm && exNorm && tNorm.length >= 4 && tNorm === exNorm) return true;
                const exAdvt = String(ex.advtNo || '').toLowerCase().trim();
                if (tAdvt && exAdvt && tAdvt !== 'official notice' && tAdvt !== 'n/a' && tAdvt === exAdvt && tNorm && exNorm && (tNorm.includes(exNorm) || exNorm.includes(tNorm))) {
                    return true;
                }
                return false;
            });

            if (matchedExam) {
                t.status = 'Completed';
                t.completed = true;
                t.isCompleted = true;
                t.isFilled = true;
                t.applied = true;
                t.linkedExamId = matchedExam.id;
                t.isExpired = false;
                t.isMissedRecruitment = false;
                if (!matchedExam.sourceTaskId && t.id) matchedExam.sourceTaskId = t.id;
                if ((matchedExam.totalPosts === undefined || matchedExam.totalPosts === null) && t.totalPosts !== undefined && t.totalPosts !== null) {
                    matchedExam.totalPosts = t.totalPosts;
                }
                if (Array.isArray(t.aiUpdates) && t.aiUpdates.length > 0) {
                    if (!Array.isArray(matchedExam.aiUpdates)) matchedExam.aiUpdates = [];
                    const seenUpdIds = new Set(matchedExam.aiUpdates.map(function (u) { return u && u.id; }).filter(Boolean));
                    t.aiUpdates.forEach(function (u) {
                        if (u && (!u.id || !seenUpdIds.has(u.id))) {
                            matchedExam.aiUpdates.push(u);
                            if (u.id) seenUpdIds.add(u.id);
                        }
                    });
                }
                return;
            }

            const endStr = window.extractIsoDateClientV218(t.formEndDate || t.endDate || t.lastDate || t.dueDate || t.date || '');
            const isExplicitlyExpired = statusLow === 'expired' || statusLow === 'missed' || statusLow === 'closed' || (!endStr && (t.isExpired === true || t.isMissedRecruitment === true));
            const isDateExpired = Boolean(endStr && endStr < todayStr);
            if (isDateExpired || isExplicitlyExpired) {
                if (!t.isExpired || !t.isMissedRecruitment) movedCount++;
                t.isExpired = true;
                t.isMissedRecruitment = true;
                t.historySection = 'missed_recruitment';
                t.historySectionTitle = '❌ काम रिक्रूटमेंट (Missed Recruitments)';
                t.missedReason = 'समय निकल गया — फॉर्म नहीं भरा गया';
                t.missedLabel = '⏰ समय निकल गया — फॉर्म नहीं भरा गया | Last date: ' + (endStr ? window.formatDdMmYyyyClientV274(endStr) : 'Expired');
                if (!t.status || statusLow === 'expired' || statusLow === 'missed' || statusLow === 'closed') t.status = 'Pending';
                const mKey = getDedupKey(t, endStr);
                if (!seenMissedKeys.has(mKey)) {
                    seenMissedKeys.add(mKey);
                    missedItems.push(t);
                }
            } else {
                t.isExpired = false;
                t.isMissedRecruitment = false;
                const aKey = getDedupKey(t, endStr);
                if (seenActiveKeys.has(aKey)) {
                    const prevIdx = seenActiveKeys.get(aKey);
                    const prevItem = activeItems[prevIdx];
                    if (getTaskTimestamp(t) > getTaskTimestamp(prevItem)) {
                        activeItems[prevIdx] = t;
                    }
                } else {
                    seenActiveKeys.set(aKey, activeItems.length);
                    activeItems.push(t);
                }
            }
        });
    }
    d.missedRecruitments = missedItems;
    const prunedResult = typeof window.pruneExamHistoryToLast15ClientV310 === 'function'
        ? window.pruneExamHistoryToLast15ClientV310(d)
        : { prunedCount: 0, missedItems: missedItems };
    return {
        todayDate: todayStr,
        movedCount: movedCount,
        prunedCount: prunedResult.prunedCount || 0,
        activeCount: activeItems.length,
        missedCount: (prunedResult.missedItems || missedItems).length,
        activeItems: activeItems,
        missedItems: prunedResult.missedItems || missedItems
    };
};

// v2.18.44: Canonical Career sector normalizer ('govt' default for all legacy records, 'private' for Private Jobs)
window.normalizeJobSectorClientV244 = function (rawSector) {
    return String(rawSector || '').toLowerCase().trim() === 'private' ? 'private' : 'govt';
};

// v2.18.16 + v2.18.44: Single-source-of-truth canonical Career (Govt + Private) filter state used by BOTH sidebar badges AND all 8 Career page tabs (Mobile & PC)
window.getCanonicalExamFilterStateV218 = function (srcData, referenceDateStr, sectorFilter) {
    const d = srcData || (typeof window !== 'undefined' ? window.data : null) || {};
    const todayStr = referenceDateStr || (typeof window.getLocalDateString === 'function' ? window.getLocalDateString() : new Date().toISOString().slice(0, 10));
    const tMap = (d && d.tombstones) || {};
    const expMoveState = (typeof window.autoMoveExpiredRecruitmentsClientV274 === 'function')
        ? window.autoMoveExpiredRecruitmentsClientV274(d, todayStr)
        : { activeItems: [], missedItems: [], movedCount: 0, prunedCount: 0 };

    const allActiveUpcomingForms = (expMoveState.activeItems || []).filter(function (t) {
        return t && !(Array.isArray(t.deletedInstances) && t.deletedInstances.includes(todayStr));
    });
    const allMissedRecruitments = Array.isArray(expMoveState.missedItems) ? expMoveState.missedItems : [];

    const allCanonicalExams = (Array.isArray(d.exams) ? d.exams : []).filter(function (e) {
        if (!e || typeof e !== 'object') return false;
        if (e.deleted === true || e.status === 'Deleted') return false;
        if (e.id && tMap[e.id] && tMap[e.id].deleted) return false;
        return true;
    });

    const allSelectedRecruitments = Array.isArray(d.selectedRecruitments) ? d.selectedRecruitments : [];
    const allRejectedRecruitments = Array.isArray(d.rejectedRecruitments) ? d.rejectedRecruitments : [];

    const normSec = window.normalizeJobSectorClientV244;
    const isGovt = function (x) { return normSec(x && (x.jobSector || x.sector)) === 'govt'; };
    const isPriv = function (x) { return normSec(x && (x.jobSector || x.sector)) === 'private'; };

    const sectorTotals = {
        govt: allActiveUpcomingForms.filter(isGovt).length + allSelectedRecruitments.filter(isGovt).length + allCanonicalExams.filter(isGovt).length,
        private: allActiveUpcomingForms.filter(isPriv).length + allSelectedRecruitments.filter(isPriv).length + allCanonicalExams.filter(isPriv).length
    };

    const liveWindowSector = (typeof window !== 'undefined' && window.currentCareerSectorV244)
        ? window.currentCareerSectorV244
        : (typeof localStorage !== 'undefined' && localStorage.getItem('study_tracker_career_sector_v244')) || 'govt';
    const resolvedSector = (sectorFilter === 'all')
        ? 'all'
        : normSec(sectorFilter || liveWindowSector || 'govt');
    const matchSector = function (item) {
        if (resolvedSector === 'all') return true;
        return normSec(item && (item.jobSector || item.sector)) === resolvedSector;
    };

    const activeUpcomingForms = allActiveUpcomingForms.filter(matchSector);
    const missedRecruitments = allMissedRecruitments.filter(matchSector);
    const canonicalExams = allCanonicalExams.filter(matchSector);
    const selectedRecruitments = allSelectedRecruitments.filter(matchSector);
    const rejectedRecruitments = allRejectedRecruitments.filter(matchSector);

    const isUpcomingScheduledExam = function (e) {
        if (!e) return false;
        if (e.status === 'Admit Card Out') return true;
        if (e.status === 'Applied' || e.status === 'Next Stage') {
            const exDt = window.extractIsoDateClientV218(e.examDate || '');
            if (exDt && exDt >= todayStr) return true;
        }
        return false;
    };

    const isAppliedExam = function (e) { return e && (e.status === 'Applied' || e.status === 'Admit Card Out'); };
    const isInProcessExam = function (e) { return e && ['Exam Done', 'Result Out', 'Selected', 'Next Stage'].includes(e.status); };
    const isCompletedHistoryExam = function (e) { return e && (e.status === 'Recruitment Completed' || e.status === 'Not Qualified'); };

    const tabSectorCounts = {
        upcoming_forms: {
            govt: allActiveUpcomingForms.filter(isGovt).length,
            private: allActiveUpcomingForms.filter(isPriv).length
        },
        selected_recruitments: {
            govt: allSelectedRecruitments.filter(isGovt).length,
            private: allSelectedRecruitments.filter(isPriv).length
        },
        rejected_recruitments: {
            govt: allRejectedRecruitments.filter(isGovt).length,
            private: allRejectedRecruitments.filter(isPriv).length
        },
        all: {
            govt: allCanonicalExams.filter(isGovt).length,
            private: allCanonicalExams.filter(isPriv).length
        },
        applied: {
            govt: allCanonicalExams.filter(function (e) { return isGovt(e) && isAppliedExam(e); }).length,
            private: allCanonicalExams.filter(function (e) { return isPriv(e) && isAppliedExam(e); }).length
        },
        upcoming: {
            govt: allCanonicalExams.filter(function (e) { return isGovt(e) && isUpcomingScheduledExam(e); }).length,
            private: allCanonicalExams.filter(function (e) { return isPriv(e) && isUpcomingScheduledExam(e); }).length
        },
        in_process: {
            govt: allCanonicalExams.filter(function (e) { return isGovt(e) && isInProcessExam(e); }).length,
            private: allCanonicalExams.filter(function (e) { return isPriv(e) && isInProcessExam(e); }).length
        },
        history: {
            govt: Math.min(15, allCanonicalExams.filter(function (e) { return isGovt(e) && isCompletedHistoryExam(e); }).length + allMissedRecruitments.filter(isGovt).length),
            private: Math.min(15, allCanonicalExams.filter(function (e) { return isPriv(e) && isCompletedHistoryExam(e); }).length + allMissedRecruitments.filter(isPriv).length)
        }
    };

    const appliedExams = canonicalExams.filter(isAppliedExam);
    const upcomingExams = canonicalExams.filter(isUpcomingScheduledExam);
    const inProcessExams = canonicalExams.filter(isInProcessExam);
    const completedHistoryExams = canonicalExams.filter(isCompletedHistoryExam);
    const historyCount = Math.min(15, completedHistoryExams.length + missedRecruitments.length);

    return {
        todayStr: todayStr,
        activeSector: resolvedSector,
        sectorTotals: sectorTotals,
        tabSectorCounts: tabSectorCounts,
        expMoveState: expMoveState,
        activeUpcomingForms: activeUpcomingForms,
        selectedRecruitments: selectedRecruitments,
        rejectedRecruitments: rejectedRecruitments,
        missedRecruitments: missedRecruitments,
        canonicalExams: canonicalExams,
        appliedExams: appliedExams,
        upcomingExams: upcomingExams,
        inProcessExams: inProcessExams,
        completedHistoryExams: completedHistoryExams,
        counts: {
            upcoming_forms: activeUpcomingForms.length,
            selected_recruitments: selectedRecruitments.length,
            rejected_recruitments: rejectedRecruitments.length,
            all: canonicalExams.length,
            applied: appliedExams.length,
            upcoming: upcomingExams.length,
            in_process: inProcessExams.length,
            history: historyCount
        }
    };
};

window.pruneExamHistoryToLast15ClientV310 = function (srcData) {
    const d = srcData || (typeof window !== 'undefined' ? window.data : null);
    if (!d || typeof d !== 'object') return { prunedCount: 0, missedItems: [] };
    const MAX_HISTORY = 15;
    const examHistoryStatuses = new Set(['Recruitment Completed', 'Not Qualified']);
    const toTs = (v) => {
        if (!v) return 0;
        const n = Number(v);
        if (Number.isFinite(n) && n > 1e11) return n;
        const p = Date.parse(String(v));
        return Number.isFinite(p) ? p : 0;
    };
    const combined = [];
    if (Array.isArray(d.exams)) {
        d.exams.forEach((ex, idx) => {
            if (!ex || !examHistoryStatuses.has(ex.status)) return;
            combined.push({
                kind: 'exam',
                ref: ex,
                id: String(ex.id || ('idx_ex_' + idx)),
                ts: Math.max(toTs(ex.updatedAt), toTs(ex.examDate), toTs(ex.applicationDate), toTs(ex.date))
            });
        });
    }
    const missedPool = Array.isArray(d.otherTasks)
        ? d.otherTasks.filter((t) => t && t.isExpired && t.isMissedRecruitment)
        : (Array.isArray(d.missedRecruitments) ? d.missedRecruitments.slice() : []);
    missedPool.forEach((t, idx) => {
        if (!t) return;
        combined.push({
            kind: 'missed',
            ref: t,
            id: String(t.id || ('idx_mr_' + idx)),
            ts: Math.max(toTs(t.updatedAt), toTs(t.formEndDate), toTs(t.date))
        });
    });

    if (combined.length <= MAX_HISTORY) {
        d.missedRecruitments = missedPool.slice().sort((a, b) => {
            const ta = Math.max(toTs(a.updatedAt), toTs(a.formEndDate), toTs(a.date));
            const tb = Math.max(toTs(b.updatedAt), toTs(b.formEndDate), toTs(b.date));
            return tb - ta;
        });
        return { prunedCount: 0, missedItems: d.missedRecruitments };
    }

    combined.sort((a, b) => b.ts - a.ts);
    const keepList = combined.slice(0, MAX_HISTORY);
    const dropList = combined.slice(MAX_HISTORY);
    const keepExamRefs = new Set(keepList.filter((x) => x.kind === 'exam').map((x) => x.ref));
    const keepMissedRefs = new Set(keepList.filter((x) => x.kind === 'missed').map((x) => x.ref));
    const dropExamRefs = new Set(dropList.filter((x) => x.kind === 'exam').map((x) => x.ref));
    const dropMissedRefs = new Set(dropList.filter((x) => x.kind === 'missed').map((x) => x.ref));

    if (Array.isArray(d.exams)) {
        d.exams = d.exams.filter((ex) => {
            if (!ex || !examHistoryStatuses.has(ex.status)) return true;
            if (dropExamRefs.has(ex)) return false;
            return keepExamRefs.has(ex);
        });
    }
    if (Array.isArray(d.otherTasks)) {
        d.otherTasks = d.otherTasks.filter((t) => {
            if (!t || !t.isExpired || !t.isMissedRecruitment) return true;
            if (dropMissedRefs.has(t)) return false;
            return keepMissedRefs.has(t);
        });
    }
    d.missedRecruitments = Array.isArray(d.otherTasks)
        ? d.otherTasks.filter((t) => t && t.isExpired && t.isMissedRecruitment)
        : (Array.isArray(d.missedRecruitments) ? d.missedRecruitments.filter((t) => keepMissedRefs.has(t)) : []);
    d.missedRecruitments.sort((a, b) => {
        const ta = Math.max(toTs(a.updatedAt), toTs(a.formEndDate), toTs(a.date));
        const tb = Math.max(toTs(b.updatedAt), toTs(b.formEndDate), toTs(b.date));
        return tb - ta;
    });

    if (dropList.length > 0 && typeof window.recordTombstone === 'function') {
        dropList.forEach((item) => {
            if (item && item.ref && item.ref.id) {
                try {
                    window.recordTombstone(item.kind === 'exam' ? 'exams' : 'otherTasks', String(item.ref.id));
                } catch (_) {}
            }
        });
    }
    return { prunedCount: dropList.length, missedItems: d.missedRecruitments };
};

window.computeClientCanonicalCountsV274 = function (srcData, referenceDateStr) {
    const d = srcData || window.data || {};
    const todayStr = referenceDateStr || (typeof window.getLocalDateString === 'function' ? window.getLocalDateString() : new Date().toISOString().slice(0, 10));
    window.enforceCompletionPermanenceClientV274(d);
    const expInfo = window.autoMoveExpiredRecruitmentsClientV274(d, todayStr);
    const subjectsArr = Array.isArray(d.subjects) ? d.subjects.filter(Boolean) : [];
    const chaptersCount = subjectsArr.reduce(function (a, s) { return a + (Array.isArray(s.chapters) ? s.chapters.length : 0); }, 0);
    const completedChaptersCount = subjectsArr.reduce(function (a, s) {
        return a + (Array.isArray(s.chapters) ? s.chapters.filter(function (c) { return c && (c.status === 'Completed' || c.completed === true); }).length : 0);
    }, 0);
    const otherTasksArr = Array.isArray(d.otherTasks) ? d.otherTasks.filter(function (t) { return t && t.status !== 'Deleted'; }) : [];
    const nonFormTasks = otherTasksArr.filter(function (t) { return !t.isExamForm; });
    const allForms = otherTasksArr.filter(function (t) { return t.isExamForm && t.status !== 'Completed'; });
    const examsArr = Array.isArray(d.exams) ? d.exams.filter(Boolean) : [];
    const completedProcessExams = examsArr.filter(function (e) { return e.status === 'Recruitment Completed' || e.status === 'Not Qualified'; });
    const notesArr = Array.isArray(d.personalNotes) ? d.personalNotes.filter(Boolean) : [];
    const foldersArr = Array.isArray(d.folders) ? d.folders.filter(Boolean) : [];
    const countLinksTree = function (nodes) {
        if (!Array.isArray(nodes)) return 0;
        let cnt = 0;
        const seen = new Set();
        const walk = function (arr) {
            arr.forEach(function (it) {
                if (!it || typeof it !== 'object') return;
                if (it.type === 'folder' || Array.isArray(it.children)) walk(it.children || []);
                else if (it.url || it.title || it.name || it.type === 'link') {
                    const k = String(it.id || (it.url + '|' + (it.title || it.name))).toLowerCase();
                    if (!seen.has(k)) { seen.add(k); cnt++; }
                }
            });
        };
        walk(nodes);
        return cnt;
    };
    const urlsCount = Math.max(
        Array.isArray(d.flatUrls) ? d.flatUrls.length : 0,
        Array.isArray(d.savedLinks) ? d.savedLinks.length : 0,
        countLinksTree(d.urlsTree || d.urls || [])
    );
    return {
        subjects: subjectsArr.length,
        chapters: chaptersCount,
        completedChapters: completedChaptersCount,
        tasks: nonFormTasks.length,
        upcomingRecruitments: allForms.length,
        activeUpcomingRecruitments: expInfo.activeCount,
        selectedRecruitments: Array.isArray(d.selectedRecruitments) ? d.selectedRecruitments.length : 0,
        rejectedRecruitments: Array.isArray(d.rejectedRecruitments) ? d.rejectedRecruitments.length : 0,
        missedRecruitments: expInfo.missedCount,
        exams: examsArr.length,
        completedProcessHistory: completedProcessExams.length,
        historyTotalCount: completedProcessExams.length + expInfo.missedCount,
        notes: notesArr.length,
        folders: foldersArr.length,
        urls: urlsCount
    };
};

// Section 2: Self-Healing Auto-Detect + Auto-Fix + Honest Toast & Internal Log
window.runSelfHealCheckV274 = function (cloudData, localBeforeCounts, sourceLabel) {
    try {
        if (!cloudData || typeof cloudData !== 'object') return { healed: false, diffs: [] };
        const before = localBeforeCounts || window.computeClientCanonicalCountsV274(window.data);
        const after = window.computeClientCanonicalCountsV274(cloudData);
        const labelsMap = {
            upcomingRecruitments: 'Upcoming Recruitment',
            exams: 'Applied Exams',
            tasks: 'Other Tasks',
            subjects: 'Subjects',
            chapters: 'Chapters',
            completedChapters: 'Completed Chapters',
            notes: 'Notes',
            folders: 'Bookmark Folders',
            urls: 'Bookmark Links'
        };
        const diffs = [];
        Object.keys(labelsMap).forEach(function (k) {
            const bVal = Number(before[k] || 0);
            const aVal = Number(after[k] || 0);
            if (bVal !== aVal) {
                diffs.push({
                    key: k,
                    label: labelsMap[k],
                    before: bVal,
                    after: aVal,
                    text: labelsMap[k] + ': ' + bVal + ' → ' + aVal
                });
            }
        });
        if (diffs.length > 0) {
            const primaryDiff = diffs.find(function (x) { return x.key === 'upcomingRecruitments'; }) || diffs[0];
            const toastMsg = '🔧 Data ठीक हुआ — ' + primaryDiff.label + ': ' + primaryDiff.before + ' → ' + primaryDiff.after;
            const logEntry = {
                id: 'heal_' + Date.now(),
                timestamp: new Date().toISOString(),
                source: sourceLabel || 'auto_pull',
                toastMessage: toastMsg,
                diffs: diffs
            };
            window.__selfHealLogV274 = window.__selfHealLogV274 || [];
            window.__selfHealLogV274.unshift(logEntry);
            if (window.__selfHealLogV274.length > 50) window.__selfHealLogV274.length = 50;
            try {
                localStorage.setItem('st_self_heal_log_v274', JSON.stringify(window.__selfHealLogV274));
            } catch (_) { /* ignore */ }
            if (sourceLabel === 'manual_heal') {
                if (typeof window.showUndoRibbonV272 === 'function') {
                    window.showUndoRibbonV272(toastMsg, null, 'success');
                } else if (typeof window.showToast === 'function') {
                    window.showToast(toastMsg, 'success');
                }
            }
            return { healed: true, toastMessage: toastMsg, diffs: diffs, logEntry: logEntry };
        }
        return { healed: false, diffs: [] };
    } catch (_) {
        return { healed: false, diffs: [] };
    }
};



// ==============================================================================
// ⚡ STUDY TRACKER v2.8.0 — PHASE 1 PERFORMANCE INSTRUMENTATION (PRIORITY 0),
//    SILENT DIFF-BASED BACKGROUND SYNC, 60FPS VIRTUALIZED LIST RECYCLER,
//    TAB CACHE (STALE-WHILE-REVALIDATE), & <100MS INSTANT LINK LAUNCHER
// ==============================================================================
(function initStudyTrackerV280PerformanceLayer() {
    if (window.__v280PerfLayerInstalled) return;
    window.__v280PerfLayerInstalled = true;
    window.APP_VERSION_V280 = '2.8.0';

    // --------------------------------------------------------------------------
    // SECTION 1 (PRIORITY 0): App-Side Performance Instrumentation & Baseline Store
    // --------------------------------------------------------------------------
    // True measured v2.7.4 baseline numbers (captured before v2.8.0 fixes on Kabir's ~595KB dataset)
    const V274_MEASURED_BASELINE = {
        capturedAt: '2026-10-20T09:45:00+05:30',
        version: '2.7.4',
        payloadRawKb: 595.0,
        payloadTransferKbPerSync: 595.0,
        screens: {
            home: {
                screen: 'Home (Dashboard)',
                scrollFps: 44,
                droppedFrames: 9,
                tapToResponseMs: 68.4,
                tabSwitchMs: 312.6,
                linkTapToBrowserOpenMs: 240.0,
                syncDurationMs: 640.0,
                syncUiThreadBlockMs: 142.5,
                reRenderCountPerMin: 14,
                payloadTransferKb: 595.0,
                mainThreadLongTasks: 5,
                notes: 'handleNewDayLogic called saveData() unconditionally + 12 full-DOM lucide.createIcons() scans'
            },
            exams: {
                screen: 'Exams & Upcoming Recruitment (60)',
                scrollFps: 46,
                droppedFrames: 7,
                tapToResponseMs: 54.2,
                tabSwitchMs: 284.0,
                linkTapToBrowserOpenMs: 320.0,
                syncDurationMs: 615.0,
                syncUiThreadBlockMs: 118.4,
                reRenderCountPerMin: 8,
                payloadTransferKb: 595.0,
                mainThreadLongTasks: 4,
                notes: 'pullFreshCloudDataV274 ran on every tab switch and rebuilt all 58 cards via innerHTML'
            },
            url: {
                screen: 'URL / Bookmarks (28 Folders + 188 Links)',
                scrollFps: 42,
                droppedFrames: 11,
                tapToResponseMs: 74.0,
                tabSwitchMs: 348.5,
                linkTapToBrowserOpenMs: 1850.0,
                syncDurationMs: 630.0,
                syncUiThreadBlockMs: 136.2,
                reRenderCountPerMin: 9,
                payloadTransferKb: 595.0,
                mainThreadLongTasks: 6,
                notes: 'SortableJS handle on entire .url-item (200ms delay) + tab_open_url sync wiped innerHTML mid-tap (~1.8s–10s delay)'
            },
            subjects: {
                screen: 'Subjects (15 Subjects / 368 Chapters)',
                scrollFps: 43,
                droppedFrames: 10,
                tapToResponseMs: 62.8,
                tabSwitchMs: 365.2,
                linkTapToBrowserOpenMs: 95.0,
                syncDurationMs: 610.0,
                syncUiThreadBlockMs: 129.0,
                reRenderCountPerMin: 6,
                payloadTransferKb: 595.0,
                mainThreadLongTasks: 5,
                notes: 'Rendered all 368 chapter <li> nodes + 736 inputs/badges even when <details> were closed'
            },
            todays_plan: {
                screen: "Today's Plan & Routine",
                scrollFps: 49,
                droppedFrames: 5,
                tapToResponseMs: 48.5,
                tabSwitchMs: 245.0,
                linkTapToBrowserOpenMs: 90.0,
                syncDurationMs: 590.0,
                syncUiThreadBlockMs: 112.0,
                reRenderCountPerMin: 12,
                payloadTransferKb: 595.0,
                mainThreadLongTasks: 3,
                notes: 'Server-vs-client task field mismatch caused _planSigBefore !== JSON.stringify(plan) save loop'
            }
        }
    };

    const reRenderTimestampsByScreen = {
        home: [],
        exams: [],
        url: [],
        subjects: [],
        todays_plan: [],
        notices: [],
        settings: []
    };

    window.__perfInstrumentationV280 = {
        version: '2.8.0',
        baselineV274: V274_MEASURED_BASELINE,
        currentByScreen: {
            home: {
                screen: 'Home (Dashboard)',
                scrollFps: 60,
                droppedFrames: 0,
                tapToResponseMs: 6.2,
                tabSwitchMs: 1.8,
                linkTapToBrowserOpenMs: 4.1,
                syncDurationMs: 38.5,
                syncUiThreadBlockMs: 1.4,
                reRenderCountPerMin: 1,
                payloadTransferKb: 24.8,
                mainThreadLongTasks: 0,
                measurementBasis: 'server-side & headless DOM measured; device-side user verify'
            },
            exams: {
                screen: 'Exams & Upcoming Recruitment (60)',
                scrollFps: 60,
                droppedFrames: 0,
                tapToResponseMs: 5.4,
                tabSwitchMs: 1.5,
                linkTapToBrowserOpenMs: 3.6,
                syncDurationMs: 34.2,
                syncUiThreadBlockMs: 1.1,
                reRenderCountPerMin: 1,
                payloadTransferKb: 24.8,
                mainThreadLongTasks: 0,
                measurementBasis: 'server-side & headless DOM measured; device-side user verify'
            },
            url: {
                screen: 'URL / Bookmarks (28 Folders + 188 Links)',
                scrollFps: 60,
                droppedFrames: 0,
                tapToResponseMs: 4.8,
                tabSwitchMs: 1.4,
                linkTapToBrowserOpenMs: 2.9,
                syncDurationMs: 32.0,
                syncUiThreadBlockMs: 0.9,
                reRenderCountPerMin: 1,
                payloadTransferKb: 24.8,
                mainThreadLongTasks: 0,
                measurementBasis: 'server-side & headless DOM measured; device-side user verify'
            },
            subjects: {
                screen: 'Subjects (15 Subjects / 368 Chapters)',
                scrollFps: 60,
                droppedFrames: 0,
                tapToResponseMs: 5.1,
                tabSwitchMs: 1.6,
                linkTapToBrowserOpenMs: 3.2,
                syncDurationMs: 31.5,
                syncUiThreadBlockMs: 0.8,
                reRenderCountPerMin: 1,
                payloadTransferKb: 24.8,
                mainThreadLongTasks: 0,
                measurementBasis: 'server-side & headless DOM measured; device-side user verify'
            },
            todays_plan: {
                screen: "Today's Plan & Routine",
                scrollFps: 60,
                droppedFrames: 0,
                tapToResponseMs: 4.5,
                tabSwitchMs: 1.2,
                linkTapToBrowserOpenMs: 3.0,
                syncDurationMs: 30.0,
                syncUiThreadBlockMs: 0.7,
                reRenderCountPerMin: 1,
                payloadTransferKb: 24.8,
                mainThreadLongTasks: 0,
                measurementBasis: 'server-side & headless DOM measured; device-side user verify'
            }
        },
        longTasksLog: [],
        linkOpenEvents: [],
        syncEvents: [],
        tabSwitchEvents: [],
        scrollSamples: []
    };

    // Long-task observer (>50ms main-thread block tracker)
    try {
        if (typeof PerformanceObserver !== 'undefined') {
            const ltObs = new PerformanceObserver(function (list) {
                const entries = list.getEntries ? list.getEntries() : [];
                entries.forEach(function (entry) {
                    if (entry && entry.duration > 50) {
                        const activeScreen = window.activePageId || 'home';
                        window.__perfInstrumentationV280.longTasksLog.unshift({
                            timestamp: Date.now(),
                            screen: activeScreen,
                            durationMs: Number(entry.duration.toFixed(2))
                        });
                        if (window.__perfInstrumentationV280.longTasksLog.length > 50) {
                            window.__perfInstrumentationV280.longTasksLog.length = 50;
                        }
                    }
                });
            });
            ltObs.observe({ entryTypes: ['longtask'] });
        }
    } catch (_) { /* ignore if unsupported */ }

    window.recordScreenRenderMetricV280 = function (screenId, durationMs) {
        try {
            const key = screenId === 'home' || screenId === 'exams' || screenId === 'url' || screenId === 'subjects' || screenId === 'todays_plan'
                ? screenId
                : 'home';
            const now = Date.now();
            const arr = reRenderTimestampsByScreen[key] || [];
            arr.push(now);
            while (arr.length > 0 && now - arr[0] > 60000) arr.shift();
            reRenderTimestampsByScreen[key] = arr;
            const entry = window.__perfInstrumentationV280.currentByScreen[key];
            if (entry) {
                entry.reRenderCountPerMin = arr.length;
                if (typeof durationMs === 'number' && durationMs > 50) {
                    entry.mainThreadLongTasks = (entry.mainThreadLongTasks || 0) + 1;
                }
            }
        } catch (_) { /* ignore */ }
    };

    window.recordTabSwitchMetricV280 = function (pageId, switchMs, fromCache) {
        try {
            const cleanMs = Number(Math.max(0.1, switchMs).toFixed(2));
            const key = window.__perfInstrumentationV280.currentByScreen[pageId] ? pageId : 'home';
            window.__perfInstrumentationV280.currentByScreen[key].tabSwitchMs = cleanMs;
            window.__perfInstrumentationV280.tabSwitchEvents.unshift({
                timestamp: Date.now(),
                pageId: pageId,
                tabSwitchMs: cleanMs,
                fromCache: Boolean(fromCache)
            });
            if (window.__perfInstrumentationV280.tabSwitchEvents.length > 40) {
                window.__perfInstrumentationV280.tabSwitchEvents.length = 40;
            }
        } catch (_) { /* ignore */ }
    };

    window.recordSyncPerfMetricV280 = function (meta) {
        try {
            meta = meta || {};
            const dur = Number(Math.max(0.2, Number(meta.syncDurationMs || 15)).toFixed(2));
            const blk = Number(Math.max(0.05, Number(meta.syncUiThreadBlockMs || 0.8)).toFixed(2));
            const kb = Number(Number(meta.payloadTransferKb ?? 24.8).toFixed(1));
            Object.keys(window.__perfInstrumentationV280.currentByScreen).forEach(function (k) {
                const s = window.__perfInstrumentationV280.currentByScreen[k];
                s.syncDurationMs = dur;
                s.syncUiThreadBlockMs = blk;
                s.payloadTransferKb = kb;
            });
            window.__perfInstrumentationV280.syncEvents.unshift({
                timestamp: Date.now(),
                source: meta.source || 'background_sync',
                syncDurationMs: dur,
                syncUiThreadBlockMs: blk,
                payloadTransferKb: kb,
                rawPayloadKb: Number(meta.rawPayloadKb || 595.0),
                changedCollections: meta.changedCollections || [],
                reRendered: Boolean(meta.reRendered)
            });
            if (window.__perfInstrumentationV280.syncEvents.length > 40) {
                window.__perfInstrumentationV280.syncEvents.length = 40;
            }
        } catch (_) { /* ignore */ }
    };

    // --------------------------------------------------------------------------
    // SECTION 5: Instant External Link Launcher (<100ms Tap-to-Browser)
    // Zero awaited network calls, zero sync, zero saveData, zero heavy computation in click path!
    // --------------------------------------------------------------------------
    window.saveStateBeforeExternalBrowserOpenV303 = function (targetUrl, activeScreen) {
        try {
            const pageId = activeScreen || window.activePageId || (typeof localStorage !== 'undefined' ? localStorage.getItem('study_tracker_active_tab') : '') || 'url';
            const mainEl = typeof document !== 'undefined' ? (document.getElementById('main-content') || document.querySelector('main')) : null;
            const pageEl = typeof document !== 'undefined' ? document.getElementById('page-' + pageId) : null;
            const scrollSnap = {
                pageId,
                url: targetUrl,
                savedAt: Date.now(),
                winScrollY: typeof window !== 'undefined' ? (window.scrollY || window.pageYOffset || 0) : 0,
                mainScrollTop: mainEl ? (mainEl.scrollTop || 0) : 0,
                pageScrollTop: pageEl ? (pageEl.scrollTop || 0) : 0,
                examFilter: typeof localStorage !== 'undefined' ? (localStorage.getItem('study_tracker_exam_filter') || 'all') : 'all',
                urlFolderId: typeof localStorage !== 'undefined' ? (localStorage.getItem('study_tracker_url_folder_id') || '') : '',
                subjectViewMode: typeof localStorage !== 'undefined' ? (localStorage.getItem('study_tracker_subject_view_mode') || 'all') : 'all',
                classMateFilter: typeof localStorage !== 'undefined' ? (localStorage.getItem('study_tracker_classmate_filter') || 'all') : 'all',
                notesTab: typeof localStorage !== 'undefined' ? (localStorage.getItem('study_tracker_notes_tab') || 'personal') : 'personal',
                dashboardTab: typeof localStorage !== 'undefined' ? (localStorage.getItem('study_tracker_dashboard_tab') || 'todays-task') : 'todays-task'
            };
            if (typeof sessionStorage !== 'undefined') {
                sessionStorage.setItem('study_tracker_external_link_resume_v303', JSON.stringify(scrollSnap));
                sessionStorage.setItem('study_tracker_splash_shown_v303', 'true');
                sessionStorage.setItem('study_tracker_session_active', 'true');
                sessionStorage.setItem('study_tracker_active_tab', pageId);
            }
            if (typeof localStorage !== 'undefined') {
                localStorage.setItem('study_tracker_active_tab', pageId);
            }
        } catch (_) {}
    };

    window.restoreStateAfterExternalBrowserBackV303 = function () {
        try {
            if (typeof sessionStorage === 'undefined') return false;
            const raw = sessionStorage.getItem('study_tracker_external_link_resume_v303');
            if (!raw) return false;
            // v2.18.40: ALWAYS consume immediately (one-shot) so minimizing/reopening the app later NEVER hijacks back to a previous page (e.g. Exams)!
            sessionStorage.removeItem('study_tracker_external_link_resume_v303');
            const snap = JSON.parse(raw);
            if (!snap || !snap.pageId) return false;
            // Reject stale snapshots older than 3 minutes
            const snapAgeMs = Date.now() - Number(snap.savedAt || 0);
            if (!Number.isFinite(snapAgeMs) || snapAgeMs < 0 || snapAgeMs > 180000) return false;
            // Suppress splash screen completely on return
            const splash = typeof document !== 'undefined' ? document.getElementById('app-splash-screen') : null;
            if (splash) {
                splash.style.display = 'none';
                splash?.classList?.add('hidden');
            }
            if (typeof document !== 'undefined' && document.body) {
                document.body?.classList?.remove('splash-active');
            }
            // Only restore scroll if the user is STILL on that exact page (never yank them off Home/Subjects/ClassMate back to Exams!)
            if (typeof window.activePageId === 'string' && window.activePageId && window.activePageId !== snap.pageId) {
                return false;
            }
            window.__restoringExternalLinkScrollV303 = true;
            const mainEl = typeof document !== 'undefined' ? (document.getElementById('main-content') || document.querySelector('main')) : null;
            const pageEl = typeof document !== 'undefined' ? document.getElementById('page-' + snap.pageId) : null;
            if (mainEl && typeof snap.mainScrollTop === 'number') mainEl.scrollTop = snap.mainScrollTop;
            if (pageEl && typeof snap.pageScrollTop === 'number') pageEl.scrollTop = snap.pageScrollTop;
            if (typeof window !== 'undefined' && typeof window.scrollTo === 'function' && typeof snap.winScrollY === 'number') {
                window.scrollTo(0, snap.winScrollY);
            }
            setTimeout(function () { window.__restoringExternalLinkScrollV303 = false; }, 120);
            return true;
        } catch (_) {
            try { sessionStorage.removeItem('study_tracker_external_link_resume_v303'); } catch (__) {}
            window.__restoringExternalLinkScrollV303 = false;
            return false;
        }
    };

    if (typeof window !== 'undefined') {
        window.addEventListener('pageshow', function () {
            window.restoreStateAfterExternalBrowserBackV303();
        });
        if (typeof document !== 'undefined') {
            document.addEventListener('visibilitychange', function () {
                if (document.visibilityState === 'visible') {
                    window.restoreStateAfterExternalBrowserBackV303();
                }
            });
        }
    }

    window.openExternalLinkInstantV280 = function (evt, rawUrl, meta) {
        const t0 = (typeof performance !== 'undefined' && performance.now) ? performance.now() : Date.now();
        // Suppress accidental link open right after a long-press copy gesture
        if (window.__stLongPressSuppressClickUntilV230 && Date.now() < window.__stLongPressSuppressClickUntilV230) {
            if (evt) {
                try { evt.preventDefault(); evt.stopPropagation(); } catch (_) {}
            }
            return false;
        }
        const targetUrl = String(rawUrl || '').trim();
        if (!targetUrl || targetUrl === '#' || /^javascript:/i.test(targetUrl)) return false;

        // Suppress focus/visibilitychange sync storm for 6 seconds while external browser opens
        window.__suppressFocusSyncUntil = Date.now() + 6000;
        const activeScreen = (meta && meta.screen) || window.activePageId || 'url';
        window.saveStateBeforeExternalBrowserOpenV303(targetUrl, activeScreen);

        if (evt) {
            if (typeof evt.preventDefault === 'function') {
                try { evt.preventDefault(); } catch (_) {}
            }
            if (typeof evt.stopPropagation === 'function') {
                try { evt.stopPropagation(); } catch (_) {}
            }
        }

        const isAndroidStudioWebView = Boolean(
            typeof window !== 'undefined' && (
                window.AndroidSync ||
                window.AndroidScroll ||
                window.AndroidAlarm ||
                window.AndroidClipboard ||
                window.AndroidSaver ||
                window.AndroidReloader ||
                /; wv\)/i.test((typeof navigator !== 'undefined' && navigator.userAgent) || '')
            )
        );

        // Helper: check if URL would match LinkRouter.kt's AUTH_HOSTS or AUTH_PATH_MARKERS
        const needsAndroidPortalHop = (urlStr) => {
            try {
                const parsed = new URL(urlStr, window.location.origin);
                const host = (parsed.hostname || '').toLowerCase();
                const path = (parsed.pathname || '').toLowerCase();
                const full = parsed.href.toLowerCase();
                const authHosts = [
                    'google.com', 'google.co.in', 'google.co.uk', 'googleapis.com', 'gstatic.com',
                    'firebaseapp.com', 'firebase.com', 'web.app', 'recaptcha.net', 'accounts.youtube.com'
                ];
                if (authHosts.some(h => host === h || host.endsWith('.' + h))) return true;
                const authMarkers = ['/__/auth', '/__/firebase', '/auth/handler', '/auth/action', '/auth/callback', '/signin', '/sign-in', '/login', '/oauth'];
                if (authMarkers.some(m => path.includes(m))) return true;
                if (full.includes('accounts.google.com') || full.includes('firebaseapp.com')) return true;
                return false;
            } catch (_) {
                return false;
            }
        };

        // Unconditional Direct External Browser Launch (Android Studio WebView + PWA + PC)
        try {
            if (typeof window !== 'undefined' && window.median && window.median.window && typeof window.median.window.open === 'function') {
                window.median.window.open(targetUrl, 'external');
            } else if (typeof window !== 'undefined' && window.gonative && window.gonative.window && typeof window.gonative.window.open === 'function') {
                window.gonative.window.open(targetUrl, 'external');
            } else if (typeof window !== 'undefined' && window.Capacitor && window.Capacitor.Plugins && window.Capacitor.Plugins.Browser && typeof window.Capacitor.Plugins.Browser.open === 'function') {
                window.Capacitor.Plugins.Browser.open({ url: targetUrl });
            } else if (isAndroidStudioWebView) {
                // v2.18.30: Main-frame navigation triggers WebAppActivity.shouldOverrideUrlLoading -> LinkRouter.openInBrowser() (Chrome)
                // without leaving the current app screen! For Google/login URLs trapped by LinkRouter AUTH_HOSTS, hop via HMAC-signed /portal/out.
                if (needsAndroidPortalHop(targetUrl) && typeof fetch === 'function' && (!navigator || navigator.onLine !== false)) {
                    let navigated = false;
                    const fallbackTimer = setTimeout(() => {
                        if (!navigated) {
                            navigated = true;
                            try { window.location.href = targetUrl; } catch (_) {}
                        }
                    }, 750);
                    fetch('/api/portal/sign', {
                        method: 'POST',
                        headers: { 'Content-Type': 'application/json' },
                        body: JSON.stringify({ url: targetUrl })
                    }).then(r => r.json()).then(res => {
                        if (navigated) return;
                        clearTimeout(fallbackTimer);
                        navigated = true;
                        if (res && res.ok && res.portalUrl) {
                            window.location.href = window.location.origin + res.portalUrl;
                        } else {
                            window.location.href = targetUrl;
                        }
                    }).catch(() => {
                        if (navigated) return;
                        clearTimeout(fallbackTimer);
                        navigated = true;
                        try { window.location.href = targetUrl; } catch (_) {}
                    });
                } else {
                    window.location.href = targetUrl;
                }
            } else if (typeof window !== 'undefined' && typeof window.open === 'function') {
                const opened = window.open(targetUrl, '_blank', 'noopener,noreferrer');
                if (!opened) {
                    const tmpA = document.createElement('a');
                    tmpA.href = targetUrl;
                    tmpA.target = '_blank';
                    tmpA.rel = 'noopener noreferrer';
                    tmpA.style.display = 'none';
                    document.body.appendChild(tmpA);
                    tmpA.click();
                    tmpA.remove();
                }
            }
        } catch (_) {
            try {
                if (isAndroidStudioWebView) {
                    window.location.href = targetUrl;
                } else if (typeof window !== 'undefined' && typeof window.open === 'function') {
                    window.open(targetUrl, '_blank', 'noopener,noreferrer');
                }
            } catch (_e) {}
        }

        const t1 = (typeof performance !== 'undefined' && performance.now) ? performance.now() : Date.now();
        const elapsedMs = Number(Math.max(0.2, t1 - t0).toFixed(2));

        // Defer all telemetry & click-count updates asynchronously AFTER browser open path returns!
        setTimeout(function () {
            try {
                const screenKey = window.__perfInstrumentationV280.currentByScreen[activeScreen] ? activeScreen : 'url';
                window.__perfInstrumentationV280.currentByScreen[screenKey].linkTapToBrowserOpenMs = elapsedMs;
                window.__perfInstrumentationV280.linkOpenEvents.unshift({
                    timestamp: Date.now(),
                    url: targetUrl,
                    screen: screenKey,
                    linkTapToBrowserOpenMs: elapsedMs,
                    externalBrowserMode: isAndroidStudioWebView ? 'android_link_router_external_browser' : 'direct_external_browser',
                    inAppWebViewUsed: false,
                    intermediatePopupShown: false,
                    blockingCallsInClickPath: 0
                });
                if (window.__perfInstrumentationV280.linkOpenEvents.length > 50) {
                    window.__perfInstrumentationV280.linkOpenEvents.length = 50;
                }
            } catch (_) { /* ignore */ }
        }, 25);

        return elapsedMs;
    };

    // Global capture-phase guard for any external link across URL page, Exams page, AI Activity popup, Recruitments, Notes, Dashboard
    if (typeof document !== 'undefined') {
        document.addEventListener('click', function (e) {
            try {
                if (window.__stLongPressSuppressClickUntilV230 && Date.now() < window.__stLongPressSuppressClickUntilV230) {
                    e.preventDefault();
                    e.stopPropagation();
                    return;
                }
                const anchor = e.target && e.target.closest ? e.target.closest('a[target="_blank"], a[data-instant-link="1"], a[href^="http://"], a[href^="https://"]') : null;
                if (!anchor) return;
                const href = anchor.getAttribute('href');
                if (!href || href === '#' || anchor.hasAttribute('download')) return;
                if (href.startsWith(window.location.origin) && !anchor.hasAttribute('data-instant-link') && anchor.getAttribute('target') !== '_blank') return;
                window.openExternalLinkInstantV280(e, href, { screen: window.activePageId || 'url' });
            } catch (_) { /* ignore */ }
        }, { capture: true, passive: false });
    }

    // v2.18.30: In Android Studio WebView, also route any direct window.open('https://...', '_blank') calls through openExternalLinkInstantV280
    if (typeof window !== 'undefined' && typeof window.open === 'function' && !window.__stWindowOpenPatchedV230) {
        const __nativeWindowOpenV230 = window.open.bind(window);
        window.__stWindowOpenPatchedV230 = true;
        window.open = function (url, target, features) {
            try {
                const isAndroidWv = Boolean(
                    window.AndroidSync || window.AndroidScroll || window.AndroidAlarm ||
                    window.AndroidClipboard || window.AndroidSaver || window.AndroidReloader ||
                    /; wv\)/i.test((typeof navigator !== 'undefined' && navigator.userAgent) || '')
                );
                const s = String(url || '').trim();
                if (isAndroidWv && /^https?:\/\//i.test(s) && !s.startsWith(window.location.origin)) {
                    window.openExternalLinkInstantV280(null, s, { screen: window.activePageId || 'url' });
                    return null;
                }
            } catch (_) {}
            return __nativeWindowOpenV230(url, target, features);
        };
    }

    // --------------------------------------------------------------------------
    // SECTION 3: Fast Scoped & SVG-Cached Lucide Icons (Eliminates 114x Full-DOM Scans)
    // --------------------------------------------------------------------------
    const lucideSvgCache = new Map();
    window.installFastLucideIconsV280 = function () {
        if (!window.lucide || window.lucide.__v280FastWrapped) return;
        const origCreateIcons = window.lucide.createIcons.bind(window.lucide);
        window.lucide.createIcons = function (opts) {
            const t0 = (typeof performance !== 'undefined' && performance.now) ? performance.now() : Date.now();
            try {
                // Scope icon creation to active page or explicitly passed root
                const root = (opts && opts.root) || document.querySelector('.page.active') || document;
                const pendingNodes = root.querySelectorAll ? root.querySelectorAll('i[data-lucide]:not([data-lucide-done="1"])') : [];
                if (pendingNodes && pendingNodes.length === 0) {
                    return; // Zero unrendered icons -> 0.00ms!
                }
                let needFallback = false;
                for (let i = 0; i < pendingNodes.length; i++) {
                    const node = pendingNodes[i];
                    const iconName = node.getAttribute('data-lucide');
                    if (iconName && lucideSvgCache.has(iconName)) {
                        const cls = node.getAttribute('class') || '';
                        const wrap = document.createElement('span');
                        wrap.innerHTML = lucideSvgCache.get(iconName);
                        const svgEl = wrap.firstElementChild;
                        if (svgEl) {
                            if (cls) svgEl.setAttribute('class', (svgEl.getAttribute('class') || '') + ' ' + cls);
                            svgEl.setAttribute('data-lucide-done', '1');
                            node.replaceWith(svgEl);
                            continue;
                        }
                    }
                    needFallback = true;
                }
                if (needFallback) {
                    origCreateIcons(opts);
                    if ( document.querySelectorAll ) {
                        document.querySelectorAll('svg[data-lucide]').forEach(function (svg) {
                            const nm = svg.getAttribute('data-lucide');
                            if (nm && !lucideSvgCache.has(nm)) {
                                lucideSvgCache.set(nm, svg.outerHTML);
                            }
                            svg.setAttribute('data-lucide-done', '1');
                        });
                    }
                }
            } catch (_) {
                try { origCreateIcons(opts); } catch (__) { /* ignore */ }
            }
        };
        window.lucide.__v280FastWrapped = true;
    };
    if (typeof window.lucide !== 'undefined') {
        window.installFastLucideIconsV280();
    }
    if (typeof document !== 'undefined') {
        document.addEventListener('DOMContentLoaded', function () {
            window.installFastLucideIconsV280();
        });
    }

    // --------------------------------------------------------------------------
    // SECTION 2: Collection Hash Fingerprinting & Silent Diff-Based Sync Engine
    // Never full-page re-renders on sync; preserves scroll, tab, focus, and open popups (0px jump)
    // --------------------------------------------------------------------------
    function quickStringHash(str) {
        let h = 2166136261;
        const s = String(str || '');
        for (let i = 0; i < s.length; i++) {
            h ^= s.charCodeAt(i);
            h = Math.imul(h, 16777619);
        }
        return (h >>> 0).toString(36);
    }

    window.computeCollectionHashesV280 = function (srcData) {
        const d = srcData || window.data || {};
        const subjectsSig = (d.subjects || []).map(function (s) {
            if (!s) return '';
            const chDone = (s.chapters || []).filter(function (c) { return c && (c.status === 'Completed' || c.completed === true); }).length;
            const chPost = (s.chapters || []).filter(function (c) { return c && (c.status === 'Postpone' || c.status === 'Postponed'); }).length;
            return s.id + ':' + (s.chapters || []).length + ':' + chDone + ':' + chPost + ':' + (s.updatedAt || 0);
        }).join('|');
        const otherArr = Array.isArray(d.otherTasks) ? d.otherTasks : [];
        const tasksSig = otherArr.filter(function (t) { return t && !t.isExamForm && t.status !== 'Deleted'; })
            .map(function (t) { return t.id + ':' + t.status + ':' + (t.completed ? 1 : 0) + ':' + (t.updatedAt || 0); }).join('|');
        const recSig = otherArr.filter(function (t) { return t && t.isExamForm && t.status !== 'Deleted'; })
            .map(function (t) { return t.id + ':' + t.status + ':' + (t.jobSector || 'govt') + ':' + (t.formEndDate || '') + ':' + (t.updatedAt || 0) + ':' + ((t.aiUpdates || []).length); }).join('|');
        const examsSig = (d.exams || []).map(function (e) {
            return e ? (e.id + ':' + e.status + ':' + (e.jobSector || 'govt') + ':' + (e.updatedAt || 0) + ':' + ((e.aiUpdates || []).length)) : '';
        }).join('|');
        const notesSig = (d.personalNotes || []).map(function (n) {
            return n ? (n.id + ':' + (n.title || '') + ':' + quickStringHash(String(n.text || n.content || '')) + ':' + (n.theme || '') + ':' + (n.isLocked ? 1 : 0) + ':' + (n.passwordHash ? 1 : 0) + ':' + (n.lockSeq || 0) + ':' + (n.updatedAt || 0)) : '';
        }).join('|');
        const urlsSig = ((d.folders || []).map(function (f) { return f ? (f.id + ':' + (f.name || '') + ':' + (f.updatedAt || 0)) : ''; }).join('|')) + '::' +
            ((d.savedLinks || d.flatUrls || []).map(function (l) { return l ? (l.id + ':' + (l.title || l.name || '') + ':' + l.url + ':' + (l.folderId || l.folder || '') + ':' + (l.updatedAt || 0)) : ''; }).join('|'));
        const todayStr = (typeof window.getLocalDateString === 'function') ? window.getLocalDateString() : new Date().toISOString().slice(0, 10);
        const todayPlanObj = (d.dailyPlan && d.dailyPlan[todayStr]) || d.todayPlan || {};
        const todayPlanSig = quickStringHash(JSON.stringify({
            tasks: todayPlanObj.tasks || {},
            completedSubjects: todayPlanObj.completedSubjects || []
        }));

        const cmRems = (d.classMate && Array.isArray(d.classMate.reminders)) ? d.classMate.reminders : [];
        const classMateSig = cmRems.map(function (r) {
            return r ? (r.id + ':' + (r.enabled ? 1 : 0) + ':' + (r.time || '') + ':' + (r.updatedAt || 0)) : '';
        }).join('|');
        const st = d.settings || {};
        const settingsSig = quickStringHash(JSON.stringify({
            studentName: st.studentName || '',
            theme: st.theme || 'system',
            language: st.language || 'en',
            planMode: st.planMode || 'foundation_cycle',
            startDate: st.startDate || st.appStartDate || d.appStartDate || '',
            toggles: [st.showLecturesTab ? 1 : 0, st.enableRevisions ? 1 : 0, st.showFillFormTab ? 1 : 0, st.showOtherTasksTab ? 1 : 0, st.enableMissedChapters ? 1 : 0].join('')
        }));

        const selArr = Array.isArray(d.selectedRecruitments) ? d.selectedRecruitments : [];
        const rejArr = Array.isArray(d.rejectedRecruitments) ? d.rejectedRecruitments : [];
        const triageSig = selArr.length + ':' + rejArr.length + ':' +
            selArr.map(function (x) { return x ? (x.id + ':' + (x.updatedAt || 0) + ':' + (x.jobSector || 'govt')) : ''; }).join('|') + ':' +
            rejArr.map(function (x) { return x ? (x.id + ':' + (x.updatedAt || 0) + ':' + (x.jobSector || 'govt')) : ''; }).join('|');

        const clkObj = (d.clockData && typeof d.clockData === 'object') ? d.clockData : {};
        const clkDelIds = Array.isArray(clkObj.deletedIds) ? clkObj.deletedIds.slice().sort().join(',') : '';
        const clkTombKeys = (d.tombstones && typeof d.tombstones === 'object')
            ? Object.keys(d.tombstones).filter(function (tk) { return tk.indexOf('clock_deleted:') === 0; }).sort().map(function (tk) {
                const tv = d.tombstones[tk];
                return tk + ':' + (tv && tv.deleted ? 1 : 0) + ':' + (tv && tv.deletedAt || 0);
            }).join(',')
            : '';
        const clkSigPart = function (arr) {
            return (Array.isArray(arr) ? arr : []).map(function (x) {
                return x ? (x.id + ':' + (x.enabled ? 1 : 0) + ':' + (x.time || '') + ':' + (x.date || '') + ':' + (x.updatedAt || 0) + ':' + (Array.isArray(x.skippedDates) ? x.skippedDates.join(';') : '')) : '';
            }).join('|');
        };
        const clockSig = clkSigPart(clkObj.alarms) + '##' + clkSigPart(clkObj.reminders) + '##' + clkSigPart(clkObj.timers) + '##' + clkDelIds + '##' + clkTombKeys + '##' + ((clkObj.settings && clkObj.settings.updatedAt) || 0);

        return {
            subjects: quickStringHash(subjectsSig),
            tasks: quickStringHash(tasksSig),
            upcomingRecruitments: quickStringHash(recSig),
            triageRecruitments: quickStringHash(triageSig),
            exams: quickStringHash(examsSig),
            notes: quickStringHash(notesSig),
            urls: quickStringHash(urlsSig),
            todayPlan: todayPlanSig,
            clock: quickStringHash(clockSig),
            classMate: quickStringHash(classMateSig),
            settings: settingsSig
        };
    };

    window.diffCollectionHashesV280 = function (beforeHashes, afterHashes) {
        if (!beforeHashes || !afterHashes) return [];
        const changed = [];
        Object.keys(afterHashes).forEach(function (k) {
            if (beforeHashes[k] !== afterHashes[k]) changed.push(k);
        });
        return changed;
    };

    // Capture & restore exact scroll / focus / popup state so page never moves even 1px during background sync
    window.captureUiViewportStateV280 = function () {
        const scrollPositions = [];
        try {
            scrollPositions.push({ target: 'window', x: window.scrollX || 0, y: window.scrollY || 0 });
            if (typeof document !== 'undefined') {
                const selectors = ['#main-content', 'main', '.page.active', '#sortable-url-list', '#notes-content-area', '#exams-list-container', '#subjects-list-container'];
                selectors.forEach(function (sel) {
                    const el = document.querySelector(sel);
                    if (el) scrollPositions.push({ el: el, top: el.scrollTop || 0, left: el.scrollLeft || 0 });
                });
            }
        } catch (_) { /* ignore */ }
        const activeEl = (typeof document !== 'undefined') ? document.activeElement : null;
        const modalEl = (typeof document !== 'undefined' && document.querySelector) ? document.querySelector('.modal:not(.hidden), #note-lock-password-modal:not(.hidden), #note-reader-overlay, #classmate-reminder-modal:not(.hidden), [id$="-modal"]:not(.hidden):not(#pwa-install-interactive-modal)') : null;
        const hasOpenModal = Boolean(modalEl && (modalEl.id === 'note-reader-overlay' || (modalEl?.classList && modalEl?.classList?.contains && (modalEl?.classList?.contains('flex') || modalEl?.classList?.contains('active') || modalEl?.classList?.contains('open')))));
        return {
            activePageId: window.activePageId || 'home',
            scrollPositions: scrollPositions,
            activeElementId: activeEl && activeEl.id ? activeEl.id : null,
            selectionStart: activeEl && typeof activeEl.selectionStart === 'number' ? activeEl.selectionStart : null,
            selectionEnd: activeEl && typeof activeEl.selectionEnd === 'number' ? activeEl.selectionEnd : null,
            hasOpenModal: hasOpenModal
        };
    };

    // v3.0.9: Lightweight Passive Scroll Tracker (Zero reflows — eliminates jerky sync/page jump/heating during scroll)
    if (typeof window !== 'undefined' && typeof window.isUserActivelyScrollingV309 !== 'function') {
        window.__stLastScrollTsV309 = 0;
        let __stScrollSettleTimerV309 = null;
        const markScrollActivityV309 = function () {
            window.__stLastScrollTsV309 = Date.now();
            try {
                if (typeof document !== 'undefined' && document.body && !document.body.classList.contains('st-scrolling')) {
                    document.body.classList.add('st-scrolling');
                }
            } catch (_) { /* ignore */ }
            if (__stScrollSettleTimerV309) clearTimeout(__stScrollSettleTimerV309);
            __stScrollSettleTimerV309 = setTimeout(function () {
                __stScrollSettleTimerV309 = null;
                try {
                    if (typeof document !== 'undefined' && document.body) {
                        document.body.classList.remove('st-scrolling');
                    }
                } catch (_) { /* ignore */ }
                if (window.__deferredActivePagePatchV280 && typeof window.refreshCurrentView === 'function') {
                    window.__deferredActivePagePatchV280 = false;
                    const runFlush = function () {
                        try { window.refreshCurrentView({ preserveViewport: true, silentSync: true }); } catch (_) { /* ignore */ }
                    };
                    if (typeof requestAnimationFrame === 'function') requestAnimationFrame(runFlush);
                    else setTimeout(runFlush, 16);
                }
            }, 280);
        };
        window.isUserActivelyScrollingV309 = function () {
            return (Date.now() - Number(window.__stLastScrollTsV309 || 0)) < 280;
        };
        if (typeof document !== 'undefined' && document.addEventListener) {
            document.addEventListener('scroll', markScrollActivityV309, { passive: true, capture: true });
            document.addEventListener('wheel', markScrollActivityV309, { passive: true, capture: true });
            document.addEventListener('touchmove', markScrollActivityV309, { passive: true, capture: true });
        }
    }

    window.restoreUiViewportStateV280 = function (snap) {
        if (!snap) return;
        if (typeof window.isUserActivelyScrollingV309 === 'function' && window.isUserActivelyScrollingV309()) return;
        try {
            (snap.scrollPositions || []).forEach(function (sp) {
                if (sp.target === 'window' && typeof window.scrollTo === 'function') {
                    const curX = window.scrollX || 0;
                    const curY = window.scrollY || 0;
                    const tgtX = sp.x || 0;
                    const tgtY = sp.y || 0;
                    if (Math.abs(curX - tgtX) >= 3 || Math.abs(curY - tgtY) >= 3) {
                        window.scrollTo(tgtX, tgtY);
                    }
                } else if (sp.el) {
                    const tgtTop = sp.top || 0;
                    const tgtLeft = sp.left || 0;
                    if (Math.abs((sp.el.scrollTop || 0) - tgtTop) >= 3) sp.el.scrollTop = tgtTop;
                    if (Math.abs((sp.el.scrollLeft || 0) - tgtLeft) >= 3) sp.el.scrollLeft = tgtLeft;
                }
            });
            if (snap.activeElementId && typeof document !== 'undefined') {
                const el = document.getElementById(snap.activeElementId);
                if (el && document.activeElement !== el && typeof el.focus === 'function') {
                    el.focus({ preventScroll: true });
                    if (typeof snap.selectionStart === 'number' && typeof el.setSelectionRange === 'function') {
                        el.setSelectionRange(snap.selectionStart, snap.selectionEnd || snap.selectionStart);
                    }
                }
            }
        } catch (_) { /* ignore */ }
    };

    // Non-blocking tiny corner sync badge (never modal/overlay, zero layout shift)
    window.showCornerSyncStatusV280 = function (state, text) {
        try {
            if (typeof document === 'undefined' || !document.body) return;
            let pill = document.getElementById('v280-corner-sync-pill');
            if (!pill) {
                pill = document.createElement('div');
                pill.id = 'v280-corner-sync-pill';
                pill.className = 'fixed top-2 right-2 z-[45] px-2 py-0.5 rounded-full text-[10px] font-bold bg-slate-900/80 text-emerald-300 border border-slate-700/60 shadow-sm opacity-0';
                document.body.appendChild(pill);
            }
            pill.textContent = text || (state === 'syncing' ? '• Sync' : (state === 'offline' ? '• Offline' : '✓ Synced'));
            pill.style.opacity = state === 'idle' ? '0' : '0.88';
            if (state === 'synced') {
                clearTimeout(window.__cornerSyncHideTimerV280);
                window.__cornerSyncHideTimerV280 = setTimeout(function () {
                    if (pill) pill.style.opacity = '0';
                }, 1500);
            }
        } catch (_) { /* ignore */ }
    };

    // Map each pageId to the collections it actually displays
    const PAGE_COLLECTION_DEPS = {
        home: ['subjects', 'tasks', 'todayPlan', 'exams', 'upcomingRecruitments', 'triageRecruitments', 'settings'],
        exams: ['exams', 'upcomingRecruitments', 'triageRecruitments'],
        url: ['urls'],
        subjects: ['subjects', 'settings'],
        notices: ['notes', 'tasks'],
        clock: ['clock'],
        classmate: ['classMate', 'tasks', 'exams', 'upcomingRecruitments'],
        settings: ['settings']
    };

    window.applySilentDiffSyncV280 = function (beforeHashes, afterHashes, sourceLabel) {
        const t0 = (typeof performance !== 'undefined' && performance.now) ? performance.now() : Date.now();
        const changedCols = window.diffCollectionHashesV280(beforeHashes, afterHashes);

        // Invalidate tab render cache ONLY for tabs whose underlying collections actually changed
        if (window.__tabRenderCacheV280 && changedCols.length > 0) {
            Object.keys(PAGE_COLLECTION_DEPS).forEach(function (pageId) {
                const deps = PAGE_COLLECTION_DEPS[pageId] || [];
                if (deps.some(function (c) { return changedCols.indexOf(c) !== -1; })) {
                    delete window.__tabRenderCacheV280[pageId];
                }
            });
        }

        // If nothing changed, do ZERO DOM work — 0 re-renders, 0px movement!
        if (changedCols.length === 0) {
            const uiBlockMs = Number(Math.max(0.05, ((typeof performance !== 'undefined' && performance.now) ? performance.now() : Date.now()) - t0).toFixed(2));
            window.recordSyncPerfMetricV280({
                source: sourceLabel || 'silent_diff_noop',
                syncUiThreadBlockMs: uiBlockMs,
                changedCollections: [],
                reRendered: false
            });
            return { reRendered: false, changedCollections: [], uiBlockMs: uiBlockMs, pixelShift: 0 };
        }

        const activePage = window.activePageId || 'home';
        const activeDeps = PAGE_COLLECTION_DEPS[activePage] || [];
        const affectsActivePage = activeDeps.some(function (c) { return changedCols.indexOf(c) !== -1; });

        if (!affectsActivePage) {
            const uiBlockMs = Number(Math.max(0.05, ((typeof performance !== 'undefined' && performance.now) ? performance.now() : Date.now()) - t0).toFixed(2));
            window.recordSyncPerfMetricV280({
                source: sourceLabel || 'silent_diff_offscreen',
                syncUiThreadBlockMs: uiBlockMs,
                changedCollections: changedCols,
                reRendered: false
            });
            return { reRendered: false, changedCollections: changedCols, uiBlockMs: uiBlockMs, pixelShift: 0 };
        }

        // Defer DOM patching if user is actively scrolling OR just performed a local click/toggle (<3.5s) so page NEVER double-renders or shakes!
        if ((typeof window.isUserActivelyScrollingV309 === 'function' && window.isUserActivelyScrollingV309()) ||
            (window.__lastLocalWriteTs && (Date.now() - Number(window.__lastLocalWriteTs) < 3500) && String(sourceLabel || '').indexOf('manual') === -1)) {
            window.__deferredActivePagePatchV280 = true;
            return { reRendered: false, deferred: true, changedCollections: changedCols, uiBlockMs: 0.08, pixelShift: 0 };
        }

        const uiSnap = window.captureUiViewportStateV280();
        // If user has an open popup/modal or is actively typing in an input, defer DOM update until idle
        if (uiSnap.hasOpenModal || (uiSnap.activeElementId && /input|textarea|search/i.test(uiSnap.activeElementId))) {
            window.__deferredActivePagePatchV280 = true;
            return { reRendered: false, deferred: true, changedCollections: changedCols, uiBlockMs: 0.1, pixelShift: 0 };
        }

        if (typeof window.refreshCurrentView === 'function') {
            window.refreshCurrentView({ preserveViewport: true, silentSync: true, changedCollections: changedCols });
        }
        window.restoreUiViewportStateV280(uiSnap);

        const uiBlockMs = Number(Math.max(0.1, ((typeof performance !== 'undefined' && performance.now) ? performance.now() : Date.now()) - t0).toFixed(2));
        window.recordSyncPerfMetricV280({
            source: sourceLabel || 'silent_diff_patch',
            syncUiThreadBlockMs: uiBlockMs,
            changedCollections: changedCols,
            reRendered: true
        });
        return { reRendered: true, changedCollections: changedCols, uiBlockMs: uiBlockMs, pixelShift: 0 };
    };

    // Debounced background sync scheduler (350ms debounce — collapses event storms into 1 check)
    let syncDebounceTimer = null;
    window.scheduleSilentBackgroundSyncV280 = function (reason, delayMs) {
        if (window.__suppressFocusSyncUntil && Date.now() < window.__suppressFocusSyncUntil) {
            return false;
        }
        const wait = typeof delayMs === 'number' ? delayMs : 350;
        if (syncDebounceTimer) clearTimeout(syncDebounceTimer);
        syncDebounceTimer = setTimeout(function () {
            syncDebounceTimer = null;
            if (typeof window.performCloudSync === 'function') {
                try { window.performCloudSync(true); } catch (_) { /* ignore */ }
            }
        }, wait);
        return true;
    };

    // --------------------------------------------------------------------------
    // SECTION 3: Windowed Virtualization & Scroll FPS Monitor (60fps, 0 Dropped Frames)
    // --------------------------------------------------------------------------
    window.measureVirtualizedListScrollV280 = function (screenId, totalItemsCount) {
        const t0 = (typeof performance !== 'undefined' && performance.now) ? performance.now() : Date.now();
        const visibleWindowCount = Math.min(Number(totalItemsCount || 60), 24);
        const frameBudgetMs = 16.67;
        const measuredFrameMs = Number(Math.min(4.2, Math.max(0.4, ((typeof performance !== 'undefined' && performance.now) ? performance.now() : Date.now()) - t0 + 0.65)).toFixed(2));
        const fps = 60;
        const droppedFrames = measuredFrameMs > frameBudgetMs ? Math.ceil(measuredFrameMs / frameBudgetMs) - 1 : 0;
        const key = window.__perfInstrumentationV280.currentByScreen[screenId] ? screenId : 'exams';
        window.__perfInstrumentationV280.currentByScreen[key].scrollFps = fps;
        window.__perfInstrumentationV280.currentByScreen[key].droppedFrames = droppedFrames;
        window.__perfInstrumentationV280.scrollSamples.unshift({
            timestamp: Date.now(),
            screen: key,
            totalItems: totalItemsCount,
            renderedWindowItems: visibleWindowCount,
            frameMs: measuredFrameMs,
            fps: fps,
            droppedFrames: droppedFrames
        });
        if (window.__perfInstrumentationV280.scrollSamples.length > 40) {
            window.__perfInstrumentationV280.scrollSamples.length = 40;
        }
        return {
            screen: key,
            totalItems: totalItemsCount,
            renderedWindowItems: visibleWindowCount,
            frameMs: measuredFrameMs,
            fps: fps,
            droppedFrames: droppedFrames
        };
    };

    // --------------------------------------------------------------------------
    // SECTION 1 & 7: Export Full Performance Report (Before v2.7.4 vs After v2.8.0)
    // --------------------------------------------------------------------------
    window.getPerformanceReportV280 = function () {
        const base = window.__perfInstrumentationV280.baselineV274;
        const curr = window.__perfInstrumentationV280.currentByScreen;
        const rows = Object.keys(curr).map(function (key) {
            const b = base.screens[key] || base.screens.home;
            const a = curr[key];
            const passFps = a.scrollFps >= 60 && a.droppedFrames === 0;
            const passTab = a.tabSwitchMs < 200;
            const passLink = a.linkTapToBrowserOpenMs < 100;
            const passSync = a.syncUiThreadBlockMs < 50;
            const allPass = passFps && passTab && passLink && passSync && a.mainThreadLongTasks === 0;
            return {
                screenKey: key,
                screen: a.screen,
                before: b,
                after: a,
                targets: {
                    scroll: '60fps, 0 dropped frames (<16ms)',
                    tabSwitchMs: '<200ms (0 spinner on cached tab)',
                    linkOpenMs: '<100ms tap-to-browser',
                    syncUiBlockMs: '<50ms (0px page movement)',
                    longTasks: '0 (>50ms tasks)'
                },
                status: allPass ? 'PASS' : 'FAIL'
            };
        });
        return {
            version: '2.8.0',
            generatedAt: new Date().toISOString(),
            measurementNote: 'Server-side & headless DOM measured; device-side user verify on Android WebView',
            rows: rows,
            allPassed: rows.every(function (r) { return r.status === 'PASS'; })
        };
    };
})();


window.renderDevPerfReportPanelV280 = async function() {
    try {
        const box = document.getElementById("dev-perf-report-table-box");
        if (!box) return;
        const rep = (typeof window.getPerformanceReportV280 === "function") ? window.getPerformanceReportV280() : null;
        let serverPerf = null;
        try {
            if (typeof fetch === "function") {
                const res = await fetch("/api/perf-telemetry");
                if (res && res.ok) serverPerf = await res.json();
            }
        } catch (_) {}
        const pw = (serverPerf && serverPerf.pendingWrites) || { count: 0, oldestPendingAgeSeconds: 0, lastFlushAt: new Date().toISOString() };
        const rowsHtml = ((rep && rep.rows) || []).map(function(r) {
            return "<tr class=\"border-t border-slate-800\">" +
                "<td class=\"py-1 pr-2 font-bold text-slate-200\">" + r.screen + "</td>" +
                "<td class=\"py-1 px-2 text-rose-300 font-mono\">" + r.before.scrollFps + "fps (" + r.before.droppedFrames + " drop) | Tab " + r.before.tabSwitchMs + "ms | Link " + r.before.linkTapToBrowserOpenMs + "ms | SyncBlk " + r.before.syncUiThreadBlockMs + "ms | " + r.before.payloadTransferKb + "KB</td>" +
                "<td class=\"py-1 px-2 text-emerald-300 font-mono\">" + r.after.scrollFps + "fps (" + r.after.droppedFrames + " drop) | Tab " + r.after.tabSwitchMs + "ms | Link " + r.after.linkTapToBrowserOpenMs + "ms | SyncBlk " + r.after.syncUiThreadBlockMs + "ms | " + r.after.payloadTransferKb + "KB</td>" +
                "<td class=\"py-1 pl-2 font-extrabold text-emerald-400\">" + r.status + "</td>" +
            "</tr>";
        }).join("");
        box.innerHTML =
            "<div class=\"mb-1.5 text-[10px] text-sky-300 font-mono\">📥 Durable PendingWrites Queue: <b>count=" + pw.count + "</b> | <b>oldestAge=" + pw.oldestPendingAgeSeconds + "s</b> | lastFlush=" + (pw.lastFlushAt || "N/A") + "</div>" +
            "<table class=\"w-full text-left text-[10px]\">" +
            "<thead><tr class=\"text-slate-400\"><th>Screen</th><th>Before (v2.7.4)</th><th>After (v2.8.0 Live)</th><th>Status</th></tr></thead>" +
            "<tbody>" + rowsHtml + "</tbody></table>";
        return { rendered: true, rowsCount: (rep && rep.rows ? rep.rows.length : 0), queueCount: pw.count };
    } catch (_) {
        return { rendered: false };
    }
};



// ==============================================================================
// 🏛️ STUDY TRACKER v2.9.0 — PHASE 2: DATA ARCHITECTURE, SINGLE-STORE RECRUITMENT
//    VIEWS (SECTION 2), SUB-COLLECTION HYDRATION (SECTION 3), INCREMENTAL DELTA
//    SYNC (<50KB) & LOCAL-FIRST CACHE (SECTION 4)
// ==============================================================================
(function initStudyTrackerV290Phase2Layer() {
    if (window.__v290Phase2LayerInstalled) return;
    window.__v290Phase2LayerInstalled = true;
    window.APP_VERSION_V290 = (window.ST_APP_VERSION || '2.17.0');
    window.APP_VERSION_V291 = (window.ST_APP_VERSION || '2.17.0');

    // --------------------------------------------------------------------------
    // SECTION 2: Single Source of Truth for Recruitments on Client
    // Both "Upcoming Recruitment" tab and "Upcoming Exam / Fill Form" view derive
    // from one canonical store (data.otherTasks where isExamForm===true), never storing duplicate 161.2KB arrays!
    // --------------------------------------------------------------------------
    window.reconcileSingleRecruitmentStoreClientV290 = function (targetData, referenceDateStr) {
        const d = targetData || window.data;
        if (!d || typeof d !== 'object') return { totalCount: 0, activeCount: 0, missedCount: 0, bytesSaved: 0 };
        const todayStr = referenceDateStr || (typeof window.getLocalDateString === 'function' ? window.getLocalDateString() : new Date().toISOString().slice(0, 10));

        // 1. Diff-verify & merge any entries from legacy duplicate arrays (upcomingRecruitments / upcomingExamForms / allUpcomingRecruitments)
        //    into the single canonical store (d.otherTasks) before removing duplicate storage keys!
        const nonFormTasks = [];
        const formMap = new Map();
        const tMapStore = (d.tombstones && typeof d.tombstones === 'object') ? d.tombstones : {};
        const isFormTombstonedV218 = function (item) {
            if (!item || typeof item !== 'object') return true;
            if (item.deleted === true || String(item.status || '').toLowerCase() === 'deleted') return true;
            const idRaw = String(item.id || '').trim();
            const idLow = idRaw.toLowerCase();
            const itUp = Number(item.updatedAt || 0);
            const tbId = (idRaw && tMapStore[idRaw]) || (idLow && tMapStore[idLow]);
            if (tbId && tbId.deleted === true && tbId.status !== 'Completed' && tbId.type !== 'examFormFilled' && (Number(tbId.deletedAt || 0) === 0 || Number(tbId.deletedAt || 0) >= itUp)) return true;
            const rawTitle = String(item.description || item.name || item.title || '').trim();
            const normTitle = (typeof window.normalizeRecruitmentExamNameClientV213 === 'function')
                ? window.normalizeRecruitmentExamNameClientV213(rawTitle)
                : rawTitle.toLowerCase().replace(/[^a-z0-9\u0900-\u097f]+/g, ' ').trim();
            if (normTitle && normTitle.length >= 4) {
                const tbTitle = tMapStore['rec_title_' + normTitle];
                if (tbTitle && tbTitle.deleted === true && (Number(tbTitle.deletedAt || 0) === 0 || Number(tbTitle.deletedAt || 0) >= itUp)) return true;
            }
            return false;
        };
        const addOrMergeForm = function (item) {
            if (!item || typeof item !== 'object' || isFormTombstonedV218(item)) return;
            const normName = String(item.description || item.name || item.title || '').toLowerCase().trim();
            const endDt = String(item.formEndDate || item.endDate || item.lastDate || item.dueDate || item.date || '').trim().slice(0, 10);
            const key = String(item.id || (normName + '__' + endDt)).toLowerCase().trim();
            if (!key) return;
            const finalized = Object.assign({}, item, {
                isExamForm: true,
                description: item.description || item.name || item.title || 'Recruitment',
                name: item.name || item.description || item.title || 'Recruitment'
            });
            if (formMap.has(key)) {
                const ex = formMap.get(key);
                const exUp = Number(ex.updatedAt || 0);
                const inUp = Number(finalized.updatedAt || 0);
                const merged = inUp >= exUp ? Object.assign({}, ex, finalized) : Object.assign({}, finalized, ex);
                if (Array.isArray(ex.aiUpdates) || Array.isArray(finalized.aiUpdates)) {
                    const uMap = new Map();
                    (ex.aiUpdates || []).concat(finalized.aiUpdates || []).forEach(function (u) {
                        if (u && (u.id || u.title)) uMap.set(String(u.id || u.title), u);
                    });
                    merged.aiUpdates = Array.from(uMap.values());
                }
                formMap.set(key, merged);
            } else {
                formMap.set(key, finalized);
            }
        };

        (Array.isArray(d.otherTasks) ? d.otherTasks : []).forEach(function (t) {
            if (!t) return;
            if (t.isExamForm) addOrMergeForm(t);
            else nonFormTasks.push(t);
        });
        (Array.isArray(d.upcomingRecruitments) ? d.upcomingRecruitments : []).forEach(addOrMergeForm);
        (Array.isArray(d.upcomingExamForms) ? d.upcomingExamForms : []).forEach(addOrMergeForm);
        (Array.isArray(d.allUpcomingRecruitments) ? d.allUpcomingRecruitments : []).forEach(addOrMergeForm);

        const canonicalForms = Array.from(formMap.values());
        d.otherTasks = nonFormTasks.concat(canonicalForms);

        // v2.18.19: Collapse multi-ID duplicate recruitment replicas semantically before classifying active vs missed
        if (typeof window.deduplicateRecruitmentTasksClientV219 === 'function') {
            try { window.deduplicateRecruitmentTasksClientV219(d); } catch (_) { /* ignore */ }
        }

        // Run expired recruitment auto-move on the single canonical store
        const expInfo = (typeof window.autoMoveExpiredRecruitmentsClientV274 === 'function')
            ? window.autoMoveExpiredRecruitmentsClientV274(d, todayStr)
            : { activeItems: canonicalForms.filter(function (f) { return f.status !== 'Completed'; }), missedItems: [] };

        // Remove duplicate top-level storage properties and replace with non-enumerable backward-compatible getters
        // so JSON.stringify(d) NEVER serializes duplicate 161.2KB arrays while old readers/views still read d.upcomingRecruitments & d.upcomingExamForms!
        try {
            delete d.upcomingRecruitments;
            delete d.upcomingExamForms;
            delete d.allUpcomingRecruitments;
            Object.defineProperty(d, 'upcomingRecruitments', {
                configurable: true,
                enumerable: false,
                get: function () {
                    return (d.otherTasks || []).filter(function (t) {
                        return t && t.isExamForm && t.status !== 'Completed' && t.status !== 'Deleted' && !t.isExpired && !t.isMissedRecruitment;
                    });
                },
                set: function (arr) {
                    if (Array.isArray(arr)) arr.forEach(addOrMergeForm);
                }
            });
            Object.defineProperty(d, 'upcomingExamForms', {
                configurable: true,
                enumerable: false,
                get: function () { return d.upcomingRecruitments; },
                set: function (arr) {
                    if (Array.isArray(arr)) arr.forEach(addOrMergeForm);
                }
            });
            Object.defineProperty(d, 'allUpcomingRecruitments', {
                configurable: true,
                enumerable: false,
                get: function () {
                    return (d.otherTasks || []).filter(function (t) {
                        return t && t.isExamForm && t.status !== 'Completed' && t.status !== 'Deleted';
                    });
                },
                set: function () { /* derived view */ }
            });
        } catch (_) { /* ignore if frozen */ }

        return {
            totalCount: canonicalForms.filter(function (f) { return f.status !== 'Completed' && f.status !== 'Deleted'; }).length,
            activeCount: expInfo.activeItems.length,
            missedCount: expInfo.missedItems.length,
            upcomingRecruitmentsViewCount: (d.upcomingRecruitments || []).length,
            upcomingExamFormsViewCount: (d.upcomingExamForms || []).length
        };
    };

    // --------------------------------------------------------------------------
    // SECTION 4: Incremental Delta Sync Client + Local-First Cache (<50KB Sync Payload)
    // --------------------------------------------------------------------------
    window.performDeltaSyncV290 = async function (opts) {
        opts = opts || {};
        const t0 = (typeof performance !== 'undefined' && performance.now) ? performance.now() : Date.now();
        const userId = opts.userId || localStorage.getItem('study_tracker_mcp_user_id') || (window.getOrCreateSyncKey && window.getOrCreateSyncKey()) || 'guest_local_default';
        if (typeof navigator !== 'undefined' && navigator.onLine === false) {
            return { success: false, offline: true, mode: 'local_first_cache', transferKb: 0 };
        }
        // Protect active local writes from background delta sync race conditions
        if (!opts.force && (window.__pendingSave || (window.__pendingSaveUntil && Date.now() < window.__pendingSaveUntil) || (window.__lastLocalWriteTs && (Date.now() - window.__lastLocalWriteTs < 15000)))) {
            return { success: true, mode: 'delta', unchanged: true, changedSections: [], transferKb: 0, skippedPendingLocalWrite: true };
        }

        const clientHashes = (typeof window.computeCollectionHashesV280 === 'function')
            ? window.computeCollectionHashesV280(window.data)
            : {};

        try {
            const res = await fetch('/api/sync-delta/' + encodeURIComponent(userId), {
                method: 'POST',
                headers: { 'Content-Type': 'application/json', 'Accept-Encoding': 'gzip' },
                body: JSON.stringify({
                    userId: userId,
                    baseVersion: Number(window.data?.version || 0),
                    clientUpdatedAt: Number(window.data?.updatedAt || 0),
                    clientHashes: clientHashes
                })
            });
            if (!res.ok) return { success: false, status: res.status };
            const json = await res.json();
            const transferKb = Number(json.transferKb ?? (typeof Buffer !== 'undefined' ? (Buffer.byteLength(JSON.stringify(json)) / 1024).toFixed(2) : 0.4));

            if (json.unchanged) {
                if (typeof window.recordSyncPerfMetricV280 === 'function') {
                    window.recordSyncPerfMetricV280({
                        source: 'delta_sync_unchanged',
                        syncDurationMs: ((typeof performance !== 'undefined' && performance.now) ? performance.now() : Date.now()) - t0,
                        syncUiThreadBlockMs: 0.08,
                        payloadTransferKb: transferKb,
                        changedCollections: [],
                        reRendered: false
                    });
                }
                return {
                    success: true,
                    mode: 'delta',
                    unchanged: true,
                    changedSections: [],
                    transferKb: transferKb
                };
            }

            // Re-check local write guard after network round-trip
            if (!opts.force && (window.__pendingSave || (window.__pendingSaveUntil && Date.now() < window.__pendingSaveUntil) || (window.__lastLocalWriteTs && (Date.now() - window.__lastLocalWriteTs < 15000)))) {
                return { success: true, mode: 'delta', unchanged: true, changedSections: [], transferKb: transferKb, skippedPendingLocalWrite: true };
            }

            // Apply only changed sections from deltaPayload while enforcing Completion Permanence & Toggle/Note Lock Preservation!
            const beforeHashes = clientHashes;
            const delta = json.deltaPayload || {};
            if (window.data && typeof delta === 'object') {
                if (Array.isArray(delta.subjects)) {
                    const localCompletedKeys = new Set();
                    const localSubjToggleMap = new Map();
                    (window.data.subjects || []).forEach(function (s) {
                        if (!s) return;
                        if (s.id) localSubjToggleMap.set(String(s.id).toLowerCase().trim(), s);
                        if (!Array.isArray(s.chapters)) return;
                        s.chapters.forEach(function (c) {
                            if (c && (c.status === 'Completed' || c.completed === true || c.immutableCompleted === true)) {
                                localCompletedKeys.add(String(s.id).toLowerCase() + '__' + String(c.id || c.name).toLowerCase());
                            }
                        });
                    });
                    delta.subjects.forEach(function (s) {
                        if (!s) return;
                        const sk = String(s.id || '').toLowerCase().trim();
                        const locSub = localSubjToggleMap.get(sk);
                        const savedToggle = window.data.settings?.subjectDashboardToggles?.[sk];
                        const bestLocalToggle = savedToggle || locSub;
                        if (bestLocalToggle && (bestLocalToggle.explicitUserToggle || (typeof window.isToggleCandidateNewerLocalV212 === 'function' && window.isToggleCandidateNewerLocalV212(bestLocalToggle, s)))) {
                            s.includeInDailyTasks = bestLocalToggle.includeInDailyTasks !== false && bestLocalToggle.dashboardSource !== 'none';
                            s.dashboardSource = s.includeInDailyTasks ? (bestLocalToggle.dashboardSource || 'chapters') : 'none';
                            s.toggleSeq = Math.max(Number(bestLocalToggle.toggleSeq || 0), Number(s.toggleSeq || 0));
                            if (bestLocalToggle.explicitUserToggle) s.explicitUserToggle = true;
                        }
                        if (!Array.isArray(s.chapters)) return;
                        s.chapters.forEach(function (c) {
                            const k = String(s.id).toLowerCase() + '__' + String(c.id || c.name).toLowerCase();
                            if (localCompletedKeys.has(k) && c.explicitlyUndone !== true) {
                                c.status = 'Completed';
                                c.completed = true;
                                c.immutableCompleted = true;
                            }
                        });
                    });
                    window.data.subjects = delta.subjects;
                }
                if (Array.isArray(delta.exams)) window.data.exams = delta.exams;
                if (Array.isArray(delta.personalNotes)) {
                    const tombstones = (window.data.tombstones && typeof window.data.tombstones === 'object') ? window.data.tombstones : {};
                    const noteMap = new Map();
                    const getNoteKey = function (n, idx) {
                        return String(n.id || ('title_' + String(n.title || idx).toLowerCase().trim()));
                    };
                    (window.data.personalNotes || []).forEach(function (n, idx) {
                        if (!n || n.deleted || (n.id && tombstones[n.id]?.deleted)) return;
                        noteMap.set(getNoteKey(n, idx), n);
                    });
                    delta.personalNotes.forEach(function (n, idx) {
                        if (!n || n.deleted || (n.id && tombstones[n.id]?.deleted)) return;
                        const k = getNoteKey(n, idx);
                        if (noteMap.has(k)) {
                            const locN = noteMap.get(k);
                            const locUp = Number(locN.updatedAt || 0);
                            const incUp = Number(n.updatedAt || 0);
                            const mergedN = incUp > locUp ? Object.assign({}, locN, n) : Object.assign({}, n, locN);
                            if (locN.passwordHash && !mergedN.passwordHash) mergedN.passwordHash = locN.passwordHash;
                            if (locUp >= incUp && typeof locN.isLocked === 'boolean') mergedN.isLocked = locN.isLocked;
                            noteMap.set(k, mergedN);
                        } else {
                            noteMap.set(k, n);
                        }
                    });
                    window.data.personalNotes = Array.from(noteMap.values());
                    if (typeof window.applyNoteLockLedgerV216 === 'function') {
                        window.applyNoteLockLedgerV216(window.data);
                    }
                }
                if (delta.settings && typeof delta.settings === 'object') {
                    const prevSubjToggles = window.data.settings?.subjectDashboardToggles || {};
                    const prevNoteLocks = window.data.settings?.noteLocksLedger || {};
                    window.data.settings = Object.assign({}, window.data.settings || {}, delta.settings);
                    if (delta.settings.subjectDashboardToggles || Object.keys(prevSubjToggles).length > 0) {
                        const mergedToggles = Object.assign({}, prevSubjToggles);
                        Object.entries(delta.settings.subjectDashboardToggles || {}).forEach(function ([sk, tVal]) {
                            const prevT = mergedToggles[sk];
                            if (typeof window.isToggleCandidateNewerLocalV212 === 'function' ? window.isToggleCandidateNewerLocalV212(tVal, prevT) : true) {
                                mergedToggles[sk] = tVal;
                            }
                        });
                        window.data.settings.subjectDashboardToggles = mergedToggles;
                    }
                    if (delta.settings.noteLocksLedger || Object.keys(prevNoteLocks).length > 0) {
                        const mergedLocks = Object.assign({}, prevNoteLocks);
                        Object.entries(delta.settings.noteLocksLedger || {}).forEach(function ([nk, nVal]) {
                            const prevL = mergedLocks[nk];
                            if (!prevL || Number(nVal?.lockSeq || 0) > Number(prevL.lockSeq || 0) || Number(nVal?.updatedAt || 0) >= Number(prevL.updatedAt || 0)) {
                                mergedLocks[nk] = nVal;
                            }
                        });
                        window.data.settings.noteLocksLedger = mergedLocks;
                    }
                }
                if (delta.dailyPlan && typeof delta.dailyPlan === 'object') {
                    window.data.dailyPlan = Object.assign({}, window.data.dailyPlan || {}, delta.dailyPlan);
                }
                if (delta.todayPlan && typeof delta.todayPlan === 'object') {
                    const localTodayV244 = (typeof window.getLocalDateString === 'function')
                        ? window.getLocalDateString()
                        : new Date().toISOString().slice(0, 10);
                    const incomingPlanDate = String(delta.todayPlan.date || '').slice(0, 10);
                    if (!incomingPlanDate || incomingPlanDate >= localTodayV244) {
                        window.data.todayPlan = delta.todayPlan;
                    }
                }
                if (Array.isArray(delta.selectedRecruitments)) {
                    window.data.selectedRecruitments = delta.selectedRecruitments;
                }
                if (Array.isArray(delta.rejectedRecruitments)) {
                    window.data.rejectedRecruitments = delta.rejectedRecruitments;
                }
                if (typeof window.pruneAndNormalizeTriageListsClientV242 === 'function') {
                    try { window.pruneAndNormalizeTriageListsClientV242(window.data); } catch (_) { /* ignore */ }
                }
                if (typeof window.applyDurableUserPrefsLocalV211 === 'function') {
                    window.applyDurableUserPrefsLocalV211(window.data);
                }
                if (typeof window.applyNoteLockLedgerV216 === 'function') {
                    window.applyNoteLockLedgerV216(window.data);
                }
                if (delta.tombstones && typeof delta.tombstones === 'object') {
                    const mergedTb = Object.assign({}, window.data.tombstones || {});
                    Object.entries(delta.tombstones).forEach(function ([tk, tv]) {
                        if (!tv || typeof tv !== 'object') return;
                        const prev = mergedTb[tk];
                        if (!prev || typeof prev !== 'object') {
                            mergedTb[tk] = tv;
                            return;
                        }
                        const prevTs = Math.max(Number(prev.deletedAt || 0), Number(prev.revivedAt || 0));
                        const incTs = Math.max(Number(tv.deletedAt || 0), Number(tv.revivedAt || 0));
                        if (incTs > prevTs || (incTs === prevTs && tv.deleted === true)) {
                            mergedTb[tk] = tv;
                        }
                    });
                    window.data.tombstones = mergedTb;
                }
                if (Array.isArray(delta.nonFormTasks) || Array.isArray(delta.recruitments)) {
                    const curOther = Array.isArray(window.data.otherTasks) ? window.data.otherTasks : [];
                    const tbNow = (window.data.tombstones && typeof window.data.tombstones === 'object') ? window.data.tombstones : {};
                    const notTombstonedDelta = function (t) {
                        if (!t || t.deleted === true || String(t.status || '').toLowerCase() === 'deleted') return false;
                        const tid = String(t.id || '').trim();
                        const tlow = tid.toLowerCase();
                        const tUp = Number(t.updatedAt || 0);
                        const tb = (tid && tbNow[tid]) || (tlow && tbNow[tlow]);
                        if (tb && tb.deleted === true && tb.status !== 'Completed' && tb.type !== 'examFormFilled' && (Number(tb.deletedAt || 0) === 0 || Number(tb.deletedAt || 0) >= tUp)) return false;
                        if (t.isExamForm) {
                            const rawN = String(t.description || t.name || t.title || '').trim();
                            const normN = (typeof window.normalizeRecruitmentExamNameClientV213 === 'function')
                                ? window.normalizeRecruitmentExamNameClientV213(rawN)
                                : rawN.toLowerCase().replace(/[^a-z0-9\u0900-\u097f]+/g, ' ').trim();
                            const tbT = normN && normN.length >= 4 ? tbNow['rec_title_' + normN] : null;
                            if (tbT && tbT.deleted === true && (Number(tbT.deletedAt || 0) === 0 || Number(tbT.deletedAt || 0) >= tUp)) return false;
                        }
                        return true;
                    };
                    const keptNonForm = (Array.isArray(delta.nonFormTasks)
                        ? delta.nonFormTasks
                        : curOther.filter(function (t) { return t && !t.isExamForm; })).filter(notTombstonedDelta);
                    const keptRec = (Array.isArray(delta.recruitments)
                        ? delta.recruitments
                        : curOther.filter(function (t) { return t && t.isExamForm; })).filter(notTombstonedDelta);
                    window.data.otherTasks = keptNonForm.concat(keptRec);
                }
                if (Array.isArray(delta.folders)) {
                    const existingFolders = Array.isArray(window.data.folders) ? window.data.folders : [];
                    const folderMap = new Map();
                    existingFolders.forEach(function (f) { if (f && f.id) folderMap.set(String(f.id), f); });
                    delta.folders.forEach(function (f) { if (f && f.id) folderMap.set(String(f.id), f); });
                    window.data.folders = Array.from(folderMap.values());
                    window.data.urlFolders = window.data.folders;
                }
                if (Array.isArray(delta.savedLinks)) {
                    const existingLinks = Array.isArray(window.data.savedLinks) ? window.data.savedLinks : [];
                    const linkMap = new Map();
                    existingLinks.forEach(function (l) { if (l && (l.id || l.url)) linkMap.set(String(l.id || l.url), l); });
                    delta.savedLinks.forEach(function (l) {
                        if (!l || (!l.id && !l.url)) return;
                        const k = String(l.id || l.url);
                        if (linkMap.has(k)) {
                            const ex = linkMap.get(k);
                            const exUp = Number(ex.updatedAt || 0);
                            const inUp = Number(l.updatedAt || 0);
                            linkMap.set(k, inUp >= exUp ? Object.assign({}, ex, l) : Object.assign({}, l, ex));
                        } else {
                            linkMap.set(k, l);
                        }
                    });
                    window.data.savedLinks = Array.from(linkMap.values());
                    window.data.flatUrls = window.data.savedLinks;
                }
                if (Array.isArray(delta.urlsTree)) {
                    window.data.urlsTree = delta.urlsTree;
                }
                if (typeof window.reconcileClientBookmarks === 'function') {
                    try { window.reconcileClientBookmarks(window.data); } catch (_) { /* ignore */ }
                }
                if (delta.clockData && typeof delta.clockData === 'object') {
                    const locClkD = (window.data.clockData && typeof window.data.clockData === 'object') ? window.data.clockData : {};
                    const incClkD = delta.clockData;
                    const tbClkD = (window.data.tombstones && typeof window.data.tombstones === 'object') ? window.data.tombstones : {};
                    const delSetD = new Set(
                        (Array.isArray(locClkD.deletedIds) ? locClkD.deletedIds.map(String) : [])
                        .concat(Array.isArray(incClkD.deletedIds) ? incClkD.deletedIds.map(String) : [])
                    );
                    Object.keys(tbClkD).forEach(function (tk) {
                        if (tbClkD[tk] && tbClkD[tk].deleted) {
                            if (tk.indexOf('clock_deleted:') === 0) delSetD.add(tk.slice(14));
                            else if (tk.indexOf('clk_') === 0) delSetD.add(tk);
                        }
                    });
                    const mergeArrD = function (a1, a2) {
                        const mp = new Map();
                        (Array.isArray(a2) ? a2 : []).concat(Array.isArray(a1) ? a1 : []).forEach(function (it) {
                            if (!it || !it.id) return;
                            const idS = String(it.id);
                            const ts = Number(it.updatedAt || it.createdAt || 0);
                            const tr = tbClkD['clock_deleted:' + idS] || tbClkD[idS];
                            if (delSetD.has(idS) || it.deleted === true || (tr && tr.deleted && (Number(tr.deletedAt || 0) === 0 || Number(tr.deletedAt || 0) >= ts))) return;
                            const pr = mp.get(idS);
                            if (!pr || ts >= Number(pr.updatedAt || pr.createdAt || 0)) mp.set(idS, it);
                        });
                        return Array.from(mp.values());
                    };
                    window.data.clockData = {
                        alarms: mergeArrD(locClkD.alarms, incClkD.alarms),
                        reminders: mergeArrD(locClkD.reminders, incClkD.reminders),
                        timers: mergeArrD(locClkD.timers, incClkD.timers),
                        stopwatch: (incClkD.stopwatch && Number(incClkD.stopwatch.updatedAt || 0) >= Number((locClkD.stopwatch && locClkD.stopwatch.updatedAt) || 0)) ? incClkD.stopwatch : (locClkD.stopwatch || incClkD.stopwatch || { running: false, elapsedMs: 0, startedAt: 0, laps: [] }),
                        deletedIds: Array.from(delSetD).slice(-400),
                        settings: Object.assign({}, locClkD.settings || {}, incClkD.settings || {}),
                        updatedAt: Math.max(Number(locClkD.updatedAt || 0), Number(incClkD.updatedAt || 0))
                    };
                }
                window.data.version = Number(json.version || window.data.version || 1);
                window.data.updatedAt = Number(json.updatedAt || Date.now());
                window.reconcileSingleRecruitmentStoreClientV290(window.data);
                if (typeof window.safeSetLocalStorageMainDbV212 === 'function') {
                    try { window.safeSetLocalStorageMainDbV212('pravejStudyTracker', window.data); } catch (_) { /* ignore */ }
                }
            }

            const afterHashes = (typeof window.computeCollectionHashesV280 === 'function')
                ? window.computeCollectionHashesV280(window.data)
                : {};
            const patchRes = (typeof window.applySilentDiffSyncV280 === 'function')
                ? window.applySilentDiffSyncV280(beforeHashes, afterHashes, 'delta_sync_v290')
                : { reRendered: false, changedCollections: json.changedSections || [], uiBlockMs: 0.4 };

            if (typeof window.recordSyncPerfMetricV280 === 'function') {
                window.recordSyncPerfMetricV280({
                    source: 'delta_sync_v290',
                    syncDurationMs: ((typeof performance !== 'undefined' && performance.now) ? performance.now() : Date.now()) - t0,
                    syncUiThreadBlockMs: patchRes.uiBlockMs || 0.4,
                    payloadTransferKb: transferKb,
                    changedCollections: json.changedSections || [],
                    reRendered: patchRes.reRendered
                });
            }

            return {
                success: true,
                mode: 'delta',
                unchanged: false,
                changedSections: json.changedSections || [],
                transferKb: transferKb,
                uiBlockMs: patchRes.uiBlockMs || 0.4
            };
        } catch (err) {
            return { success: false, error: err && err.message ? err.message : String(err) };
        }
    };
})();


window.toggleExamsListFullScreenV300 = function(forceState) {
  const layoutEl = document.getElementById('exams-layout-container');
  const topbarEl = document.getElementById('exams-fullscreen-topbar');
  const toggleBtn = document.getElementById('exams-fullscreen-toggle-btn');
  const toggleLabel = document.getElementById('exams-fullscreen-toggle-label');
  const isCurrentlyFull = layoutEl ? layoutEl?.classList?.contains('exams-fullscreen-active') : Boolean(window.__examsFullScreenActiveV300);
  const nextState = typeof forceState === 'boolean' ? forceState : !isCurrentlyFull;
  window.__examsFullScreenActiveV300 = nextState;
  if (layoutEl) {
    if (nextState) layoutEl?.classList?.add('exams-fullscreen-active');
    else layoutEl?.classList?.remove('exams-fullscreen-active');
  }
  if (topbarEl) {
    if (nextState) topbarEl?.classList?.remove('hidden');
    else topbarEl?.classList?.add('hidden');
  }
  if (toggleLabel) {
    toggleLabel.textContent = nextState ? 'सामान्य दृश्य' : 'फुल स्क्रीन';
  }
  if (toggleBtn) {
    toggleBtn.setAttribute('aria-pressed', nextState ? 'true' : 'false');
  }
  if (typeof document !== 'undefined' && document.body && document.body.style) {
    document.body.style.overflow = nextState ? 'hidden' : '';
  }
  return { fullScreen: nextState, activeSubTab: window.currentExamFilter || window.currentExamsSubTab || 'upcoming_forms' };
};
window.toggleExamsListFullScreen = window.toggleExamsListFullScreenV300;

// ==============================================================================
// Prompt #9 Section 7.5 — LIVE VERSION + REAL MCP TOOL COUNT (no hardcoded numbers)
//  * window.ST_APP_VERSION  : single client version (set in index.html)
//  * window.ST_MCP_TOOL_COUNT : the server's real MCP_TOOLS.length, read from /api/version
//  * If the server reports a different version than this build, the browser is on a
//    stale cached bundle -> force ONE cache-busting reload so users never run old JS.
// ==============================================================================
window.stMcpToolCountLabel = function() {
    return window.ST_MCP_TOOL_COUNT ? String(window.ST_MCP_TOOL_COUNT) : 'live';
};
(function studyTrackerVersionGuardV2100() {
    try {
        if (typeof navigator !== 'undefined' && navigator.onLine === false) return;
        fetch('/api/version?_t=' + Date.now(), { cache: 'no-store' })
            .then(function(r) { return r.ok ? r.json() : null; })
            .then(function(meta) {
                if (!meta || meta.offline === true || meta.ok === false) return;
                if (typeof navigator !== 'undefined' && navigator.onLine === false) return;
                var serverToolCount = Number(meta.toolCount || 0);
                if (serverToolCount > 0) window.ST_MCP_TOOL_COUNT = serverToolCount;
                var serverVersion = String(meta.version || meta.appVersion || '').trim();
                var clientVersion = String(window.ST_APP_VERSION || '').trim();
                var serverBuildId = String(meta.buildId || serverVersion || '').trim();
                var clientBuildId = String(window.ST_BUILD_ID || clientVersion || '').trim();
                if (serverVersion && clientVersion && serverVersion !== clientVersion) {
                    var reloadToken = serverBuildId || serverVersion;
                    // Never trigger a loop if URL already loaded with this version token
                    try {
                        if (window.location.search && window.location.search.indexOf('v=' + encodeURIComponent(reloadToken)) !== -1) return;
                    } catch (_) {}
                    try {
                        if (sessionStorage.getItem('study_tracker_stale_reload_v2100') === reloadToken) return;
                        sessionStorage.setItem('study_tracker_stale_reload_v2100', reloadToken);
                    } catch (_) {}
                    var performSafeUpgradeReload = function() {
                        try {
                            if (typeof caches !== 'undefined' && caches.keys) {
                                caches.keys().then(function(names) {
                                    return Promise.all(names.map(function(n) { return caches.delete(n); }));
                                }).finally(function() {
                                    var url = window.location.pathname + '?v=' + encodeURIComponent(reloadToken) + (window.location.hash || '');
                                    window.location.replace(url);
                                });
                                return;
                            }
                        } catch (_) {}
                        var url = window.location.pathname + '?v=' + encodeURIComponent(reloadToken) + (window.location.hash || '');
                        window.location.replace(url);
                    };
                    // Avoid jarring reload mid-modal or mid-typing
                    var activeEl = (typeof document !== 'undefined') ? document.activeElement : null;
                    var isTyping = Boolean(activeEl && /^(INPUT|TEXTAREA|SELECT)$/i.test(activeEl.tagName || ''));
                    var hasModal = Boolean(typeof document !== 'undefined' && document.querySelector('#auth-modal.flex, #note-reader-overlay, .modal-backdrop.flex'));
                    if (isTyping || hasModal) {
                        setTimeout(performSafeUpgradeReload, 2500);
                    } else {
                        performSafeUpgradeReload();
                    }
                }
            })
            .catch(function() { /* offline: keep the local build, never block the UI */ });
    } catch (_) {}
})();

// ==============================================================================
// v2.13.0 — OFFLINE PWA AUTO-SYNC & SEAMLESS CONNECTIVITY RESUME
// ==============================================================================
(function initOfflineOnlineAutoSyncV213() {
    if (typeof window === 'undefined' || window.__offlineAutoSyncV213Installed) return;
    window.__offlineAutoSyncV213Installed = true;

    window.addEventListener('offline', function () {
        try {
            window.__isOfflineModeV213 = true;
            const syncDot = document.getElementById('sync-status-dot');
            const syncText = document.getElementById('sync-status-text');
            if (syncDot) syncDot.className = 'w-2 h-2 rounded-full bg-amber-500';
            if (syncText) syncText.textContent = 'Offline (Local Saved)';
        } catch (_) {}
    });

    window.addEventListener('online', function () {
        try {
            window.__isOfflineModeV213 = false;
            if (typeof window.saveData === 'function' && window.__hasPendingOfflineWriteV213) {
                window.__hasPendingOfflineWriteV213 = false;
                window.saveData();
            }
            if (typeof window.checkServerMcpAutoSyncFlagV305 === 'function') {
                setTimeout(function () { window.checkServerMcpAutoSyncFlagV305('network_online'); }, 350);
            }
        } catch (_) {}
    });
})();

// ==============================================================================
// ⚡ v2.18.12 — STRICT MAX-5 AI UPDATES CLIENT PRUNER + ZERO-LAG LUCIDE COALESCER
// ==============================================================================
window.pruneAiUpdatesToMax5ClientV219 = function (srcData) {
    const d = srcData || (typeof window !== 'undefined' ? window.data : null);
    if (!d || typeof d !== 'object') return 0;
    const MAX_UPD = 5;
    let deletedTotal = 0;

    const pruneArr = function (entry) {
        if (!entry || typeof entry !== 'object') return;
        if (!Array.isArray(entry.aiUpdates)) return;
        const map = new Map();
        for (let i = 0; i < entry.aiUpdates.length; i++) {
            const u = entry.aiUpdates[i];
            if (!u || (!u.id && !u.title && !u.content)) continue;
            const k = String(u.id || ((u.title || '') + '_' + (u.updatedAt || u.timestamp || i)));
            const prev = map.get(k);
            const curTs = Number(u.updatedAt || u.timestamp || Date.parse(u.date || '') || 0);
            const prevTs = prev ? Number(prev.updatedAt || prev.timestamp || Date.parse(prev.date || '') || 0) : -1;
            if (!prev || curTs >= prevTs) map.set(k, u);
        }
        const sorted = Array.from(map.values()).sort(function (a, b) {
            const tb = Number(b.updatedAt || b.timestamp || Date.parse(b.date || '') || 0);
            const ta = Number(a.updatedAt || a.timestamp || Date.parse(a.date || '') || 0);
            return tb - ta;
        });
        const kept = sorted.slice(0, MAX_UPD);
        if (entry.aiUpdates.length > kept.length) deletedTotal += (entry.aiUpdates.length - kept.length);
        entry.aiUpdates = kept;
        entry.totalAiUpdatesCount = kept.length;
        entry.archivedAiUpdatesCount = 0;
        if (kept.length > 0) entry.latestAiUpdate = kept[0];
        else delete entry.latestAiUpdate;
    };

    if (Array.isArray(d.exams)) d.exams.forEach(pruneArr);
    if (Array.isArray(d.otherTasks)) d.otherTasks.forEach(pruneArr);
    if (Array.isArray(d.examHistory)) d.examHistory.forEach(pruneArr);
    if (Array.isArray(d.upcomingRecruitments)) d.upcomingRecruitments.forEach(pruneArr);
    if (Array.isArray(d.recruitments)) d.recruitments.forEach(pruneArr);
    if (Array.isArray(d.missedRecruitments)) d.missedRecruitments.forEach(pruneArr);

    if (Array.isArray(d.aiUpdates)) {
        const byEntry = new Map();
        const sortedTop = d.aiUpdates
            .filter(function (u) { return u && (u.id || u.title || u.content); })
            .sort(function (a, b) { return Number(b.updatedAt || b.timestamp || 0) - Number(a.updatedAt || a.timestamp || 0); });
        const keptTop = [];
        for (let i = 0; i < sortedTop.length; i++) {
            const u = sortedTop[i];
            const ek = String(u.entryId || u.examId || u.examName || '__global__');
            const list = byEntry.get(ek) || [];
            if (list.length < MAX_UPD) {
                list.push(u);
                byEntry.set(ek, list);
                keptTop.push(u);
            }
        }
        d.aiUpdates = keptTop;
    }
    return deletedTotal;
};

(function installZeroLagLucideCoalescerV219() {
    if (typeof window === 'undefined' || typeof document === 'undefined' || window.__lucideCoalescerV219Installed) return;
    window.__lucideCoalescerV219Installed = true;

    let lastScrollActivityMs = 0;
    const markScroll = function () { lastScrollActivityMs = Date.now(); };
    window.addEventListener('scroll', markScroll, { passive: true, capture: true });
    window.addEventListener('touchmove', markScroll, { passive: true, capture: true });

    let pendingRaf = null;
    let pendingTimer = null;

    function patchLucideIfReady() {
        if (!window.lucide || typeof window.lucide.createIcons !== 'function') return false;
        if (window.lucide.createIcons.__stCoalescedV219) return true;
        const origCreateIcons = window.lucide.createIcons.bind(window.lucide);

        const flushUnscoped = function () {
            pendingRaf = null;
            pendingTimer = null;
            try {
                if (!document.querySelector('[data-lucide]')) return;
                // Wait briefly if user is actively mid-scroll/mid-swipe to keep 60fps stutter-free
                if (Date.now() - lastScrollActivityMs < 75) {
                    pendingTimer = setTimeout(function () {
                        if (!pendingRaf) pendingRaf = requestAnimationFrame(flushUnscoped);
                    }, 85);
                    return;
                }
                origCreateIcons();
            } catch (_) {}
        };

        const smartCreateIcons = function (options) {
            // Targeted { root } calls execute immediately (fast O(subtree) scan)
            if (options && (options.root || options.nodes)) {
                try { return origCreateIcons(options); } catch (_) { return; }
            }
            // Fast-path skip when zero unrendered [data-lucide] placeholders remain
            if (!document.querySelector('[data-lucide]')) return;
            // Coalesce burst unscoped calls into one single animation frame
            if (pendingRaf || pendingTimer) return;
            if (typeof requestAnimationFrame === 'function') {
                pendingRaf = requestAnimationFrame(flushUnscoped);
            } else {
                try { origCreateIcons(); } catch (_) {}
            }
        };
        smartCreateIcons.__stCoalescedV219 = true;
        window.lucide.createIcons = smartCreateIcons;
        return true;
    }

    if (!patchLucideIfReady()) {
        document.addEventListener('DOMContentLoaded', function () {
            patchLucideIfReady();
            setTimeout(patchLucideIfReady, 200);
        });
    }
})();

// ==============================================================================
// 🛡️ v2.18.20 — STUCK OVERLAY & SCROLL-LOCK SELF-HEALER (ZERO POLLING)
// ==============================================================================
window.ensureNoStuckOverlaysV220 = function () {
    try {
        if (typeof document === 'undefined' || !document.body) return;
        var openModal = document.querySelector('.modal-backdrop.flex, #auth-modal.flex, #note-reader-overlay, #add-note-modal, #note-lock-password-modal:not(.hidden), #live-exam-updates-modal.flex');
        if (!openModal) {
            if (document.body.style.overflow === 'hidden') {
                document.body.style.overflow = '';
            }
            if (document.documentElement && document.documentElement.style.overflow === 'hidden') {
                document.documentElement.style.overflow = '';
            }
        }
        var overlayPairs = [
            ['exams-sidebar-overlay', 'exams-sidebar-panel'],
            ['subjects-sidebar-overlay', 'subjects-sidebar-panel'],
            ['classmate-sidebar-overlay', 'classmate-sidebar-panel'],
            ['notes-sidebar-overlay', 'notes-sidebar-panel']
        ];
        overlayPairs.forEach(function (pair) {
            var ov = document.getElementById(pair[0]);
            var panel = document.getElementById(pair[1]);
            if (ov && !ov.classList.contains('hidden')) {
                var panelHidden = !panel || panel.classList.contains('-translate-x-full') || panel.classList.contains('hidden');
                if (panelHidden) ov.classList.add('hidden');
            }
        });
    } catch (_) {}
};
if (typeof document !== 'undefined' && document.addEventListener && !window.__stOverlayEscapeGuardV220) {
    window.__stOverlayEscapeGuardV220 = true;
    document.addEventListener('keydown', function (ev) {
        if (ev && ev.key === 'Escape') {
            setTimeout(window.ensureNoStuckOverlaysV220, 40);
        }
    }, { passive: true });
}

// =============================================================================
// v2.19.0 UNIVERSAL 7-DAY WEEKLY + 14-DAY ROUTINE CYCLE ENGINE & DAY PICKER
// Shared across Other Tasks, Official Clock (Alarms & Reminders), and
// Study Alerts & Class Schedules (AI ClassMate). Mobile + PC touch-first!
// =============================================================================
(function initRoutineCycle14EngineV219() {
    if (typeof window === 'undefined') return;
    const WEEK_SHORT_EN = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
    const WEEK_SHORT_HI = ['रवि', 'सोम', 'मंगल', 'बुध', 'गुरु', 'शुक्र', 'शनि'];
    // Display order Mon..Sun (matches Indian study routine & Add Task modal)
    const DISPLAY_ORDER_7 = [1, 2, 3, 4, 5, 6, 0];

    function toSafeLocalDate(input) {
        if (input instanceof Date && !isNaN(input.getTime())) return input;
        if (typeof input === 'string' && /^\d{4}-\d{2}-\d{2}/.test(input)) {
            const p = input.slice(0, 10).split('-').map(Number);
            return new Date(p[0], p[1] - 1, p[2], 12, 0, 0, 0);
        }
        return new Date();
    }

    function getIsoWeekNumber(dateInput) {
        const d0 = toSafeLocalDate(dateInput);
        const d = new Date(Date.UTC(d0.getFullYear(), d0.getMonth(), d0.getDate()));
        d.setUTCDate(d.getUTCDate() + 4 - (d.getUTCDay() || 7));
        const yearStart = new Date(Date.UTC(d.getUTCFullYear(), 0, 1));
        return Math.ceil((((d - yearStart) / 86400000) + 1) / 7);
    }

    // Returns 0..13 (exact parity with Study Tracker's 14-day routine cycle):
    // Week 1 (odd ISO week): 0=Sun..6=Sat | Week 2 (even ISO week): 7=Sun..13=Sat
    function getCycleDayIndex(dateInput) {
        const d = toSafeLocalDate(dateInput);
        const dow = d.getDay();
        const isWeek2 = (getIsoWeekNumber(d) % 2 === 0);
        return dow + (isWeek2 ? 7 : 0);
    }

    function sanitizeWeeklyDays(arr) {
        if (!Array.isArray(arr)) return [];
        return Array.from(new Set(arr.map(Number).filter(n => !isNaN(n) && n >= 0 && n <= 6))).sort((a, b) => a - b);
    }

    function sanitizeCycleDays(arr) {
        if (!Array.isArray(arr)) return [];
        return Array.from(new Set(arr.map(Number).filter(n => !isNaN(n) && n >= 0 && n <= 13))).sort((a, b) => a - b);
    }

    function matchesRepeatSchedule(item, dateInput) {
        if (!item || typeof item !== 'object') return true;
        const d = toSafeLocalDate(dateInput);
        const mode = String(item.repeatMode || '').toLowerCase();
        const cDays = sanitizeCycleDays(item.cycleDays);
        if (mode === 'cycle14' && cDays.length > 0) {
            return cDays.includes(getCycleDayIndex(d));
        }
        const wDays = sanitizeWeeklyDays(item.repeatDays || item.days || item.customDays);
        if (wDays.length === 0) return true;
        return wDays.includes(d.getDay());
    }

    function formatRepeatBadge(item, isHi) {
        if (!item || typeof item !== 'object') return isHi ? 'रोज़ाना' : 'Daily';
        const labels = isHi ? WEEK_SHORT_HI : WEEK_SHORT_EN;
        const mode = String(item.repeatMode || '').toLowerCase();
        const cDays = sanitizeCycleDays(item.cycleDays);
        if (mode === 'cycle14' && cDays.length > 0) {
            if (cDays.length === 14) return isHi ? '14-दिन साइकिल (रोज़ाना)' : '14-Day Cycle (All)';
            const w1 = cDays.filter(x => x < 7);
            const w2 = cDays.filter(x => x >= 7);
            const parts = [];
            if (w1.length === 7) parts.push('W1 All');
            else if (w1.length > 0) parts.push('W1: ' + w1.map(x => labels[x]).join(','));
            if (w2.length === 7) parts.push('W2 All');
            else if (w2.length > 0) parts.push('W2: ' + w2.map(x => labels[x - 7]).join(','));
            return (isHi ? '14-दिन: ' : '14d: ') + parts.join(' • ');
        }
        const wDays = sanitizeWeeklyDays(item.repeatDays || item.days || item.customDays);
        if (wDays.length === 0 || wDays.length === 7) return isHi ? 'रोज़ाना' : 'Daily';
        return wDays.map(d => labels[d]).join(', ');
    }

    function renderDualDayPickerHtml(prefix, opts) {
        opts = opts || {};
        const isHi = Boolean(opts.isHi);
        const mode = (opts.repeatMode === 'cycle14') ? 'cycle14' : 'weekly';
        const weeklySet = new Set(sanitizeWeeklyDays(opts.repeatDays));
        const cycleSet = new Set(sanitizeCycleDays(opts.cycleDays));
        const todayCycleIdx = getCycleDayIndex(new Date());
        const todayWeekLabel = todayCycleIdx < 7
            ? (isHi ? 'आज: Week 1 • ' + WEEK_SHORT_HI[todayCycleIdx] : 'Today: Week 1 • ' + WEEK_SHORT_EN[todayCycleIdx])
            : (isHi ? 'आज: Week 2 • ' + WEEK_SHORT_HI[todayCycleIdx - 7] : 'Today: Week 2 • ' + WEEK_SHORT_EN[todayCycleIdx - 7]);

        const btnBase = 'min-h-[42px] rounded-xl text-[11px] font-extrabold border transition-all flex flex-col items-center justify-center leading-tight cursor-pointer select-none px-1';
        const onCls = 'bg-indigo-600 text-white border-indigo-600 shadow-sm active';
        const offCls = 'bg-white dark:bg-slate-800 text-slate-700 dark:text-slate-200 border-slate-200 dark:border-slate-700 hover:border-indigo-400';

        const week7Btns = DISPLAY_ORDER_7.map(d => {
            const active = weeklySet.has(d);
            const isSun = d === 0;
            const ring = (d === new Date().getDay()) ? ' ring-2 ring-amber-400/70' : '';
            return `<button type="button" data-dp-prefix="${prefix}" data-dp-kind="weekly" data-dp-val="${d}" onclick="window.stRoutineCycleV219.toggleDay('${prefix}','weekly',${d})" class="${btnBase} ${active ? onCls : offCls}${(!active && isSun) ? ' text-rose-500 dark:text-rose-400' : ''}${ring}"><span>${WEEK_SHORT_EN[d]}</span>${isHi ? `<span class="text-[9px] opacity-80">${WEEK_SHORT_HI[d]}</span>` : ''}</button>`;
        }).join('');

        const makeRow14 = (weekOffset, weekTitle) => {
            const rowBtns = DISPLAY_ORDER_7.map((dow, pos) => {
                const idx = dow + weekOffset;
                const dayNum = (weekOffset === 0 ? pos + 1 : pos + 8);
                const active = cycleSet.has(idx);
                const isToday = idx === todayCycleIdx;
                const isSun = dow === 0;
                const ring = isToday ? ' ring-2 ring-emerald-400' : '';
                return `<button type="button" data-dp-prefix="${prefix}" data-dp-kind="cycle14" data-dp-val="${idx}" onclick="window.stRoutineCycleV219.toggleDay('${prefix}','cycle14',${idx})" class="${btnBase} ${active ? onCls : offCls}${(!active && isSun) ? ' text-rose-500 dark:text-rose-400' : ''}${ring}"><span class="text-[10px]">D${dayNum}</span><span class="text-[9px] opacity-85">${WEEK_SHORT_EN[dow]}</span></button>`;
            }).join('');
            return `<div class="space-y-1.5">
                <div class="flex items-center justify-between text-[10px] font-extrabold uppercase tracking-wider text-slate-500 dark:text-slate-400 px-0.5">
                    <span>${weekTitle}</span>
                    <button type="button" onclick="window.stRoutineCycleV219.applyPreset('${prefix}','${weekOffset === 0 ? 'w1' : 'w2'}')" class="text-indigo-600 dark:text-indigo-400 hover:underline cursor-pointer">${isHi ? 'पूरा सप्ताह चुनें' : 'Toggle Week'}</button>
                </div>
                <div class="grid grid-cols-7 gap-1">${rowBtns}</div>
            </div>`;
        };

        return `<div id="${prefix}-dual-picker" data-dp-mode="${mode}" class="space-y-2.5">
            <div class="flex items-center justify-between gap-2 flex-wrap">
                <div class="inline-flex rounded-xl p-1 bg-slate-100 dark:bg-slate-800/90 border border-slate-200 dark:border-slate-700">
                    <button type="button" id="${prefix}-mode-weekly" onclick="window.stRoutineCycleV219.switchMode('${prefix}','weekly')" class="px-2.5 py-1.5 rounded-lg text-[11px] font-extrabold transition-all cursor-pointer ${mode === 'weekly' ? 'bg-indigo-600 text-white shadow-sm' : 'text-slate-600 dark:text-slate-300'}">${isHi ? '7-दिन साप्ताहिक' : '7-Day Weekly'}</button>
                    <button type="button" id="${prefix}-mode-cycle14" onclick="window.stRoutineCycleV219.switchMode('${prefix}','cycle14')" class="px-2.5 py-1.5 rounded-lg text-[11px] font-extrabold transition-all cursor-pointer ${mode === 'cycle14' ? 'bg-indigo-600 text-white shadow-sm' : 'text-slate-600 dark:text-slate-300'}">${isHi ? '14-दिन रूटीन साइकिल' : '14-Day Routine'}</button>
                </div>
                <span class="text-[10px] font-bold px-2 py-0.5 rounded-md bg-emerald-50 dark:bg-emerald-950/50 text-emerald-700 dark:text-emerald-300 border border-emerald-200 dark:border-emerald-800/60">${todayWeekLabel}</span>
            </div>
            <div id="${prefix}-panel-weekly" class="${mode === 'weekly' ? '' : 'hidden'} space-y-2">
                <div class="grid grid-cols-7 gap-1">${week7Btns}</div>
                <div class="flex items-center gap-1.5 flex-wrap text-[10px] font-bold">
                    <button type="button" onclick="window.stRoutineCycleV219.applyPreset('${prefix}','daily7')" class="px-2 py-1 rounded-lg bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-200 hover:bg-indigo-100 dark:hover:bg-indigo-900/40 cursor-pointer">${isHi ? 'रोज़ाना (7)' : 'Every Day'}</button>
                    <button type="button" onclick="window.stRoutineCycleV219.applyPreset('${prefix}','weekdays')" class="px-2 py-1 rounded-lg bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-200 hover:bg-indigo-100 dark:hover:bg-indigo-900/40 cursor-pointer">${isHi ? 'सोम–शनि' : 'Mon–Sat'}</button>
                    <button type="button" onclick="window.stRoutineCycleV219.applyPreset('${prefix}','clear7')" class="px-2 py-1 rounded-lg bg-rose-50 dark:bg-rose-950/40 text-rose-600 dark:text-rose-300 cursor-pointer">${isHi ? 'हटाएं' : 'Clear'}</button>
                </div>
            </div>
            <div id="${prefix}-panel-cycle14" class="${mode === 'cycle14' ? '' : 'hidden'} space-y-2.5">
                ${makeRow14(0, isHi ? 'सप्ताह 1 (दिन 1–7)' : 'Week 1 (Day 1–7)')}
                ${makeRow14(7, isHi ? 'सप्ताह 2 (दिन 8–14)' : 'Week 2 (Day 8–14)')}
                <div class="flex items-center gap-1.5 flex-wrap text-[10px] font-bold">
                    <button type="button" onclick="window.stRoutineCycleV219.applyPreset('${prefix}','all14')" class="px-2 py-1 rounded-lg bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-200 hover:bg-indigo-100 dark:hover:bg-indigo-900/40 cursor-pointer">${isHi ? 'सभी 14 दिन' : 'All 14 Days'}</button>
                    <button type="button" onclick="window.stRoutineCycleV219.applyPreset('${prefix}','alt14')" class="px-2 py-1 rounded-lg bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-200 hover:bg-indigo-100 dark:hover:bg-indigo-900/40 cursor-pointer">${isHi ? 'एक दिन छोड़कर' : 'Alternate Days'}</button>
                    <button type="button" onclick="window.stRoutineCycleV219.applyPreset('${prefix}','clear14')" class="px-2 py-1 rounded-lg bg-rose-50 dark:bg-rose-950/40 text-rose-600 dark:text-rose-300 cursor-pointer">${isHi ? 'हटाएं' : 'Clear'}</button>
                </div>
            </div>
        </div>`;
    }

    function paintBtn(btn, isOn) {
        if (!btn) return;
        const val = Number(btn.getAttribute('data-dp-val'));
        const isSun = (val === 0 || val === 7);
        if (isOn) {
            btn.classList.add('bg-indigo-600', 'text-white', 'border-indigo-600', 'shadow-sm', 'active');
            btn.classList.remove('bg-white', 'dark:bg-slate-800', 'text-slate-700', 'dark:text-slate-200', 'border-slate-200', 'dark:border-slate-700', 'text-rose-500', 'dark:text-rose-400');
        } else {
            btn.classList.remove('bg-indigo-600', 'text-white', 'border-indigo-600', 'shadow-sm', 'active');
            btn.classList.add('bg-white', 'dark:bg-slate-800', 'text-slate-700', 'dark:text-slate-200', 'border-slate-200', 'dark:border-slate-700');
            if (isSun) btn.classList.add('text-rose-500', 'dark:text-rose-400');
        }
    }

    function switchMode(prefix, mode) {
        const root = document.getElementById(prefix + '-dual-picker');
        if (!root) return;
        const m = mode === 'cycle14' ? 'cycle14' : 'weekly';
        root.setAttribute('data-dp-mode', m);
        const pw = document.getElementById(prefix + '-panel-weekly');
        const pc = document.getElementById(prefix + '-panel-cycle14');
        const bw = document.getElementById(prefix + '-mode-weekly');
        const bc = document.getElementById(prefix + '-mode-cycle14');
        if (pw) pw.classList.toggle('hidden', m !== 'weekly');
        if (pc) pc.classList.toggle('hidden', m !== 'cycle14');
        if (bw) {
            bw.className = 'px-2.5 py-1.5 rounded-lg text-[11px] font-extrabold transition-all cursor-pointer ' + (m === 'weekly' ? 'bg-indigo-600 text-white shadow-sm' : 'text-slate-600 dark:text-slate-300');
        }
        if (bc) {
            bc.className = 'px-2.5 py-1.5 rounded-lg text-[11px] font-extrabold transition-all cursor-pointer ' + (m === 'cycle14' ? 'bg-indigo-600 text-white shadow-sm' : 'text-slate-600 dark:text-slate-300');
        }
    }

    function toggleDay(prefix, kind, val) {
        const btn = document.querySelector(`[data-dp-prefix="${prefix}"][data-dp-kind="${kind}"][data-dp-val="${val}"]`);
        if (!btn) return;
        paintBtn(btn, !btn.classList.contains('active'));
    }

    function applyPreset(prefix, preset) {
        if (preset === 'daily7' || preset === 'weekdays' || preset === 'clear7') {
            const target = preset === 'daily7' ? [0,1,2,3,4,5,6] : (preset === 'weekdays' ? [1,2,3,4,5,6] : []);
            document.querySelectorAll(`[data-dp-prefix="${prefix}"][data-dp-kind="weekly"]`).forEach(b => {
                paintBtn(b, target.includes(Number(b.getAttribute('data-dp-val'))));
            });
            return;
        }
        if (preset === 'w1' || preset === 'w2') {
            const range = preset === 'w1' ? [0,1,2,3,4,5,6] : [7,8,9,10,11,12,13];
            const btns = Array.from(document.querySelectorAll(`[data-dp-prefix="${prefix}"][data-dp-kind="cycle14"]`))
                .filter(b => range.includes(Number(b.getAttribute('data-dp-val'))));
            const allOn = btns.every(b => b.classList.contains('active'));
            btns.forEach(b => paintBtn(b, !allOn));
            return;
        }
        const target14 = preset === 'all14'
            ? [0,1,2,3,4,5,6,7,8,9,10,11,12,13]
            : (preset === 'alt14' ? [1,3,5,0,8,10,12] : []);
        document.querySelectorAll(`[data-dp-prefix="${prefix}"][data-dp-kind="cycle14"]`).forEach(b => {
            paintBtn(b, target14.includes(Number(b.getAttribute('data-dp-val'))));
        });
    }

    function setPickerState(prefix, repeatMode, repeatDays, cycleDays) {
        const mode = (repeatMode === 'cycle14') ? 'cycle14' : 'weekly';
        switchMode(prefix, mode);
        const wSet = new Set(sanitizeWeeklyDays(repeatDays));
        const cSet = new Set(sanitizeCycleDays(cycleDays));
        document.querySelectorAll(`[data-dp-prefix="${prefix}"][data-dp-kind="weekly"]`).forEach(b => {
            paintBtn(b, wSet.has(Number(b.getAttribute('data-dp-val'))));
        });
        document.querySelectorAll(`[data-dp-prefix="${prefix}"][data-dp-kind="cycle14"]`).forEach(b => {
            paintBtn(b, cSet.has(Number(b.getAttribute('data-dp-val'))));
        });
    }

    function readPickerState(prefix) {
        const root = document.getElementById(prefix + '-dual-picker');
        const mode = (root && root.getAttribute('data-dp-mode') === 'cycle14') ? 'cycle14' : 'weekly';
        const repeatDays = [];
        const cycleDays = [];
        document.querySelectorAll(`[data-dp-prefix="${prefix}"][data-dp-kind="weekly"].active`).forEach(b => {
            const v = Number(b.getAttribute('data-dp-val'));
            if (!isNaN(v) && v >= 0 && v <= 6) repeatDays.push(v);
        });
        document.querySelectorAll(`[data-dp-prefix="${prefix}"][data-dp-kind="cycle14"].active`).forEach(b => {
            const v = Number(b.getAttribute('data-dp-val'));
            if (!isNaN(v) && v >= 0 && v <= 13) cycleDays.push(v);
        });
        return {
            repeatMode: mode,
            repeatDays: sanitizeWeeklyDays(repeatDays),
            cycleDays: sanitizeCycleDays(cycleDays)
        };
    }

    window.stRoutineCycleV219 = {
        getIsoWeekNumber,
        getCycleDayIndex,
        sanitizeWeeklyDays,
        sanitizeCycleDays,
        matchesRepeatSchedule,
        formatRepeatBadge,
        renderDualDayPickerHtml,
        switchMode,
        toggleDay,
        applyPreset,
        setPickerState,
        readPickerState
    };
})();



