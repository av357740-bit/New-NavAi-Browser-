/**
 * Study Tracker v2.18.47 — Official Clock Tab (Alarms, Reminders, Timer, Stopwatch, Settings), Universal Per-Item Custom Ringtone Engine,
 * and Smart Android/Web Notification Center Engine.
 *
 * Modules exposed cleanly on `window`:
 *  - window.STRingtoneEngine   : Built-in WebAudio tones + IndexedDB MP3 + Android SAF MP3 + Android Phone Ringtone Picker
 *  - window.STClockEngine      : Official Clock Tab (Alarms, Reminders, Timer, Stopwatch w/ Laps, Clock Settings)
 *  - window.STClockTimer       : Pomodoro & Custom Study Timer inside Clock Tab (Hours/Min + Custom Ringtone)
 *  - window.STSmartNotify      : Smart 6-Category Notification Engine + Quiet Hours (22:00-06:00) + Anti-Spam Caps + Closed-App Test
 *  - window.renderClockPage    : Page renderer called by navigateTo('clock')
 */
(function () {
    'use strict';

    const BUILTIN_TONES = [
        { id: 'classic_bell', label: 'Classic Alarm', labelHi: 'क्लासिक अलार्म' },
        { id: 'soft_sunrise', label: 'Soft Sunrise', labelHi: 'सॉफ्ट सनराइज' },
        { id: 'focus_bell', label: 'Focus Bell', labelHi: 'फोकस बेल' },
        { id: 'gentle_chime', label: 'Gentle Chime', labelHi: 'जेंटल चाइम' },
        { id: 'digital_pulse', label: 'Digital Pulse', labelHi: 'डिजिटल पल्स' },
        { id: 'calm_flute', label: 'Calm Flute', labelHi: 'शांत बांसुरी' }
    ];

    const DEFAULT_TONE = { source: 'builtin', id: 'classic_bell', name: 'Classic Alarm', uri: '' };

    const DEFAULT_REMINDER_TONE = { source: 'builtin', id: 'gentle_chime', name: 'Gentle Chime', uri: '' };

    const DEFAULT_CLOCK_DATA = () => ({
        alarms: [],
        reminders: [],
        timers: [],
        deletedIds: [],
        settings: {
            format24h: false,
            defaultSnooze: 10,
            defaultSnoozeCount: 3,
            vibration: true,
            gradualVolume: true,
            defaultTone: Object.assign({}, DEFAULT_TONE),
            defaultReminderTone: Object.assign({}, DEFAULT_REMINDER_TONE)
        }
    });

    const DEFAULT_SMART_NOTIF = () => ({
        enabled: true,
        quietHoursEnabled: true,
        quietStart: '22:00',
        quietEnd: '06:00',
        dailyCap: 6,
        morningTime: '07:00',
        eveningTime: '19:30',
        categories: {
            examCountdown: true,
            formLastDate: true,
            newJobAdded: true,
            eveningPending: true,
            aiModelSync: true,
            morningPlan: true
        }
    });

    const esc = (s) => String(s == null ? '' : s)
        .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;').replace(/'/g, '&#39;');

    const isHindi = () => {
        try {
            const d = window.data;
            return ((d && d.settings && d.settings.language) || 'hi') !== 'en';
        } catch (_) {
            return true;
        }
    };

    const hasAndroidBridge = () => {
        try {
            return Boolean(window.AndroidAlarm && typeof window.AndroidAlarm === 'object');
        } catch (_) {
            return false;
        }
    };

    const toast = (msg, type) => {
        try {
            if (typeof window.showToast === 'function') {
                window.showToast(msg, type || 'info');
                return;
            }
            if (typeof window.showUndoToast === 'function') {
                window.showUndoToast(msg, function () {});
                return;
            }
        } catch (_) {}
    };

    const markClockTombstone = (idStr, deleted = true) => {
        try {
            const d = (typeof window.data !== 'undefined' && window.data) ? window.data : null;
            if (!d) return;
            if (!d.tombstones || typeof d.tombstones !== 'object') d.tombstones = {};
            const now = Date.now();
            if (deleted) {
                d.tombstones['clock_deleted:' + idStr] = { id: idStr, type: 'clock', deleted: true, deletedAt: now };
            } else {
                delete d.tombstones['clock_deleted:' + idStr];
                delete d.tombstones[idStr];
            }
        } catch (_) {}
    };

    const saveAppData = (urgentSync) => {
        try {
            const cd = ensureClockData();
            cd.updatedAt = Date.now();
            if (window.data && typeof window.data === 'object') {
                window.data.updatedAt = Date.now();
            }
            if (typeof window.saveData === 'function') {
                window.saveData(true);
            }
            if (urgentSync && typeof window.performCloudSync === 'function') {
                if (window.__syncRunning) {
                    // v2.19.4: Never drop an urgent delete/toggle sync while another sync is in flight!
                    window.__pendingSave = true;
                    window.__syncNeedsRerun = true;
                } else {
                    setTimeout(() => {
                        try { window.performCloudSync(true); } catch (_) {}
                    }, 120);
                }
            }
        } catch (_) {}
        syncAllToAndroid();
    };

    const getTodayISO = () => {
        const d = new Date();
        const y = d.getFullYear();
        const m = String(d.getMonth() + 1).padStart(2, '0');
        const day = String(d.getDate()).padStart(2, '0');
        return `${y}-${m}-${day}`;
    };

    const formatClockTime = (hhmm, use24h) => {
        const parts = String(hhmm || '07:00').split(':');
        let h = parseInt(parts[0], 10);
        const m = parseInt(parts[1], 10);
        if (isNaN(h) || isNaN(m)) return String(hhmm || '07:00');
        if (use24h) {
            return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}`;
        }
        const ampm = h >= 12 ? 'PM' : 'AM';
        h = h % 12;
        if (h === 0) h = 12;
        return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')} ${ampm}`;
    };

    // =========================================================================
    // 1. UNIVERSAL PER-ITEM CUSTOM RINGTONE ENGINE (IndexedDB + WebAudio + Android)
    // =========================================================================
    const IDB_NAME = 'st_custom_tones_db_v1';
    const IDB_STORE = 'tones';

    const openToneDb = () => new Promise((resolve, reject) => {
        try {
            if (typeof indexedDB === 'undefined') return reject(new Error('no_idb'));
            const req = indexedDB.open(IDB_NAME, 1);
            req.onupgradeneeded = (e) => {
                const db = e.target.result;
                if (!db.objectStoreNames.contains(IDB_STORE)) {
                    db.createObjectStore(IDB_STORE, { keyPath: 'id' });
                }
            };
            req.onsuccess = () => resolve(req.result);
            req.onerror = () => reject(req.error || new Error('idb_open_err'));
        } catch (err) {
            reject(err);
        }
    });

    const saveWebToneBlob = async (file) => {
        const id = 'web_mp3_' + Date.now() + '_' + Math.random().toString(36).slice(2, 7);
        const db = await openToneDb();
        return new Promise((resolve, reject) => {
            const tx = db.transaction(IDB_STORE, 'readwrite');
            tx.objectStore(IDB_STORE).put({
                id,
                name: file.name || 'Custom Audio.mp3',
                type: file.type || 'audio/mpeg',
                blob: file,
                savedAt: Date.now()
            });
            tx.oncomplete = () => resolve({ source: 'web_mp3', id, name: file.name || 'Custom Audio.mp3', uri: '' });
            tx.onerror = () => reject(tx.error || new Error('idb_put_err'));
        });
    };

    const getWebToneRecord = async (id) => {
        if (!id) return null;
        try {
            const db = await openToneDb();
            return new Promise((resolve) => {
                const tx = db.transaction(IDB_STORE, 'readonly');
                const req = tx.objectStore(IDB_STORE).get(id);
                req.onsuccess = () => resolve(req.result || null);
                req.onerror = () => resolve(null);
            });
        } catch (_) {
            return null;
        }
    };

    let activeAudioEl = null;
    let activeAudioUrl = null;
    let activeWebAudioCtx = null;
    let activeLoopTimer = null;
    let pendingNativePickCallbacks = {};
    let nativePickSeq = 1;

    const normalizeTone = (raw) => {
        if (!raw) return Object.assign({}, DEFAULT_TONE);
        if (typeof raw === 'string') {
            const found = BUILTIN_TONES.find(t => t.id === raw);
            return found
                ? { source: 'builtin', id: found.id, name: found.label, uri: '' }
                : Object.assign({}, DEFAULT_TONE);
        }
        return {
            source: String(raw.source || 'builtin'),
            id: String(raw.id || 'classic_bell'),
            name: String(raw.name || 'Classic Alarm'),
            uri: String(raw.uri || '')
        };
    };

    const stopAllAudioPreview = () => {
        if (activeLoopTimer) {
            clearInterval(activeLoopTimer);
            activeLoopTimer = null;
        }
        if (activeAudioEl) {
            try { activeAudioEl.pause(); activeAudioEl.currentTime = 0; } catch (_) {}
            activeAudioEl = null;
        }
        if (activeAudioUrl) {
            try { URL.revokeObjectURL(activeAudioUrl); } catch (_) {}
            activeAudioUrl = null;
        }
        if (activeWebAudioCtx) {
            try { activeWebAudioCtx.close(); } catch (_) {}
            activeWebAudioCtx = null;
        }
        try {
            if (hasAndroidBridge() && typeof window.AndroidAlarm.stopPreview === 'function') {
                window.AndroidAlarm.stopPreview();
            }
        } catch (_) {}
    };

    const playBuiltinOnce = (toneId) => {
        try {
            const AudioCtx = window.AudioContext || window.webkitAudioContext;
            if (!AudioCtx) return false;
            const ctx = new AudioCtx();
            activeWebAudioCtx = ctx;
            const now = ctx.currentTime;
            const patterns = {
                classic_bell: [[880, 0, 0.16, 'triangle'], [1174.66, 0.19, 0.16, 'triangle'], [880, 0.38, 0.18, 'triangle'], [1174.66, 0.59, 0.24, 'triangle']],
                soft_sunrise: [[523.25, 0, 0.28, 'sine'], [659.25, 0.26, 0.28, 'sine'], [783.99, 0.52, 0.36, 'sine'], [1046.5, 0.86, 0.45, 'sine']],
                focus_bell: [[659.25, 0, 0.22, 'sine'], [987.77, 0.24, 0.35, 'sine'], [1318.5, 0.62, 0.4, 'sine']],
                gentle_chime: [[587.33, 0, 0.2, 'sine'], [739.99, 0.2, 0.2, 'sine'], [880, 0.4, 0.3, 'sine'], [1174.66, 0.72, 0.35, 'sine']],
                digital_pulse: [[1046.5, 0, 0.1, 'square'], [1046.5, 0.14, 0.1, 'square'], [1318.5, 0.28, 0.16, 'square'], [1046.5, 0.5, 0.1, 'square']],
                calm_flute: [[440, 0, 0.32, 'sine'], [493.88, 0.32, 0.3, 'sine'], [587.33, 0.62, 0.42, 'sine']]
            };
            const seq = patterns[toneId] || patterns.classic_bell;
            seq.forEach(([freq, offset, dur, wave]) => {
                const osc = ctx.createOscillator();
                const gain = ctx.createGain();
                osc.type = wave || 'sine';
                osc.frequency.setValueAtTime(freq, now + offset);
                gain.gain.setValueAtTime(0.001, now + offset);
                gain.gain.exponentialRampToValueAtTime(wave === 'square' ? 0.12 : 0.22, now + offset + 0.02);
                gain.gain.exponentialRampToValueAtTime(0.001, now + offset + dur);
                osc.connect(gain);
                gain.connect(ctx.destination);
                osc.start(now + offset);
                osc.stop(now + offset + dur + 0.02);
            });
            return true;
        } catch (_) {
            return false;
        }
    };

    const previewTone = async (rawTone, loop) => {
        stopAllAudioPreview();
        const tone = normalizeTone(rawTone);

        // 1. Android native ringtone or Android MP3 URI
        if ((tone.source === 'android_mp3' || tone.source === 'android_ringtone') && tone.uri) {
            if (hasAndroidBridge() && typeof window.AndroidAlarm.previewRingtone === 'function') {
                try {
                    window.AndroidAlarm.previewRingtone(tone.uri, tone.source, Boolean(loop));
                    return true;
                } catch (_) {}
            }
            // Fallback on web browser if synced from phone
            playBuiltinOnce('classic_bell');
            return true;
        }

        // 2. Web / PC locally stored MP3 blob in IndexedDB
        if (tone.source === 'web_mp3' && tone.id) {
            const rec = await getWebToneRecord(tone.id);
            if (rec && rec.blob) {
                try {
                    activeAudioUrl = URL.createObjectURL(rec.blob);
                    activeAudioEl = new Audio(activeAudioUrl);
                    activeAudioEl.loop = Boolean(loop);
                    await activeAudioEl.play();
                    if (!loop) {
                        setTimeout(() => {
                            if (activeAudioEl && !activeAudioEl.loop) stopAllAudioPreview();
                        }, 12000);
                    }
                    return true;
                } catch (_) {
                    playBuiltinOnce('classic_bell');
                    return true;
                }
            }
        }

        // 3. Built-in WebAudio tone
        if (hasAndroidBridge() && typeof window.AndroidAlarm.previewRingtone === 'function' && loop) {
            try {
                window.AndroidAlarm.previewRingtone(tone.id, 'builtin', true);
                return true;
            } catch (_) {}
        }
        playBuiltinOnce(tone.id);
        if (loop) {
            activeLoopTimer = setInterval(() => playBuiltinOnce(tone.id), 2000);
        }
        return true;
    };

    // Native Android callback target invoked by WebAppActivity when SAF MP3 or RingtonePicker returns
    window.__stOnAndroidTonePicked = function (cbId, source, uri, displayName) {
        const cb = pendingNativePickCallbacks[cbId];
        delete pendingNativePickCallbacks[cbId];
        if (!cb) return;
        if (!uri) {
            cb(null);
            return;
        }
        cb({
            source: String(source || 'android_ringtone'),
            id: String(source || 'android') + '_' + Date.now(),
            name: String(displayName || (source === 'android_mp3' ? 'Custom MP3' : 'Phone Ringtone')),
            uri: String(uri)
        });
    };

    const pickAudioFile = (onPicked) => {
        if (hasAndroidBridge() && typeof window.AndroidAlarm.pickAudioFile === 'function') {
            const cbId = 'pick_mp3_' + (nativePickSeq++);
            pendingNativePickCallbacks[cbId] = onPicked;
            try {
                window.AndroidAlarm.pickAudioFile(cbId);
                return;
            } catch (_) {
                delete pendingNativePickCallbacks[cbId];
            }
        }
        // Web / PC browser file picker -> store in IndexedDB
        let inp = document.getElementById('st-universal-mp3-input');
        if (!inp) {
            inp = document.createElement('input');
            inp.type = 'file';
            inp.id = 'st-universal-mp3-input';
            inp.accept = 'audio/*,.mp3,.wav,.m4a,.ogg';
            inp.className = 'hidden';
            document.body.appendChild(inp);
        }
        inp.value = '';
        inp.onchange = async () => {
            const file = inp.files && inp.files[0];
            if (!file) return;
            if (file.size > 15 * 1024 * 1024) {
                toast(isHindi() ? 'ऑडियो फाइल 15 MB से कम चुनें।' : 'Please choose an audio file under 15 MB.', 'error');
                return;
            }
            try {
                const saved = await saveWebToneBlob(file);
                toast((isHindi() ? '🎵 रिंगटोन सेव हुई: ' : '🎵 Ringtone saved: ') + saved.name, 'success');
                if (typeof onPicked === 'function') onPicked(saved);
            } catch (_) {
                toast(isHindi() ? 'ऑडियो फाइल लोड नहीं हो पाई।' : 'Could not save audio file.', 'error');
            }
        };
        inp.click();
    };

    const pickPhoneRingtone = (onPicked) => {
        if (hasAndroidBridge() && typeof window.AndroidAlarm.pickSystemRingtone === 'function') {
            const cbId = 'pick_sys_' + (nativePickSeq++);
            pendingNativePickCallbacks[cbId] = onPicked;
            try {
                window.AndroidAlarm.pickSystemRingtone(cbId);
                return;
            } catch (_) {
                delete pendingNativePickCallbacks[cbId];
            }
        }
        toast(
            isHindi()
                ? '📱 फोन की सिस्टम रिंगटोन Study Tracker Android APK में सीधे खुलती है। PC/ब्राउज़र पर "Own MP3" या Built-in टोन चुनें।'
                : '📱 Phone system ringtones open inside the Study Tracker Android APK. On PC/Web, pick your own MP3 or a built-in tone.',
            'info'
        );
    };

    const toneBadgeLabel = (rawTone) => {
        const t = normalizeTone(rawTone);
        if (t.source === 'android_mp3' || t.source === 'web_mp3') return `🎵 MP3: ${t.name}`;
        if (t.source === 'android_ringtone') return `📱 ${t.name}`;
        const b = BUILTIN_TONES.find(x => x.id === t.id);
        return `🔔 ${b ? (isHindi() ? b.labelHi : b.label) : t.name}`;
    };

    const renderTonePickerBlock = (prefix, rawTone) => {
        const t = normalizeTone(rawTone);
        const hi = isHindi();
        const opts = BUILTIN_TONES.map(b =>
            `<option value="${b.id}" ${t.source === 'builtin' && t.id === b.id ? 'selected' : ''}>🔔 ${hi ? b.labelHi : b.label}</option>`
        ).join('');
        return `
            <div class="p-3 rounded-xl bg-slate-50 dark:bg-slate-800/70 border border-slate-200 dark:border-slate-700 space-y-2.5" data-tone-picker="${esc(prefix)}">
                <div class="flex items-center justify-between gap-2">
                    <span class="text-xs font-extrabold text-slate-700 dark:text-slate-200">🎵 ${hi ? 'कस्टम रिंगटोन (Ringtone)' : 'Custom Ringtone'}</span>
                    <span id="${esc(prefix)}-tone-badge" class="text-[11px] font-bold px-2 py-0.5 rounded-lg bg-indigo-100 dark:bg-indigo-950/70 text-indigo-700 dark:text-indigo-300 truncate max-w-[180px]">${esc(toneBadgeLabel(t))}</span>
                </div>
                <input type="hidden" id="${esc(prefix)}-tone-json" value="${esc(JSON.stringify(t))}">
                <div class="grid grid-cols-1 sm:grid-cols-2 gap-2">
                    <select id="${esc(prefix)}-tone-builtin" onchange="window.STRingtoneEngine.onBuiltinSelect('${esc(prefix)}', this.value)" class="w-full min-h-[42px] px-2.5 rounded-xl bg-white dark:bg-slate-900 border border-slate-300 dark:border-slate-700 text-xs font-bold text-slate-800 dark:text-slate-100">
                        ${opts}
                    </select>
                    <div class="grid grid-cols-2 gap-1.5">
                        <button type="button" onclick="window.STRingtoneEngine.previewFromPicker('${esc(prefix)}')" class="min-h-[42px] px-2.5 rounded-xl bg-indigo-600 hover:bg-indigo-700 text-white text-xs font-bold cursor-pointer">▶ ${hi ? 'सुनें' : 'Preview'}</button>
                        <button type="button" onclick="window.STRingtoneEngine.stop()" class="min-h-[42px] px-2.5 rounded-xl bg-slate-200 dark:bg-slate-700 hover:bg-slate-300 dark:hover:bg-slate-600 text-slate-800 dark:text-slate-100 text-xs font-bold cursor-pointer">⏹ ${hi ? 'रोकें' : 'Stop'}</button>
                    </div>
                </div>
                <div class="grid grid-cols-2 gap-2">
                    <button type="button" onclick="window.STRingtoneEngine.pickMp3ForPicker('${esc(prefix)}')" class="min-h-[42px] px-2.5 rounded-xl bg-white dark:bg-slate-900 hover:bg-indigo-50 dark:hover:bg-indigo-950/50 border border-indigo-300 dark:border-indigo-700 text-indigo-700 dark:text-indigo-300 text-xs font-extrabold cursor-pointer">
                        📂 ${hi ? 'अपना MP3 चुनें' : 'Pick Own MP3'}
                    </button>
                    <button type="button" onclick="window.STRingtoneEngine.pickPhoneForPicker('${esc(prefix)}')" class="min-h-[42px] px-2.5 rounded-xl bg-white dark:bg-slate-900 hover:bg-emerald-50 dark:hover:bg-emerald-950/50 border border-emerald-300 dark:border-emerald-700 text-emerald-700 dark:text-emerald-300 text-xs font-extrabold cursor-pointer">
                        📱 ${hi ? 'फोन रिंगटोन' : 'Phone Ringtone'}
                    </button>
                </div>
            </div>
        `;
    };

    const readToneFromPicker = (prefix) => {
        const el = document.getElementById(prefix + '-tone-json');
        if (!el || !el.value) return Object.assign({}, DEFAULT_TONE);
        try { return normalizeTone(JSON.parse(el.value)); } catch (_) { return Object.assign({}, DEFAULT_TONE); }
    };

    const writeToneToPicker = (prefix, toneObj) => {
        const t = normalizeTone(toneObj);
        const el = document.getElementById(prefix + '-tone-json');
        if (el) el.value = JSON.stringify(t);
        const badge = document.getElementById(prefix + '-tone-badge');
        if (badge) badge.textContent = toneBadgeLabel(t);
        const sel = document.getElementById(prefix + '-tone-builtin');
        if (sel && t.source === 'builtin') sel.value = t.id;
        // Fire optional hook if registered for auto-save (e.g. Clock Settings or ClassMate Timer)
        if (window.STRingtoneEngine._pickerChangeHooks && window.STRingtoneEngine._pickerChangeHooks[prefix]) {
            try { window.STRingtoneEngine._pickerChangeHooks[prefix](t); } catch (_) {}
        }
    };

    window.STRingtoneEngine = {
        BUILTIN_TONES,
        DEFAULT_TONE,
        normalizeTone,
        toneBadgeLabel,
        preview: previewTone,
        stop: stopAllAudioPreview,
        pickAudioFile,
        pickPhoneRingtone,
        renderTonePickerBlock,
        readToneFromPicker,
        writeToneToPicker,
        _pickerChangeHooks: {},
        registerChangeHook(prefix, fn) { this._pickerChangeHooks[prefix] = fn; },
        onBuiltinSelect(prefix, builtinId) {
            const b = BUILTIN_TONES.find(x => x.id === builtinId) || BUILTIN_TONES[0];
            writeToneToPicker(prefix, { source: 'builtin', id: b.id, name: b.label, uri: '' });
        },
        previewFromPicker(prefix) {
            previewTone(readToneFromPicker(prefix), false);
        },
        pickMp3ForPicker(prefix) {
            pickAudioFile((tone) => {
                if (tone) writeToneToPicker(prefix, tone);
            });
        },
        pickPhoneForPicker(prefix) {
            pickPhoneRingtone((tone) => {
                if (tone) writeToneToPicker(prefix, tone);
            });
        }
    };

    // =========================================================================
    // 2. DATA ACCESSORS (clockData + smartNotifications)
    // =========================================================================
    const ensureClockData = () => {
        window.data = window.data || {};
        if (!window.data.clockData || typeof window.data.clockData !== 'object') {
            let localSaved = null;
            try { localSaved = JSON.parse(localStorage.getItem('st_clock_data_v1') || 'null'); } catch (_) {}
            window.data.clockData = localSaved && typeof localSaved === 'object' ? localSaved : DEFAULT_CLOCK_DATA();
        }
        const cd = window.data.clockData;
        if (!Array.isArray(cd.alarms)) cd.alarms = [];
        if (!Array.isArray(cd.reminders)) cd.reminders = [];
        if (!Array.isArray(cd.timers)) cd.timers = [];
        if (!Array.isArray(cd.deletedIds)) cd.deletedIds = [];
        if (!cd.settings || typeof cd.settings !== 'object') cd.settings = DEFAULT_CLOCK_DATA().settings;
        cd.settings.defaultTone = normalizeTone(cd.settings.defaultTone);
        cd.settings.defaultReminderTone = cd.settings.defaultReminderTone
            ? normalizeTone(cd.settings.defaultReminderTone)
            : Object.assign({}, DEFAULT_REMINDER_TONE);
        if (!cd.settings.defaultSnoozeCount) cd.settings.defaultSnoozeCount = 3;
        // v2.19.3: Always prune any deleted/tombstoned IDs so stale local caches can never resurrect deleted alarms/reminders/timers
        try {
            const tombs = (window.data.tombstones && typeof window.data.tombstones === 'object') ? window.data.tombstones : {};
            const delSet = new Set(cd.deletedIds.map(String));
            Object.keys(tombs).forEach(tk => {
                if (tombs[tk] && tombs[tk].deleted === true) {
                    if (tk.startsWith('clock_deleted:')) delSet.add(tk.slice('clock_deleted:'.length));
                    else if (tk.startsWith('clk_')) delSet.add(tk);
                }
            });
            const keepAlive = (it) => {
                if (!it || !it.id) return false;
                const idStr = String(it.id);
                if (it.deleted === true) return false;
                const ts = Number(it.updatedAt || it.createdAt || 0);
                const tr = tombs['clock_deleted:' + idStr] || tombs[idStr];
                if (tr && tr.deleted === true) {
                    const dAt = Number(tr.deletedAt || 0);
                    if (dAt === 0 || dAt >= ts) return false;
                } else if (delSet.has(idStr) && !(tr && tr.deleted === false)) {
                    return false;
                }
                return true;
            };
            cd.alarms = cd.alarms.filter(keepAlive);
            cd.reminders = cd.reminders.filter(keepAlive);
            cd.timers = cd.timers.filter(keepAlive);
            cd.deletedIds = Array.from(delSet).slice(-400);
        } catch (_) {}
        return cd;
    };

    const persistClockLocal = () => {
        try {
            localStorage.setItem('st_clock_data_v1', JSON.stringify(ensureClockData()));
        } catch (_) {}
    };

    const ensureSmartNotifPrefs = () => {
        window.data = window.data || {};
        window.data.settings = window.data.settings || {};
        if (!window.data.settings.smartNotifications || typeof window.data.settings.smartNotifications !== 'object') {
            let localSaved = null;
            try { localSaved = JSON.parse(localStorage.getItem('st_smart_notif_v1') || 'null'); } catch (_) {}
            window.data.settings.smartNotifications = Object.assign(DEFAULT_SMART_NOTIF(), localSaved || {});
        }
        const sn = window.data.settings.smartNotifications;
        sn.categories = Object.assign(DEFAULT_SMART_NOTIF().categories, sn.categories || {});
        if (!sn.quietStart) sn.quietStart = '22:00';
        if (!sn.quietEnd) sn.quietEnd = '06:00';
        if (!sn.morningTime) sn.morningTime = '07:00';
        if (!sn.eveningTime) sn.eveningTime = '19:30';
        if (!sn.dailyCap || sn.dailyCap < 1) sn.dailyCap = 6;
        return sn;
    };

    const persistSmartNotifLocal = () => {
        try {
            localStorage.setItem('st_smart_notif_v1', JSON.stringify(ensureSmartNotifPrefs()));
        } catch (_) {}
    };

    function syncAllToAndroid() {
        persistClockLocal();
        persistSmartNotifLocal();
        try {
            if (hasAndroidBridge() && typeof window.AndroidAlarm.syncClockAndNotify === 'function') {
                const cmList = (window.data && window.data.classMate && Array.isArray(window.data.classMate.reminders))
                    ? window.data.classMate.reminders
                    : ((window.data && window.data.classmate && Array.isArray(window.data.classmate.reminders))
                        ? window.data.classmate.reminders
                        : []);
                const payload = {
                    clockData: ensureClockData(),
                    smartNotifications: ensureSmartNotifPrefs(),
                    classmateReminders: cmList
                };
                window.AndroidAlarm.syncClockAndNotify(JSON.stringify(payload));
            } else if (hasAndroidBridge() && typeof window.AndroidAlarm.reschedule === 'function') {
                window.AndroidAlarm.reschedule();
            }
        } catch (_) {}
    }

    // =========================================================================
    // 2B. v2.18.48 PC PWA DESKTOP NOTIFICATIONS & BILINGUAL DEEP-LINK ROUTER
    // =========================================================================
    window.__stSendDesktopNotifV248 = function (title, body, opts) {
        opts = opts || {};
        if (hasAndroidBridge()) return false; // Android APK uses native notification channels
        try {
            if (typeof Notification === 'undefined' || Notification.permission !== 'granted') return false;
            const tab = String(opts.tab || 'home');
            const subTab = String(opts.subTab || '');
            const itemId = String(opts.itemId || '');
            const tag = String(opts.tag || ('st_pwa_' + tab + '_' + Math.floor(Date.now() / 5000)));
            const silent = Boolean(opts.silent);
            const safeTitle = String(title || 'Study Tracker');
            const safeBody = String(body || '');

            // Prefer active Service Worker showNotification so clicking focuses/opens the PC PWA cleanly
            if (typeof navigator !== 'undefined' && navigator.serviceWorker && navigator.serviceWorker.controller) {
                try {
                    navigator.serviceWorker.controller.postMessage({
                        type: 'SHOW_NOTIFICATION',
                        title: safeTitle,
                        body: safeBody,
                        tag,
                        silent,
                        tab,
                        subTab,
                        itemId
                    });
                    return true;
                } catch (_) {}
            }
            const n = new Notification(safeTitle, {
                body: safeBody,
                icon: '/icon-192.png',
                badge: '/icon-192.png',
                tag,
                silent
            });
            n.onclick = function () {
                try { window.focus(); } catch (_) {}
                try {
                    if (typeof window.__stOpenDeepLinkV248 === 'function') {
                        window.__stOpenDeepLinkV248(tab, subTab, itemId);
                    }
                } catch (_) {}
                try { n.close(); } catch (_) {}
            };
            return true;
        } catch (_) {
            return false;
        }
    };

    window.__stOpenDeepLinkV248 = function (rawRoute, rawSubTab, rawItemId) {
        const route = String(rawRoute || 'home').trim().toLowerCase();
        const subTab = String(rawSubTab || '').trim().toLowerCase();
        const itemId = String(rawItemId || '').trim();
        const nav = (pageId) => {
            try {
                if (typeof window.navigateTo === 'function') window.navigateTo(pageId);
            } catch (_) {}
        };
        const clickFirstMatching = (selectors) => {
            for (let i = 0; i < selectors.length; i++) {
                try {
                    const el = document.querySelector(selectors[i]);
                    if (el) { el.click(); return true; }
                } catch (_) {}
            }
            return false;
        };

        if (route === 'clock' || route === 'alarm' || route === 'alarms' || route === 'timer' || route === 'stopwatch') {
            const targetSub = subTab || (['alarms', 'reminders', 'timer', 'stopwatch', 'settings'].includes(route) ? route : 'alarms');
            nav('clock');
            setTimeout(() => {
                try {
                    if (window.STClockEngine && typeof window.STClockEngine.setTab === 'function') {
                        window.STClockEngine.setTab(targetSub);
                    }
                } catch (_) {}
            }, 90);
            return true;
        }
        if (route === 'classmate' || route === 'classmate_reminders' || route === 'ai_classmate') {
            nav('classmate');
            return true;
        }
        if (route === 'selected_recruitments' || route === 'selected' || route === 'recruit') {
            nav('exams');
            setTimeout(() => {
                try {
                    if (typeof window.setCareerSectorV244 === 'function') window.setCareerSectorV244('govt');
                } catch (_) {}
                if (!clickFirstMatching([
                    '.exam-filter-btn[data-filter="selected_recruitments"]',
                    '[data-filter="selected_recruitments"]',
                    '[data-exam-tab="selected_recruitments"]',
                    '[data-tab="selected_recruitments"]',
                    '#tab-selected-recruitments',
                    '#exams-tab-selected-recruitments',
                    'button[onclick*="selected_recruitments"]'
                ])) {
                    try {
                        if (typeof window.switchExamsTab === 'function') window.switchExamsTab('selected_recruitments');
                    } catch (_) {}
                }
            }, 140);
            return true;
        }
        if (route === 'upcoming_recruitments' || route === 'recruitments' || route === 'upcoming_forms') {
            nav('exams');
            setTimeout(() => {
                if (!clickFirstMatching([
                    '.exam-filter-btn[data-filter="upcoming_forms"]',
                    '[data-filter="upcoming_forms"]',
                    '[data-exam-tab="upcoming_recruitments"]',
                    '[data-tab="upcoming_recruitments"]',
                    '#tab-upcoming-recruitments',
                    'button[onclick*="upcoming_recruitments"]'
                ])) {
                    try {
                        if (typeof window.switchExamsTab === 'function') window.switchExamsTab('upcoming_recruitments');
                    } catch (_) {}
                }
            }, 140);
            return true;
        }
        if (route === 'exams' || route === 'exam' || route === 'career') {
            nav('exams');
            return true;
        }
        if (route === 'other' || route === 'other_tasks' || route === 'othertasks') {
            nav('home');
            setTimeout(() => {
                clickFirstMatching([
                    '#home-other-tasks-card',
                    '[data-home-tab="other"]',
                    'button[onclick*="other-tasks"]'
                ]);
                const el = document.getElementById('other-tasks-list') || document.getElementById('dashboard-other-tasks-container') || document.getElementById('other-tasks-card');
                if (el && typeof el.scrollIntoView === 'function') el.scrollIntoView({ behavior: 'smooth', block: 'center' });
            }, 160);
            return true;
        }
        if (route === 'progress' || route === 'analytics') {
            nav('settings');
            setTimeout(() => {
                try {
                    if (typeof window.openSettingsSubpageV219 === 'function') window.openSettingsSubpageV219('analytics');
                } catch (_) {}
            }, 140);
            return true;
        }
        if (route === 'notes' || route === 'notices') {
            nav('notices');
            return true;
        }
        if (route === 'mcp' || route === 'ai') {
            nav('mcp');
            return true;
        }
        if (route === 'subjects' || route === 'syllabus') {
            nav('subjects');
            return true;
        }
        if (route === 'settings') {
            nav('settings');
            if (subTab) {
                setTimeout(() => {
                    try {
                        if (typeof window.openSettingsSubpageV219 === 'function') window.openSettingsSubpageV219(subTab);
                    } catch (_) {}
                }, 140);
            }
            return true;
        }
        // Default: home / day / today / todaytask
        nav('home');
        if (itemId) {
            setTimeout(() => {
                try {
                    const target = document.querySelector(`[data-task-id="${itemId}"], [data-id="${itemId}"]`);
                    if (target && typeof target.scrollIntoView === 'function') target.scrollIntoView({ behavior: 'smooth', block: 'center' });
                } catch (_) {}
            }, 220);
        }
        return true;
    };

    // =========================================================================
    // 3. OFFICIAL CLOCK TAB (Alarms, Reminders, Stopwatch, Settings)
    // =========================================================================
    const DAY_LABELS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
    let clockSubTab = 'alarms';
    let clockLiveInterval = null;
    let swRunning = false;
    let swStartEpoch = 0;
    let swElapsedMs = 0;
    let swLaps = [];
    let swRafId = 0;
    let clockTickInterval = null;
    let activeRingingItem = null;
    let clockModalNeedsRerenderOnClose = false;
    const firedMinuteKeys = new Set();
    const firedPreAlarmKeys = new Set();

    const formatStopwatch = (ms) => {
        const totalCs = Math.floor(Math.max(0, ms) / 10);
        const cs = totalCs % 100;
        const totalSec = Math.floor(totalCs / 100);
        const sec = totalSec % 60;
        const totalMin = Math.floor(totalSec / 60);
        const min = totalMin % 60;
        const hr = Math.floor(totalMin / 60);
        if (hr > 0) {
            return `${String(hr).padStart(2, '0')}:${String(min).padStart(2, '0')}:${String(sec).padStart(2, '0')}.${String(cs).padStart(2, '0')}`;
        }
        return `${String(min).padStart(2, '0')}:${String(sec).padStart(2, '0')}.${String(cs).padStart(2, '0')}`;
    };

    const computeNextTriggerMs = (item, isReminder) => {
        if (!item || !item.enabled) return null;
        const now = new Date();
        const [hh, mm] = String(item.time || '07:00').split(':').map(n => parseInt(n, 10));
        if (isNaN(hh) || isNaN(mm)) return null;

        const skippedSet = new Set(Array.isArray(item.skippedDates) ? item.skippedDates.map(String) : []);
        const toLocalIso = (dtObj) => `${dtObj.getFullYear()}-${String(dtObj.getMonth() + 1).padStart(2, '0')}-${String(dtObj.getDate()).padStart(2, '0')}`;
        const matchesCycleOrWeek = (dtObj) => {
            if (window.stRoutineCycleV219 && typeof window.stRoutineCycleV219.matchesRepeatSchedule === 'function') {
                return window.stRoutineCycleV219.matchesRepeatSchedule(item, dtObj);
            }
            const daysArr = Array.isArray(item.days) && item.days.length > 0 ? item.days : null;
            return !daysArr || daysArr.includes(dtObj.getDay());
        };
        const isCycle14 = item.repeatMode === 'cycle14' && Array.isArray(item.cycleDays) && item.cycleDays.length > 0;
        if (isReminder) {
            if (isCycle14 || (item.repeat === 'custom' && Array.isArray(item.days) && item.days.length > 0)) {
                for (let add = 0; add <= 28; add++) {
                    const cand = new Date(now.getFullYear(), now.getMonth(), now.getDate() + add, hh, mm, 0, 0);
                    if (cand.getTime() <= now.getTime()) continue;
                    if (skippedSet.has(toLocalIso(cand))) continue;
                    if (matchesCycleOrWeek(cand)) return cand.getTime();
                }
                return null;
            }
            if (item.date) {
                const p = String(item.date).split('-').map(Number);
                if (p.length === 3 && p[0] > 2000) {
                    const dt = new Date(p[0], p[1] - 1, p[2], hh, mm, 0, 0);
                    if (dt.getTime() > now.getTime() && !skippedSet.has(toLocalIso(dt))) return dt.getTime();
                    if (item.repeat === 'daily') {
                        const nxt = new Date(now.getFullYear(), now.getMonth(), now.getDate(), hh, mm, 0, 0);
                        while (nxt.getTime() <= now.getTime() || skippedSet.has(toLocalIso(nxt))) nxt.setDate(nxt.getDate() + 1);
                        return nxt.getTime();
                    }
                    if (item.repeat === 'weekly') {
                        while (dt.getTime() <= now.getTime() || skippedSet.has(toLocalIso(dt))) dt.setDate(dt.getDate() + 7);
                        return dt.getTime();
                    }
                    if (item.repeat === 'monthly') {
                        while (dt.getTime() <= now.getTime() || skippedSet.has(toLocalIso(dt))) dt.setMonth(dt.getMonth() + 1);
                        return dt.getTime();
                    }
                    return null;
                }
            }
        }

        if (!isReminder && item.date && /^\d{4}-\d{2}-\d{2}$/.test(String(item.date).trim())) {
            const dp = String(item.date).trim().split('-').map(Number);
            const datedDt = new Date(dp[0], dp[1] - 1, dp[2], hh, mm, 0, 0);
            const hasRepeat = isCycle14 || (Array.isArray(item.days) && item.days.length > 0);
            if (!hasRepeat) {
                if (datedDt.getTime() > now.getTime() && !skippedSet.has(toLocalIso(datedDt))) {
                    return datedDt.getTime();
                }
                return null;
            }
            // Repeating alarm with explicit start date: start searching from max(today, startDate)
            if (datedDt.getTime() > now.getTime()) {
                const horizonStart = Math.max(0, Math.floor((new Date(dp[0], dp[1] - 1, dp[2]).getTime() - new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime()) / 86400000));
                const endHorizon = horizonStart + (isCycle14 ? 28 : 14);
                for (let add = horizonStart; add <= endHorizon; add++) {
                    const cand = new Date(now.getFullYear(), now.getMonth(), now.getDate() + add, hh, mm, 0, 0);
                    if (cand.getTime() <= now.getTime()) continue;
                    if (skippedSet.has(toLocalIso(cand))) continue;
                    if (matchesCycleOrWeek(cand)) return cand.getTime();
                }
                return null;
            }
        }

        const horizon = isCycle14 ? 28 : 14;
        for (let add = 0; add <= horizon; add++) {
            const cand = new Date(now.getFullYear(), now.getMonth(), now.getDate() + add, hh, mm, 0, 0);
            if (cand.getTime() <= now.getTime()) continue;
            if (skippedSet.has(toLocalIso(cand))) continue;
            if (matchesCycleOrWeek(cand)) return cand.getTime();
        }
        return null;
    };

    const getNextUpcomingClockSummary = () => {
        const cd = ensureClockData();
        let best = null;
        cd.alarms.forEach(a => {
            const ts = computeNextTriggerMs(a, false);
            if (ts && (!best || ts < best.ts)) best = { ts, kind: 'alarm', item: a };
        });
        cd.reminders.forEach(r => {
            const ts = computeNextTriggerMs(r, true);
            if (ts && (!best || ts < best.ts)) best = { ts, kind: 'reminder', item: r };
        });
        return best;
    };

    const formatCountdownShort = (targetMs) => {
        const diffMin = Math.max(1, Math.round((targetMs - Date.now()) / 60000));
        const d = Math.floor(diffMin / 1440);
        const h = Math.floor((diffMin % 1440) / 60);
        const m = diffMin % 60;
        if (d > 0) return `${d}d ${h}h`;
        if (h > 0) return `${h}h ${m}m`;
        return `${m}m`;
    };

    const repeatDaysText = (days) => {
        const hi = isHindi();
        if (!Array.isArray(days) || days.length === 0) return hi ? 'एक बार (Once)' : 'Once';
        if (days.length === 7) return hi ? 'रोज़ (Daily)' : 'Daily';
        if (days.length === 5 && [1, 2, 3, 4, 5].every(x => days.includes(x))) return hi ? 'सोम–शुक्र (Weekdays)' : 'Weekdays';
        return days.slice().sort((a, b) => a - b).map(i => DAY_LABELS[i] || '').join(', ');
    };

    const updateLiveHeroClock = () => {
        const timeEl = document.getElementById('st-clock-live-time');
        const dateEl = document.getElementById('st-clock-live-date');
        if (!timeEl) return;
        const cd = ensureClockData();
        const now = new Date();
        const hh = now.getHours();
        const mm = String(now.getMinutes()).padStart(2, '0');
        const ss = String(now.getSeconds()).padStart(2, '0');
        if (cd.settings.format24h) {
            timeEl.textContent = `${String(hh).padStart(2, '0')}:${mm}:${ss}`;
        } else {
            const h12 = hh % 12 || 12;
            const ap = hh >= 12 ? 'PM' : 'AM';
            timeEl.textContent = `${String(h12).padStart(2, '0')}:${mm}:${ss} ${ap}`;
        }
        if (dateEl) {
            dateEl.textContent = now.toLocaleDateString(isHindi() ? 'hi-IN' : 'en-IN', {
                weekday: 'long', day: 'numeric', month: 'long', year: 'numeric'
            });
        }
    };

    // v2.19.2: Shared long-press multi-select state for Alarms, Reminders & Timers (Screenshot 2: [-] | N selected | ✕ + bottom Delete bar)
    const clockMS = { active: false, kind: 'alarms', selected: new Set(), pressTimer: null, startX: 0, startY: 0, moved: false, suppressClickUntil: 0 };
    const clearClockPressTimer = () => {
        if (clockMS.pressTimer) { clearTimeout(clockMS.pressTimer); clockMS.pressTimer = null; }
    };
    const bindClockLongPress = (containerId, kind) => {
        setTimeout(() => {
            const el = document.getElementById(containerId);
            if (!el || el.dataset.stLpBound === '1') return;
            el.dataset.stLpBound = '1';
            el.addEventListener('pointerdown', (ev) => {
                if (ev.target && ev.target.closest && ev.target.closest('label,input,button')) return;
                const card = ev.target && ev.target.closest ? ev.target.closest('[data-st-ms-id]') : null;
                if (!card) return;
                const id = card.getAttribute('data-st-ms-id');
                if (!id || clockMS.active) return;
                clockMS.startX = ev.clientX || 0;
                clockMS.startY = ev.clientY || 0;
                clockMS.moved = false;
                clearClockPressTimer();
                clockMS.pressTimer = setTimeout(() => {
                    clockMS.pressTimer = null;
                    if (clockMS.moved) return;
                    try { if (navigator.vibrate) navigator.vibrate(25); } catch (_) {}
                    clockMS.active = true;
                    clockMS.suppressClickUntil = Date.now() + 550;
                    clockMS.kind = kind;
                    clockMS.selected.clear();
                    clockMS.selected.add(String(id));
                    renderClockPage();
                }, 450);
            }, { passive: true });
            el.addEventListener('pointermove', (ev) => {
                if (!clockMS.pressTimer) return;
                if (Math.hypot((ev.clientX || 0) - clockMS.startX, (ev.clientY || 0) - clockMS.startY) > 10) {
                    clockMS.moved = true;
                    clearClockPressTimer();
                }
            }, { passive: true });
            el.addEventListener('pointerup', clearClockPressTimer, { passive: true });
            el.addEventListener('pointercancel', clearClockPressTimer, { passive: true });
            el.addEventListener('contextmenu', (ev) => {
                if (ev.target && ev.target.closest && ev.target.closest('[data-st-ms-id]')) ev.preventDefault();
            });
        }, 0);
    };
    const getActiveClockVisibleIds = () => {
        const cd = ensureClockData();
        if (clockMS.kind === 'timers') return (cd.timers || []).filter(t => t && !t.deleted).map(x => String(x.id));
        if (clockMS.kind === 'reminders') return (cd.reminders || []).map(x => String(x.id));
        return (cd.alarms || []).map(x => String(x.id));
    };
    const renderMultiSelectTopBar = () => '';
    const syncMultiSelectBottomBar = (hi) => {
        // v2.19.3: Remove old buried bottom bar; render high-z FIXED TOP bar ONLY when selecting on #page-clock!
        const oldBot = document.getElementById('st-clock-multiselect-bottom-bar');
        if (oldBot) oldBot.remove();
        let topBar = document.getElementById('st-clock-multiselect-top-bar');
        const clockPageEl = document.getElementById('page-clock');
        const onClockNow = !clockPageEl || clockPageEl.classList.contains('active');
        if (!clockMS.active || !onClockNow) {
            if (topBar) topBar.remove();
            return;
        }
        const visibleIds = getActiveClockVisibleIds();
        const allSel = visibleIds.length > 0 && visibleIds.every(id => clockMS.selected.has(String(id)));
        const disabled = clockMS.selected.size === 0;
        if (!topBar) {
            topBar = document.createElement('div');
            topBar.id = 'st-clock-multiselect-top-bar';
            topBar.className = 'st-oneui-select-topbar';
            document.body.appendChild(topBar);
        }
        topBar.innerHTML = `
            <div class="st-oneui-select-topbar-inner">
                <div class="flex items-center gap-2.5 min-w-0">
                    <button type="button" onclick="window.STClockEngine.toggleSelectAll()" aria-label="Select all" class="w-9 h-9 rounded-xl bg-indigo-200 dark:bg-indigo-300 text-slate-900 font-black text-xl flex items-center justify-center cursor-pointer shrink-0 active:scale-95 transition">${allSel ? '−' : '☐'}</button>
                    <span class="text-sm sm:text-base font-extrabold text-slate-900 dark:text-white tracking-tight truncate">${clockMS.selected.size} ${hi ? 'चयनित' : 'selected'}</span>
                </div>
                <div class="flex items-center gap-2 shrink-0">
                    <button type="button" onclick="window.STClockEngine.confirmDeleteSelected()" ${disabled ? 'disabled' : ''} class="st-oneui-select-delete-btn">
                        <svg class="w-4 h-4 shrink-0" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><polyline points="3 6 5 6 21 6"/><path d="M19 6l-1 14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2L5 6"/><path d="M10 11v6"/><path d="M14 11v6"/><path d="M9 6V4a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2"/></svg>
                        <span>${hi ? 'डिलीट' : 'Delete'}</span>
                    </button>
                    <button type="button" onclick="window.STClockEngine.exitMultiSelect()" aria-label="Cancel selection" class="w-9 h-9 rounded-full hover:bg-slate-200/70 dark:hover:bg-slate-800 text-slate-700 dark:text-slate-200 text-lg font-bold flex items-center justify-center cursor-pointer shrink-0">✕</button>
                </div>
            </div>
        `;
    };

    const renderAlarmsTab = (cd, hi) => {
        const list = cd.alarms || [];
        const isSel = clockMS.active && clockMS.kind === 'alarms';
        if (isSel) {
            const idsNow = new Set(list.map(x => String(x.id)));
            Array.from(clockMS.selected).forEach(s => { if (!idsNow.has(s)) clockMS.selected.delete(s); });
        }
        const cards = list.length === 0
            ? `<div class="p-8 text-center rounded-[22px] bg-slate-50 dark:bg-slate-800/50 border border-dashed border-slate-300 dark:border-slate-700 space-y-2">
                    <div class="text-3xl">⏰</div>
                    <p class="font-extrabold text-sm text-slate-800 dark:text-slate-100">${hi ? 'अभी कोई अलार्म नहीं लगा है' : 'No alarms set yet'}</p>
                    <p class="text-xs text-slate-500 dark:text-slate-400">${hi ? 'पढ़ाई, रिवीजन या सुबह उठने के लिए कस्टम रिंगटोन वाला अलार्म जोड़ें।' : 'Add an alarm with custom MP3 or phone ringtone for study and wake-up.'}</p>
               </div>`
            : list.map(a => {
                const aid = String(a.id);
                const checked = isSel && clockMS.selected.has(aid);
                const repBadge = (window.stRoutineCycleV219 && (a.repeatMode === 'cycle14' || (Array.isArray(a.days) && a.days.length > 0)))
                    ? window.stRoutineCycleV219.formatRepeatBadge(a, hi)
                    : repeatDaysText(a.days);
                const todayIsoA = getTodayISO();
                const activeSkipsA = Array.isArray(a.skippedDates) ? a.skippedDates.filter(d => String(d) >= todayIsoA) : [];
                const timeFmt = formatClockTime(a.time, cd.settings.format24h);
                const tMatch = String(timeFmt).match(/^(\d{1,2}:\d{2})\s*(AM|PM)?$/i);
                const mainTime = tMatch ? tMatch[1] : timeFmt;
                const ampmTxt = tMatch && tMatch[2] ? tMatch[2].toUpperCase() : '';
                const subLine = [a.label || (hi ? 'अलार्म' : 'Alarm'), repBadge].filter(Boolean).join(', ');
                return `
                <div data-st-ms-id="${esc(aid)}" class="st-clock-oneui-card px-4 py-4 sm:px-5 transition select-none flex items-center justify-between gap-3 ${a.enabled ? '' : 'opacity-60'} ${checked ? 'ring-2 ring-indigo-400 dark:ring-indigo-300' : ''}">
                    ${isSel ? `
                        <button type="button" onclick="event.stopPropagation(); window.STClockEngine.toggleSelectItem('${esc(aid)}')" aria-label="Select alarm" class="w-6 h-6 rounded-md border-2 shrink-0 flex items-center justify-center cursor-pointer transition ${checked ? 'bg-indigo-300 border-indigo-300 text-slate-950 font-black' : 'border-slate-400 dark:border-slate-500 bg-transparent'}">
                            ${checked ? '✓' : ''}
                        </button>
                    ` : ''}
                    <div class="min-w-0 flex-1 cursor-pointer" onclick="${isSel ? `window.STClockEngine.toggleSelectItem('${esc(aid)}')` : `window.STClockEngine.openAlarmModal('${esc(aid)}')`}">
                        <div class="flex items-baseline gap-1.5">
                            <span class="text-[30px] sm:text-4xl font-bold tracking-tight tabular-nums leading-none text-slate-900 dark:text-white">${esc(mainTime)}</span>
                            ${ampmTxt ? `<span class="text-xs sm:text-sm font-bold text-slate-600 dark:text-slate-300 uppercase">${esc(ampmTxt)}</span>` : ''}
                        </div>
                        <div class="mt-1 text-[12px] sm:text-[13px] font-medium text-slate-600 dark:text-slate-400 truncate">${esc(subLine)}</div>
                        ${activeSkipsA.length > 0 && !isSel ? `<button type="button" onclick="event.stopPropagation(); window.STClockEngine.undoSkipAlarm('${esc(aid)}')" class="mt-1 text-[11px] font-bold text-amber-700 dark:text-amber-300 underline underline-offset-2 cursor-pointer">⏭️ ${hi ? 'स्किप: ' + activeSkipsA[0] + ' (Undo)' : 'Skipped ' + activeSkipsA[0] + ' (Undo)'}</button>` : ''}
                    </div>
                    ${isSel ? '' : `
                        <label class="relative inline-flex items-center cursor-pointer min-h-[44px] px-0.5 shrink-0" onclick="event.stopPropagation()">
                            <input type="checkbox" ${a.enabled ? 'checked' : ''} onchange="window.STClockEngine.toggleAlarm('${esc(aid)}', this.checked, this)" class="sr-only peer" aria-label="Toggle alarm">
                            <div class="w-12 h-7 bg-slate-300 dark:bg-slate-700 rounded-full peer peer-checked:bg-indigo-500 after:content-[''] after:absolute after:top-[11px] after:left-[5px] after:bg-white after:rounded-full after:h-[22px] after:w-[22px] after:shadow-sm after:transition-all peer-checked:after:translate-x-5"></div>
                        </label>
                    `}
                </div>`;
            }).join('');

        bindClockLongPress('st-clock-alarms-list', 'alarms');
        return `
            ${isSel ? renderMultiSelectTopBar(hi, list.map(x => x.id)) : `
                <div class="flex items-center justify-between gap-2 mb-3 px-0.5">
                    <h3 class="font-extrabold text-sm sm:text-base text-slate-800 dark:text-slate-100">${hi ? 'अलार्म (Alarms)' : 'Alarms'} <span class="text-xs font-bold text-slate-400 tabular-nums">(${list.length})</span></h3>
                    <div class="flex items-center gap-1.5 relative">
                        <button type="button" onclick="window.STClockEngine.openAlarmModal()" class="min-h-[40px] px-3.5 rounded-full bg-indigo-600 hover:bg-indigo-700 text-white text-xs font-extrabold shadow-sm cursor-pointer active:scale-95 transition">
                            + ${hi ? 'नया अलार्म' : 'Add'}
                        </button>
                        <button type="button" onclick="window.STClockEngine.toggleOverflowMenu('alarms', event)" aria-label="Alarm menu" class="min-h-[40px] min-w-[40px] rounded-full hover:bg-slate-200/70 dark:hover:bg-slate-800 text-slate-700 dark:text-slate-200 font-black text-lg leading-none cursor-pointer flex items-center justify-center">⋮</button>
                        <div id="st-clock-menu-alarms" class="hidden absolute right-0 top-11 z-40 w-48 rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 shadow-xl py-1.5 text-xs font-bold">
                            ${list.length > 0 ? `<button type="button" onclick="window.STClockEngine.closeMenus(); window.STClockEngine.enterMultiSelect('alarms')" class="w-full text-left px-4 py-2.5 hover:bg-slate-100 dark:hover:bg-slate-800 text-slate-700 dark:text-slate-200 cursor-pointer">☑️ ${hi ? 'चुनें / डिलीट करें' : 'Select / Delete'}</button>` : ''}
                            <button type="button" onclick="window.STClockEngine.closeMenus(); window.STClockEngine.openAlarmModal('${esc(list[0]?.id || '')}')" class="w-full text-left px-4 py-2.5 hover:bg-slate-100 dark:hover:bg-slate-800 text-slate-700 dark:text-slate-200 cursor-pointer">${list.length > 0 ? (hi ? '✏️ अलार्म एडिट करें' : 'Edit alarm') : (hi ? '+ नया अलार्म जोड़ें' : '+ Add alarm')}</button>
                            <button type="button" onclick="window.STClockEngine.closeMenus(); window.STClockEngine.setTab('settings')" class="w-full text-left px-4 py-2.5 hover:bg-slate-100 dark:hover:bg-slate-800 text-slate-700 dark:text-slate-200 cursor-pointer">${hi ? '⚙️ सेटिंग्स' : 'Settings'}</button>
                        </div>
                    </div>
                </div>
            `}
            <div id="st-clock-alarms-list" class="space-y-2.5 pb-20">${cards}</div>
            ${isSel ? '' : `<button type="button" onclick="window.STClockEngine.openAlarmModal()" aria-label="Add Alarm" class="fixed right-5 bottom-[78px] md:bottom-7 z-[45] w-14 h-14 rounded-full bg-indigo-600 hover:bg-indigo-700 text-white text-3xl font-light shadow-lg shadow-indigo-500/30 flex items-center justify-center cursor-pointer active:scale-95 transition">+</button>`}
        `;
    };

    const renderRemindersTab = (cd, hi) => {
        const list = cd.reminders || [];
        const isSel = clockMS.active && clockMS.kind === 'reminders';
        if (isSel) {
            const idsNow = new Set(list.map(x => String(x.id)));
            Array.from(clockMS.selected).forEach(s => { if (!idsNow.has(s)) clockMS.selected.delete(s); });
        }
        const prioDot = {
            urgent: 'bg-rose-500',
            important: 'bg-amber-500',
            normal: 'bg-sky-500'
        };
        const todayIsoR = getTodayISO();
        const cards = list.length === 0
            ? `<div class="st-clock-oneui-card p-8 text-center border-dashed space-y-2">
                    <div class="text-3xl">🔔</div>
                    <p class="font-extrabold text-sm text-slate-800 dark:text-slate-100">${hi ? 'कोई रिमाइंडर सेव नहीं है' : 'No clock reminders yet'}</p>
                    <p class="text-xs text-slate-500 dark:text-slate-400">${hi ? 'एक बार बजने वाला या दोहराने वाला रिमाइंडर जोड़ें — ग्लोबल या अपनी कस्टम टोन के साथ।' : 'Add a single-ring or repeating reminder with global or custom tone.'}</p>
               </div>`
            : list.map(r => {
                const rid = String(r.id);
                const checked = isSel && clockMS.selected.has(rid);
                const remRepLabel = (r.repeatMode === 'cycle14' && window.stRoutineCycleV219)
                    ? window.stRoutineCycleV219.formatRepeatBadge(r, hi)
                    : (r.repeat === 'custom' && window.stRoutineCycleV219 ? window.stRoutineCycleV219.formatRepeatBadge(r, hi) : (r.repeat === 'once' || !r.repeat ? (hi ? 'एक बार' : 'Once') : r.repeat));
                const activeSkipsR = Array.isArray(r.skippedDates) ? r.skippedDates.filter(d => String(d) >= todayIsoR) : [];
                const effectiveTone = r.toneMode === 'global' ? cd.settings.defaultReminderTone : (r.tone || cd.settings.defaultReminderTone);
                return `
                <div data-st-ms-id="${esc(rid)}" class="st-clock-oneui-card p-4 sm:px-5 transition select-none ${r.enabled ? 'ring-1 ring-emerald-200/80 dark:ring-emerald-800/70' : 'opacity-70'} ${checked ? 'ring-2 ring-indigo-400 dark:ring-indigo-300' : ''} flex items-center justify-between gap-3">
                    ${isSel ? `
                        <button type="button" onclick="event.stopPropagation(); window.STClockEngine.toggleSelectItem('${esc(rid)}')" aria-label="Select reminder" class="w-6 h-6 rounded-md border-2 shrink-0 flex items-center justify-center cursor-pointer transition ${checked ? 'bg-indigo-300 border-indigo-300 text-slate-950 font-black' : 'border-slate-400 dark:border-slate-500 bg-transparent'}">
                            ${checked ? '✓' : ''}
                        </button>
                    ` : ''}
                    <div class="min-w-0 flex-1 space-y-1 cursor-pointer" onclick="${isSel ? `window.STClockEngine.toggleSelectItem('${esc(rid)}')` : `window.STClockEngine.openReminderModal('${esc(rid)}')`}">
                        <div class="flex items-center gap-2 min-w-0">
                            <span class="w-2 h-2 rounded-full shrink-0 ${prioDot[r.priority] || prioDot.normal}"></span>
                            <span class="font-extrabold text-sm sm:text-[15px] text-slate-900 dark:text-white truncate">${esc(r.title || 'Reminder')}</span>
                        </div>
                        <div class="text-xs font-bold text-indigo-600 dark:text-indigo-400 tabular-nums">
                            ${esc(r.date || todayIsoR)} • ${esc(formatClockTime(r.time, cd.settings.format24h))} • ${esc(remRepLabel)}
                        </div>
                        ${r.notes ? `<p class="text-xs text-slate-600 dark:text-slate-400 truncate">${esc(r.notes)}</p>` : ''}
                        <div class="text-[11px] font-medium text-slate-500 dark:text-slate-400 truncate">♪ ${esc(r.toneMode === 'global' ? (hi ? 'ग्लोबल रिमाइंडर टोन' : 'Global reminder tone') : toneBadgeLabel(effectiveTone))}</div>
                        ${activeSkipsR.length > 0 && !isSel ? `<button type="button" onclick="event.stopPropagation(); window.STClockEngine.undoSkipReminder('${esc(rid)}')" class="text-[11px] font-bold text-amber-700 dark:text-amber-300 underline underline-offset-2 cursor-pointer">⏭️ ${hi ? 'स्किप: ' + activeSkipsR[0] + ' (Undo)' : 'Skipped ' + activeSkipsR[0] + ' (Undo)'}</button>` : ''}
                    </div>
                    ${isSel ? '' : `
                        <div class="flex items-center gap-2 shrink-0">
                            <button type="button" onclick="window.STClockEngine.deleteReminder('${esc(rid)}')" aria-label="Delete reminder" class="min-h-[44px] min-w-[38px] px-1.5 rounded-xl text-slate-400 hover:text-rose-600 hover:bg-rose-50 dark:hover:bg-rose-950/40 text-sm cursor-pointer transition">🗑️</button>
                            <label class="relative inline-flex items-center cursor-pointer min-h-[44px] px-0.5">
                                <input type="checkbox" ${r.enabled ? 'checked' : ''} onchange="window.STClockEngine.toggleReminder('${esc(rid)}', this.checked)" class="sr-only peer" aria-label="Toggle reminder">
                                <div class="w-12 h-7 bg-slate-300 dark:bg-slate-700 rounded-full peer peer-checked:bg-emerald-600 after:content-[''] after:absolute after:top-[11px] after:left-[5px] after:bg-white after:rounded-full after:h-[22px] after:w-[22px] after:shadow-sm after:transition-all peer-checked:after:translate-x-5"></div>
                            </label>
                        </div>
                    `}
                </div>`;
            }).join('');

        bindClockLongPress('st-clock-reminders-list', 'reminders');
        return `
            <div class="flex items-center justify-between gap-2 mb-3 px-0.5">
                <h3 class="font-extrabold text-sm sm:text-base text-slate-800 dark:text-slate-100">${hi ? 'रिमाइंडर्स (Reminders)' : 'Reminders'} <span class="text-xs font-bold text-slate-400 tabular-nums">(${list.length})</span></h3>
                <div class="flex items-center gap-1.5 relative">
                    <button type="button" onclick="window.STClockEngine.openReminderModal()" class="min-h-[40px] px-3.5 rounded-full bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-extrabold shadow-sm cursor-pointer active:scale-95 transition">
                        + ${hi ? 'नया रिमाइंडर' : 'Add'}
                    </button>
                    <button type="button" onclick="window.STClockEngine.toggleOverflowMenu('reminders', event)" aria-label="Reminders menu" class="min-h-[40px] min-w-[40px] rounded-full hover:bg-slate-200/70 dark:hover:bg-slate-800 text-slate-700 dark:text-slate-200 font-black text-lg leading-none cursor-pointer flex items-center justify-center">⋮</button>
                    <div id="st-clock-menu-reminders" class="hidden absolute right-0 top-11 z-40 w-48 rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 shadow-xl py-1.5 text-xs font-bold">
                        ${list.length > 0 ? `<button type="button" onclick="window.STClockEngine.closeMenus(); window.STClockEngine.enterMultiSelect('reminders')" class="w-full text-left px-4 py-2.5 hover:bg-slate-100 dark:hover:bg-slate-800 text-slate-700 dark:text-slate-200 cursor-pointer">☑️ ${hi ? 'चुनें / डिलीट करें' : 'Select / Delete'}</button>` : ''}
                        <button type="button" onclick="window.STClockEngine.closeMenus(); window.STClockEngine.setTab('settings')" class="w-full text-left px-4 py-2.5 hover:bg-slate-100 dark:hover:bg-slate-800 text-slate-700 dark:text-slate-200 cursor-pointer">${hi ? '⚙️ सेटिंग्स' : 'Settings'}</button>
                    </div>
                </div>
            </div>
            <div id="st-clock-reminders-list" class="space-y-2.5 pb-16">${cards}</div>
            ${isSel ? '' : `<button type="button" onclick="window.STClockEngine.openReminderModal()" aria-label="Add Reminder" class="fixed right-5 bottom-[78px] md:bottom-7 z-[45] w-14 h-14 rounded-full bg-emerald-600 hover:bg-emerald-700 text-white text-3xl font-light shadow-lg shadow-emerald-500/30 flex items-center justify-center cursor-pointer active:scale-95 transition">+</button>`}
        `;
    };

    const getStopwatchCurrentMs = () => swRunning ? (swElapsedMs + (Date.now() - swStartEpoch)) : swElapsedMs;

    const renderStopwatchTab = (hi) => {
        const curMs = getStopwatchCurrentMs();
        let fastestIdx = -1;
        let slowestIdx = -1;
        if (swLaps.length >= 2) {
            let minV = Infinity, maxV = -1;
            swLaps.forEach((l, idx) => {
                if (l.lapMs < minV) { minV = l.lapMs; fastestIdx = idx; }
                if (l.lapMs > maxV) { maxV = l.lapMs; slowestIdx = idx; }
            });
        }
        const lapsHtml = swLaps.length === 0
            ? `<p class="text-xs text-center text-slate-500 dark:text-slate-400 py-5">${hi ? 'लैप रिकॉर्ड करने के लिए स्टॉपवॉच शुरू करें और "Lap" दबाएं।' : 'Start the stopwatch and tap "Lap" to record split times.'}</p>`
            : `<div class="divide-y divide-slate-100 dark:divide-slate-800 max-h-72 overflow-y-auto">
                ${swLaps.map((l, idx) => `
                    <div class="flex items-center justify-between py-2.5 px-3 text-xs sm:text-sm tabular-nums">
                        <span class="font-extrabold text-slate-700 dark:text-slate-200">
                            Lap #${l.num}
                            ${idx === fastestIdx ? `<span class="ml-1.5 text-[10px] px-1.5 py-0.5 rounded bg-emerald-100 dark:bg-emerald-950/70 text-emerald-700 dark:text-emerald-300 font-bold">Fastest</span>` : ''}
                            ${idx === slowestIdx ? `<span class="ml-1.5 text-[10px] px-1.5 py-0.5 rounded bg-rose-100 dark:bg-rose-950/70 text-rose-700 dark:text-rose-300 font-bold">Slowest</span>` : ''}
                        </span>
                        <span class="font-bold text-indigo-600 dark:text-indigo-400">+${formatStopwatch(l.lapMs)}</span>
                        <span class="font-semibold text-slate-600 dark:text-slate-300">${formatStopwatch(l.totalMs)}</span>
                    </div>
                `).join('')}
               </div>`;

        return `
            <div class="max-w-xl mx-auto st-clock-oneui-card p-5 sm:p-6 text-center space-y-5 relative">
                <div class="flex items-center justify-between">
                    <span class="w-10"></span>
                    <div class="text-xs font-extrabold uppercase tracking-widest text-indigo-600 dark:text-indigo-400">${hi ? 'स्टॉपवॉच (Stopwatch)' : 'Stopwatch'}</div>
                    <div class="relative">
                        <button type="button" onclick="window.STClockEngine.toggleOverflowMenu('stopwatch', event)" aria-label="Stopwatch menu" class="min-h-[40px] min-w-[40px] rounded-full hover:bg-slate-200/70 dark:hover:bg-slate-800 text-slate-700 dark:text-slate-200 font-black text-lg leading-none cursor-pointer flex items-center justify-center">⋮</button>
                        <div id="st-clock-menu-stopwatch" class="hidden absolute right-0 top-11 z-40 w-40 rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 shadow-xl py-1.5 text-xs font-bold text-left">
                            <button type="button" onclick="window.STClockEngine.closeMenus(); window.STClockEngine.setTab('settings')" class="w-full text-left px-4 py-2.5 hover:bg-slate-100 dark:hover:bg-slate-800 text-slate-700 dark:text-slate-200 cursor-pointer">${hi ? '⚙️ सेटिंग्स' : 'Settings'}</button>
                        </div>
                    </div>
                </div>
                <div id="st-stopwatch-display" class="text-5xl sm:text-6xl font-black tracking-tight tabular-nums text-slate-900 dark:text-white select-none">
                    ${formatStopwatch(curMs)}
                </div>
                <div class="grid grid-cols-3 gap-2.5">
                    <button type="button" onclick="window.STClockEngine.swToggle()" class="min-h-[48px] rounded-2xl font-extrabold text-sm text-white shadow-sm cursor-pointer active:scale-95 transition ${swRunning ? 'bg-amber-500 hover:bg-amber-600' : 'bg-indigo-600 hover:bg-indigo-700'}">
                        ${swRunning ? (hi ? '⏸ रोकें' : '⏸ Pause') : (curMs > 0 ? (hi ? '▶ जारी रखें' : '▶ Resume') : (hi ? '▶ शुरू करें' : '▶ Start'))}
                    </button>
                    <button type="button" onclick="window.STClockEngine.swLap()" ${swRunning ? '' : 'disabled'} class="min-h-[48px] rounded-2xl font-extrabold text-sm border border-indigo-300 dark:border-indigo-700 bg-indigo-50 dark:bg-indigo-950/60 text-indigo-700 dark:text-indigo-300 disabled:opacity-40 cursor-pointer active:scale-95 transition">
                        🏁 ${hi ? 'लैप' : 'Lap'}
                    </button>
                    <button type="button" onclick="window.STClockEngine.swReset()" class="min-h-[48px] rounded-2xl font-extrabold text-sm border border-slate-300 dark:border-slate-700 bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-200 cursor-pointer active:scale-95 transition">
                        ↺ ${hi ? 'रीसेट' : 'Reset'}
                    </button>
                </div>
                <div class="flex items-center justify-center gap-2 flex-wrap">
                    <button type="button" onclick="window.STClockEngine.swCopyLaps()" ${curMs > 0 || swLaps.length > 0 ? '' : 'disabled'} class="min-h-[40px] px-3.5 rounded-xl text-xs font-extrabold border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-slate-800 text-slate-700 dark:text-slate-200 disabled:opacity-40 cursor-pointer">
                        📋 ${hi ? 'लैप कॉपी करें' : 'Copy Laps'}
                    </button>
                    <button type="button" onclick="window.STClockEngine.swSaveToNotes()" ${curMs > 0 ? '' : 'disabled'} class="min-h-[40px] px-3.5 rounded-xl text-xs font-extrabold border border-emerald-200 dark:border-emerald-800 bg-emerald-50 dark:bg-emerald-950/50 text-emerald-700 dark:text-emerald-300 disabled:opacity-40 cursor-pointer">
                        📝 ${hi ? 'स्टडी नोट्स में सेव करें' : 'Save to Study Notes'}
                    </button>
                </div>
                <div class="rounded-xl bg-slate-50 dark:bg-slate-800/60 border border-slate-200/80 dark:border-slate-700/80 text-left overflow-hidden">
                    <div class="flex items-center justify-between px-3 py-2 text-[11px] font-extrabold uppercase text-slate-500 dark:text-slate-400 border-b border-slate-200/70 dark:border-slate-700/70">
                        <span>Lap</span><span>Split</span><span>Total</span>
                    </div>
                    ${lapsHtml}
                </div>
            </div>
        `;
    };

    // =========================================================================
    // 3B. CLOCK STUDY TIMER ENGINE (Pomodoro + Custom Hours/Min + Ringtone)
    // =========================================================================
    const TIMER_STORAGE_KEY = 'study_tracker_cm_timer_v245';
    const TIMER_TONE_KEY = 'st_cm_timer_tone_v1';
    const TIMER_PRESETS = [
        { id: 'pomo25', focus: 25, brk: 5, labelEn: '25 / 5', labelHi: '25 / 5 (क्लासिक)' },
        { id: 'pomo50', focus: 50, brk: 10, labelEn: '50 / 10', labelHi: '50 / 10 (डीप स्टडी)' },
        { id: 'pomo45', focus: 45, brk: 15, labelEn: '45 / 15', labelHi: '45 / 15 (संतुलित)' }
    ];
    const TIMER_CHIPS = [
        { mins: 15, label: '15m' },
        { mins: 30, label: '30m' },
        { mins: 45, label: '45m' },
        { mins: 60, label: '1h' },
        { mins: 90, label: '1.5h' },
        { mins: 120, label: '2h' }
    ];
    const defaultTimerState = () => ({
        mode: 'custom',
        presetId: 'pomo25',
        phase: 'focus',
        customMinutes: 25,
        customSeconds: 0,
        customLabel: '',
        totalSeconds: 25 * 60,
        remainingSeconds: 25 * 60,
        running: false,
        endTimeMs: 0,
        soundEnabled: true,
        completedSessions: 0,
        completedDate: getTodayISO()
    });
    let timerState = defaultTimerState();
    let timerTickHandle = null;

    const clampCustomMins = (v) => Math.max(1, Math.min(720, parseInt(v, 10) || 1));
    const saveTimerState = () => {
        try { localStorage.setItem(TIMER_STORAGE_KEY, JSON.stringify(timerState)); } catch (_) {}
    };
    const loadTimerState = () => {
        try {
            const raw = localStorage.getItem(TIMER_STORAGE_KEY);
            if (!raw) return;
            const parsed = JSON.parse(raw);
            if (parsed && typeof parsed === 'object') {
                timerState = Object.assign(defaultTimerState(), parsed);
                const today = getTodayISO();
                if (timerState.completedDate !== today) {
                    timerState.completedDate = today;
                    timerState.completedSessions = 0;
                }
                if (timerState.running && timerState.endTimeMs > 0) {
                    const left = Math.ceil((timerState.endTimeMs - Date.now()) / 1000);
                    if (left <= 0) {
                        timerState.running = false;
                        timerState.endTimeMs = 0;
                        timerState.remainingSeconds = 0;
                    } else {
                        timerState.remainingSeconds = left;
                    }
                }
            }
        } catch (_) {}
    };
    const formatTimerMMSS = (sec) => {
        const s = Math.max(0, Math.floor(Number(sec) || 0));
        const hrs = Math.floor(s / 3600);
        const mins = Math.floor((s % 3600) / 60);
        const rem = s % 60;
        const p = (n) => String(n).padStart(2, '0');
        return hrs > 0 ? `${p(hrs)}:${p(mins)}:${p(rem)}` : `${p(mins)}:${p(rem)}`;
    };
    const getSavedTimerTone = () => {
        try {
            const parsed = JSON.parse(localStorage.getItem(TIMER_TONE_KEY) || 'null');
            if (parsed) return normalizeTone(parsed);
        } catch (_) {}
        return normalizeTone(ensureClockData().settings.defaultTone);
    };
    const playTimerRingtone = (forcePlay) => {
        if (!forcePlay && !timerState.soundEnabled) return;
        previewTone(getSavedTimerTone(), false);
    };
    const syncAndroidNativeTimer = (scheduleIt) => {
        try {
            const hi = isHindi();
            const label = timerState.mode === 'custom'
                ? (timerState.customLabel.trim() || (hi ? 'कस्टम स्टडी टाइमर' : 'Custom Study Timer'))
                : (timerState.phase === 'focus'
                    ? (hi ? 'Pomodoro फोकस पूरा!' : 'Pomodoro Focus Complete!')
                    : (hi ? 'ब्रेक समाप्त — पढ़ाई शुरू करें!' : 'Break Over — Back to Study!'));
            const body = timerState.mode === 'custom'
                ? (hi ? 'आपका स्टडी टाइमर पूरा हो गया है।' : 'Your custom study timer session is complete.')
                : (timerState.phase === 'focus'
                    ? (hi ? 'शानदार! अब छोटा ब्रेक लें।' : 'Great job! Take a short break now.')
                    : (hi ? 'नया फोकस सेशन शुरू करने के लिए तैयार रहें।' : 'Ready for your next focus session.'));
            if (window.ClassMateAlarm && typeof window.ClassMateAlarm.cancelTimer === 'function') {
                if (!scheduleIt) {
                    window.ClassMateAlarm.cancelTimer();
                } else if (timerState.remainingSeconds > 0 && typeof window.ClassMateAlarm.scheduleTimer === 'function') {
                    window.ClassMateAlarm.scheduleTimer(timerState.remainingSeconds, label, body);
                }
            }
        } catch (_) {}
    };
    const syncFloatingTimerPill = () => {
        try {
            const activePage = window.activePageId || document.querySelector('.page.active')?.id?.replace('page-', '') || 'home';
            const onClockTimer = activePage === 'clock' && clockSubTab === 'timer';
            const shouldShow = Boolean(timerState.running && !onClockTimer);
            let pill = document.getElementById('st-floating-timer-pill-v247');
            if (!shouldShow) {
                if (pill) pill.remove();
                return;
            }
            if (!pill) {
                pill = document.createElement('button');
                pill.id = 'st-floating-timer-pill-v247';
                pill.type = 'button';
                pill.className = 'fixed bottom-20 lg:bottom-6 left-4 z-[55] flex items-center gap-2 px-3.5 py-2 min-h-[40px] rounded-full bg-indigo-600 hover:bg-indigo-700 text-white text-xs font-extrabold shadow-lg border border-indigo-400/50 transition active:scale-95 cursor-pointer tabular-nums';
                pill.setAttribute('aria-label', 'Open running Study Timer in Clock');
                pill.onclick = () => {
                    clockSubTab = 'timer';
                    if (typeof window.navigateTo === 'function') window.navigateTo('clock');
                    renderClockPage();
                };
                document.body.appendChild(pill);
            }
            const prefix = timerState.mode === 'pomodoro' && timerState.phase === 'break' ? '☕' : '⏲️';
            pill.textContent = `${prefix} ${formatTimerMMSS(timerState.remainingSeconds)}`;
        } catch (_) {}
    };
    const updateTimerLiveDomOnly = () => {
        const timeEl = document.getElementById('clk-timer-display');
        const barEl = document.getElementById('clk-timer-progress-bar');
        const statusEl = document.getElementById('clk-timer-status-text');
        const toggleBtn = document.getElementById('clk-timer-start-pause');
        const hi = isHindi();
        if (timeEl) timeEl.textContent = formatHMSFull(timerState.remainingSeconds);
        if (barEl) {
            const pct = timerState.totalSeconds > 0
                ? Math.max(0, Math.min(100, Math.round(((timerState.totalSeconds - timerState.remainingSeconds) / timerState.totalSeconds) * 100)))
                : 0;
            barEl.style.width = `${pct}%`;
        }
        if (statusEl) {
            if (timerState.running) {
                statusEl.textContent = timerState.mode === 'custom'
                    ? (timerState.customLabel.trim() || (hi ? 'कस्टम टाइमर चल रहा है...' : 'Custom timer running...'))
                    : (timerState.phase === 'focus' ? (hi ? 'फोकस सेशन चल रहा है' : 'Focus session running') : (hi ? 'ब्रेक टाइम चल रहा है' : 'Break time running'));
            } else {
                statusEl.textContent = timerState.mode === 'custom'
                    ? (timerState.customLabel.trim() || (hi ? 'कस्टम स्टडी टाइमर तैयार' : 'Custom study timer ready'))
                    : (timerState.phase === 'focus' ? (hi ? 'फोकस के लिए तैयार' : 'Ready to focus') : (hi ? 'ब्रेक के लिए तैयार' : 'Ready for break'));
            }
        }
        if (toggleBtn) {
            const wantState = timerState.running ? 'pause' : 'play';
            if (toggleBtn.dataset.iconState !== wantState) {
                toggleBtn.dataset.iconState = wantState;
                toggleBtn.innerHTML = timerState.running
                    ? '<svg class="w-7 h-7" viewBox="0 0 24 24" fill="currentColor"><rect x="6" y="5" width="4" height="14" rx="1"/><rect x="14" y="5" width="4" height="14" rx="1"/></svg>'
                    : '<svg class="w-8 h-8 ml-1" viewBox="0 0 24 24" fill="currentColor"><path d="M8 5v14l11-7z"/></svg>';
            }
        }
        syncFloatingTimerPill();
    };
    const onTimerComplete = () => {
        timerState.running = false;
        timerState.endTimeMs = 0;
        timerState.remainingSeconds = 0;
        syncAndroidNativeTimer(false);
        const hi = isHindi();
        if (timerState.mode === 'custom' || timerState.phase === 'focus') {
            timerState.completedSessions = (Number(timerState.completedSessions) || 0) + 1;
        }
        playTimerRingtone(false);
        try { if (navigator.vibrate) navigator.vibrate([260, 120, 260, 120, 320]); } catch (_) {}

        const notifTitle = timerState.mode === 'custom'
            ? `⏲️ ${timerState.customLabel.trim() || (hi ? 'स्टडी टाइमर पूरा!' : 'Study Timer Done!')}`
            : (timerState.phase === 'focus'
                ? (hi ? '🎯 Pomodoro फोकस पूरा!' : '🎯 Pomodoro Focus Complete!')
                : (hi ? '📚 ब्रेक खत्म — पढ़ाई शुरू करें!' : '📚 Break Over — Time to Study!'));
        const notifBody = timerState.mode === 'custom'
            ? (hi ? 'आपका कस्टम स्टडी सेशन पूरा हो गया है।' : 'Your custom study timer session is complete.')
            : (timerState.phase === 'focus'
                ? (hi ? 'शानदार मेहनत! अब छोटा ब्रेक लें।' : 'Great job! Take a short break now.')
                : (hi ? 'अगला फोकस सेशन शुरू करने का समय।' : 'Ready for your next focus session.'));
        try {
            if (window.StudyTrackerDesktop && typeof window.StudyTrackerDesktop.notify === 'function') {
                window.StudyTrackerDesktop.notify(notifTitle, notifBody);
            } else if (typeof Notification !== 'undefined' && Notification.permission === 'granted') {
                new Notification(notifTitle, { body: notifBody, icon: '/icon-192.png', tag: 'st-clock-study-timer' });
            }
        } catch (_) {}
        try {
            if (typeof window.__stSendDesktopNotifV248 === 'function') {
                window.__stSendDesktopNotifV248(notifTitle, isHindi() ? 'आपका स्टडी टाइमर सेशन पूरा हो गया!' : 'Your study timer session finished!', { tab: 'clock', subTab: 'timer', tag: 'st_timer_done_' + Date.now() });
            }
        } catch (_) {}
        toast(notifTitle, 'success');

        if (timerState.mode === 'pomodoro') {
            const preset = TIMER_PRESETS.find(p => p.id === timerState.presetId) || TIMER_PRESETS[0];
            if (timerState.phase === 'focus') {
                timerState.phase = 'break';
                timerState.totalSeconds = preset.brk * 60;
                timerState.remainingSeconds = preset.brk * 60;
            } else {
                timerState.phase = 'focus';
                timerState.totalSeconds = preset.focus * 60;
                timerState.remainingSeconds = preset.focus * 60;
            }
        } else {
            const rawSec = Math.max(0, Math.floor(Number(timerState.customMinutes || 0) * 60 + Number(timerState.customSeconds || 0)));
            const restoreSec = rawSec > 0 ? rawSec : (clampCustomMins(timerState.customMinutes || 30) * 60);
            timerState.totalSeconds = restoreSec;
            timerState.remainingSeconds = restoreSec;
        }
        saveTimerState();
        syncFloatingTimerPill();
        if (clockSubTab === 'timer') renderClockPage();
    };
    const ensureTimerTicker = () => {
        if (timerTickHandle) return;
        timerTickHandle = setInterval(() => {
            if (!timerState.running) {
                syncFloatingTimerPill();
                return;
            }
            const left = Math.ceil((timerState.endTimeMs - Date.now()) / 1000);
            if (left <= 0) {
                onTimerComplete();
            } else {
                timerState.remainingSeconds = left;
                updateTimerLiveDomOnly();
            }
        }, 500);
    };

    window.STClockTimer = {
        getState: () => timerState,
        syncFloatingPill: syncFloatingTimerPill,
        action(act, arg) {
            const hi = isHindi();
            if (act === 'mode') {
                timerState.running = false;
                timerState.endTimeMs = 0;
                syncAndroidNativeTimer(false);
                timerState.mode = arg === 'custom' ? 'custom' : 'pomodoro';
                if (timerState.mode === 'pomodoro') {
                    const preset = TIMER_PRESETS.find(p => p.id === timerState.presetId) || TIMER_PRESETS[0];
                    timerState.phase = 'focus';
                    timerState.totalSeconds = preset.focus * 60;
                    timerState.remainingSeconds = preset.focus * 60;
                } else {
                    const mins = clampCustomMins(timerState.customMinutes || 30);
                    timerState.totalSeconds = mins * 60;
                    timerState.remainingSeconds = mins * 60;
                }
            } else if (act === 'preset') {
                const preset = TIMER_PRESETS.find(p => p.id === arg) || TIMER_PRESETS[0];
                timerState.running = false;
                timerState.endTimeMs = 0;
                syncAndroidNativeTimer(false);
                timerState.mode = 'pomodoro';
                timerState.presetId = preset.id;
                timerState.phase = 'focus';
                timerState.totalSeconds = preset.focus * 60;
                timerState.remainingSeconds = preset.focus * 60;
            } else if (act === 'phase') {
                const preset = TIMER_PRESETS.find(p => p.id === timerState.presetId) || TIMER_PRESETS[0];
                timerState.running = false;
                timerState.endTimeMs = 0;
                syncAndroidNativeTimer(false);
                timerState.phase = arg === 'break' ? 'break' : 'focus';
                const mins = timerState.phase === 'break' ? preset.brk : preset.focus;
                timerState.totalSeconds = mins * 60;
                timerState.remainingSeconds = mins * 60;
            } else if (act === 'customHM') {
                const hrEl = document.getElementById('clk-timer-custom-hrs');
                const mnEl = document.getElementById('clk-timer-custom-mins');
                const h = Math.max(0, Math.min(12, parseInt(hrEl ? hrEl.value : '0', 10) || 0));
                const m = Math.max(0, Math.min(59, parseInt(mnEl ? mnEl.value : '0', 10) || 0));
                const totalMins = clampCustomMins(h * 60 + m);
                timerState.customMinutes = totalMins;
                if (!timerState.running && timerState.mode === 'custom') {
                    timerState.totalSeconds = totalMins * 60;
                    timerState.remainingSeconds = totalMins * 60;
                }
            } else if (act === 'customMinutes') {
                const mins = clampCustomMins(arg);
                timerState.customMinutes = mins;
                timerState.mode = 'custom';
                if (!timerState.running) {
                    timerState.totalSeconds = mins * 60;
                    timerState.remainingSeconds = mins * 60;
                }
            } else if (act === 'customLabel') {
                timerState.customLabel = String(arg || '').slice(0, 60);
            } else if (act === 'toggle') {
                if (timerState.running) {
                    timerState.remainingSeconds = Math.max(1, Math.ceil((timerState.endTimeMs - Date.now()) / 1000));
                    timerState.running = false;
                    timerState.endTimeMs = 0;
                    syncAndroidNativeTimer(false);
                } else {
                    if (timerState.remainingSeconds <= 0) {
                        const rawWheel = Math.max(0, Math.floor(Number(timerState.customMinutes || 0) * 60 + Number(timerState.customSeconds || 0)));
                        if (timerState.mode === 'custom' && rawWheel === 0) {
                            toast(hi ? 'कृपया पहले घंटे, मिनट या सेकंड चुनें।' : 'Please set at least 1 second first.', 'warning');
                            return;
                        }
                        timerState.remainingSeconds = rawWheel > 0 ? rawWheel : (timerState.totalSeconds || 1500);
                        timerState.totalSeconds = timerState.remainingSeconds;
                    }
                    try {
                        if (typeof Notification !== 'undefined' && Notification.permission === 'default') {
                            Notification.requestPermission().catch(() => {});
                        }
                    } catch (_) {}
                    timerState.running = true;
                    timerState.endTimeMs = Date.now() + timerState.remainingSeconds * 1000;
                    syncAndroidNativeTimer(true);
                    ensureTimerTicker();
                }
            } else if (act === 'reset') {
                timerState.running = false;
                timerState.endTimeMs = 0;
                syncAndroidNativeTimer(false);
                if (timerState.mode === 'pomodoro') {
                    const preset = TIMER_PRESETS.find(p => p.id === timerState.presetId) || TIMER_PRESETS[0];
                    const mins = timerState.phase === 'break' ? preset.brk : preset.focus;
                    timerState.totalSeconds = mins * 60;
                    timerState.remainingSeconds = mins * 60;
                } else {
                    const rawSec = Math.max(0, Math.floor(Number(timerState.customMinutes || 0) * 60 + Number(timerState.customSeconds || 0)));
                    const restoreSec = rawSec > 0 ? rawSec : (clampCustomMins(timerState.customMinutes || 30) * 60);
                    timerState.totalSeconds = restoreSec;
                    timerState.remainingSeconds = restoreSec;
                }
            } else if (act === 'wheelHMS') {
                const h = Math.max(0, Math.min(99, parseInt(arg?.h ?? 0, 10) || 0));
                const m = Math.max(0, Math.min(59, parseInt(arg?.m ?? 0, 10) || 0));
                const s = Math.max(0, Math.min(59, parseInt(arg?.s ?? 0, 10) || 0));
                const total = Math.max(0, h * 3600 + m * 60 + s);
                timerState.mode = 'custom';
                timerState.customMinutes = Math.floor(total / 60);
                timerState.customSeconds = total % 60;
                if (!timerState.running) {
                    timerState.totalSeconds = total > 0 ? total : 60;
                    timerState.remainingSeconds = total > 0 ? total : 0;
                }
            } else if (act === 'startPresetSec') {
                const total = Math.max(1, parseInt(arg, 10) || 1500);
                timerState.mode = 'custom';
                timerState.customMinutes = Math.floor(total / 60);
                timerState.customSeconds = total % 60;
                timerState.totalSeconds = total;
                timerState.remainingSeconds = total;
                timerState.running = true;
                timerState.endTimeMs = Date.now() + total * 1000;
                syncAndroidNativeTimer(true);
                ensureTimerTicker();
            } else if (act === 'sound') {
                timerState.soundEnabled = !timerState.soundEnabled;
                if (timerState.soundEnabled) playTimerRingtone(true);
            } else if (act === 'testAlert') {
                playTimerRingtone(true);
                try { if (navigator.vibrate) navigator.vibrate([140, 80, 140]); } catch (_) {}
                toast(hi ? '🔔 टाइमर टेस्ट अलर्ट बजाया गया!' : '🔔 Timer test alert played!', 'success');
                return;
            }
            saveTimerState();
            syncFloatingTimerPill();
            renderClockPage();
        }
    };

    const formatHMSFull = (sec) => {
        const s = Math.max(0, Math.floor(Number(sec) || 0));
        const h = Math.floor(s / 3600);
        const m = Math.floor((s % 3600) / 60);
        const r = s % 60;
        const p = (n) => String(n).padStart(2, '0');
        return `${p(h)}:${p(m)}:${p(r)}`;
    };

    const renderTimerWheelColumn = (colId, label, currentVal, maxVal) => {
        const p2 = (n) => String(n).padStart(2, '0');
        const cur = ((currentVal % (maxVal + 1)) + (maxVal + 1)) % (maxVal + 1);
        const items = [];
        for (let i = 0; i <= maxVal; i++) {
            items.push(`<button type="button" data-tval="${i}" onclick="window.STClockEngine.pickTimerWheelVal('${colId}', ${i})" class="st-timer-wheel-item ${i === cur ? 'active' : ''}">${p2(i)}</button>`);
        }
        return `
            <div class="flex flex-col items-center">
                <span class="text-xs font-bold tracking-wider uppercase text-slate-400 dark:text-slate-500 mb-1">${label}</span>
                <div id="st-timer-wheel-${colId}" data-val="${cur}" data-max="${maxVal}" class="st-timer-wheel-col w-20 sm:w-24">
                    ${items.join('')}
                </div>
            </div>
        `;
    };

    const bindTimerWheelScroll = () => {
        setTimeout(() => {
            ['h', 'm', 's'].forEach(col => {
                const el = document.getElementById('st-timer-wheel-' + col);
                if (!el) return;
                const val = parseInt(el.dataset.val || '0', 10) || 0;
                const itemH = 56;
                el.scrollTop = val * itemH;
                if (el.dataset.twBound === '1') return;
                el.dataset.twBound = '1';
                let tId = null;
                el.addEventListener('scroll', () => {
                    if (tId) clearTimeout(tId);
                    tId = setTimeout(() => {
                        const max = parseInt(el.dataset.max || '59', 10) || 59;
                        const idx = Math.max(0, Math.min(max, Math.round(el.scrollTop / itemH)));
                        el.dataset.val = String(idx);
                        el.querySelectorAll('.st-timer-wheel-item').forEach(btn => {
                            btn.classList.toggle('active', Number(btn.dataset.tval) === idx);
                        });
                        const h = parseInt(document.getElementById('st-timer-wheel-h')?.dataset.val || '0', 10) || 0;
                        const m = parseInt(document.getElementById('st-timer-wheel-m')?.dataset.val || '0', 10) || 0;
                        const s = parseInt(document.getElementById('st-timer-wheel-s')?.dataset.val || '0', 10) || 0;
                        const total = h * 3600 + m * 60 + s;
                        timerState.mode = 'custom';
                        timerState.customMinutes = Math.floor(total / 60);
                        timerState.customSeconds = total % 60;
                        if (!timerState.running) {
                            timerState.totalSeconds = total > 0 ? total : 60;
                            timerState.remainingSeconds = total;
                        }
                        saveTimerState();
                    }, 90);
                }, { passive: true });
            });
        }, 0);
    };

    const renderTimerTab = (hi) => {
        const cd = ensureClockData();
        const savedTimers = (cd.timers || []).filter(t => t && !t.deleted);
        const isSel = clockMS.active && clockMS.kind === 'timers';
        if (isSel) {
            const idsNow = new Set(savedTimers.map(x => String(x.id)));
            Array.from(clockMS.selected).forEach(s => { if (!idsNow.has(s)) clockMS.selected.delete(s); });
        }
        const pct = timerState.totalSeconds > 0
            ? Math.max(0, Math.min(100, Math.round(((timerState.totalSeconds - timerState.remainingSeconds) / timerState.totalSeconds) * 100)))
            : 0;
        const baseSec = (!timerState.running && timerState.remainingSeconds >= 0) ? timerState.remainingSeconds : timerState.totalSeconds;
        const initH = Math.floor(baseSec / 3600);
        const initM = Math.floor((baseSec % 3600) / 60);
        const initS = baseSec % 60;
        const savedTimerTone = getSavedTimerTone();

        window.STRingtoneEngine.registerChangeHook('clock-timer', (t) => {
            try { localStorage.setItem(TIMER_TONE_KEY, JSON.stringify(t)); } catch (_) {}
            if (hasAndroidBridge() && typeof window.AndroidAlarm.setTimerTone === 'function') {
                try { window.AndroidAlarm.setTimerTone(JSON.stringify(t)); } catch (_) {}
            }
        });

        const presetCards = savedTimers.map(tm => {
            const tid = String(tm.id);
            const checked = isSel && clockMS.selected.has(tid);
            const durSec = Math.max(1, Math.round(Number(tm.durationSeconds || (Number(tm.durationMinutes || 25) * 60))));
            const durLabel = tm.label || (durSec >= 3600 && durSec % 3600 === 0 ? `${durSec / 3600}h` : `${Math.max(1, Math.round(durSec / 60))}m`);
            return `
                <div data-st-ms-id="${esc(tid)}" class="st-clock-oneui-card px-4 py-3.5 sm:px-5 select-none flex items-center justify-between gap-3 transition ${checked ? 'ring-2 ring-indigo-400 dark:ring-indigo-300' : ''}">
                    ${isSel ? `
                        <button type="button" onclick="event.stopPropagation(); window.STClockEngine.toggleSelectItem('${esc(tid)}')" aria-label="Select timer" class="w-6 h-6 rounded-md border-2 shrink-0 flex items-center justify-center cursor-pointer transition ${checked ? 'bg-indigo-300 border-indigo-300 text-slate-950 font-black' : 'border-slate-400 dark:border-slate-500 bg-transparent'}">
                            ${checked ? '✓' : ''}
                        </button>
                    ` : ''}
                    <div class="min-w-0 flex-1 cursor-pointer" onclick="${isSel ? `window.STClockEngine.toggleSelectItem('${esc(tid)}')` : `window.STClockEngine.runSavedTimer('${esc(tid)}')`}">
                        <div class="text-2xl sm:text-[26px] font-bold tracking-tight tabular-nums leading-none text-slate-900 dark:text-white">${esc(formatHMSFull(durSec))}</div>
                        <div class="mt-1 text-xs font-medium text-slate-500 dark:text-slate-400 truncate">${esc(durLabel)}</div>
                    </div>
                    ${isSel ? '' : `
                        <button type="button" onclick="event.stopPropagation(); window.STClockEngine.runSavedTimer('${esc(tid)}')" aria-label="Start timer" class="w-11 h-11 rounded-full bg-indigo-100 dark:bg-slate-800 hover:bg-indigo-200 dark:hover:bg-slate-700 text-indigo-700 dark:text-indigo-200 flex items-center justify-center shrink-0 cursor-pointer active:scale-95 transition">
                            <svg class="w-4 h-4 ml-0.5" viewBox="0 0 24 24" fill="currentColor"><path d="M8 5v14l11-7z"/></svg>
                        </button>
                    `}
                </div>
            `;
        }).join('');

        const quickDefaultChips = savedTimers.length === 0 ? [
            { sec: 25 * 60, label: '25m' },
            { sec: 45 * 60, label: '45m' },
            { sec: 60 * 60, label: '1h' }
        ].map(c => `
            <div class="st-clock-oneui-card px-4 py-3.5 sm:px-5 flex items-center justify-between gap-3">
                <div class="min-w-0 flex-1 cursor-pointer" onclick="window.STClockTimer.action('startPresetSec', ${c.sec})">
                    <div class="text-2xl sm:text-[26px] font-bold tracking-tight tabular-nums leading-none text-slate-900 dark:text-white">${esc(formatHMSFull(c.sec))}</div>
                    <div class="mt-1 text-xs font-medium text-slate-500 dark:text-slate-400">${esc(c.label)}</div>
                </div>
                <button type="button" onclick="window.STClockTimer.action('startPresetSec', ${c.sec})" aria-label="Start timer" class="w-11 h-11 rounded-full bg-indigo-100 dark:bg-slate-800 hover:bg-indigo-200 dark:hover:bg-slate-700 text-indigo-700 dark:text-indigo-200 flex items-center justify-center shrink-0 cursor-pointer active:scale-95 transition">
                    <svg class="w-4 h-4 ml-0.5" viewBox="0 0 24 24" fill="currentColor"><path d="M8 5v14l11-7z"/></svg>
                </button>
            </div>
        `).join('') : '';

        if (!timerState.running) bindTimerWheelScroll();
        bindClockLongPress('st-clock-timers-list', 'timers');

        return `
            <div class="space-y-5 pb-20">
                ${isSel ? renderMultiSelectTopBar(hi, savedTimers.map(x => x.id)) : `
                    <div class="flex items-center justify-between gap-2 px-1">
                        <h3 class="font-bold text-xl sm:text-2xl text-slate-900 dark:text-white tracking-tight">${hi ? 'टाइमर' : 'Timer'}</h3>
                        <div class="relative flex items-center gap-1">
                            <button type="button" onclick="window.STClockEngine.toggleOverflowMenu('timer', event)" aria-label="Timer menu" class="min-h-[42px] min-w-[42px] rounded-full hover:bg-slate-200/70 dark:hover:bg-slate-800 text-slate-700 dark:text-slate-200 font-black text-xl leading-none cursor-pointer flex items-center justify-center">⋮</button>
                            <div id="st-clock-menu-timer" class="hidden absolute right-0 top-11 z-40 w-56 rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 shadow-xl py-1.5 text-xs font-bold">
                                <button type="button" onclick="window.STClockEngine.closeMenus(); window.STClockTimer.action('preset','pomo25')" class="w-full text-left px-4 py-2.5 hover:bg-slate-100 dark:hover:bg-slate-800 text-slate-700 dark:text-slate-200 cursor-pointer">🍅 Pomodoro 25 / 5</button>
                                <button type="button" onclick="window.STClockEngine.closeMenus(); window.STClockTimer.action('preset','pomo50')" class="w-full text-left px-4 py-2.5 hover:bg-slate-100 dark:hover:bg-slate-800 text-slate-700 dark:text-slate-200 cursor-pointer">🍅 Pomodoro 50 / 10</button>
                                <button type="button" onclick="window.STClockEngine.closeMenus(); window.STClockTimer.action('sound')" class="w-full text-left px-4 py-2.5 hover:bg-slate-100 dark:hover:bg-slate-800 text-slate-700 dark:text-slate-200 cursor-pointer">${timerState.soundEnabled ? '🔇 ' + (hi ? 'साउंड बंद करें' : 'Mute sound') : '🔊 ' + (hi ? 'साउंड चालू करें' : 'Enable sound')}</button>
                                <button type="button" onclick="window.STClockEngine.closeMenus(); window.STClockTimer.action('testAlert')" class="w-full text-left px-4 py-2.5 hover:bg-slate-100 dark:hover:bg-slate-800 text-slate-700 dark:text-slate-200 cursor-pointer">🔔 ${hi ? 'टेस्ट अलर्ट' : 'Test alert'}</button>
                                <button type="button" onclick="window.STClockEngine.closeMenus(); window.STClockEngine.openTimerToneModal()" class="w-full text-left px-4 py-2.5 hover:bg-slate-100 dark:hover:bg-slate-800 text-slate-700 dark:text-slate-200 cursor-pointer">🎵 ${hi ? 'टाइमर रिंगटोन' : 'Timer ringtone'}</button>
                                ${savedTimers.length > 0 ? `<button type="button" onclick="window.STClockEngine.closeMenus(); window.STClockEngine.enterMultiSelect('timers')" class="w-full text-left px-4 py-2.5 hover:bg-slate-100 dark:hover:bg-slate-800 text-rose-600 dark:text-rose-400 cursor-pointer">☑️ ${hi ? 'टाइमर चुनें / डिलीट' : 'Select / Delete timers'}</button>` : ''}
                            </div>
                        </div>
                    </div>
                `}

                <!-- Minimal OneUI 3-Column Scroll Wheel (H | M | S) OR Live Running Countdown -->
                <div class="flex flex-col items-center justify-center py-3 sm:py-5">
                    ${timerState.running || (timerState.remainingSeconds > 0 && timerState.remainingSeconds < timerState.totalSeconds) ? `
                        <div class="text-center space-y-4 w-full max-w-xs">
                            <div id="clk-timer-display" class="text-5xl sm:text-6xl font-bold tracking-tight text-slate-900 dark:text-white tabular-nums leading-none">
                                ${formatHMSFull(timerState.remainingSeconds)}
                            </div>
                            <div id="clk-timer-status-text" class="text-xs font-semibold text-slate-500 dark:text-slate-400">
                                ${esc(timerState.customLabel || (timerState.running ? (hi ? 'टाइमर चल रहा है...' : 'Timer running...') : (hi ? 'रुका हुआ' : 'Paused')))}
                            </div>
                            <div class="w-full h-1.5 rounded-full bg-slate-200 dark:bg-slate-800 overflow-hidden">
                                <div id="clk-timer-progress-bar" class="h-full bg-indigo-400 dark:bg-indigo-300 transition-all duration-300" style="width:${pct}%"></div>
                            </div>
                            <div class="flex items-center justify-center gap-4 pt-2">
                                <button type="button" onclick="window.STClockTimer.action('reset')" aria-label="Reset timer" class="w-14 h-14 rounded-full bg-slate-200 dark:bg-slate-800 hover:bg-slate-300 dark:hover:bg-slate-700 text-slate-700 dark:text-slate-200 text-xl font-bold flex items-center justify-center cursor-pointer active:scale-95 transition">✕</button>
                                <button id="clk-timer-start-pause" type="button" onclick="window.STClockTimer.action('toggle')" aria-label="Pause or resume" class="w-[74px] h-[74px] rounded-full bg-indigo-300 hover:bg-indigo-200 text-slate-950 shadow-lg flex items-center justify-center cursor-pointer active:scale-95 transition">
                                    ${timerState.running
                                        ? `<svg class="w-7 h-7" viewBox="0 0 24 24" fill="currentColor"><rect x="6" y="5" width="4" height="14" rx="1"/><rect x="14" y="5" width="4" height="14" rx="1"/></svg>`
                                        : `<svg class="w-8 h-8 ml-1" viewBox="0 0 24 24" fill="currentColor"><path d="M8 5v14l11-7z"/></svg>`}
                                </button>
                            </div>
                        </div>
                    ` : `
                        <div class="flex items-center justify-center gap-3 sm:gap-5">
                            ${renderTimerWheelColumn('h', 'H', initH, 99)}
                            <span class="text-3xl sm:text-4xl font-bold text-slate-400 dark:text-slate-500 mt-5">:</span>
                            ${renderTimerWheelColumn('m', 'M', initM, 59)}
                            <span class="text-3xl sm:text-4xl font-bold text-slate-400 dark:text-slate-500 mt-5">:</span>
                            ${renderTimerWheelColumn('s', 'S', initS, 59)}
                        </div>
                        <button id="clk-timer-start-pause" type="button" onclick="window.STClockTimer.action('toggle')" aria-label="Start timer" class="mt-6 w-[74px] h-[74px] rounded-full bg-indigo-300 hover:bg-indigo-200 text-slate-950 shadow-lg flex items-center justify-center cursor-pointer active:scale-95 transition">
                            <svg class="w-8 h-8 ml-1" viewBox="0 0 24 24" fill="currentColor"><path d="M8 5v14l11-7z"/></svg>
                        </button>
                    `}
                </div>

                <!-- Frequently Used Timers (Screenshot 3) -->
                <div class="space-y-3">
                    <div class="flex items-center justify-between px-1">
                        <h4 class="text-xs sm:text-sm font-bold text-slate-500 dark:text-slate-400">${hi ? 'अक्सर उपयोग किए जाने वाले टाइमर' : 'Frequently used timers'}</h4>
                        ${isSel ? '' : `<button type="button" onclick="window.STClockEngine.openAddTimerPresetModal()" class="text-sm font-bold text-indigo-600 dark:text-indigo-300 hover:underline cursor-pointer px-2 py-1 min-h-[36px]">${hi ? 'जोड़ें' : 'Add'}</button>`}
                    </div>
                    <div id="st-clock-timers-list" class="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
                        ${presetCards}${quickDefaultChips}
                    </div>
                </div>
            </div>
        `;
    };

    const renderClockSettingsTab = (cd, hi) => {
        const st = cd.settings;
        window.STRingtoneEngine.registerChangeHook('clock-default', (tone) => {
            ensureClockData().settings.defaultTone = normalizeTone(tone);
            saveAppData();
        });
        window.STRingtoneEngine.registerChangeHook('clock-rem-default', (tone) => {
            ensureClockData().settings.defaultReminderTone = normalizeTone(tone);
            saveAppData();
        });
        return `
            <div class="max-w-2xl mx-auto space-y-4">
                <div class="st-clock-oneui-card p-4 sm:p-5 space-y-3.5">
                    <h3 class="font-extrabold text-sm sm:text-base text-slate-900 dark:text-white">⚙️ ${hi ? 'क्लॉक सेटिंग्स (Clock Settings)' : 'Clock Settings'}</h3>
                    <div class="flex items-center justify-between p-3 rounded-2xl bg-slate-50 dark:bg-slate-800/60">
                        <div>
                            <div class="text-sm font-bold text-slate-900 dark:text-white">${hi ? '24-घंटे का समय' : '24-Hour Time Format'}</div>
                            <div class="text-xs text-slate-500 dark:text-slate-400">${hi ? 'AM/PM की जगह 00:00–23:59 दिखाएं' : 'Display 00:00–23:59 instead of AM/PM'}</div>
                        </div>
                        <input type="checkbox" ${st.format24h ? 'checked' : ''} onchange="window.STClockEngine.updateSetting('format24h', this.checked)" class="w-5 h-5 accent-indigo-600 cursor-pointer">
                    </div>
                    <div class="flex items-center justify-between p-3 rounded-2xl bg-slate-50 dark:bg-slate-800/60">
                        <div>
                            <div class="text-sm font-bold text-slate-900 dark:text-white">${hi ? 'अलार्म वाइब्रेशन' : 'Alarm Vibration'}</div>
                            <div class="text-xs text-slate-500 dark:text-slate-400">${hi ? 'अलार्म बजते समय फोन वाइब्रेट करे' : 'Vibrate device while alarm rings'}</div>
                        </div>
                        <input type="checkbox" ${st.vibration !== false ? 'checked' : ''} onchange="window.STClockEngine.updateSetting('vibration', this.checked)" class="w-5 h-5 accent-indigo-600 cursor-pointer">
                    </div>
                    <div class="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
                        <div class="flex items-center justify-between gap-2 p-3 rounded-2xl bg-slate-50 dark:bg-slate-800/60">
                            <div class="text-xs sm:text-sm font-bold text-slate-900 dark:text-white">${hi ? 'डिफ़ॉल्ट स्नूज़ समय' : 'Default Snooze'}</div>
                            <select onchange="window.STClockEngine.updateSetting('defaultSnooze', Number(this.value))" class="min-h-[40px] px-2.5 rounded-xl bg-white dark:bg-slate-900 border border-slate-300 dark:border-slate-700 text-xs font-bold text-slate-800 dark:text-slate-100">
                                ${[1, 3, 5, 10, 15, 20, 30].map(m => `<option value="${m}" ${Number(st.defaultSnooze) === m ? 'selected' : ''}>${m} min</option>`).join('')}
                            </select>
                        </div>
                        <div class="flex items-center justify-between gap-2 p-3 rounded-2xl bg-slate-50 dark:bg-slate-800/60">
                            <div class="text-xs sm:text-sm font-bold text-slate-900 dark:text-white">${hi ? 'डिफ़ॉल्ट स्नूज़ बार' : 'Snooze Repeat'}</div>
                            <select onchange="window.STClockEngine.updateSetting('defaultSnoozeCount', Number(this.value))" class="min-h-[40px] px-2.5 rounded-xl bg-white dark:bg-slate-900 border border-slate-300 dark:border-slate-700 text-xs font-bold text-slate-800 dark:text-slate-100">
                                ${[2, 3, 5, 10].map(c => `<option value="${c}" ${Number(st.defaultSnoozeCount || 3) === c ? 'selected' : ''}>${c}x</option>`).join('')}
                            </select>
                        </div>
                    </div>
                    <div class="pt-1 space-y-1.5">
                        <div class="text-xs font-extrabold text-indigo-700 dark:text-indigo-300">⏰ ${hi ? 'ग्लोबल डिफ़ॉल्ट अलार्म टोन' : 'Global Default Alarm Ringtone'}</div>
                        ${renderTonePickerBlock('clock-default', st.defaultTone)}
                    </div>
                    <div class="pt-2 border-t border-slate-200/70 dark:border-slate-800 space-y-1.5">
                        <div class="text-xs font-extrabold text-emerald-700 dark:text-emerald-300">🔔 ${hi ? 'ग्लोबल डिफ़ॉल्ट रिमाइंडर टोन' : 'Global Default Reminder Tone'}</div>
                        ${renderTonePickerBlock('clock-rem-default', st.defaultReminderTone || DEFAULT_REMINDER_TONE)}
                    </div>
                </div>

                <div class="st-clock-oneui-card p-4 sm:p-5 bg-indigo-50/50 dark:bg-indigo-950/30 border-indigo-200/80 dark:border-indigo-800/60 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                    <div>
                        <div class="text-sm font-extrabold text-indigo-900 dark:text-indigo-200">🔔 ${hi ? 'Android नोटिफिकेशन व अलार्म परमिशन' : 'Android Notification & Alarm Permissions'}</div>
                        <div class="text-xs text-indigo-700/80 dark:text-indigo-300/80 mt-0.5">${hi ? '20-मिनट शांत प्री-अलार्म काउंटडाउन, स्मार्ट नोटिफिकेशन और टेस्ट अलर्ट।' : 'Manage 20-min silent pre-alarm countdown, smart alerts, and test alarms.'}</div>
                    </div>
                    <button type="button" onclick="window.STSmartNotify.openFromClock()" class="min-h-[44px] px-4 rounded-xl bg-indigo-600 hover:bg-indigo-700 text-white text-xs font-extrabold shrink-0 cursor-pointer">
                        ${hi ? 'Notification Center' : 'Open Notification Center'}
                    </button>
                </div>
            </div>
        `;
    };

    const ensureClockModalsExist = () => {
        if (!document.getElementById('st-clock-editor-modal')) {
            const m = document.createElement('div');
            m.id = 'st-clock-editor-modal';
            m.className = 'fixed inset-0 z-[100040] hidden items-center justify-center p-3 sm:p-4 bg-black/60 backdrop-blur-sm';
            m.onclick = (e) => { if (e.target === m) window.STClockEngine.closeModal(); };
            m.innerHTML = `<div id="st-clock-editor-card" class="w-full max-w-lg rounded-3xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 shadow-2xl p-4 sm:p-6 max-h-[92dvh] overflow-y-auto"></div>`;
            document.body.appendChild(m);
        }
        if (!document.getElementById('st-clock-ringing-overlay')) {
            const ov = document.createElement('div');
            ov.id = 'st-clock-ringing-overlay';
            ov.className = 'fixed inset-0 z-[200050] hidden flex-col items-center justify-between p-6 bg-gradient-to-b from-[#070712] via-[#111329] to-[#070712] text-white select-none';
            ov.innerHTML = `
                <div class="text-center pt-10 space-y-2 w-full max-w-sm">
                    <div id="st-ring-badge" class="text-xs font-bold uppercase tracking-[0.2em] text-indigo-300/90">Alarm</div>
                    <div id="st-ring-time" class="text-6xl sm:text-7xl font-light tabular-nums tracking-tight">07:00</div>
                    <div id="st-ring-date" class="text-xs sm:text-sm text-slate-300 font-medium"></div>
                    <h2 id="st-ring-title" class="text-xl sm:text-2xl font-bold pt-4 break-words">Alarm</h2>
                    <p id="st-ring-sub" class="text-xs text-indigo-200/80 truncate"></p>
                </div>
                <div class="w-full max-w-sm flex flex-col items-center gap-6 pb-8">
                    <div class="w-full flex items-center justify-between gap-2 px-1">
                        <button id="st-ring-snooze-btn" type="button" onclick="window.STClockEngine.snoozeRinging()" class="text-xs font-bold text-indigo-200 bg-white/10 hover:bg-white/20 px-4 py-2.5 rounded-full cursor-pointer">← Zzz Snooze</button>
                        <div id="st-ring-swipe-handle" title="Swipe left to Snooze, right to Dismiss" class="w-20 h-20 rounded-full bg-indigo-500/25 border-2 border-indigo-300/80 flex items-center justify-center shadow-[0_0_32px_rgba(99,102,241,0.55)] animate-pulse cursor-grab active:cursor-grabbing touch-none">
                            <span class="text-3xl">⏰</span>
                        </div>
                        <button type="button" aria-label="Close alarm" onclick="window.STClockEngine.dismissRinging()" class="text-xs font-bold text-rose-100 bg-rose-600/80 hover:bg-rose-600 px-4 py-2.5 rounded-full cursor-pointer">Dismiss →</button>
                    </div>
                    <p id="st-ring-swipe-hint" class="text-[11px] text-slate-400">बाएँ स्वाइप: Snooze (Zzz) &nbsp;•&nbsp; दाएँ स्वाइप: Dismiss</p>
                </div>
            `;
            document.body.appendChild(ov);
            // Smooth touch/pointer swipe on the pulsing center handle
            const handle = ov.querySelector('#st-ring-swipe-handle');
            if (handle) {
                let startX = 0;
                let dragging = false;
                const canSnoozeNow = () => {
                    if (!activeRingingItem) return true;
                    const it = activeRingingItem.item || {};
                    if (it.snoozeEnabled === false) return false;
                    return (activeRingingItem.snoozeLeft ?? 1) > 0;
                };
                handle.addEventListener('pointerdown', (e) => {
                    dragging = true;
                    startX = e.clientX;
                    handle.setPointerCapture && handle.setPointerCapture(e.pointerId);
                });
                handle.addEventListener('pointermove', (e) => {
                    if (!dragging) return;
                    const minDx = canSnoozeNow() ? -120 : 0;
                    const dx = Math.max(minDx, Math.min(120, e.clientX - startX));
                    handle.style.transform = `translateX(${dx}px)`;
                });
                const endDrag = (e) => {
                    if (!dragging) return;
                    dragging = false;
                    const dx = (e.clientX || startX) - startX;
                    handle.style.transform = '';
                    if (dx <= -70 && canSnoozeNow()) window.STClockEngine.snoozeRinging();
                    else if (dx >= 70) window.STClockEngine.dismissRinging();
                };
                handle.addEventListener('pointerup', endDrag);
                handle.addEventListener('pointercancel', endDrag);
            }
        }
    };

    const renderClockPage = () => {
        const root = document.getElementById('clock-page-root');
        if (!root) return;
        ensureClockModalsExist();
        const cd = ensureClockData();
        const hi = isHindi();
        const nextUp = getNextUpcomingClockSummary();
        const nextLabelRaw = nextUp ? (nextUp.item.label || nextUp.item.title || '') : '';
        const nextLabelShort = nextLabelRaw.length > 22 ? nextLabelRaw.slice(0, 21) + '…' : nextLabelRaw;

        const nextLineHtml = nextUp
            ? `<div class="mt-1.5 flex items-center justify-center sm:justify-start gap-1.5 text-[11px] sm:text-xs font-semibold text-indigo-100/95 min-w-0">
                    <span class="shrink-0">⏰</span>
                    <span class="truncate">${hi ? 'अगला:' : 'Next:'} <strong class="tabular-nums text-white">${esc(formatClockTime(nextUp.item.time, cd.settings.format24h))}</strong>${nextLabelShort ? ` · ${esc(nextLabelShort)}` : ''} · <span class="text-emerald-300 tabular-nums">${esc(formatCountdownShort(nextUp.ts))}</span></span>
               </div>`
            : `<div class="mt-1.5 text-[11px] sm:text-xs font-medium text-indigo-200/80">${hi ? 'कोई सक्रिय अलार्म सेट नहीं है' : 'No active alarm scheduled'}</div>`;

        const tabs = [
            { id: 'alarms', icon: '⏰', label: hi ? 'अलार्म' : 'Alarm', count: cd.alarms.filter(a => a.enabled).length },
            { id: 'reminders', icon: '🔔', label: hi ? 'रिमाइंडर' : 'Reminder', count: cd.reminders.filter(r => r.enabled).length },
            { id: 'timer', icon: '⏲️', label: hi ? 'टाइमर' : 'Timer', count: timerState.running ? 1 : 0 },
            { id: 'stopwatch', icon: '⏱️', label: hi ? 'स्टॉपवॉच' : 'Stopwatch', count: 0 },
            { id: 'settings', icon: '⚙️', label: hi ? 'सेटिंग्स' : 'Settings', count: 0 }
        ];
        const activeTabObj = tabs.find(t => t.id === clockSubTab) || tabs[0];

        const bodyHtml = clockSubTab === 'alarms'
            ? renderAlarmsTab(cd, hi)
            : clockSubTab === 'reminders'
                ? renderRemindersTab(cd, hi)
                : clockSubTab === 'timer'
                    ? renderTimerTab(hi)
                    : clockSubTab === 'stopwatch'
                        ? renderStopwatchTab(hi)
                        : renderClockSettingsTab(cd, hi);

        root.innerHTML = `
            <div class="max-w-4xl mx-auto space-y-3.5 pb-6">
                <!-- Compact OneUI Hero Live Clock Card + Clean Single-Line Next Alarm -->
                <div class="px-4 py-3.5 sm:px-5 sm:py-4 rounded-3xl bg-gradient-to-br from-indigo-950 via-slate-900 to-indigo-950 text-white shadow-md border border-indigo-400/20 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2 text-center sm:text-left">
                    <div class="min-w-0 flex-1">
                        <div class="flex items-baseline justify-center sm:justify-start gap-2.5 flex-wrap">
                            <div id="st-clock-live-time" class="text-[28px] sm:text-4xl font-extrabold tracking-tight tabular-nums leading-none">--:--:--</div>
                            <div id="st-clock-live-date" class="text-[11px] sm:text-xs text-indigo-200/90 font-medium truncate"></div>
                        </div>
                        ${nextLineHtml}
                    </div>
                </div>

                <!-- Top 5-Tab Bar (Alarm, Reminder, Timer, Stopwatch, Settings — No World Clock) -->
                <div class="space-y-1">
                    <div class="grid grid-cols-5 gap-1 p-1 rounded-2xl bg-slate-100 dark:bg-slate-800/80 border border-slate-200/80 dark:border-slate-700/70">
                        ${tabs.map(t => `
                            <button type="button" onclick="window.STClockEngine.setTab('${t.id}')" title="${esc(t.label)}" aria-label="${esc(t.label)}" class="relative min-h-[44px] px-1 sm:px-2 py-1.5 rounded-xl text-xs font-extrabold flex items-center justify-center gap-1 transition cursor-pointer ${clockSubTab === t.id ? 'bg-white dark:bg-slate-900 text-indigo-600 dark:text-indigo-300 shadow-sm' : 'text-slate-600 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white'}">
                                <span class="text-lg sm:text-sm leading-none">${t.icon}</span>
                                <span class="hidden sm:inline">${t.label}</span>
                                ${t.count > 0 ? `<span class="inline-flex items-center justify-center min-w-[15px] h-[15px] px-1 rounded-full bg-indigo-600 text-white text-[9px] font-black">${t.count}</span>` : ''}
                            </button>
                        `).join('')}
                    </div>
                    <div class="sm:hidden text-center text-[11px] font-extrabold tracking-wide text-indigo-600 dark:text-indigo-300">
                        ${esc(activeTabObj.label)}
                    </div>
                </div>

                <!-- Active Sub-Tab Body -->
                <div>${bodyHtml}</div>
            </div>
        `;

        syncMultiSelectBottomBar(hi);
        updateLiveHeroClock();
        if (!clockLiveInterval) {
            clockLiveInterval = setInterval(updateLiveHeroClock, 1000);
        }
        if (typeof lucide !== 'undefined' && lucide.createIcons) {
            try { lucide.createIcons(); } catch (_) {}
        }
    };

    const tickStopwatchDisplay = () => {
        if (!swRunning) return;
        const el = document.getElementById('st-stopwatch-display');
        if (el) el.textContent = formatStopwatch(getStopwatchCurrentMs());
        swRafId = requestAnimationFrame(tickStopwatchDisplay);
    };

    const triggerWebRinging = (item, kind, snoozeLeftOverride) => {
        ensureClockModalsExist();
        const cd = ensureClockData();
        const defaultCount = Number(item.snoozeCount || cd.settings.defaultSnoozeCount || 3);
        const snoozeLeft = typeof snoozeLeftOverride === 'number' ? snoozeLeftOverride : defaultCount;
        const canSnooze = item.snoozeEnabled !== false && snoozeLeft > 0;
        activeRingingItem = { item, kind, snoozeLeft };
        const ov = document.getElementById('st-clock-ringing-overlay');
        if (ov) {
            const badge = document.getElementById('st-ring-badge');
            const tm = document.getElementById('st-ring-time');
            const tt = document.getElementById('st-ring-title');
            const sub = document.getElementById('st-ring-sub');
            const dateEl = document.getElementById('st-ring-date');
            const snoozeBtn = document.getElementById('st-ring-snooze-btn');
            const hintEl = document.getElementById('st-ring-swipe-hint');
            if (badge) badge.textContent = kind === 'alarm' ? 'Study Tracker Alarm' : 'Study Tracker Reminder';
            if (tm) tm.textContent = formatClockTime(item.time, cd.settings.format24h);
            if (dateEl) dateEl.textContent = new Date().toLocaleDateString(isHindi() ? 'hi-IN' : 'en-IN', { weekday: 'short', day: 'numeric', month: 'short' });
            if (tt) tt.textContent = item.label || item.title || 'Alarm';
            if (sub) sub.textContent = item.notes || '';
            if (snoozeBtn) {
                const mins = Number(item.snoozeMinutes || cd.settings.defaultSnooze || 10);
                snoozeBtn.style.visibility = canSnooze ? 'visible' : 'hidden';
                snoozeBtn.textContent = `← Zzz ${mins}m (${snoozeLeft}x)`;
            }
            if (hintEl) {
                hintEl.innerHTML = canSnooze
                    ? 'बाएँ स्वाइप: Snooze (Zzz) &nbsp;•&nbsp; दाएँ स्वाइप: Dismiss'
                    : 'दाएँ स्वाइप: Dismiss';
            }
            ov.classList.remove('hidden');
            ov.classList.add('flex');
        }
        const effectiveTone = kind === 'reminder'
            ? (item.toneMode === 'global' ? cd.settings.defaultReminderTone : (item.tone || cd.settings.defaultReminderTone))
            : (item.toneMode === 'global' ? cd.settings.defaultTone : (item.tone || cd.settings.defaultTone));
        previewTone(effectiveTone, true);
        try {
            if (typeof window.__stSendDesktopNotifV248 === 'function') {
                const nTitle = kind === 'alarm' ? ('⏰ ' + (item.label || 'Study Tracker Alarm')) : ('🔔 ' + (item.title || item.label || 'Study Tracker Reminder'));
                const nBody = (item.notes || formatClockTime(item.time, cd.settings.format24h));
                window.__stSendDesktopNotifV248(nTitle, nBody, { tab: 'clock', subTab: kind === 'alarm' ? 'alarms' : 'reminders', itemId: item.id || '', tag: 'st_clock_' + (item.id || Date.now()) });
            }
        } catch (_) {}
        try {
            if (item.vibration !== false && navigator.vibrate) navigator.vibrate([400, 200, 400, 200, 400]);
        } catch (_) {}
    };

    const checkWebClockDue = () => {
        // When inside Android APK, native AlarmManager rings alarms reliably; still evaluate silent pre-alarm on Web/PC PWA
        const cd = ensureClockData();
        const now = new Date();
        const nowMs = now.getTime();
        const hhmm = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`;
        const today = getTodayISO();
        const dow = now.getDay();

        (cd.alarms || []).forEach(a => {
            if (!a || !a.enabled) return;

            // Silent 20-minute pre-alarm countdown notification on PC PWA / Web
            if (!hasAndroidBridge()) {
                const nextMs = computeNextTriggerMs(a, false);
                if (nextMs && nextMs > nowMs + 60_000 && nextMs - nowMs <= 20 * 60 * 1000) {
                    const preKey = `pre_${a.id}_${Math.floor(nextMs / 60000)}`;
                    if (!firedPreAlarmKeys.has(preKey)) {
                        firedPreAlarmKeys.add(preKey);
                        try {
                            if (typeof window.__stSendDesktopNotifV248 === 'function') {
                                const minsLeft = Math.max(1, Math.round((nextMs - nowMs) / 60000));
                                window.__stSendDesktopNotifV248(
                                    '⏰ ' + (a.label || 'Upcoming Alarm'),
                                    `${formatClockTime(a.time, cd.settings.format24h)} (${minsLeft} min)`,
                                    { tab: 'clock', subTab: 'alarms', itemId: a.id || '', tag: 'st_pre_' + a.id, silent: true }
                                );
                            }
                        } catch (_) {}
                    }
                }
            }

            if (a.time !== hhmm) return;
            if (Array.isArray(a.skippedDates) && a.skippedDates.includes(today)) return;
            const isRepA = (a.repeatMode === 'cycle14' && Array.isArray(a.cycleDays) && a.cycleDays.length > 0) || (Array.isArray(a.days) && a.days.length > 0);
            if (!isRepA && a.date && /^\d{4}-\d{2}-\d{2}$/.test(String(a.date).trim()) && String(a.date).trim() !== today) return;
            if (isRepA && a.date && /^\d{4}-\d{2}-\d{2}$/.test(String(a.date).trim()) && today < String(a.date).trim()) return;
            const matchesTodayA = (window.stRoutineCycleV219 && typeof window.stRoutineCycleV219.matchesRepeatSchedule === 'function')
                ? window.stRoutineCycleV219.matchesRepeatSchedule(a, now)
                : (!Array.isArray(a.days) || a.days.length === 0 || a.days.includes(dow));
            if (!matchesTodayA) return;
            const key = `alarm_${a.id}_${today}_${hhmm}`;
            if (firedMinuteKeys.has(key)) return;
            firedMinuteKeys.add(key);
            if (!isRepA) {
                a.enabled = false;
                saveAppData();
            }
            if (!hasAndroidBridge()) {
                triggerWebRinging(a, 'alarm');
            }
        });

        (cd.reminders || []).forEach(r => {
            if (!r || !r.enabled) return;
            if (r.time !== hhmm) return;
            if (Array.isArray(r.skippedDates) && r.skippedDates.includes(today)) return;
            if (r.repeatMode === 'cycle14' || r.repeat === 'custom') {
                const matchesTodayR = (window.stRoutineCycleV219 && typeof window.stRoutineCycleV219.matchesRepeatSchedule === 'function')
                    ? window.stRoutineCycleV219.matchesRepeatSchedule(r, now)
                    : true;
                if (!matchesTodayR) return;
            } else if (r.date && r.repeat === 'once' && r.date !== today) {
                return;
            }
            const key = `rem_${r.id}_${today}_${hhmm}`;
            if (firedMinuteKeys.has(key)) return;
            firedMinuteKeys.add(key);
            if (r.repeat === 'once' && r.repeatMode !== 'cycle14') {
                r.enabled = false;
                saveAppData();
            }
            if (!hasAndroidBridge()) {
                triggerWebRinging(r, 'reminder');
            }
        });
    };

    let pendingConfirmDeleteCb = null;
    window.STClockEngine = {
        setTab(tab) {
            clockMS.active = false;
            clockMS.selected.clear();
            syncMultiSelectBottomBar(isHindi());
            clockSubTab = tab;
            renderClockPage();
        },
        enterMultiSelect(kind) {
            clockMS.active = true;
            clockMS.kind = kind || 'alarms';
            clockMS.selected.clear();
            renderClockPage();
        },
        exitMultiSelect() {
            clockMS.active = false;
            clockMS.selected.clear();
            syncMultiSelectBottomBar(isHindi());
            renderClockPage();
        },
        toggleSelectItem(id) {
            if (clockMS.suppressClickUntil && Date.now() < clockMS.suppressClickUntil) return;
            const k = String(id);
            if (clockMS.selected.has(k)) clockMS.selected.delete(k);
            else clockMS.selected.add(k);
            renderClockPage();
        },
        toggleSelectAll() {
            const cd = ensureClockData();
            const src = clockMS.kind === 'timers'
                ? (cd.timers || []).filter(t => t && !t.deleted)
                : (clockMS.kind === 'reminders' ? (cd.reminders || []) : (cd.alarms || []));
            const vis = src.map(x => String(x.id));
            const allSel = vis.length > 0 && vis.every(id => clockMS.selected.has(id));
            if (allSel) clockMS.selected.clear();
            else vis.forEach(id => clockMS.selected.add(id));
            renderClockPage();
        },
        openConfirmDeleteDialog(msgText, onConfirm) {
            ensureClockModalsExist();
            const hi = isHindi();
            pendingConfirmDeleteCb = typeof onConfirm === 'function' ? onConfirm : null;
            let wrap = document.getElementById('st-clock-confirm-modal-v2192');
            if (!wrap) {
                wrap = document.createElement('div');
                wrap.id = 'st-clock-confirm-modal-v2192';
                wrap.className = 'fixed inset-0 z-[120] hidden items-center justify-center bg-black/65 backdrop-blur-sm p-4';
                wrap.onclick = (e) => { if (e.target === wrap) window.STClockEngine.closeConfirmDeleteDialog(); };
                document.body.appendChild(wrap);
            }
            wrap.innerHTML = `
                <div class="w-full max-w-sm rounded-3xl bg-white dark:bg-[#1f1f23] border border-slate-200 dark:border-slate-700/80 shadow-2xl p-5 sm:p-6 space-y-5">
                    <div class="space-y-1.5">
                        <h3 class="text-base sm:text-lg font-bold text-slate-900 dark:text-white">${hi ? 'क्या आप वाकई हटाना चाहते हैं?' : 'Are you sure you want to delete?'}</h3>
                        <p class="text-xs sm:text-sm text-slate-600 dark:text-slate-300 leading-relaxed">${esc(msgText || (hi ? 'चयनित आइटम हमेशा के लिए हटा दिए जाएंगे।' : 'Selected items will be permanently deleted.'))}</p>
                    </div>
                    <div class="grid grid-cols-2 gap-3">
                        <button type="button" onclick="window.STClockEngine.closeConfirmDeleteDialog()" class="min-h-[44px] rounded-full bg-slate-100 dark:bg-slate-800 hover:bg-slate-200 dark:hover:bg-slate-700 text-slate-800 dark:text-slate-200 font-bold text-sm cursor-pointer">${hi ? 'रद्द करें' : 'Cancel'}</button>
                        <button type="button" onclick="window.STClockEngine.executeConfirmDeleteDialog()" class="min-h-[44px] rounded-full bg-rose-600 hover:bg-rose-700 text-white font-bold text-sm cursor-pointer">${hi ? 'डिलीट करें' : 'Delete'}</button>
                    </div>
                </div>
            `;
            wrap.classList.remove('hidden');
            wrap.classList.add('flex');
        },
        closeConfirmDeleteDialog() {
            pendingConfirmDeleteCb = null;
            const wrap = document.getElementById('st-clock-confirm-modal-v2192');
            if (wrap) { wrap.classList.add('hidden'); wrap.classList.remove('flex'); }
        },
        executeConfirmDeleteDialog() {
            const cb = pendingConfirmDeleteCb;
            this.closeConfirmDeleteDialog();
            if (typeof cb === 'function') cb();
        },
        confirmDeleteSelected() {
            if (clockMS.selected.size === 0) return;
            const hi = isHindi();
            const ids = Array.from(clockMS.selected);
            const kind = clockMS.kind;
            const msg = hi
                ? `क्या आप वाकई ${ids.length} ${kind === 'timers' ? 'टाइमर' : (kind === 'reminders' ? 'रिमाइंडर' : 'अलार्म')} को हमेशा के लिए डिलीट करना चाहते हैं? (रिपीटिंग अलार्म भी पूरा डिलीट हो जाएगा।)`
                : `Permanently delete ${ids.length} selected ${kind === 'timers' ? 'timer' : (kind === 'reminders' ? 'reminder' : 'alarm')}${ids.length > 1 ? 's' : ''}? Repeating alarms will be completely deleted.`;
            this.openConfirmDeleteDialog(msg, () => {
                const cd = ensureClockData();
                ids.forEach(idStr => {
                    if (kind === 'timers') {
                        cd.timers = (cd.timers || []).filter(x => String(x.id) !== idStr);
                    } else if (kind === 'reminders') {
                        cd.reminders = (cd.reminders || []).filter(x => String(x.id) !== idStr);
                    } else {
                        cd.alarms = (cd.alarms || []).filter(x => String(x.id) !== idStr);
                    }
                    if (!Array.isArray(cd.deletedIds)) cd.deletedIds = [];
                    if (!cd.deletedIds.includes(idStr)) cd.deletedIds.push(idStr);
                    markClockTombstone(idStr, true);
                });
                if (cd.deletedIds && cd.deletedIds.length > 400) cd.deletedIds = cd.deletedIds.slice(-400);
                clockMS.active = false;
                clockMS.selected.clear();
                syncMultiSelectBottomBar(hi);
                saveAppData(true);
                renderClockPage();
                toast(hi ? 'स्थायी रूप से डिलीट किया गया।' : 'Deleted permanently.', 'info');
            });
        },
        pickTimerWheelVal(col, val) {
            const el = document.getElementById('st-timer-wheel-' + col);
            if (!el) return;
            el.dataset.val = String(val);
            el.scrollTo({ top: Number(val) * 56, behavior: 'smooth' });
            el.querySelectorAll('.st-timer-wheel-item').forEach(btn => {
                btn.classList.toggle('active', Number(btn.dataset.tval) === Number(val));
            });
            const h = parseInt(document.getElementById('st-timer-wheel-h')?.dataset.val || '0', 10) || 0;
            const m = parseInt(document.getElementById('st-timer-wheel-m')?.dataset.val || '0', 10) || 0;
            const s = parseInt(document.getElementById('st-timer-wheel-s')?.dataset.val || '0', 10) || 0;
            const total = h * 3600 + m * 60 + s;
            timerState.mode = 'custom';
            timerState.customMinutes = Math.floor(total / 60);
            timerState.customSeconds = total % 60;
            timerState.totalSeconds = total > 0 ? total : 60;
            timerState.remainingSeconds = total;
            saveTimerState();
        },
        openAddTimerPresetModal() {
            ensureClockModalsExist();
            const hi = isHindi();
            const card = document.getElementById('st-clock-editor-card');
            card.innerHTML = `
                <div class="space-y-4 text-sm">
                    <div class="flex items-center justify-between">
                        <h3 class="text-base sm:text-lg font-bold text-slate-900 dark:text-white">${hi ? 'नया टाइमर जोड़ें' : 'Add timer preset'}</h3>
                        <button type="button" onclick="window.STClockEngine.closeModal()" class="p-1.5 text-slate-400 hover:text-slate-700 cursor-pointer">✕</button>
                    </div>
                    <form onsubmit="window.STClockEngine.saveTimerPreset(event)" class="space-y-3">
                        <div class="grid grid-cols-3 gap-2">
                            <div>
                                <label class="block text-xs font-bold text-slate-500 mb-1">${hi ? 'घंटे (H)' : 'Hours (H)'}</label>
                                <input id="st-tp-h" type="number" min="0" max="99" value="0" class="w-full min-h-[44px] px-3 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-300 dark:border-slate-700 font-bold text-center tabular-nums">
                            </div>
                            <div>
                                <label class="block text-xs font-bold text-slate-500 mb-1">${hi ? 'मिनट (M)' : 'Minutes (M)'}</label>
                                <input id="st-tp-m" type="number" min="0" max="59" value="25" class="w-full min-h-[44px] px-3 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-300 dark:border-slate-700 font-bold text-center tabular-nums">
                            </div>
                            <div>
                                <label class="block text-xs font-bold text-slate-500 mb-1">${hi ? 'सेकंड (S)' : 'Seconds (S)'}</label>
                                <input id="st-tp-s" type="number" min="0" max="59" value="0" class="w-full min-h-[44px] px-3 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-300 dark:border-slate-700 font-bold text-center tabular-nums">
                            </div>
                        </div>
                        <div>
                            <label class="block text-xs font-bold text-slate-500 mb-1">${hi ? 'नाम (वैकल्पिक)' : 'Label (optional)'}</label>
                            <input id="st-tp-label" type="text" maxlength="40" placeholder="${hi ? 'उदा. Physics Revision' : 'e.g. Study / Physics'}" class="w-full min-h-[44px] px-3 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-300 dark:border-slate-700 font-semibold">
                        </div>
                        <div class="grid grid-cols-2 gap-2.5 pt-2">
                            <button type="button" onclick="window.STClockEngine.closeModal()" class="min-h-[44px] rounded-full bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-200 font-bold cursor-pointer">${hi ? 'रद्द करें' : 'Cancel'}</button>
                            <button type="submit" class="min-h-[44px] rounded-full bg-indigo-600 hover:bg-indigo-700 text-white font-bold cursor-pointer">${hi ? 'सेव करें' : 'Save'}</button>
                        </div>
                    </form>
                </div>
            `;
            const m = document.getElementById('st-clock-editor-modal');
            m.classList.remove('hidden');
            m.classList.add('flex');
        },
        saveTimerPreset(ev) {
            if (ev && ev.preventDefault) ev.preventDefault();
            const h = Math.max(0, Math.min(99, parseInt(document.getElementById('st-tp-h')?.value || '0', 10) || 0));
            const mn = Math.max(0, Math.min(59, parseInt(document.getElementById('st-tp-m')?.value || '0', 10) || 0));
            const sc = Math.max(0, Math.min(59, parseInt(document.getElementById('st-tp-s')?.value || '0', 10) || 0));
            const totalSec = h * 3600 + mn * 60 + sc;
            if (totalSec <= 0) {
                toast(isHindi() ? 'कम से कम 1 सेकंड चुनें।' : 'Please enter at least 1 second.', 'warning');
                return;
            }
            const labelRaw = String(document.getElementById('st-tp-label')?.value || '').trim();
            const label = labelRaw || (totalSec >= 3600 && totalSec % 3600 === 0 ? `${totalSec / 3600}h` : `${Math.max(1, Math.round(totalSec / 60))}m`);
            const cd = ensureClockData();
            if (!Array.isArray(cd.timers)) cd.timers = [];
            const id = 'clk_tmr_' + Date.now() + '_' + Math.random().toString(36).slice(2, 6);
            cd.timers.unshift({
                id, label, durationSeconds: totalSec, durationMinutes: Math.max(1, Math.round(totalSec / 60)),
                status: 'idle', createdAt: Date.now(), updatedAt: Date.now()
            });
            markClockTombstone(id, false);
            this.closeModal();
            saveAppData(true);
            renderClockPage();
            toast(isHindi() ? 'टाइमर सेव हो गया!' : 'Timer preset added!', 'success');
        },
        openTimerToneModal() {
            ensureClockModalsExist();
            const hi = isHindi();
            const card = document.getElementById('st-clock-editor-card');
            card.innerHTML = `
                <div class="space-y-4 text-sm">
                    <div class="flex items-center justify-between">
                        <h3 class="text-base sm:text-lg font-bold text-slate-900 dark:text-white">${hi ? 'टाइमर रिंगटोन' : 'Timer ringtone'}</h3>
                        <button type="button" onclick="window.STClockEngine.closeModal()" class="p-1.5 text-slate-400 hover:text-slate-700 cursor-pointer">✕</button>
                    </div>
                    ${renderTonePickerBlock('clock-timer', getSavedTimerTone())}
                    <button type="button" onclick="window.STClockEngine.closeModal()" class="w-full min-h-[44px] rounded-full bg-indigo-600 text-white font-bold cursor-pointer">${hi ? 'हो गया' : 'Done'}</button>
                </div>
            `;
            const m = document.getElementById('st-clock-editor-modal');
            m.classList.remove('hidden');
            m.classList.add('flex');
        },
        toggleOverflowMenu(which, ev) {
            if (ev && ev.stopPropagation) ev.stopPropagation();
            const el = document.getElementById('st-clock-menu-' + which);
            if (!el) return;
            const willOpen = el.classList.contains('hidden');
            this.closeMenus();
            if (willOpen) el.classList.remove('hidden');
        },
        closeMenus() {
            document.querySelectorAll('[id^="st-clock-menu-"]').forEach(m => m.classList.add('hidden'));
        },
        _syncWheelTime() {
            const hh = Number(document.getElementById('st-wheel-hh')?.dataset.val || 6);
            const mm = Number(document.getElementById('st-wheel-mm')?.dataset.val || 0);
            const ap = String(document.getElementById('st-wheel-ap')?.dataset.val || 'AM');
            let h24 = hh % 12;
            if (ap === 'PM') h24 += 12;
            const out = `${String(h24).padStart(2, '0')}:${String(mm).padStart(2, '0')}`;
            const hidden = document.getElementById('st-alarm-time');
            if (hidden) hidden.value = out;
        },
        pickWheelVal(col, val) {
            const wrap = document.getElementById('st-wheel-' + col);
            if (!wrap) return;
            wrap.dataset.val = String(val);
            wrap.querySelectorAll('.st-clock-wheel-item').forEach(btn => {
                btn.classList.toggle('active', String(btn.dataset.val) === String(val));
            });
            const active = wrap.querySelector('.st-clock-wheel-item.active');
            if (active && typeof active.scrollIntoView === 'function') {
                active.scrollIntoView({ block: 'center', behavior: 'smooth' });
            }
            this._syncWheelTime();
        },
        openAlarmModal(editId) {
            if (clockMS.suppressClickUntil && Date.now() < clockMS.suppressClickUntil) return;
            ensureClockModalsExist();
            const cd = ensureClockData();
            const hi = isHindi();
            const existing = editId ? cd.alarms.find(a => a.id === editId) : null;
            const days = existing && Array.isArray(existing.days) ? existing.days : [1, 2, 3, 4, 5, 6];
            const toneMode = existing?.toneMode === 'global' ? 'global' : 'custom';
            const tone = existing ? normalizeTone(existing.tone) : normalizeTone(cd.settings.defaultTone);
            const initTime = existing ? String(existing.time || '06:00') : '06:00';
            const [rawH, rawM] = initTime.split(':').map(n => parseInt(n, 10) || 0);
            const initAp = rawH >= 12 ? 'PM' : 'AM';
            const initH12 = rawH % 12 || 12;
            const snoozeEnabled = existing ? existing.snoozeEnabled !== false : true;
            const snoozeCount = Number(existing?.snoozeCount || cd.settings.defaultSnoozeCount || 3);
            const snoozeMins = Number(existing?.snoozeMinutes || cd.settings.defaultSnooze || 10);
            const deleteAfterOff = Boolean(existing?.deleteAfterOff);
            const card = document.getElementById('st-clock-editor-card');
            card.innerHTML = `
                <div class="flex items-center justify-between mb-3">
                    <h3 class="text-base sm:text-lg font-black text-slate-900 dark:text-white">${existing ? (hi ? 'अलार्म एडिट करें' : 'Edit Alarm') : (hi ? 'नया अलार्म' : 'New Alarm')}</h3>
                    <button type="button" onclick="window.STClockEngine.closeModal()" class="p-1.5 rounded-lg text-slate-400 hover:text-slate-700 dark:hover:text-slate-200 cursor-pointer">✕</button>
                </div>
                <form onsubmit="window.STClockEngine.saveAlarm(event)" class="space-y-3 text-xs sm:text-sm">
                    <input type="hidden" id="st-alarm-id" value="${esc(existing ? existing.id : '')}">
                    <input type="hidden" id="st-alarm-time" value="${esc(initTime)}">
                    <!-- Smooth OneUI Wheel Time Picker -->
                    <div class="rounded-2xl bg-slate-50 dark:bg-slate-800/70 border border-slate-200/80 dark:border-slate-700 px-3 py-1">
                        <div class="grid grid-cols-3 gap-1 items-center">
                            <div id="st-wheel-hh" data-val="${initH12}" class="st-clock-wheel-col">
                                ${Array.from({ length: 12 }, (_, i) => i + 1).map(h => `<div class="st-clock-wheel-item ${h === initH12 ? 'active' : ''}" data-val="${h}" onclick="window.STClockEngine.pickWheelVal('hh', ${h})">${String(h).padStart(2, '0')}</div>`).join('')}
                            </div>
                            <div id="st-wheel-mm" data-val="${rawM}" class="st-clock-wheel-col">
                                ${Array.from({ length: 60 }, (_, m) => m).map(m => `<div class="st-clock-wheel-item ${m === rawM ? 'active' : ''}" data-val="${m}" onclick="window.STClockEngine.pickWheelVal('mm', ${m})">${String(m).padStart(2, '0')}</div>`).join('')}
                            </div>
                            <div id="st-wheel-ap" data-val="${initAp}" class="st-clock-wheel-col">
                                ${['AM', 'PM'].map(ap => `<div class="st-clock-wheel-item ${ap === initAp ? 'active' : ''}" data-val="${ap}" onclick="window.STClockEngine.pickWheelVal('ap', '${ap}')">${ap}</div>`).join('')}
                            </div>
                        </div>
                    </div>
                    <div class="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
                        <div>
                            <label class="block font-bold text-slate-700 dark:text-slate-300 mb-1">${hi ? 'लेबल (Label)' : 'Label'}</label>
                            <input type="text" id="st-alarm-label" value="${esc(existing ? existing.label : '')}" placeholder="${hi ? 'उदा. Morning Study' : 'e.g. Morning Study'}" class="w-full min-h-[42px] px-3 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-300 dark:border-slate-700 font-semibold">
                        </div>
                        <div>
                            <label class="block font-bold text-slate-700 dark:text-slate-300 mb-1">${hi ? 'तारीख़ (वैकल्पिक)' : 'Date (optional)'}</label>
                            <input type="date" id="st-alarm-date" value="${esc(existing?.date || '')}" class="w-full min-h-[42px] px-3 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-300 dark:border-slate-700 font-semibold">
                        </div>
                    </div>
                    <div>
                        <label class="block font-bold text-slate-700 dark:text-slate-300 mb-1.5">${hi ? 'दोहराव (7-दिन / 14-दिन साइकिल)' : 'Repeat (7-Day / 14-Day Cycle)'}</label>
                        ${window.stRoutineCycleV219
                            ? window.stRoutineCycleV219.renderDualDayPickerHtml('clk_alm', {
                                isHi: hi,
                                repeatMode: existing?.repeatMode || 'weekly',
                                repeatDays: days,
                                cycleDays: existing?.cycleDays || []
                            })
                            : `<div class="grid grid-cols-7 gap-1.5">${DAY_LABELS.map((d, idx) => `<label class="flex flex-col items-center justify-center min-h-[42px] rounded-xl border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-slate-800 cursor-pointer text-[11px] font-extrabold"><input type="checkbox" class="st-alarm-day-cb mb-0.5 accent-indigo-600" value="${idx}" ${days.includes(idx) ? 'checked' : ''}><span>${d}</span></label>`).join('')}</div>`}
                    </div>
                    <div class="rounded-2xl bg-slate-50 dark:bg-slate-800/60 border border-slate-200 dark:border-slate-700 p-3 space-y-2.5">
                        <label class="flex items-center justify-between cursor-pointer">
                            <span class="font-bold text-slate-700 dark:text-slate-200">💤 ${hi ? 'स्नूज़ (Snooze)' : 'Snooze'}</span>
                            <input type="checkbox" id="st-alarm-snooze-enabled" ${snoozeEnabled ? 'checked' : ''} onchange="const off=!this.checked; const s1=document.getElementById('st-alarm-snooze'); const s2=document.getElementById('st-alarm-snooze-count'); if(s1) s1.disabled=off; if(s2) s2.disabled=off; const row=document.getElementById('st-alarm-snooze-row'); if(row) row.classList.toggle('opacity-45', off);" class="w-5 h-5 accent-indigo-600">
                        </label>
                        <div id="st-alarm-snooze-row" class="grid grid-cols-2 gap-2 ${snoozeEnabled ? '' : 'opacity-45'}">
                            <select id="st-alarm-snooze" ${snoozeEnabled ? '' : 'disabled'} class="min-h-[40px] px-2.5 rounded-xl bg-white dark:bg-slate-900 border border-slate-300 dark:border-slate-700 text-xs font-bold disabled:cursor-not-allowed">
                                ${[1, 3, 5, 10, 15, 20, 30].map(m => `<option value="${m}" ${snoozeMins === m ? 'selected' : ''}>${m} ${hi ? 'मिनट' : 'min'}</option>`).join('')}
                            </select>
                            <select id="st-alarm-snooze-count" ${snoozeEnabled ? '' : 'disabled'} class="min-h-[40px] px-2.5 rounded-xl bg-white dark:bg-slate-900 border border-slate-300 dark:border-slate-700 text-xs font-bold disabled:cursor-not-allowed">
                                ${[2, 3, 5, 10].map(c => `<option value="${c}" ${snoozeCount === c ? 'selected' : ''}>${c} ${hi ? 'बार' : 'times'}</option>`).join('')}
                            </select>
                        </div>
                    </div>
                    <div class="grid grid-cols-1 sm:grid-cols-2 gap-2">
                        <label class="flex items-center justify-between p-3 rounded-xl bg-slate-50 dark:bg-slate-800/60 border border-slate-200 dark:border-slate-700 cursor-pointer">
                            <span class="font-bold text-xs text-slate-700 dark:text-slate-200">📳 ${hi ? 'वाइब्रेशन' : 'Vibrate'}</span>
                            <input type="checkbox" id="st-alarm-vibrate" ${(!existing || existing.vibration !== false) ? 'checked' : ''} class="w-5 h-5 accent-indigo-600">
                        </label>
                        <label class="flex items-center justify-between p-3 rounded-xl bg-slate-50 dark:bg-slate-800/60 border border-slate-200 dark:border-slate-700 cursor-pointer">
                            <span class="font-bold text-xs text-slate-700 dark:text-slate-200">🗑️ ${hi ? 'बंद होते ही डिलीट' : 'Delete after off'}</span>
                            <input type="checkbox" id="st-alarm-delete-after-off" ${deleteAfterOff ? 'checked' : ''} class="w-5 h-5 accent-indigo-600">
                        </label>
                    </div>
                    <div class="space-y-1.5">
                        <div class="flex items-center justify-between">
                            <label class="font-bold text-xs text-slate-700 dark:text-slate-300">♪ ${hi ? 'रिंगटोन मोड' : 'Ringtone Mode'}</label>
                            <select id="st-alarm-tone-mode" onchange="document.getElementById('st-alarm-custom-tone-wrap')?.classList.toggle('hidden', this.value === 'global')" class="min-h-[34px] px-2.5 rounded-lg bg-slate-100 dark:bg-slate-800 border border-slate-300 dark:border-slate-700 text-xs font-bold">
                                <option value="global" ${toneMode === 'global' ? 'selected' : ''}>${hi ? 'ग्लोबल डिफ़ॉल्ट टोन' : 'Use global default'}</option>
                                <option value="custom" ${toneMode === 'custom' ? 'selected' : ''}>${hi ? 'इस अलार्म की अलग टोन' : 'Custom for this alarm'}</option>
                            </select>
                        </div>
                        <div id="st-alarm-custom-tone-wrap" class="${toneMode === 'global' ? 'hidden' : ''}">
                            ${renderTonePickerBlock('clock-alarm', tone)}
                        </div>
                    </div>
                    <div class="flex items-center gap-2 pt-2">
                        ${existing ? `<button type="button" onclick="window.STClockEngine.deleteAlarm('${esc(existing.id)}')" aria-label="Delete alarm" class="min-h-[44px] px-4 rounded-full bg-rose-50 dark:bg-rose-950/60 text-rose-600 dark:text-rose-300 border border-rose-200 dark:border-rose-800/70 font-bold cursor-pointer">🗑️</button>` : ''}
                        <button type="button" onclick="window.STClockEngine.closeModal()" class="min-h-[44px] px-5 rounded-full bg-slate-100 dark:bg-slate-800 font-bold cursor-pointer">${hi ? 'रद्द करें' : 'Cancel'}</button>
                        <button type="submit" class="flex-1 min-h-[44px] px-5 rounded-full bg-indigo-600 hover:bg-indigo-700 text-white font-extrabold shadow-sm cursor-pointer">${hi ? 'सेव करें' : 'Save'}</button>
                    </div>
                </form>
            `;
            const m = document.getElementById('st-clock-editor-modal');
            m.classList.remove('hidden');
            m.classList.add('flex');
            setTimeout(() => {
                ['hh', 'mm', 'ap'].forEach(col => {
                    const wrap = document.getElementById('st-wheel-' + col);
                    if (!wrap) return;
                    const el = wrap.querySelector('.st-clock-wheel-item.active');
                    if (el && el.scrollIntoView) el.scrollIntoView({ block: 'center', behavior: 'auto' });
                    if (!wrap.dataset.wheelScrollBound) {
                        wrap.dataset.wheelScrollBound = '1';
                        let timer = null;
                        wrap.addEventListener('scroll', () => {
                            if (timer) clearTimeout(timer);
                            timer = setTimeout(() => {
                                const items = wrap.querySelectorAll('.st-clock-wheel-item');
                                if (!items.length) return;
                                const idx = Math.max(0, Math.min(items.length - 1, Math.round(wrap.scrollTop / 44)));
                                const picked = items[idx];
                                if (!picked) return;
                                wrap.dataset.val = String(picked.dataset.val);
                                items.forEach((it, i) => it.classList.toggle('active', i === idx));
                                window.STClockEngine._syncWheelTime();
                            }, 90);
                        }, { passive: true });
                    }
                });
            }, 30);
        },
        setModalDays(arr) {
            document.querySelectorAll('.st-alarm-day-cb').forEach(cb => {
                cb.checked = arr.includes(Number(cb.value));
            });
        },
        saveAlarm(ev) {
            if (ev) ev.preventDefault();
            stopAllAudioPreview();
            const cd = ensureClockData();
            const id = (document.getElementById('st-alarm-id')?.value || '').trim();
            const time = (document.getElementById('st-alarm-time')?.value || '06:00').trim();
            const label = (document.getElementById('st-alarm-label')?.value || '').trim() || (isHindi() ? 'स्टडी अलार्म' : 'Study Alarm');
            const date = (document.getElementById('st-alarm-date')?.value || '').trim();
            const snoozeEnabled = Boolean(document.getElementById('st-alarm-snooze-enabled')?.checked);
            const snoozeMinutes = Number(document.getElementById('st-alarm-snooze')?.value) || 10;
            const snoozeCount = Number(document.getElementById('st-alarm-snooze-count')?.value) || 3;
            const vibration = Boolean(document.getElementById('st-alarm-vibrate')?.checked);
            const deleteAfterOff = Boolean(document.getElementById('st-alarm-delete-after-off')?.checked);
            const toneMode = (document.getElementById('st-alarm-tone-mode')?.value || 'custom') === 'global' ? 'global' : 'custom';
            let repeatMode = 'weekly';
            let days = [];
            let cycleDays = [];
            if (window.stRoutineCycleV219 && document.getElementById('clk_alm-dual-picker')) {
                const dp = window.stRoutineCycleV219.readPickerState('clk_alm');
                repeatMode = dp.repeatMode;
                days = dp.repeatMode === 'cycle14' ? Array.from(new Set(dp.cycleDays.map(c => c % 7))).sort((a, b) => a - b) : dp.repeatDays;
                cycleDays = dp.cycleDays;
            } else {
                days = Array.from(document.querySelectorAll('.st-alarm-day-cb:checked')).map(cb => Number(cb.value));
            }
            const tone = toneMode === 'global' ? normalizeTone(cd.settings.defaultTone) : readToneFromPicker('clock-alarm');

            const idx = id ? cd.alarms.findIndex(a => a.id === id) : -1;
            const prevSkips = idx >= 0 && Array.isArray(cd.alarms[idx].skippedDates) ? cd.alarms[idx].skippedDates : [];
            const rec = {
                id: idx >= 0 ? id : ('clk_alm_' + Date.now() + '_' + Math.random().toString(36).slice(2, 6)),
                time, label, date, days, repeatMode, cycleDays, skippedDates: prevSkips,
                snoozeEnabled, snoozeMinutes, snoozeCount, vibration, deleteAfterOff, toneMode, tone,
                enabled: true, updatedAt: Date.now()
            };
            if (idx >= 0) cd.alarms[idx] = rec;
            else cd.alarms.unshift(rec);
            cd.deletedIds = (cd.deletedIds || []).filter(x => String(x) !== String(rec.id));
            markClockTombstone(String(rec.id), false);

            this.closeModal();
            saveAppData(true);
            renderClockPage();
            toast(isHindi() ? '⏰ अलार्म सेव और शेड्यूल हो गया!' : '⏰ Alarm saved & scheduled!', 'success');
        },
        openToggleOffRepeatDialog(alarm) {
            ensureClockModalsExist();
            const hi = isHindi();
            const nextMs = computeNextTriggerMs(alarm, false);
            const nextDateObj = nextMs ? new Date(nextMs) : new Date(Date.now() + 86400000);
            const nextIso = `${nextDateObj.getFullYear()}-${String(nextDateObj.getMonth() + 1).padStart(2, '0')}-${String(nextDateObj.getDate()).padStart(2, '0')}`;
            const tomorrowObj = new Date(Date.now() + 86400000);
            const isTomorrow = nextDateObj.getFullYear() === tomorrowObj.getFullYear() && nextDateObj.getMonth() === tomorrowObj.getMonth() && nextDateObj.getDate() === tomorrowObj.getDate();
            const isToday = nextDateObj.getFullYear() === new Date().getFullYear() && nextDateObj.getMonth() === new Date().getMonth() && nextDateObj.getDate() === new Date().getDate();
            const monthDayStr = nextDateObj.toLocaleDateString(hi ? 'hi-IN' : 'en-US', { month: 'long', day: 'numeric' });
            const relStr = isTomorrow ? (hi ? 'कल' : 'Tomorrow') : (isToday ? (hi ? 'आज' : 'Today') : nextDateObj.toLocaleDateString(hi ? 'hi-IN' : 'en-US', { weekday: 'long' }));
            const fullDateLabel = `${monthDayStr} (${relStr})`;

            let sheet = document.getElementById('st-repeat-toggle-sheet-v2192');
            if (!sheet) {
                sheet = document.createElement('div');
                sheet.id = 'st-repeat-toggle-sheet-v2192';
                sheet.className = 'fixed inset-0 z-[125] hidden items-end justify-center bg-black/60 p-3 sm:p-5';
                sheet.onclick = (e) => {
                    if (e.target === sheet) {
                        window.STClockEngine.closeRepeatToggleSheet();
                    }
                };
                document.body.appendChild(sheet);
            }
            sheet.innerHTML = `
                <div class="w-full max-w-md rounded-[28px] bg-[#242428] text-white shadow-2xl overflow-hidden border border-white/10">
                    <button type="button" onclick="window.STClockEngine.skipNextAlarm('${esc(alarm.id)}','${esc(nextIso)}'); window.STClockEngine.closeRepeatToggleSheet(true);" class="w-full text-left px-6 py-5 text-[15px] sm:text-base font-medium leading-snug hover:bg-white/5 active:bg-white/10 cursor-pointer transition">
                        ${hi ? `केवल ${esc(fullDateLabel)} के लिए एक बार बंद करें` : `Only dismiss once for ${esc(fullDateLabel)}`}
                    </button>
                    <div class="h-px bg-white/10 mx-5"></div>
                    <button type="button" onclick="window.STClockEngine.disableAlarmCompletely('${esc(alarm.id)}'); window.STClockEngine.closeRepeatToggleSheet(true);" class="w-full text-left px-6 py-5 text-[15px] sm:text-base font-medium hover:bg-white/5 active:bg-white/10 cursor-pointer transition">
                        ${hi ? 'सभी दोहराए जाने वाले अलार्म बंद करें' : 'Dismiss repeated alarms'}
                    </button>
                    <div class="px-6 pt-2 pb-5 flex justify-center">
                        <button type="button" onclick="window.STClockEngine.closeRepeatToggleSheet()" class="min-w-[140px] min-h-[44px] px-6 rounded-full text-indigo-300 hover:bg-white/5 text-[15px] font-semibold cursor-pointer transition">
                            ${hi ? 'रद्द करें' : 'Cancel'}
                        </button>
                    </div>
                </div>
            `;
            sheet.classList.remove('hidden');
            sheet.classList.add('flex');
        },
        closeRepeatToggleSheet(skipRerender) {
            const sheet = document.getElementById('st-repeat-toggle-sheet-v2192');
            if (sheet) { sheet.classList.add('hidden'); sheet.classList.remove('flex'); }
            if (!skipRerender) renderClockPage();
        },
        disableAlarmCompletely(id) {
            const cd = ensureClockData();
            const a = cd.alarms.find(x => String(x.id) === String(id));
            if (!a) return;
            if (a.deleteAfterOff) {
                this.deleteAlarmPermanent(id);
                return;
            }
            a.enabled = false;
            a.updatedAt = Date.now();
            this.closeModal();
            saveAppData(true);
            renderClockPage();
        },
        toggleAlarm(id, enabled) {
            const cd = ensureClockData();
            const a = cd.alarms.find(x => String(x.id) === String(id));
            if (!a) return;
            const isRep = Boolean((a.repeatMode === 'cycle14' && Array.isArray(a.cycleDays) && a.cycleDays.length > 0) || (Array.isArray(a.days) && a.days.length > 0));
            if (!enabled && isRep) {
                this.openToggleOffRepeatDialog(a);
                return;
            }
            if (!enabled && a.deleteAfterOff) {
                this.deleteAlarmPermanent(id);
                return;
            }
            a.enabled = Boolean(enabled);
            if (enabled) a.skippedDates = [];
            a.updatedAt = Date.now();
            saveAppData(true);
            renderClockPage();
        },
        openRepeatDeleteDialog(kind, item) {
            // Confirm permanent delete directly via clean OneUI confirmation modal
            const hi = isHindi();
            const titleText = kind === 'alarm' ? (item.label || (hi ? 'अलार्म' : 'Alarm')) : (item.title || (hi ? 'रिमाइंडर' : 'Reminder'));
            this.openConfirmDeleteDialog(
                hi ? `क्या आप वाकई "${titleText}" को हमेशा के लिए डिलीट करना चाहते हैं?` : `Are you sure you want to permanently delete "${titleText}"?`,
                () => {
                    if (kind === 'alarm') this.deleteAlarmPermanent(item.id);
                    else this.deleteReminderPermanent(item.id);
                }
            );
        },
        deleteAlarm(id) {
            const cd = ensureClockData();
            const idStr = String(id || '').trim();
            const found = cd.alarms.find(x => String(x.id) === idStr);
            const hi = isHindi();
            this.openConfirmDeleteDialog(
                hi ? `क्या आप वाकई "${found?.label || 'इस अलार्म'}" को हमेशा के लिए डिलीट करना चाहते हैं?` : `Are you sure you want to permanently delete "${found?.label || 'this alarm'}"?`,
                () => this.deleteAlarmPermanent(idStr)
            );
        },
        skipNextAlarm(id, dateIso) {
            const cd = ensureClockData();
            const a = cd.alarms.find(x => String(x.id) === String(id));
            if (!a) return;
            if (!Array.isArray(a.skippedDates)) a.skippedDates = [];
            const dStr = String(dateIso || getTodayISO()).slice(0, 10);
            if (!a.skippedDates.includes(dStr)) a.skippedDates.push(dStr);
            a.skippedDates = a.skippedDates.slice(-14);
            a.updatedAt = Date.now();
            this.closeModal();
            saveAppData(true);
            renderClockPage();
            toast(isHindi() ? `⏭️ अगला अलार्म (${dStr}) स्किप किया गया!` : `⏭️ Next alarm (${dStr}) skipped once!`, 'info');
        },
        undoSkipAlarm(id) {
            const cd = ensureClockData();
            const a = cd.alarms.find(x => String(x.id) === String(id));
            if (!a) return;
            a.skippedDates = [];
            a.updatedAt = Date.now();
            saveAppData(true);
            renderClockPage();
            toast(isHindi() ? '✅ स्किप हटाया गया — अलार्म फिर सक्रिय है!' : '✅ Skip cleared — alarm active!', 'success');
        },
        deleteAlarmPermanent(id) {
            const cd = ensureClockData();
            const idStr = String(id || '').trim();
            cd.alarms = cd.alarms.filter(x => String(x.id) !== idStr);
            if (!Array.isArray(cd.deletedIds)) cd.deletedIds = [];
            if (idStr && !cd.deletedIds.includes(idStr)) {
                cd.deletedIds.push(idStr);
                if (cd.deletedIds.length > 400) cd.deletedIds = cd.deletedIds.slice(-400);
            }
            if (idStr) markClockTombstone(idStr, true);
            this.closeModal();
            saveAppData(true);
            renderClockPage();
            toast(isHindi() ? 'अलार्म स्थायी रूप से हटाया गया।' : 'Alarm deleted permanently.', 'info');
        },
        openReminderModal(editId) {
            ensureClockModalsExist();
            const cd = ensureClockData();
            const hi = isHindi();
            const existing = editId ? cd.reminders.find(r => r.id === editId) : null;
            const toneMode = existing?.toneMode === 'global' ? 'global' : (existing ? 'custom' : 'global');
            const tone = existing ? normalizeTone(existing.tone || cd.settings.defaultReminderTone) : normalizeTone(cd.settings.defaultReminderTone);
            const showCustomDays = Boolean(existing && (existing.repeat === 'custom' || existing.repeatMode === 'cycle14'));
            const card = document.getElementById('st-clock-editor-card');
            card.innerHTML = `
                <div class="flex items-center justify-between mb-4">
                    <h3 class="text-base sm:text-lg font-black text-slate-900 dark:text-white">${existing ? (hi ? 'रिमाइंडर एडिट करें' : 'Edit Reminder') : (hi ? 'नया रिमाइंडर' : 'Add Reminder')}</h3>
                    <button type="button" onclick="window.STClockEngine.closeModal()" class="p-1.5 rounded-lg text-slate-400 hover:text-slate-700 cursor-pointer">✕</button>
                </div>
                <form onsubmit="window.STClockEngine.saveReminder(event)" class="space-y-3 text-xs sm:text-sm">
                    <input type="hidden" id="st-rem-id" value="${esc(existing ? existing.id : '')}">
                    <div>
                        <label class="block font-bold text-slate-700 dark:text-slate-300 mb-1">${hi ? 'शीर्षक (किस बारे में है?)' : 'Title (what is it for?)'}</label>
                        <input type="text" id="st-rem-title" required value="${esc(existing ? existing.title : '')}" placeholder="${hi ? 'उदा. Mock Test / Admit Card Check' : 'e.g. Mock Test / Form Submission'}" class="w-full min-h-[44px] px-3 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-300 dark:border-slate-700 font-semibold">
                    </div>
                    <div class="grid grid-cols-2 gap-3">
                        <div>
                            <label class="block font-bold text-slate-700 dark:text-slate-300 mb-1">${hi ? 'तारीख़' : 'Date'}</label>
                            <input type="date" id="st-rem-date" required value="${esc(existing ? existing.date : getTodayISO())}" class="w-full min-h-[44px] px-3 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-300 dark:border-slate-700 font-bold">
                        </div>
                        <div>
                            <label class="block font-bold text-slate-700 dark:text-slate-300 mb-1">${hi ? 'समय' : 'Time'}</label>
                            <input type="time" id="st-rem-time" required value="${esc(existing ? existing.time : '18:00')}" class="w-full min-h-[44px] px-3 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-300 dark:border-slate-700 font-bold tabular-nums">
                        </div>
                    </div>
                    <div class="grid grid-cols-2 gap-3">
                        <div>
                            <label class="block font-bold text-slate-700 dark:text-slate-300 mb-1">${hi ? 'दोहराव' : 'Repeat'}</label>
                            <select id="st-rem-repeat" onchange="document.getElementById('st-rem-days-wrap')?.classList.toggle('hidden', this.value !== 'custom' && this.value !== 'cycle14')" class="w-full min-h-[44px] px-3 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-300 dark:border-slate-700 font-bold">
                                <option value="once" ${(!existing || existing.repeat === 'once') ? 'selected' : ''}>${hi ? 'एक बार (Once)' : 'Once (Single Ring)'}</option>
                                <option value="daily" ${existing && existing.repeat === 'daily' ? 'selected' : ''}>Daily</option>
                                <option value="weekly" ${existing && existing.repeat === 'weekly' ? 'selected' : ''}>Weekly</option>
                                <option value="custom" ${existing && existing.repeat === 'custom' && existing.repeatMode !== 'cycle14' ? 'selected' : ''}>${hi ? 'चुने हुए दिन (7-Day)' : 'Custom Days (7-Day)'}</option>
                                <option value="cycle14" ${existing && existing.repeatMode === 'cycle14' ? 'selected' : ''}>${hi ? '14-दिन रूटीन साइकिल' : '14-Day Routine Cycle'}</option>
                                <option value="monthly" ${existing && existing.repeat === 'monthly' ? 'selected' : ''}>Monthly</option>
                            </select>
                        </div>
                        <div>
                            <label class="block font-bold text-slate-700 dark:text-slate-300 mb-1">${hi ? 'प्राथमिकता' : 'Priority'}</label>
                            <select id="st-rem-priority" class="w-full min-h-[44px] px-3 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-300 dark:border-slate-700 font-bold">
                                <option value="normal" ${existing && existing.priority === 'normal' ? 'selected' : ''}>Normal</option>
                                <option value="important" ${(!existing || existing.priority === 'important') ? 'selected' : ''}>Important</option>
                                <option value="urgent" ${existing && existing.priority === 'urgent' ? 'selected' : ''}>Urgent (Alarm)</option>
                            </select>
                        </div>
                    </div>
                    <div id="st-rem-days-wrap" class="${showCustomDays ? '' : 'hidden'} p-3 rounded-xl bg-slate-50 dark:bg-slate-800/60 border border-slate-200 dark:border-slate-700">
                        ${window.stRoutineCycleV219
                            ? window.stRoutineCycleV219.renderDualDayPickerHtml('clk_rem', {
                                isHi: hi,
                                repeatMode: existing?.repeatMode === 'cycle14' ? 'cycle14' : 'weekly',
                                repeatDays: existing?.days || [1,2,3,4,5,6],
                                cycleDays: existing?.cycleDays || []
                            })
                            : ''}
                    </div>
                    <div>
                        <label class="block font-bold text-slate-700 dark:text-slate-300 mb-1">${hi ? 'छोटा नोट (वैकल्पिक)' : 'Short Note (optional)'}</label>
                        <input type="text" id="st-rem-notes" value="${esc(existing ? existing.notes : '')}" placeholder="${hi ? 'वैकल्पिक विवरण...' : 'Optional details...'}" class="w-full min-h-[44px] px-3 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-300 dark:border-slate-700">
                    </div>
                    <div class="space-y-1.5">
                        <div class="flex items-center justify-between">
                            <label class="font-bold text-xs text-slate-700 dark:text-slate-300">♪ ${hi ? 'रिमाइंडर टोन' : 'Reminder Tone'}</label>
                            <select id="st-rem-tone-mode" onchange="document.getElementById('st-rem-custom-tone-wrap')?.classList.toggle('hidden', this.value === 'global')" class="min-h-[34px] px-2.5 rounded-lg bg-slate-100 dark:bg-slate-800 border border-slate-300 dark:border-slate-700 text-xs font-bold">
                                <option value="global" ${toneMode === 'global' ? 'selected' : ''}>${hi ? 'ग्लोबल डिफ़ॉल्ट टोन' : 'Use global default'}</option>
                                <option value="custom" ${toneMode === 'custom' ? 'selected' : ''}>${hi ? 'अलग कस्टम टोन' : 'Custom for this reminder'}</option>
                            </select>
                        </div>
                        <div id="st-rem-custom-tone-wrap" class="${toneMode === 'global' ? 'hidden' : ''}">
                            ${renderTonePickerBlock('clock-rem', tone)}
                        </div>
                    </div>
                    <div class="flex items-center gap-2 pt-2">
                        <button type="button" onclick="window.STClockEngine.closeModal()" class="min-h-[44px] px-5 rounded-full bg-slate-100 dark:bg-slate-800 font-bold cursor-pointer">${hi ? 'रद्द करें' : 'Cancel'}</button>
                        <button type="submit" class="flex-1 min-h-[44px] px-5 rounded-full bg-emerald-600 hover:bg-emerald-700 text-white font-extrabold shadow-sm cursor-pointer">${hi ? 'सेव करें' : 'Save'}</button>
                    </div>
                </form>
            `;
            const m = document.getElementById('st-clock-editor-modal');
            m.classList.remove('hidden');
            m.classList.add('flex');
        },
        saveReminder(ev) {
            if (ev) ev.preventDefault();
            stopAllAudioPreview();
            const cd = ensureClockData();
            const id = (document.getElementById('st-rem-id')?.value || '').trim();
            const title = (document.getElementById('st-rem-title')?.value || '').trim() || 'Reminder';
            const date = (document.getElementById('st-rem-date')?.value || getTodayISO()).trim();
            const time = (document.getElementById('st-rem-time')?.value || '18:00').trim();
            let repeat = (document.getElementById('st-rem-repeat')?.value || 'once').trim();
            const priority = (document.getElementById('st-rem-priority')?.value || 'important').trim();
            const notes = (document.getElementById('st-rem-notes')?.value || '').trim();
            const toneMode = (document.getElementById('st-rem-tone-mode')?.value || 'global') === 'custom' ? 'custom' : 'global';
            const tone = toneMode === 'global' ? normalizeTone(cd.settings.defaultReminderTone) : readToneFromPicker('clock-rem');
            let repeatMode = 'weekly';
            let days = [];
            let cycleDays = [];
            if ((repeat === 'custom' || repeat === 'cycle14') && window.stRoutineCycleV219 && document.getElementById('clk_rem-dual-picker')) {
                const dp = window.stRoutineCycleV219.readPickerState('clk_rem');
                repeatMode = (repeat === 'cycle14' || dp.repeatMode === 'cycle14') ? 'cycle14' : 'weekly';
                days = repeatMode === 'cycle14' ? Array.from(new Set(dp.cycleDays.map(c => c % 7))).sort((a, b) => a - b) : dp.repeatDays;
                cycleDays = dp.cycleDays;
                if (repeatMode === 'cycle14') repeat = 'cycle14';
            }

            const idx = id ? cd.reminders.findIndex(r => r.id === id) : -1;
            const prevSkips = idx >= 0 && Array.isArray(cd.reminders[idx].skippedDates) ? cd.reminders[idx].skippedDates : [];
            const rec = {
                id: idx >= 0 ? id : ('clk_rem_' + Date.now() + '_' + Math.random().toString(36).slice(2, 6)),
                title, date, time, repeat, repeatMode, days, cycleDays, skippedDates: prevSkips, priority, notes, toneMode, tone, enabled: true, updatedAt: Date.now()
            };
            if (idx >= 0) cd.reminders[idx] = rec;
            else cd.reminders.unshift(rec);
            cd.deletedIds = (cd.deletedIds || []).filter(x => String(x) !== String(rec.id));

            this.closeModal();
            saveAppData();
            renderClockPage();
            toast(isHindi() ? '🔔 रिमाइंडर सेव और शेड्यूल हो गया!' : '🔔 Reminder saved & scheduled!', 'success');
        },
        toggleReminder(id, enabled) {
            const cd = ensureClockData();
            const r = cd.reminders.find(x => x.id === id);
            if (!r) return;
            r.enabled = Boolean(enabled);
            r.updatedAt = Date.now();
            saveAppData();
            renderClockPage();
        },
        deleteReminder(id) {
            const cd = ensureClockData();
            const idStr = String(id || '').trim();
            const found = cd.reminders.find(x => String(x.id) === idStr);
            const isRep = Boolean(found && (found.repeat && found.repeat !== 'once' || found.repeatMode === 'cycle14'));
            if (found && isRep) {
                this.openRepeatDeleteDialog('reminder', found);
                return;
            }
            this.deleteReminderPermanent(idStr);
        },
        skipNextReminder(id, dateIso) {
            const cd = ensureClockData();
            const r = cd.reminders.find(x => String(x.id) === String(id));
            if (!r) return;
            if (!Array.isArray(r.skippedDates)) r.skippedDates = [];
            const dStr = String(dateIso || getTodayISO()).slice(0, 10);
            if (!r.skippedDates.includes(dStr)) r.skippedDates.push(dStr);
            r.skippedDates = r.skippedDates.slice(-14);
            r.updatedAt = Date.now();
            this.closeModal();
            saveAppData();
            renderClockPage();
            toast(isHindi() ? `⏭️ अगला रिमाइंडर (${dStr}) स्किप किया गया!` : `⏭️ Next reminder (${dStr}) skipped once!`, 'info');
        },
        undoSkipReminder(id) {
            const cd = ensureClockData();
            const r = cd.reminders.find(x => String(x.id) === String(id));
            if (!r) return;
            r.skippedDates = [];
            r.updatedAt = Date.now();
            saveAppData();
            renderClockPage();
            toast(isHindi() ? '✅ स्किप हटाया गया — रिमाइंडर फिर सक्रिय है!' : '✅ Skip cleared — reminder active!', 'success');
        },
        deleteReminderPermanent(id) {
            const cd = ensureClockData();
            const idStr = String(id || '').trim();
            cd.reminders = cd.reminders.filter(x => String(x.id) !== idStr);
            if (!Array.isArray(cd.deletedIds)) cd.deletedIds = [];
            if (idStr && !cd.deletedIds.includes(idStr)) {
                cd.deletedIds.push(idStr);
                if (cd.deletedIds.length > 400) cd.deletedIds = cd.deletedIds.slice(-400);
            }
            if (idStr) markClockTombstone(idStr, true);
            this.closeModal();
            saveAppData(true);
            renderClockPage();
            toast(isHindi() ? 'रिमाइंडर स्थायी रूप से हटाया गया।' : 'Reminder deleted permanently.', 'info');
        },
        runSavedTimer(id) {
            if (clockMS.suppressClickUntil && Date.now() < clockMS.suppressClickUntil) return;
            const cd = ensureClockData();
            const tm = (cd.timers || []).find(x => x.id === id);
            if (!tm) return;
            const totalSec = Math.max(1, Math.round(Number(tm.durationSeconds || (Number(tm.durationMinutes || 25) * 60))));
            const mins = Math.max(1, Math.round(totalSec / 60));
            timerState.mode = 'custom';
            timerState.customMinutes = Math.floor(totalSec / 60);
            timerState.customSeconds = totalSec % 60;
            timerState.customLabel = String(tm.label || 'Study Timer').slice(0, 60);
            timerState.totalSeconds = totalSec;
            timerState.remainingSeconds = totalSec;
            timerState.running = true;
            timerState.endTimeMs = Date.now() + timerState.remainingSeconds * 1000;
            tm.status = 'running';
            tm.endTimeMs = timerState.endTimeMs;
            tm.updatedAt = Date.now();
            syncAndroidNativeTimer(true);
            ensureTimerTicker();
            saveTimerState();
            saveAppData(true);
            syncFloatingTimerPill();
            renderClockPage();
            toast(isHindi() ? `⏲️ "${timerState.customLabel}" शुरू हुआ!` : `⏲️ "${timerState.customLabel}" started!`, 'success');
        },
        deleteSavedTimer(id) {
            const cd = ensureClockData();
            const idStr = String(id || '').trim();
            cd.timers = (cd.timers || []).filter(x => String(x.id) !== idStr);
            if (!Array.isArray(cd.deletedIds)) cd.deletedIds = [];
            if (idStr && !cd.deletedIds.includes(idStr)) {
                cd.deletedIds.push(idStr);
                if (cd.deletedIds.length > 400) cd.deletedIds = cd.deletedIds.slice(-400);
            }
            if (idStr) markClockTombstone(idStr, true);
            saveAppData(true);
            renderClockPage();
            toast(isHindi() ? 'टाइमर हटाया गया।' : 'Timer deleted.', 'info');
        },
        previewItemTone(kind, id) {
            const cd = ensureClockData();
            const list = kind === 'alarm' ? cd.alarms : cd.reminders;
            const found = list.find(x => x.id === id);
            if (found) previewTone(found.tone || cd.settings.defaultTone, false);
        },
        closeModal() {
            stopAllAudioPreview();
            const m = document.getElementById('st-clock-editor-modal');
            if (m) { m.classList.add('hidden'); m.classList.remove('flex'); }
            if (clockModalNeedsRerenderOnClose) {
                clockModalNeedsRerenderOnClose = false;
                renderClockPage();
            }
        },
        updateSetting(key, val) {
            const cd = ensureClockData();
            cd.settings[key] = val;
            saveAppData();
            renderClockPage();
        },
        swToggle() {
            if (swRunning) {
                swElapsedMs += (Date.now() - swStartEpoch);
                swRunning = false;
                if (swRafId) cancelAnimationFrame(swRafId);
            } else {
                swStartEpoch = Date.now();
                swRunning = true;
                tickStopwatchDisplay();
            }
            const cd = ensureClockData();
            cd.stopwatch = { running: swRunning, elapsedMs: swElapsedMs, startedAt: swStartEpoch, laps: swLaps.slice(0, 50), updatedAt: Date.now() };
            saveAppData(true);
            renderClockPage();
        },
        swLap() {
            if (!swRunning) return;
            const totalMs = getStopwatchCurrentMs();
            const prevTotal = swLaps.length > 0 ? swLaps[0].totalMs : 0;
            swLaps.unshift({ num: swLaps.length + 1, lapMs: totalMs - prevTotal, totalMs });
            const cd = ensureClockData();
            cd.stopwatch = { running: swRunning, elapsedMs: swElapsedMs, startedAt: swStartEpoch, laps: swLaps.slice(0, 50), updatedAt: Date.now() };
            saveAppData(true);
            renderClockPage();
        },
        swReset() {
            swRunning = false;
            swElapsedMs = 0;
            swStartEpoch = 0;
            swLaps = [];
            if (swRafId) cancelAnimationFrame(swRafId);
            const cd = ensureClockData();
            cd.stopwatch = { running: false, elapsedMs: 0, startedAt: 0, laps: [], updatedAt: Date.now() };
            saveAppData(true);
            renderClockPage();
        },
        swCopyLaps() {
            const total = formatStopwatch(getStopwatchCurrentMs());
            const lines = [`Stopwatch Total: ${total}`].concat(
                swLaps.slice().reverse().map(l => `Lap #${l.num}: +${formatStopwatch(l.lapMs)} (Total ${formatStopwatch(l.totalMs)})`)
            );
            const text = lines.join('\n');
            try {
                if (navigator.clipboard && navigator.clipboard.writeText) {
                    navigator.clipboard.writeText(text);
                }
            } catch (_) {}
            toast(isHindi() ? '📋 स्टॉपवॉच लैप्स कॉपी हो गए!' : '📋 Stopwatch laps copied!', 'success');
        },
        swSaveToNotes() {
            const curMs = getStopwatchCurrentMs();
            if (curMs <= 0) return;
            const d = window.data || {};
            if (!Array.isArray(d.personalNotes)) d.personalNotes = [];
            const totalStr = formatStopwatch(curMs);
            const lapsText = swLaps.length > 0
                ? '\n' + swLaps.slice().reverse().map(l => `• Lap #${l.num}: +${formatStopwatch(l.lapMs)} (Total ${formatStopwatch(l.totalMs)})`).join('\n')
                : '';
            const todayStr = getTodayISO();
            d.personalNotes.unshift({
                id: 'sw_note_' + Date.now(),
                title: `⏱️ Study Session — ${todayStr} (${totalStr})`,
                text: `Total Study Stopwatch Time: ${totalStr}${lapsText}`,
                category: 'Study Log',
                pinned: false,
                createdAt: Date.now(),
                updatedAt: Date.now()
            });
            saveAppData();
            toast(isHindi() ? '📝 स्टडी सेशन Personal Notes में सेव हो गया!' : '📝 Session saved to Personal Notes!', 'success');
        },
        snoozeRinging() {
            if (!activeRingingItem || !activeRingingItem.item) return;
            const it = activeRingingItem.item;
            const left = Number(activeRingingItem.snoozeLeft ?? 1);
            if (it.snoozeEnabled === false || left <= 0) {
                toast(isHindi() ? 'स्नूज़ उपलब्ध नहीं — बंद करने के लिए दाएँ स्वाइप करें' : 'Snooze unavailable — swipe right to dismiss', 'info');
                return;
            }
            stopAllAudioPreview();
            const ov = document.getElementById('st-clock-ringing-overlay');
            if (ov) { ov.classList.add('hidden'); ov.classList.remove('flex'); }
            const mins = Number(it.snoozeMinutes || ensureClockData().settings.defaultSnooze || 10);
            const copy = Object.assign({}, it);
            const kind = activeRingingItem.kind;
            toast(`💤 Snoozed for ${mins} minutes (${left - 1} left)`, 'info');
            setTimeout(() => triggerWebRinging(copy, kind, left - 1), mins * 60 * 1000);
            activeRingingItem = null;
        },
        dismissRinging() {
            stopAllAudioPreview();
            const ov = document.getElementById('st-clock-ringing-overlay');
            if (ov) { ov.classList.add('hidden'); ov.classList.remove('flex'); }
            if (activeRingingItem && activeRingingItem.kind === 'alarm' && activeRingingItem.item && activeRingingItem.item.deleteAfterOff) {
                const it = activeRingingItem.item;
                const isRep = Boolean((it.repeatMode === 'cycle14' && Array.isArray(it.cycleDays) && it.cycleDays.length > 0) || (Array.isArray(it.days) && it.days.length > 0));
                if (!isRep && it.id) {
                    this.deleteAlarmPermanent(it.id);
                }
            }
            activeRingingItem = null;
        },
        syncFromCloud() {
            try {
                // Prune any tombstoned items and immediately mirror updated window.data.clockData -> localStorage + Android AlarmManager
                ensureClockData();
                persistClockLocal();
                syncAllToAndroid();
                if (typeof document !== 'undefined' && document.getElementById('page-clock')?.classList?.contains('active')) {
                    const ae = document.activeElement;
                    const typing = Boolean(ae && (ae.tagName === 'INPUT' || ae.tagName === 'TEXTAREA') && ae.type !== 'checkbox' && ae.type !== 'button');
                    const editorOpen = Boolean(document.getElementById('st-clock-editor-modal') && !document.getElementById('st-clock-editor-modal').classList.contains('hidden'));
                    if (!typing && !editorOpen) renderClockPage();
                }
            } catch (_) {}
        }
    };
    window.renderClockPage = renderClockPage;

    // =========================================================================
    // 4. SMART NOTIFICATION ENGINE (All 6 Confirmed Triggers + Quiet Hours 10PM-6AM)
    // =========================================================================
    const SMART_LOG_KEY = 'st_smart_notif_log_v1';

    const readNotifLog = () => {
        try {
            const raw = JSON.parse(localStorage.getItem(SMART_LOG_KEY) || '{}');
            const today = getTodayISO();
            if (raw.date !== today) return { date: today, count: 0, keys: [] };
            return { date: today, count: Number(raw.count) || 0, keys: Array.isArray(raw.keys) ? raw.keys : [] };
        } catch (_) {
            return { date: getTodayISO(), count: 0, keys: [] };
        }
    };

    const writeNotifLog = (log) => {
        try { localStorage.setItem(SMART_LOG_KEY, JSON.stringify(log)); } catch (_) {}
    };

    const isQuietHoursNow = (prefs) => {
        if (!prefs || !prefs.quietHoursEnabled) return false;
        const parseM = (hhmm, fallback) => {
            const p = String(hhmm || fallback).split(':');
            return (parseInt(p[0], 10) || 0) * 60 + (parseInt(p[1], 10) || 0);
        };
        const now = new Date();
        const cur = now.getHours() * 60 + now.getMinutes();
        const start = parseM(prefs.quietStart, '22:00');
        const end = parseM(prefs.quietEnd, '06:00');
        if (start > end) return cur >= start || cur < end;
        return cur >= start && cur < end;
    };

    const deliverSmartNotification = (category, dedupeKey, title, body, opts) => {
        opts = opts || {};
        const prefs = ensureSmartNotifPrefs();
        if (!opts.force) {
            if (!prefs.enabled) return false;
            if (prefs.categories && prefs.categories[category] === false) return false;
            if (isQuietHoursNow(prefs)) return false;
            const log = readNotifLog();
            if (log.count >= (prefs.dailyCap || 6)) return false;
            if (dedupeKey && log.keys.includes(dedupeKey)) return false;
            log.count += 1;
            if (dedupeKey) log.keys.push(dedupeKey);
            writeNotifLog(log);
        }

        // 1. Native Android Notification Channel (works even in background / lock screen)
        if (hasAndroidBridge() && typeof window.AndroidAlarm.sendSmartNotification === 'function') {
            try {
                const ok = window.AndroidAlarm.sendSmartNotification(String(category), String(title), String(body), String(opts.tab || 'home'));
                if (ok) return true;
            } catch (_) {}
        }

        // 2. Web / PC PWA Desktop Notification (Service Worker click-to-route + direct fallback)
        try {
            if (typeof window.__stSendDesktopNotifV248 === 'function') {
                const sent = window.__stSendDesktopNotifV248(title, body, {
                    tab: opts.tab || 'home',
                    subTab: opts.subTab || '',
                    itemId: opts.itemId || '',
                    tag: 'st_smart_' + (dedupeKey || category)
                });
                if (sent) return true;
            }
        } catch (_) {}

        if (opts.force) {
            toast(`${title} — ${body}`, 'success');
            return true;
        }
        return false;
    };

    const daysBetweenISO = (fromIso, toIso) => {
        try {
            const a = new Date(fromIso + 'T00:00:00');
            const b = new Date(toIso.slice(0, 10) + 'T00:00:00');
            return Math.round((b.getTime() - a.getTime()) / 86400000);
        } catch (_) {
            return null;
        }
    };

    const evaluateSmartNotifications = () => {
        const prefs = ensureSmartNotifPrefs();
        if (!prefs.enabled || isQuietHoursNow(prefs)) return;
        const d = window.data;
        if (!d) return;
        const today = getTodayISO();
        const now = new Date();
        const curMin = now.getHours() * 60 + now.getMinutes();

        // 1. Exam Countdown & Exam Day Alerts (15d, 7d, 3d, 1d, 0d) — supports date ranges too!
        if (prefs.categories.examCountdown && Array.isArray(d.exams)) {
            d.exams.forEach(ex => {
                if (!ex || ex.deleted) return;
                const parsedRange = typeof window.parseExamDateRangeClientV248 === 'function' ? window.parseExamDateRangeClientV248(ex) : null;
                const isoTarget = parsedRange && parsedRange.startIso ? parsedRange.startIso : (ex.examDate ? String(ex.examDate).slice(0, 10) : '');
                if (!isoTarget) return;
                const diff = daysBetweenISO(today, isoTarget);
                if (diff === null || ![0, 1, 3, 7, 15].includes(diff)) return;
                const rangeSuffix = parsedRange && parsedRange.isRange && parsedRange.rangeLabel ? ` (${parsedRange.rangeLabel})` : '';
                const title = diff === 0
                    ? `🎯 आज आपका Exam है: ${ex.name || 'Exam'}${rangeSuffix}!`
                    : `⏳ Exam Countdown: ${ex.name || 'Exam'} (${diff} दिन बाकी)`;
                const body = diff === 0
                    ? 'All the best! Admit card, ID proof और ज़रूरी डॉक्यूमेंट्स चेक कर लें।'
                    : `परीक्षा तिथि ${parsedRange && parsedRange.rangeLabel ? parsedRange.rangeLabel : isoTarget} — रिवीजन और मॉक टेस्ट पर फोकस करें।`;
                deliverSmartNotification('examCountdown', `exam_${ex.id || ex.name}_${diff}`, title, body, { tab: 'exams' });
            });
        }

        // 2. Form Last Date Urgent Alerts (5d, 2d, 1d, 0d) — check both exams[] and otherTasks[] (isExamForm)
        if (prefs.categories.formLastDate) {
            const formItems = [];
            if (Array.isArray(d.exams)) {
                d.exams.forEach(ex => {
                    if (ex && !ex.deleted && ex.lastDate) {
                        formItems.push({ id: ex.id || ex.name, name: ex.name || 'Recruitment', lastDate: String(ex.lastDate) });
                    }
                });
            }
            if (Array.isArray(d.otherTasks)) {
                d.otherTasks.forEach(t => {
                    if (t && t.isExamForm && !t.deleted && !t.isExpired && t.status !== 'Deleted' && t.status !== 'Completed') {
                        const dt = t.formEndDate || t.lastDate;
                        if (dt) formItems.push({ id: 'rec_' + (t.id || t.description || t.name), name: t.description || t.name || 'Recruitment', lastDate: String(dt) });
                    }
                });
            }
            formItems.forEach(ex => {
                const diff = daysBetweenISO(today, ex.lastDate);
                if (diff === null || ![0, 1, 2, 5].includes(diff)) return;
                const title = diff === 0
                    ? `🚨 आज Form भरने का आखिरी दिन: ${ex.name}`
                    : `📝 Form Last Date Alert: ${ex.name} (${diff} दिन शेष)`;
                const body = diff === 0
                    ? 'देर न करें — आज ही अपना ऑनलाइन फॉर्म और फीस सबमिट करें।'
                    : `अंतिम तिथि ${ex.lastDate.slice(0, 10)} है। समय रहते आवेदन पूरा करें।`;
                deliverSmartNotification('formLastDate', `form_${ex.id}_${diff}`, title, body, { tab: 'exams' });
            });
        }

        // 3. Morning Study Plan & Streak Reminder (after morningTime)
        if (prefs.categories.morningPlan) {
            const [mh, mm] = String(prefs.morningTime || '07:00').split(':').map(Number);
            const targetMin = (mh || 7) * 60 + (mm || 0);
            if (curMin >= targetMin && curMin <= targetMin + 180) {
                const plan = d.dailyPlan && d.dailyPlan[today];
                const taskCount = plan && plan.tasks ? Object.keys(plan.tasks).length : 0;
                const streak = (d.stats && Number(d.stats.streak)) || 0;
                deliverSmartNotification(
                    'morningPlan',
                    `morning_${today}`,
                    '☀️ सुप्रभात! आज का Study Plan तैयार है',
                    `आज ${taskCount || 'आपके'} विषय निर्धारित हैं${streak > 0 ? ` • 🔥 ${streak} दिन की स्ट्रीक जारी रखें!` : ' — चलिए पढ़ाई शुरू करें!'}`,
                    { tab: 'home' }
                );
            }
        }

        // 4. Evening Pending Subject / Task Nudge (after eveningTime)
        if (prefs.categories.eveningPending) {
            const [eh, em] = String(prefs.eveningTime || '19:30').split(':').map(Number);
            const targetMin = (eh || 19) * 60 + (em || 30);
            if (curMin >= targetMin && curMin <= targetMin + 120) {
                const plan = d.dailyPlan && d.dailyPlan[today];
                const total = plan && plan.tasks ? Object.keys(plan.tasks).length : 0;
                const done = plan && Array.isArray(plan.completedSubjects) ? plan.completedSubjects.length : 0;
                const pending = Math.max(0, total - done);
                if (pending > 0) {
                    deliverSmartNotification(
                        'eveningPending',
                        `evening_${today}`,
                        `📚 आज के ${pending} विषय अभी बाकी हैं`,
                        'सोने से पहले आज का टारगेट पूरा करें ताकि आपकी स्ट्रीक न टूटे।',
                        { tab: 'home' }
                    );
                }
            }
        }
    };

    const renderSmartNotifCenterCard = () => {
        const container = document.getElementById('control-panel-smart-notif-card');
        if (!container) return;
        const prefs = ensureSmartNotifPrefs();
        const hi = isHindi();

        let permSummary = hi ? 'ब्राउज़र मोड — Android APK में बैकग्राउंड नोटिफिकेशन स्वतः चलते हैं।' : 'Web mode — install Android APK for full background notifications.';
        let permOk = false;
        if (hasAndroidBridge() && typeof window.AndroidAlarm.status === 'function') {
            try {
                const st = JSON.parse(window.AndroidAlarm.status() || '{}');
                permOk = Boolean(st.notifications != null ? st.notifications : st.notificationsAllowed);
                const exactOk = Boolean(st.exact != null ? st.exact : st.exactAlarmAllowed);
                permSummary = permOk
                    ? (hi
                        ? `✅ Android Notifications चालू हैं • Exact Alarms: ${exactOk ? 'सक्रिय' : 'सेटिंग ज़रूरी'}`
                        : `✅ Android Notifications enabled • Exact Alarms: ${exactOk ? 'Allowed' : 'Needs permission'}`)
                    : (hi
                        ? '⚠️ Android Notification Permission बंद है — नीचे "Enable Permission" दबाएं।'
                        : '⚠️ Android Notification permission is OFF — tap Enable Permission below.');
            } catch (_) {}
        } else if (typeof Notification !== 'undefined') {
            permOk = Notification.permission === 'granted';
            permSummary = permOk
                ? (hi ? '✅ ब्राउज़र नोटिफिकेशन चालू हैं' : '✅ Browser notifications allowed')
                : (hi ? '⚠️ नोटिफिकेशन अनुमति दें ताकि अलर्ट दिख सकें' : '⚠️ Allow notifications so alerts can appear');
        }

        const catRows = [
            { k: 'examCountdown', icon: '🎯', title: hi ? 'Exam Countdown व Exam Day अलर्ट' : 'Exam Countdown & Exam Day Alerts', desc: hi ? '15, 7, 3, 1 दिन पहले और परीक्षा की सुबह' : '15d, 7d, 3d, 1d before & exam morning' },
            { k: 'formLastDate', icon: '📝', title: hi ? 'Form Last Date अर्जेंट अलर्ट' : 'Form Last Date Urgent Alerts', desc: hi ? 'अंतिम तिथि से 5, 2, 1 दिन पहले और आखिरी दिन' : '5d, 2d, 1d before & final deadline day' },
            { k: 'newJobAdded', icon: '📢', title: hi ? 'नई Govt / Private Job अलर्ट' : 'New Govt / Private Job Added Alerts', desc: hi ? 'जब नई भर्ती मैन्युअल या AI/MCP से जुड़े' : 'When new recruitment is added manually or via AI' },
            { k: 'eveningPending', icon: '🌆', title: hi ? 'शाम का Pending Subject / Task रिमाइंडर' : 'Evening Pending Subject / Task Nudge', desc: hi ? 'शाम को याद दिलाएगा अगर आज का टास्क बाकी हो' : 'Gentle nudge if today’s plan is still incomplete' },
            { k: 'aiModelSync', icon: '🤖', title: hi ? 'AI / MCP मॉडल कनेक्ट व सिंक अलर्ट' : 'AI Model Connected & Sync Alerts', desc: hi ? 'जब AI मॉडल डेटा अपडेट या सिंक पूरा करे' : 'When AI/MCP connects or completes sync' },
            { k: 'morningPlan', icon: '☀️', title: hi ? 'सुबह का Daily Study Plan व Streak अलर्ट' : 'Daily Morning Study Plan & Streak', desc: hi ? 'हर सुबह आज के विषय और स्ट्रीक की याद दिलाए' : 'Morning plan summary & streak reminder' }
        ];

        container.innerHTML = `
            <div class="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                <div class="flex items-start gap-3 min-w-0">
                    <div class="w-10 h-10 rounded-xl bg-emerald-50 dark:bg-emerald-950/70 text-emerald-600 dark:text-emerald-300 flex items-center justify-center shrink-0 border border-emerald-200/70 dark:border-emerald-800/60">
                        🔔
                    </div>
                    <div class="min-w-0">
                        <h3 class="font-extrabold text-sm sm:text-base text-slate-900 dark:text-white">${hi ? 'Smart Android Notifications (6 अलर्ट कैटेगरी)' : 'Smart Android Notifications'}</h3>
                        <p class="text-xs text-slate-500 dark:text-slate-400 mt-0.5">${esc(permSummary)}</p>
                    </div>
                </div>
                <label class="relative inline-flex items-center cursor-pointer shrink-0">
                    <input type="checkbox" ${prefs.enabled ? 'checked' : ''} onchange="window.STSmartNotify.toggleMaster(this.checked)" class="sr-only peer">
                    <div class="w-12 h-7 bg-slate-300 dark:bg-slate-700 rounded-full peer peer-checked:bg-emerald-600 after:content-[''] after:absolute after:top-[3px] after:left-[3px] after:bg-white after:rounded-full after:h-[22px] after:w-[22px] after:transition-all peer-checked:after:translate-x-5"></div>
                </label>
            </div>

            <div class="flex flex-wrap gap-2">
                <button type="button" onclick="window.STSmartNotify.requestPermission()" class="min-h-[42px] px-3.5 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-extrabold cursor-pointer">
                    🔓 ${hi ? 'परमिशन चालू करें (Enable)' : 'Enable Permission'}
                </button>
                <button type="button" onclick="window.STSmartNotify.sendTest()" class="min-h-[42px] px-3.5 rounded-xl bg-indigo-600 hover:bg-indigo-700 text-white text-xs font-extrabold cursor-pointer">
                    🧪 ${hi ? 'तुरंत टेस्ट भेजें' : 'Send Test Now'}
                </button>
                <button type="button" onclick="window.STSmartNotify.sendClosedAppTest()" class="min-h-[42px] px-3.5 rounded-xl bg-amber-600 hover:bg-amber-700 text-white text-xs font-extrabold cursor-pointer">
                    ⏱️ ${hi ? '10s बंद-ऐप टेस्ट' : '10s Closed-App Test'}
                </button>
                <button type="button" onclick="window.navigateTo && window.navigateTo('clock')" class="min-h-[42px] px-3.5 rounded-xl bg-slate-100 dark:bg-slate-800 hover:bg-slate-200 dark:hover:bg-slate-700 text-slate-800 dark:text-slate-100 text-xs font-extrabold cursor-pointer">
                    ⏰ ${hi ? 'Clock टैब खोलें' : 'Open Clock Tab'}
                </button>
            </div>

            <!-- Quiet Hours (10 PM - 6 AM) & Smart Anti-Spam Cap -->
            <div class="p-3 rounded-xl bg-slate-50 dark:bg-slate-800/60 border border-slate-200/80 dark:border-slate-700/80 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                <div class="flex items-center gap-2.5">
                    <input type="checkbox" ${prefs.quietHoursEnabled ? 'checked' : ''} onchange="window.STSmartNotify.updateField('quietHoursEnabled', this.checked)" class="w-5 h-5 accent-indigo-600 cursor-pointer">
                    <div>
                        <div class="text-xs sm:text-sm font-extrabold text-slate-900 dark:text-white">🌙 ${hi ? 'Quiet Hours (स्पैम-मुक्त रात का समय)' : 'Quiet Hours (No Spam)'}</div>
                        <div class="text-[11px] text-slate-500 dark:text-slate-400">${hi ? 'रात में स्मार्ट नोटिफिकेशन शांत रहेंगे (यूज़र अलार्म फिर भी बजेंगे)' : 'Smart nudges stay silent at night (your alarms still ring)'}</div>
                    </div>
                </div>
                <div class="flex items-center gap-2 shrink-0">
                    <input type="time" value="${esc(prefs.quietStart)}" onchange="window.STSmartNotify.updateField('quietStart', this.value)" class="min-h-[38px] px-2 rounded-lg bg-white dark:bg-slate-900 border border-slate-300 dark:border-slate-700 text-xs font-bold tabular-nums">
                    <span class="text-xs font-bold text-slate-400">to</span>
                    <input type="time" value="${esc(prefs.quietEnd)}" onchange="window.STSmartNotify.updateField('quietEnd', this.value)" class="min-h-[38px] px-2 rounded-lg bg-white dark:bg-slate-900 border border-slate-300 dark:border-slate-700 text-xs font-bold tabular-nums">
                </div>
            </div>

            <!-- All 6 Confirmed Categories -->
            <div class="grid grid-cols-1 md:grid-cols-2 gap-2">
                ${catRows.map(c => `
                    <label class="flex items-center justify-between gap-2.5 p-3 rounded-xl bg-slate-50 dark:bg-slate-800/50 border border-slate-200/70 dark:border-slate-700/70 cursor-pointer">
                        <div class="min-w-0">
                            <div class="text-xs sm:text-sm font-bold text-slate-900 dark:text-white truncate">${c.icon} ${c.title}</div>
                            <div class="text-[11px] text-slate-500 dark:text-slate-400 truncate">${c.desc}</div>
                        </div>
                        <input type="checkbox" ${prefs.categories[c.k] !== false ? 'checked' : ''} onchange="window.STSmartNotify.toggleCategory('${c.k}', this.checked)" class="w-5 h-5 accent-indigo-600 shrink-0 cursor-pointer">
                    </label>
                `).join('')}
            </div>
        `;
    };

    window.STSmartNotify = {
        ensurePrefs: ensureSmartNotifPrefs,
        renderCenterCard: renderSmartNotifCenterCard,
        evaluate: evaluateSmartNotifications,
        notifyJobAdded(jobName, jobType) {
            const name = String(jobName || 'New Recruitment').trim();
            deliverSmartNotification(
                'newJobAdded',
                `job_${name}_${getTodayISO()}`,
                `📢 नई ${jobType || 'Govt/Private'} भर्ती जुड़ी: ${name}`,
                'Career टैब में योग्यता, अंतिम तिथि और आवेदन लिंक देखें।',
                { tab: 'exams' }
            );
        },
        notifyAiSync(summaryText) {
            deliverSmartNotification(
                'aiModelSync',
                `ai_sync_${Math.floor(Date.now() / 60000)}`,
                '🤖 AI / MCP मॉडल कनेक्ट व सिंक हुआ',
                String(summaryText || 'आपका Study Tracker डेटा AI मॉडल के साथ सफलतापूर्वक सिंक हो गया है।'),
                { tab: 'mcp' }
            );
        },
        toggleMaster(val) {
            ensureSmartNotifPrefs().enabled = Boolean(val);
            saveAppData();
            renderSmartNotifCenterCard();
        },
        toggleCategory(key, val) {
            ensureSmartNotifPrefs().categories[key] = Boolean(val);
            saveAppData();
        },
        updateField(key, val) {
            ensureSmartNotifPrefs()[key] = val;
            saveAppData();
        },
        requestPermission() {
            if (hasAndroidBridge() && typeof window.AndroidAlarm.requestNotificationSetup === 'function') {
                try {
                    window.AndroidAlarm.requestNotificationSetup();
                    setTimeout(renderSmartNotifCenterCard, 1200);
                    return;
                } catch (_) {}
            }
            if (typeof Notification !== 'undefined') {
                Notification.requestPermission().then((perm) => {
                    toast(perm === 'granted' ? '✅ Notifications enabled!' : '⚠️ Permission not granted.', perm === 'granted' ? 'success' : 'error');
                    renderSmartNotifCenterCard();
                }).catch(() => {});
            } else {
                toast('📱 Install Study Tracker Android APK for native notifications.', 'info');
            }
        },
        sendTest() {
            const ok = deliverSmartNotification(
                'morningPlan',
                '',
                '✅ Study Tracker Smart Notification Test',
                'बधाई हो! आपके Android और Study Tracker नोटिफिकेशन बिल्कुल सही काम कर रहे हैं।',
                { force: true, tab: 'clock' }
            );
            previewTone(ensureClockData().settings.defaultTone, false);
            if (ok) toast(isHindi() ? '🔔 टेस्ट नोटिफिकेशन भेजा गया!' : '🔔 Test notification sent!', 'success');
        },
        sendClosedAppTest() {
            if (hasAndroidBridge() && typeof window.AndroidAlarm.scheduleTestSmartNotification === 'function') {
                try {
                    const ok = window.AndroidAlarm.scheduleTestSmartNotification(10);
                    if (ok) {
                        toast(isHindi() ? '⏱️ 10 सेकंड का टेस्ट शेड्यूल हुआ — अब ऐप पूरी तरह बंद कर दें, नोटिफिकेशन फिर भी आएगा!' : '⏱️ 10s closed-app alert scheduled — swipe app away now!', 'success');
                        return;
                    }
                } catch (_) {}
            }
            setTimeout(() => {
                this.sendTest();
            }, 10000);
            toast(isHindi() ? '⏱️ 10 सेकंड में वेब टेस्ट नोटिफिकेशन आएगा।' : '⏱️ Web test notification will fire in 10 seconds.', 'info');
        },
        openFromClock() {
            if (typeof window.navigateTo === 'function') {
                window.navigateTo('settings');
                setTimeout(() => {
                    if (typeof window.openSettingsSubpageV219 === 'function') {
                        window.openSettingsSubpageV219('control-panel');
                    }
                    const el = document.getElementById('control-panel-smart-notif-card');
                    if (el && typeof el.scrollIntoView === 'function') {
                        el.scrollIntoView({ behavior: 'smooth', block: 'center' });
                    }
                }, 120);
            }
        }
    };

    // =========================================================================
    // 5. CLASSMATE PER-ITEM CUSTOM RINGTONE INTEGRATION (Reminders + Timer)
    // =========================================================================
    const patchClassMateCustomRingtones = () => {
        // 5A. Inject Per-Reminder Custom Ringtone picker inside #classmate-reminder-form
        const cmForm = document.getElementById('classmate-reminder-form');
        if (cmForm && !document.getElementById('cm-form-custom-tone-slot')) {
            const slot = document.createElement('div');
            slot.id = 'cm-form-custom-tone-slot';
            slot.innerHTML = renderTonePickerBlock('cm-rem', DEFAULT_TONE);
            const btnRow = cmForm.lastElementChild;
            if (btnRow) cmForm.insertBefore(slot, btnRow);
            else cmForm.appendChild(slot);
        }

        // Wrap openClassMateReminderModal to populate existing reminder's custom tone
        if (typeof window.openClassMateReminderModal === 'function' && !window.openClassMateReminderModal.__stTonePatched) {
            const origOpen = window.openClassMateReminderModal;
            window.openClassMateReminderModal = function (editId) {
                const res = origOpen.apply(this, arguments);
                try {
                    const cm = typeof window.ensureClassMateDataStructureV304 === 'function' ? window.ensureClassMateDataStructureV304() : null;
                    const existing = editId && cm && Array.isArray(cm.reminders) ? cm.reminders.find(r => r.id === editId) : null;
                    const tone = existing && existing.customTone
                        ? normalizeTone(existing.customTone)
                        : normalizeTone(cm && cm.settings && cm.settings.customTone ? cm.settings.customTone : DEFAULT_TONE);
                    writeToneToPicker('cm-rem', tone);
                } catch (_) {}
                return res;
            };
            window.openClassMateReminderModal.__stTonePatched = true;
        }

        // Wrap saveClassMateReminderFromModal to attach per-reminder customTone & sync Android
        if (typeof window.saveClassMateReminderFromModal === 'function' && !window.saveClassMateReminderFromModal.__stTonePatched) {
            const origSave = window.saveClassMateReminderFromModal;
            window.saveClassMateReminderFromModal = function (directPayload) {
                const saved = origSave.apply(this, arguments);
                try {
                    if (saved) {
                        saved.customTone = directPayload && directPayload.customTone
                            ? normalizeTone(directPayload.customTone)
                            : readToneFromPicker('cm-rem');
                        saveAppData();
                    }
                } catch (_) {}
                return saved;
            };
            window.saveClassMateReminderFromModal.__stTonePatched = true;
        }

        // Wrap triggerClassMateReminderDeliveryV304 so each ClassMate reminder plays its own custom ringtone!
        if (typeof window.triggerClassMateReminderDeliveryV304 === 'function' && !window.triggerClassMateReminderDeliveryV304.__stTonePatched) {
            const origDeliver = window.triggerClassMateReminderDeliveryV304;
            window.triggerClassMateReminderDeliveryV304 = function (reminder, options) {
                const res = origDeliver.apply(this, arguments);
                try {
                    if (reminder && reminder.customTone && res && res.delivered && res.mode !== 'quiet_hours_silent') {
                        previewTone(reminder.customTone, Number(reminder.level) === 3);
                    }
                } catch (_) {}
                return res;
            };
            window.triggerClassMateReminderDeliveryV304.__stTonePatched = true;
        }

        // 5B removed (Study Timer now has its own dedicated 'clock-timer' ringtone picker inside Clock -> Timer tab).

        // 5C. Also allow custom MP3 / Phone Ringtone inside ClassMate Settings Drawer (#cm-setting-tone)
        const cmToneSelect = document.getElementById('cm-setting-tone');
        if (cmToneSelect && !document.getElementById('cm-settings-custom-tone-wrap')) {
            const box = document.createElement('div');
            box.id = 'cm-settings-custom-tone-wrap';
            box.className = 'mt-2';
            const cm = typeof window.ensureClassMateDataStructureV304 === 'function' ? window.ensureClassMateDataStructureV304() : null;
            const cur = cm && cm.settings && cm.settings.customTone ? normalizeTone(cm.settings.customTone) : DEFAULT_TONE;
            box.innerHTML = renderTonePickerBlock('cm-default', cur);
            cmToneSelect.parentNode.appendChild(box);
            window.STRingtoneEngine.registerChangeHook('cm-default', (t) => {
                try {
                    const cmObj = window.ensureClassMateDataStructureV304();
                    cmObj.settings.customTone = normalizeTone(t);
                    saveAppData();
                } catch (_) {}
            });
        }
    };

    // =========================================================================
    // 6. BOOTSTRAP & HOOKS
    // =========================================================================
    const initAll = () => {
        ensureClockData();
        ensureSmartNotifPrefs();
        patchClassMateCustomRingtones();
        renderSmartNotifCenterCard();
        syncAllToAndroid();

        // Close open 3-dots Clock menus on outside click
        if (!window.__stClockMenuOutsideBound) {
            window.__stClockMenuOutsideBound = true;
            document.addEventListener('click', (ev) => {
                try {
                    const target = ev && ev.target;
                    if (target && typeof target.closest === 'function' && target.closest('[id^="st-clock-menu-"]')) return;
                    if (window.STClockEngine && typeof window.STClockEngine.closeMenus === 'function') {
                        window.STClockEngine.closeMenus();
                    }
                } catch (_) {}
            });
        }

        // Hook Settings subpage & page renders so Smart Notification Card stays fresh on language/permission changes
        const origOpenSub = window.openSettingsSubpageV219;
        if (typeof origOpenSub === 'function' && !origOpenSub.__stSmartNotifPatched) {
            window.openSettingsSubpageV219 = function () {
                const r = origOpenSub.apply(this, arguments);
                try { renderSmartNotifCenterCard(); } catch (_) {}
                return r;
            };
            window.openSettingsSubpageV219.__stSmartNotifPatched = true;
        }
        const origRenderSettings = window.renderSettingsPage;
        if (typeof origRenderSettings === 'function' && !origRenderSettings.__stSmartNotifPatched) {
            window.renderSettingsPage = function () {
                const r = origRenderSettings.apply(this, arguments);
                try { renderSmartNotifCenterCard(); } catch (_) {}
                return r;
            };
            window.renderSettingsPage.__stSmartNotifPatched = true;
        }

        // Hook saveData so Android always receives updated clockData + smartNotifications
        const origSave = window.saveData;
        if (typeof origSave === 'function' && !origSave.__stClockSyncPatched) {
            window.saveData = function () {
                const r = origSave.apply(this, arguments);
                try { syncAllToAndroid(); } catch (_) {}
                return r;
            };
            window.saveData.__stClockSyncPatched = true;
        }

        // Load Clock Study Timer state + start foreground ticker cleanly
        loadTimerState();
        if (timerState.running) ensureTimerTicker();
        syncFloatingTimerPill();

        // Start foreground minute watcher + smart notification evaluation
        if (!clockTickInterval) {
            clockTickInterval = setInterval(() => {
                try { checkWebClockDue(); } catch (_) {}
            }, 15000);
        }
        setTimeout(() => { try { evaluateSmartNotifications(); } catch (_) {} }, 3500);
        setInterval(() => { try { evaluateSmartNotifications(); } catch (_) {} }, 15 * 60 * 1000);

        // v2.18.48: Consume URL deepLink query params (e.g. from PC PWA Desktop Notification click)
        try {
            const params = new URLSearchParams(window.location.search || '');
            const dl = params.get('deepLink');
            if (dl && typeof window.__stOpenDeepLinkV248 === 'function') {
                const stSub = params.get('subTab') || '';
                const stItem = params.get('itemId') || '';
                setTimeout(() => {
                    try { window.__stOpenDeepLinkV248(dl, stSub, stItem); } catch (_) {}
                }, 450);
                try {
                    params.delete('deepLink');
                    params.delete('subTab');
                    params.delete('itemId');
                    const qs = params.toString();
                    window.history.replaceState({}, '', window.location.pathname + (qs ? '?' + qs : '') + (window.location.hash || ''));
                } catch (_) {}
            }
        } catch (_) {}
    };

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', () => setTimeout(initAll, 300));
    } else {
        setTimeout(initAll, 300);
    }
})();
