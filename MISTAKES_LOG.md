# MISTAKES & CORRECTIONS LOG

यह फ़ाइल भविष्य में होने वाली सभी गलतियों, उनके कारणों, और सुधारों को ट्रैक करने के लिए बनाई गई है। हर नए रन से पहले इसे पढ़ना अनिवार्य है।

| क्र.सं. | गलती / समस्या | कारण | किया गया सुधार | बारंबारता |
|---|---|---|---|---|
| 1 | hardcoded text literal '$zoom%' in TabMenuSiteSettings.kt | Compose Text में सीधे स्ट्रिंग इंटरपोलेशन का उपयोग किया | values व values-ru में tab_context_zoom_percent स्ट्रिंग जोड़ी और stringResource से बदला | 1 |
| 2 | unused import org.json.JSONObject in DomBridgeController.kt | फ़ाइल निर्माण में अप्रयुक्त इम्पोर्ट रह गया था | अप्रयुक्त इम्पोर्ट को हटाया और check_invariants.py से री-वेरीफाई किया | 1 |
| 3 | duplicate mid-file import in TabProfiles.kt:49 | पैच जोड़ते समय डुप्लीकेट import रह गया | डुप्लीकेट import हटाया और mid-file import जाँच 0 की | 1 |
| 4 | unexhaustive when in PageEventHandler.kt | SetDomainDesktopMode ब्रांच जोड़ना छूटा | PageEventHandler में SetDomainDesktopMode ब्रांच जोड़ी | 1 |
| 5 | missing resource R.string.a11y_close in AiFormAssistantSheet.kt:86 | गलत string कुंजी संदर्भित की | R.string.dismiss से बदला; सभी R.* जाँच 0 त्रुटि | 1 |
| 6 | contradictory usesCleartextTraffic="true" in AndroidManifest.xml:100 | network_security_config false होने के बाद भी manifest में true था | manifest से usesCleartextTraffic="true" हटाया | 1 |
| 7 | stale prostobrowser.com privacy URL व GPL attribution अभाव | About सेक्शन अपडेट नहीं हुआ था | GitHub privacy URL जोड़ा व GPL-3.0 attribution पंक्ति जोड़ी | 1 |
| 8 | AI stores uninitialized और AI UI/PauseBanner unmounted | JestkApplication, TabPill, JestkApp वायरिंग छूटी थी | init कॉल, ActiveTabPill क्लिक, ModalBottomSheet और HumanPauseBanner माउंट किए | 1 |
| 9 | SettingsAiSection में Disconnect/Clear बटन छूटा | terminateConnector() के लिए UI नहीं थी | ai_settings_terminate_connector पंक्ति जोड़ी | 1 |
| 10 | Desktop badge केवल menu खुले होने पर दिखता था व SiteDesktopModeRepository.set कॉल नहीं हो रहा था | TabPill menu बंद होने पर TabMenuSiteActions.None भेजता था | isDesktopMode पैरामीटर जोड़ा व Workspaces.setTabWebPrefs से domain persistence जोड़ी | 1 |
| 11 | selectDropdown polling नहीं था व pause Allow/Stop पर highlight साफ नहीं होता था | डोम ब्रिज में async retry/cleanup छूटा था | 12×250ms polling और buildRemoveHighlightScript() cleanup जोड़ा | 1 |
| 12 | Android प्रोजेक्ट Prosto-main/ के अंदर बंद था, docs/assets/fastlane बाकी थे और AiConnectedGlow.kt + AiSessionState लागू नहीं हुए थे | पिछले राउंड में Task H को रोका गया था और प्रोजेक्ट रूट पर मूव नहीं किया गया था | प्रोजेक्ट रूट पर मूव कर Prosto-main/, docs/, assets/, fastlane/ हटाए; AiConnectedGlow.kt और AiSessionState जोड़े व वायर किए | 1 |
| 13 | unused import androidx.compose.ui.Alignment in SettingsAiSection.kt:40 | नया Compose स्क्रीन लिखते समय अप्रयुक्त इम्पोर्ट रह गया | इम्पोर्ट हटाया और tools/check_invariants.py + file_size_ratchet.py दोबारा पास कराए | 1 |
| 14 | AiBridgeClient.onOpen ने bridge_connected संदेश आने से पहले ConnectedIdle सेट किया | WS HTTP upgrade को वास्तविक हैंडशेक मान लिया था | onOpen में Connecting रखा और केवल bridge_connected संदेश मिलने पर ConnectedIdle सेट किया | 1 |
| 15 | AiConnectorStore में lastUsedAtMs केवल RAM में अपडेट होता था और testActiveConnector इसे अपडेट नहीं करता था | saveConnectorsJson कॉल छूटी थी | touchActiveLastUsed() जोड़कर beginWork, onToolMessage और testActiveConnector सफलता पर एन्क्रिप्टेड सेव जोड़ा | 1 |
| 16 | DomBridgeController.getScreenState JSON पेलोड में automationSpeed और speedInstruction नहीं भेज रहा था | मॉडल पेलोड में स्पीड फ़ील्ड छूटे थे | getScreenState परिणाम में automationSpeed और speedInstruction जोड़े | 1 |
| 17 | SettingsAboutSectionTest.kt:47 में पुरानी prostobrowser.com/privacy URL जाँच बाकी थी | URL बदलने के बाद टेस्ट अपडेट नहीं हुआ था | PRIVACY_POLICY_URL से सिंक किया और हटाए गए LicensesRows का टेस्ट भी हटाया | 1 |
| 18 | unused imports (background, Color, RoundedCornerShape) in SettingsAboutSection.kt व HomeScreen.kt | नया navai_logo.png लगाते समय पुराने बॉक्स/आकृति स्टाइल हटाए गए | तीनों अप्रयुक्त इम्पोर्ट हटाए और check_invariants.py पास कराया | 1 |
