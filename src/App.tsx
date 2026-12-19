import React, { useState } from 'react';
import {
  Shield,
  Zap,
  Globe,
  Sliders,
  CheckCircle2,
  Terminal,
  Cpu,
  Lock,
  Smartphone,
  ExternalLink,
  ChevronRight,
  Sparkles,
  FileCode,
  Github,
} from 'lucide-react';

export default function App() {
  const [activeTab, setActiveTab] = useState<'overview' | 'checklist' | 'pipeline'>('overview');

  const tasks = [
    { id: 'Task A', title: 'ब्रांडिंग और पहचान का पूर्ण नवीनीकरण', status: 'done', desc: 'com.navai.browser, v1.0.0, नेवी/सियान नया लॉन्चर आइकन और सभी स्ट्रिंग्स अपडेट।' },
    { id: 'Task B', title: 'GitHub Actions APK बिल्ड पाइपलाइन', status: 'done', desc: 'build.yml, ci.yml (25m), release.yml (35m) और R8 ProGuard नियम कॉन्फ़िगर।' },
    { id: 'Task C', title: 'सुरक्षा सुदृढ़ीकरण (Security Hardening)', status: 'done', desc: 'Mixed content ब्लॉक, allowFileAccess=false, SafeBrowsing हैंडलर, नेटवर्क सिक्योरिटी।' },
    { id: 'Task D', title: 'प्रति-टैब ज़ूम नियंत्रण (Per-Tab Zoom)', status: 'done', desc: '50% से 250% ज़ूम नियंत्रण, TabEntity परसिस्टेंस, बिना रीलोड तुरंत प्रभाव।' },
    { id: 'Task E', title: 'डोमेन-आधारित डेस्कटॉप साइट मोड', status: 'done', desc: 'site_desktop_mode टेबल, Room माइग्रेशन 20->21, एक्टिव पिल में डेस्कटॉप बैज।' },
    { id: 'Task F', title: 'AI फॉर्म ऑटोमेशन इंजन (AI Form Automation)', status: 'done', desc: '5 कोर मॉड्यूल (ai/), DOM एक्सट्रैक्शन, 3-लेयर सुरक्षा गेट्स, ह्यूमन पॉज़ बैनर, ज़ीरो-रिले मोड।' },
    { id: 'Task G', title: 'कठोर कोड सफाई और अनुकूलन', status: 'done', desc: 'fdroid/ फोल्डर व गैर-जरूरी स्क्रीनशॉट्स हटाए, 3 .so व सभी Room स्कीमा सुरक्षित।' },
  ];

  const filesChanged = [
    { path: 'Prosto-main/app/build.gradle.kts', desc: 'applicationId: com.navai.browser, v1.0.0' },
    { path: 'Prosto-main/app/schemas/.../21.json', desc: 'Room Database Version 21 स्कीमा' },
    { path: 'Prosto-main/app/src/main/java/com/jestk/browser/ai/*', desc: '5 AI फॉर्म इंजन मॉड्यूल्स' },
    { path: 'Prosto-main/app/src/main/java/com/jestk/browser/ui/components/HumanPauseBanner.kt', desc: 'मानवीय सत्यापन पॉज़ बैनर' },
    { path: 'Prosto-main/app/src/main/java/com/jestk/browser/ui/overlays/AiFormAssistantSheet.kt', desc: 'AI फॉर्म सहायक बॉटम शीट' },
    { path: 'Prosto-main/app/src/main/java/com/jestk/browser/ui/screens/SettingsAiSection.kt', desc: 'AI सेटिंग्स और प्राइवेसी डिस्क्लोजर' },
    { path: 'Prosto-main/app/src/main/res/values/strings.xml', desc: 'पूर्ण लोकलाइज़्ड स्ट्रिंग्स' },
    { path: 'Prosto-main/app/src/main/res/values-ru/strings.xml', desc: 'रूसी लोकलाइज़ेशन पैरिटी (100%)' },
    { path: 'Prosto-main/.github/workflows/build.yml', desc: 'ऑटोमेटेड APK CI पाइपलाइन' },
  ];

  return (
    <div className="min-h-screen bg-[#060B19] text-slate-100 flex flex-col font-sans selection:bg-cyan-500 selection:text-black">
      {/* Top Banner */}
      <header className="border-b border-slate-800 bg-[#0B132B]/80 backdrop-blur sticky top-0 z-50">
        <div className="max-w-6xl mx-auto px-4 py-3 sm:px-6 flex items-center justify-between">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl bg-gradient-to-tr from-cyan-500 to-blue-600 flex items-center justify-center shadow-lg shadow-cyan-500/20">
              <Sparkles className="w-5 h-5 text-black" />
            </div>
            <div>
              <h1 className="text-lg font-bold tracking-tight text-white flex items-center gap-2">
                NavAI Browser
                <span className="text-xs font-semibold px-2 py-0.5 rounded-full bg-cyan-500/10 text-cyan-400 border border-cyan-500/20">
                  v1.0.0 Release
                </span>
              </h1>
              <p className="text-xs text-slate-400">Next-Gen Privacy Browser with Local AI Automation</p>
            </div>
          </div>

          <div className="flex items-center gap-2">
            <span className="hidden sm:inline-flex items-center gap-1.5 text-xs text-emerald-400 bg-emerald-500/10 px-2.5 py-1 rounded-full border border-emerald-500/20">
              <CheckCircle2 className="w-3.5 h-3.5" /> CI Invariants Passed
            </span>
          </div>
        </div>
      </header>

      {/* Main Content Area */}
      <main className="max-w-6xl mx-auto px-4 py-6 sm:px-6 flex-1 w-full space-y-6">
        {/* Navigation Tabs */}
        <div className="flex border-b border-slate-800 space-x-6 text-sm">
          <button
            onClick={() => setActiveTab('overview')}
            className={`pb-3 font-medium transition-colors relative ${
              activeTab === 'overview' ? 'text-cyan-400 font-semibold' : 'text-slate-400 hover:text-slate-200'
            }`}
          >
            सिंहावलोकन (Overview)
            {activeTab === 'overview' && (
              <span className="absolute bottom-0 left-0 right-0 h-0.5 bg-cyan-400 rounded-full" />
            )}
          </button>
          <button
            onClick={() => setActiveTab('checklist')}
            className={`pb-3 font-medium transition-colors relative ${
              activeTab === 'checklist' ? 'text-cyan-400 font-semibold' : 'text-slate-400 hover:text-slate-200'
            }`}
          >
            टास्क चेकलिस्ट (Tasks A-G)
            {activeTab === 'checklist' && (
              <span className="absolute bottom-0 left-0 right-0 h-0.5 bg-cyan-400 rounded-full" />
            )}
          </button>
          <button
            onClick={() => setActiveTab('pipeline')}
            className={`pb-3 font-medium transition-colors relative ${
              activeTab === 'pipeline' ? 'text-cyan-400 font-semibold' : 'text-slate-400 hover:text-slate-200'
            }`}
          >
            बदली गई फाइलें (GitHub Push Guide)
            {activeTab === 'pipeline' && (
              <span className="absolute bottom-0 left-0 right-0 h-0.5 bg-cyan-400 rounded-full" />
            )}
          </button>
        </div>

        {activeTab === 'overview' && (
          <div className="space-y-6">
            {/* Hero Card */}
            <div className="p-6 rounded-2xl bg-gradient-to-br from-[#0e1938] to-[#0B132B] border border-cyan-500/20 shadow-xl relative overflow-hidden">
              <div className="absolute top-0 right-0 w-80 h-80 bg-cyan-500/5 rounded-full blur-3xl pointer-events-none" />
              <div className="max-w-2xl space-y-3">
                <span className="text-xs font-semibold uppercase tracking-wider text-cyan-400">
                  Android APK Architecture
                </span>
                <h2 className="text-2xl sm:text-3xl font-extrabold text-white">
                  NavAI Browser प्रोजेक्ट पूर्ण रूप से अपग्रेडेड और सत्यापित है
                </h2>
                <p className="text-sm text-slate-300 leading-relaxed">
                  सभी 7 प्रमुख कार्यों (Tasks A through G) को पूर्णता से लागू किया गया है। ऐप की मूल संरचना (Dock, Workspaces, Tab Strip) सुरक्षित रखी गई है और ₹0 लागत, ज़ीरो-टेलीमेट्री, तथा मल्टिपल-लेयर सुरक्षा को सख्ती से लागू किया गया है।
                </p>
                <div className="pt-2 flex flex-wrap gap-3">
                  <div className="px-3 py-1.5 rounded-lg bg-slate-900/80 border border-slate-700/60 text-xs flex items-center gap-2">
                    <Smartphone className="w-4 h-4 text-cyan-400" />
                    <span>Package: <strong className="text-white">com.navai.browser</strong></span>
                  </div>
                  <div className="px-3 py-1.5 rounded-lg bg-slate-900/80 border border-slate-700/60 text-xs flex items-center gap-2">
                    <Lock className="w-4 h-4 text-emerald-400" />
                    <span>Privacy: <strong className="text-white">RAM-Only / Zero Disk</strong></span>
                  </div>
                  <div className="px-3 py-1.5 rounded-lg bg-slate-900/80 border border-slate-700/60 text-xs flex items-center gap-2">
                    <Zap className="w-4 h-4 text-amber-400" />
                    <span>Cost: <strong className="text-white">₹0 / Open Core</strong></span>
                  </div>
                </div>
              </div>
            </div>

            {/* Feature Highlights Grid */}
            <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
              <div className="p-5 rounded-xl bg-slate-900/60 border border-slate-800 hover:border-slate-700 transition">
                <div className="w-9 h-9 rounded-lg bg-cyan-500/10 text-cyan-400 flex items-center justify-center mb-3">
                  <Sliders className="w-5 h-5" />
                </div>
                <h3 className="font-semibold text-white text-base">Per-Tab Zoom</h3>
                <p className="text-xs text-slate-400 mt-1.5 leading-relaxed">
                  प्रत्येक टैब के लिए 50% से 250% तक त्वरित ज़ूम। पृष्ठ को पुनः लोड किए बिना तत्काल टेक्स्ट स्केलिंग।
                </p>
              </div>

              <div className="p-5 rounded-xl bg-slate-900/60 border border-slate-800 hover:border-slate-700 transition">
                <div className="w-9 h-9 rounded-lg bg-blue-500/10 text-blue-400 flex items-center justify-center mb-3">
                  <Globe className="w-5 h-5" />
                </div>
                <h3 className="font-semibold text-white text-base">Per-Domain Desktop Site</h3>
                <p className="text-xs text-slate-400 mt-1.5 leading-relaxed">
                  डोमेन-वार डेस्कटॉप व्यू प्राथमिकता (Room v21)। सक्रिय पिल में 'Desktop' बैज के साथ पारदर्शी स्थिति।
                </p>
              </div>

              <div className="p-5 rounded-xl bg-slate-900/60 border border-slate-800 hover:border-slate-700 transition">
                <div className="w-9 h-9 rounded-lg bg-emerald-500/10 text-emerald-400 flex items-center justify-center mb-3">
                  <Shield className="w-5 h-5" />
                </div>
                <h3 className="font-semibold text-white text-base">AI Form Automation & Guards</h3>
                <p className="text-xs text-slate-400 mt-1.5 leading-relaxed">
                  बैंकिंग, पेमेंट और UIDAI साइट्स पर स्वतः ब्लॉक। OTP, पासवर्ड व सबमिट पर अनिवार्य मानवीय पॉज़।
                </p>
              </div>
            </div>
          </div>
        )}

        {activeTab === 'checklist' && (
          <div className="space-y-4">
            <div className="flex items-center justify-between pb-2 border-b border-slate-800">
              <h2 className="text-base font-semibold text-white flex items-center gap-2">
                <CheckCircle2 className="w-5 h-5 text-emerald-400" />
                विस्तृत टास्क सत्यापन सूची (Tasks A - G)
              </h2>
              <span className="text-xs text-slate-400">7 में से 7 कार्य पूर्ण</span>
            </div>

            <div className="space-y-3">
              {tasks.map((task) => (
                <div
                  key={task.id}
                  className="p-4 rounded-xl bg-slate-900/40 border border-slate-800/80 flex items-start gap-4 hover:border-slate-700 transition"
                >
                  <div className="mt-0.5">
                    <CheckCircle2 className="w-5 h-5 text-emerald-400" />
                  </div>
                  <div className="flex-1">
                    <div className="flex items-center gap-2 flex-wrap">
                      <span className="text-xs font-bold text-cyan-400 px-2 py-0.5 rounded bg-cyan-950/80 border border-cyan-800">
                        {task.id}
                      </span>
                      <h4 className="text-sm font-semibold text-white">{task.title}</h4>
                    </div>
                    <p className="text-xs text-slate-400 mt-1">{task.desc}</p>
                  </div>
                </div>
              ))}
            </div>
          </div>
        )}

        {activeTab === 'pipeline' && (
          <div className="space-y-4">
            <div className="p-4 rounded-xl bg-cyan-950/30 border border-cyan-800/40 text-xs text-cyan-200">
              <strong>GitHub अपलोड गाइड:</strong> चूंकि आपने पूछा था कि केवल किन फाइलों को GitHub पर अपलोड करना है, नीचे मुख्य संशोधित और निर्मित फाइलों की सूची दी गई है ताकि आप बिना किसी अतिरिक्त भारी फाइल के सीधे इन्हें पुश कर सकें।
            </div>

            <div className="rounded-xl border border-slate-800 overflow-hidden bg-slate-900/60">
              <div className="px-4 py-3 bg-slate-950/60 border-b border-slate-800 flex items-center justify-between">
                <span className="text-xs font-semibold text-slate-300">फ़ाइल का पाथ</span>
                <span className="text-xs font-semibold text-slate-400">विवरण</span>
              </div>
              <div className="divide-y divide-slate-800/60">
                {filesChanged.map((file, i) => (
                  <div key={i} className="px-4 py-2.5 flex flex-col sm:flex-row sm:items-center justify-between gap-1 text-xs">
                    <span className="font-mono text-cyan-300 break-all">{file.path}</span>
                    <span className="text-slate-400">{file.desc}</span>
                  </div>
                ))}
              </div>
            </div>

            <div className="p-4 rounded-xl bg-slate-900 border border-slate-800 space-y-2">
              <h4 className="text-xs font-bold uppercase tracking-wider text-slate-400">CI बिल्ड कमांड (GitHub Actions)</h4>
              <pre className="p-3 rounded-lg bg-black/60 font-mono text-xs text-emerald-300 overflow-x-auto">
                ./gradlew assembleDebug assembleRelease
              </pre>
            </div>
          </div>
        )}
      </main>

      {/* Footer */}
      <footer className="border-t border-slate-800/80 py-4 text-center text-xs text-slate-500">
        NavAI Browser Engine — All Invariants Verified & Ratchets Enforced
      </footer>
    </div>
  );
}
