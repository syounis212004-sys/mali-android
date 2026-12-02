# MALI — Implementation Plan (draft pending design approval)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** إصدار APK تجريبي محلي آمن قابل للتثبيت يثبت دقة الدفتر وتحليل رسائل اصطناعية، ثم توسعة التطبيق عبر سبع مراحل.

**Architecture:** وحدات Kotlin مستقلة للمال والدفتر وSMS والأمان والميزات، وصول بيانات Room/SQLCipher وواجهة Compose. لا شبكة في تطبيق المستخدم.

**Tech Stack:** Kotlin, Compose, Room, SQLCipher, Keystore, Gradle, GitHub Actions.

**Spec:** `docs/superpowers/specs/2026-12-01-mali-design.md`

## Global Constraints
- minSdk 29؛ RTL/LTR؛ ILS/USD بدقتين وJOD بثلاث؛ لا Float/Double للأموال.
- لا INTERNET ولا backend/telemetry، لا بيانات حقيقية في GitHub/CI.
- كل مرحلة فرع وPR وبوابات فعلية؛ لا إصدار عند فشل بوابة إلزامية.
- قفل حقيقي وتشفير وحفظ احتياطي أساسي قبل استخدام بيانات مالية؛ P1 تجريبي فقط.
- الخطة الحالية مسودة قابلة للمراجعة؛ تثبيت إصدارات AGP/Kotlin/Compose/SQLCipher ومعلمات KDF بناءً على فحص البيئة قبل التنفيذ.

## Review Focus
- JOD بثلاث منازل وعدم اختلاط العملات؛ T2.
- رسالة تحمل رصيداً ومبلغاً ورسومًا أو OTP؛ T5.
- استعادة ملف تالف أو كلمة مرور خاطئة دون مساس بالبيانات؛ T4.
- القفل أثناء قراءة بيانات مع إعادة إنشاء Activity؛ T3/T6.
- إعادة معالجة نفس الحدث بعد crash وعدم مضاعفة الحركات؛ T3/T5.

## بنية الملفات المقترحة
```
app/
core/money/
core/ledger/
core/security/
core/database/
core/sms/
core/designsystem/
feature/home/
feature/accounts/
feature/transactions/
feature/review/
feature/budget/
feature/settings/
feature/backup/
feature/debt/ feature/savings/ feature/reports/ feature/forecast/ # لاحقاً
fixtures/sms/
.github/workflows/ci.yml
.github/workflows/release.yml
docs/superpowers/specs/
docs/superpowers/plans/
docs/adr/
```
مسارات Kotlin المقترحة `src/main/kotlin/com/mali/personal/<area>/` و`src/test/kotlin/...` و`src/androidTest/kotlin/...`. يثبت namespace بعد اعتماد اسم الحزمة. يمكن تجميع الوحدات الصغيرة مع المحافظة على حدود المجال (Ponytail).

## P1 — APK 0.1.0 (أول تجربة)
### T1: Bootstrap + CI + privacy baseline
**Files:** `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/src/main/res/xml/backup_rules.xml`, `app/src/main/res/xml/data_extraction_rules.xml`, `.github/workflows/ci.yml`, `tools/check_apk_privacy.py`.
**Interfaces:** تطبيق `com.mali.personal` (مقترح)؛ CI job IDs `unit-core`, `lint-android`, `security-privacy`, `emulator-api29`, `emulator-modern`, `build-debug`, `release-gate`؛ `graphify-check` عند تثبيت أداة موثقة.
- [ ] اكتب اختبار سياسة manifest/backup يفشل مع INTERNET أو مسار نسخ مسموح.
- [ ] نفذه وأثبت رفض fixture غير صالح.
- [ ] ثبّت الإصدارات المتوافقة، Gradle wrapper والتحقق من التبعيات؛ scaffold من دون مكتبات شبكة أو صلاحيات SMS في P1.
- [ ] `./gradlew :app:assembleDebug :app:lintDebug`؛ افحص APK الفعلي وmanifest المدمج، واجتياز fixture صالح.
- [ ] Commit `chore: initialize offline android and CI`.

### T2: Money + ledger domain
**Files:** `core/money/.../Money.kt`, `MoneyTest.kt`; `core/ledger/.../Journal.kt`, `Ledger.kt`, `LedgerTest.kt`.
**Interfaces:** `Money(currency: Currency, minor: Long)`؛ `parseMoney(input: String, currency: Currency): Money` مع رفض غير دقيق؛ `Journal(id: String, postings: List<Posting>)`؛ `validateJournal(journal: Journal): Unit`؛ `balance(accountId: String, currency: Currency, entries: List<Journal>): Money`.
- [ ] اختبارات `ilsExactAddition` (10.10+20.20=3030 minor)، `jodThreeDigits` (1.234=1234)، `rejectExtraDecimals`، `rejectCrossCurrencySum`، `rejectOverflow`، `unbalancedJournalRejected`، `expenseLowersAsset` (10000-4550=5450).
- [ ] شغّل `./gradlew :core:money:test :core:ledger:test` بعد إنشاء وحدات JVM، وتحقق من فشل assertions المطلوبة قبل التطبيق.
- [ ] نفذ العملات الدقيقة، الحسابات الموقعة والقيود المتوازنة؛ لا تعديل مباشر للأرصدة.
- [ ] أعد تشغيل الاختبارات وتحقق من PASS.
- [ ] Commit `feat: exact money and ledger domain`.

### T3: Vault + encrypted database + journal repository
**Files:** `core/security/.../Vault.kt`, `VaultTest.kt`, `core/database/.../MaliDatabase.kt`, `JournalDao.kt`, `JournalRepository.kt`, `src/androidTest/.../VaultLedgerTest.kt`.
**Interfaces:** `Vault.unlock(credential): VaultSession` / `lock()`؛ `JournalRepository.post(journal, sourceId: String?): PostResult` ذري؛ `observeAccounts()` لا يعمل عند القفل؛ مفاتيح واسترداد لا تحفظ خاماً.
- [ ] اختبارات `lockedVaultCannotQuery`، `failedPinKeepsData`، `biometricInvalidationRecovery`، `duplicateSourcePostsOnce`، `crashRollback`، `plaintextAbsentOnDisk` و`migrationPreservesRows` (عند أول ترحيل فعلي).
- [ ] أثبت الفشل أولاً ثم نفذ SQLCipher وخزنة Keystore وغلاف PIN/استرداد مستقل، مصادقة وقيود DB؛ لا سجل plaintext ولا destructive migration.
- [ ] `./gradlew :core:database:connectedDebugAndroidTest :core:security:connectedDebugAndroidTest` بعد تعريف وحدات Android؛ اختبر API29 وحديث.
- [ ] Commit `feat: encrypted vault and atomic journal persistence`.

### T4: Minimal encrypted portable backup
**Files:** `feature/backup/.../BackupService.kt`, `BackupCodec.kt`, `BackupCodecTest.kt`, `BackupRestoreTest.kt`.
**Interfaces:** `export(snapshot, password, output)`؛ `preview(input, password): BackupPreview`؛ `restoreReplace(preview): RestoreResult`؛ `.mali` versioned AEAD, import validated/staged atomically.
- [ ] اختبارات `roundTripOnFreshVault`، `wrongPasswordNoMutation`، `tamperNoMutation`، `interruptedRestoreRollback` و`rejectOversizedHeader`.
- [ ] أثبت الفشل، ثم نفذ تصدير snapshot متسق واستعادة استبدال مؤكدة عبر منتقي الملفات؛ لا مفاتيح جهاز خام. دمج ومرفقات كاملة P7.
- [ ] `./gradlew :feature:backup:testDebugUnitTest :feature:backup:connectedDebugAndroidTest`.
- [ ] Commit `feat: password encrypted backup and safe restore`.

### T5: Synthetic SMS lab + local learning baseline
**Files:** `core/sms/.../SmsParser.kt`, `SmsEvent.kt`, `RuleStore.kt`, `SmsParserTest.kt`, `fixtures/sms/synthetic.json`, `feature/review/.../SmsLabViewModel.kt`.
**Interfaces:** `parse(event: SmsEvent, context: ParserContext): ParserResult` (Ignored/Review/Candidate)، `confirm(candidate): Journal`، `ignore(event, scope): RuleRevision`، `disableRule(id)`؛ حفظ idempotency عبر T3. لا صلاحيات SMS حقيقية.
- [ ] أنشئ fixtures عربية/إنجليزية/عبرية؛ اختبارات `arabicDebit4550`، `englishCredit50000`، `hebrewJod1234`، `balanceIsNotAmount`، `otpNeverStored`، `unknownSenderNotStored`، `unknownAccountReview`، `ambiguousCurrencyReview`، `similarPurchasesNotMergedSilently`، `sameEventPostsOnce`، `learnedIgnoreScoped`، `disabledIgnoreRestoresReview`.
- [ ] أثبت الفشل؛ نفذ قواعد صريحة مع normalization، تصنيف محدود وتقييم ثقة، مراجعة عند نقص أو تعارض. حفظ النصوص المقبولة فقط ضمن الخزنة. لا تسجيل تلقائي استناداً إلى درجة الثقة وحدها.
- [ ] `./gradlew :core:sms:test` (وحدة JVM)؛ تكامل مختبر debug مع T3. بيانات المختبر معزولة.
- [ ] Commit `feat: synthetic SMS parsing and reversible local rules`.

### T6: Compose baseline + budget + acceptance
**Files:** `core/designsystem/.../MaliTheme.kt`, `feature/home/.../HomeScreen.kt`, `feature/accounts/.../AccountsScreen.kt`, `feature/transactions/.../TransactionsScreen.kt`, `feature/budget/.../BudgetScreen.kt`, `feature/settings/.../PrivacySettings.kt`, `app/.../MaliNavigation.kt`, `app/src/androidTest/.../MaliJourneyTest.kt`.
**Interfaces:** `PrivacyState(hidden: Boolean, locked: Boolean)` موحد؛ `HomeUiState` أرصدة حسب العملة؛ `BudgetSummary` مصروف فعلي وحد وفائض؛ `SmsLabScreen` debug.
- [ ] اختبارات `manualExpenseUpdatesBalance`، `monthlyBudgetExcess`، `hiddenValuesStayHiddenAfterRestart`، `lockedRecentPreviewNeutral`، `rtlAndLtr`، `demoSmsConfirmAndIgnore`، `appWorksWithoutSmsOrNetwork`.
- [ ] أثبت الفشل؛ نفذ الشاشات الأساسية/عين/قفل/إعدادات الخصوصية/نسخ واستعادة/تقرير شهري نصي أساسي. لا صفحات فارغة تدعي وظائف مستقبلية.
- [ ] `./gradlew :app:connectedDebugAndroidTest :app:assembleDebug :app:lintDebug`؛ افحص على محاكي هاتف API29 وحديث ولوحي؛ اختبار يدوي بصري.
- [ ] Commit `feat: first offline finance and SMS lab experience`.

### T7: Release gates
**Files:** `.github/workflows/release.yml`, `tools/check_apk_privacy.py`, `docs/testing/p1-acceptance.md`, `CHANGELOG.md`.
- [ ] اجمع تقارير الاختبارات والـlint وprivacy وAPK، وتحقق من عدم وجود بيانات حقيقية في fixtures أو logs.
- [ ] `apksigner verify --verbose --print-certs <apk>`، تحقق من package/version/minSdk وSHA256؛ debug artifact أو release فقط إذا توافر المفتاح المحمي.
- [ ] تشغيل CI فعلي وإرفاق الروابط ونتائج البوابات؛ لا ادعاء نجاح دون سجلات. اختبار الجهاز الحقيقي لاحقاً قبل اعتماد 1.0.
- [ ] PR ومراجعة، دمج بعد البوابات، APK تجريبي `0.1.0`.

## المراحل التالية: backlog قابل للاختبار (خطط ملفات واختبارات مفصلة لكل مرحلة بعد مراجعة السابقة)
- [ ] P2 / 0.2.0: ledger كامل، الرصيد الأولي المؤكد، تحويل ورسوم/مقاصة عملات، استرداد جزئي، split، audit/undo، بحث وسلة محذوفات. القبول: تحويل 100 ورسوم 2 يغير المصروف 2 فقط؛ استرداد جزئي 20 من شراء 50 يخفض صافي المصروف إلى 30؛ رصيد البنك لا يستبدل الدفتر بصمت. فروع `feat/p2-ledger`.
- [ ] P3 / 0.3.0: SMS permission onboarding، whitelist، import since inclusive، multipart، encrypted queue، reconciliation، تعلم محلي. القبول: غير المعتمد وOTP لا يخزنان، locked inbox مشفر، إعادة تشغيل بلا تكرار، عدم السماح بالإذن يبقي الوضع اليدوي، تعويض الاستيراد؛ اختبار هاتف حقيقي وفق توفره. `feat/p3-sms`.
- [ ] P4 / 0.4.0: budgets rollover، debts/installments، recurring، goals/allocations، calendar. القبول: يوم 31 في فبراير بلا فجوة، سداد جزئي صحيح، الصندوق الافتراضي لا يزيد الأصول، عدم تكرار المتوقع والفعلي. `feat/p4-planning`.
- [ ] P5 / 0.5.0: forecasts، comparisons، local insights، charts، explainable health score. القبول: denominator صفر لا نسبة مضللة، سعر صرف غائب لا إجمالي زائف، توقع لا يضاعف دفعة سددت. `feat/p5-insights`.
- [ ] P6 / 0.6.0: themes/fonts، home reorder، density، RTL/LTR، actual composables in onboarding، widgets/shortcuts، tablet/foldables، reduce motion/TalkBack. القبول: demo لا يلوث الدفتر، widget مقفل لا يكشف المال، إعدادات ثابتة بعد إعادة التشغيل. `feat/p6-experience`.
- [ ] P7 / 1.0.0: merge/replace backup كامل، صور مشفرة، PDF/CSV/XLSX، local APK verifier، purge، مراجعة أمنية واختبار حقيقي. القبول: نسخة محمولة مع المرفقات والقواعد، دمج idempotent، ملف خبيث يرفض، CSV formula escaping، APK معدل/أقدم يرفض، عدم وجود INTERNET في APK النهائي. `feat/p7-release`.

## Handoff
هذه مسودة خطة P1 ومسار بقية المراحل؛ لا يمكن تثبيت أوامر جميع الوحدات قبل scaffold والتحقق من أسماء مهام Gradle، ويجب تحديثها وفق الواقع. لم ينفذ أو يشغل أي اختبار بعد. لا repo ولا مفتاح release متاحين في هذه المحادثة. بعد موافقة التصميم وإتاحة المستودع، تعتمد خطة P1 النهائية مع TDD ومراجعة مستقلة إذا توفر subagent، ثم يبدأ التنفيذ. لا يطلب من المستخدم إرسال أسرار التوقيع في المحادثة.

## Amendment 2026-12-02
The user's explicit request for online updates supersedes the original no-INTERNET constraint only for the signed release updater from 1.3.0 onward. Other privacy constraints and local financial data remain unchanged. See 2026-12-02-v1.3.0-online-updates.md.
