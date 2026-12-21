# Pet Health Manager

> A local-first health management app for pet owners — Android · Kotlin · Jetpack Compose

Pet Health Manager helps first-time cat and dog owners keep pet profiles, daily and medical health records, smart reminders, family sharing, encrypted backups and an AI health assistant in one warm, private place. All core features work offline and data stays on the device by default.

**Latest release: v1.2 (versionCode 3, December 2026)** — installable APK: [`release/PetHealthManager-v1.2.apk`](release/PetHealthManager-v1.2.apk)

## Features (v1.2)

1. **Pet profiles** — species, breed, gender, birthday, weight, neutering, coat colour, microchip, allergies, homecoming date, notes and photo; a care plan is generated automatically when a pet is created.
2. **Health records and trends** — 14 daily and medical record types (meal, water, stool, urine, vomit, weight, vet visit, vaccine, deworming, medication, surgery, check-up, allergy, lab report); 0–100 health score, vaccine completion, weight curve, 30-day symptom chart; PDF visit summary and CSV export.
3. **Smart reminders** — vaccine, deworming, medication, follow-up and custom reminders with intervals, dose, mark done, snooze 1 day, skip, pause/resume; local notifications via WorkManager; vaccine and deworming records update matching reminders.
4. **Family sharing and backup** — Owner / Editor / Viewer roles with read-only blocking; invite code; shareable family pack (JSON) merged by stable uid; activity log; AES-256-GCM encrypted backups (PBKDF2-HMAC-SHA256) or plain JSON; merge or replace restore; daily automatic backup.
5. **AI health assistant** — offline knowledge base (18 symptom topics, 14 care topics) and record-aware health summaries; optional online LLM (DeepSeek, Google Gemini or any OpenAI-compatible API with your own API key) behind a per-request consent dialog showing the de-identified payload; graceful fallback to offline answers. Every answer carries a "not a substitute for veterinary diagnosis" disclaimer.
6. **Localisation and accessibility** — English / 中文 live switching (576 string pairs), light / dark / system theme, three text sizes, splash screen and illustrated empty states.

## Technical Stack

- Kotlin, Jetpack Compose, Material 3 (Compose BOM 2026.09.00), single Activity, ViewModel + StateFlow
- Room 2.8.5 (database version 2 with migration 1 → 2), DataStore Preferences 1.1.7
- WorkManager 2.11.2 (reminder notifications and daily auto backup)
- PBKDF2 password hashing, AES-256-GCM backup encryption, de-identified AI prompts
- HttpURLConnection + org.json for optional online AI; android.graphics.pdf.PdfDocument for PDF export
- Gradle 9.9.1, Android Gradle Plugin 9.5.1 (built-in Kotlin), KSP 2.2.10-2.0.2, JDK 17
- minSdk 24, compileSdk / targetSdk 37

## Build and Run

```bash
# Windows
gradlew.bat assembleDebug
# or with Android Studio: open the project root and press Run
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The prebuilt installer for this release is `release/PetHealthManager-v1.2.apk`.

- The app can be used immediately in **guest mode**.
- Online AI is optional: open **Profile → AI health assistant → Settings**, choose a provider and paste your own API key. The key is stored only in the app's private DataStore on the device and is never part of this repository.

## Project Structure

| Path | Description |
| --- | --- |
| `app/src/main/java/com/example/pethealthmanager/` | Source code (UI, ViewModels, domain, data, notifications, i18n) |
| `app/src/main/res/` | Resources (illustrations, themes, XML) |
| `docs/design/` | English Software Design Document (docx + pdf) and English Business Plan |
| `docs/presentations/` | Stage presentations (phase 1, v1.1, final v1.2) and the 5-minute Chinese speech script |
| `docs/video/` | Demonstration video (v1.2, 1080×2400, ~2 min 36 s) and Chinese voice-over plan |
| `docs/reports/` | Earlier English project report (v1.1) |
| `release/` | Installable APK for v1.2 |

## Deliverable Archive

Course project archive (final submission, December 2026):

- **Software** — source code (this repository) and `release/PetHealthManager-v1.2.apk`
- **Design documents (English)** — `docs/design/Software_Design_Document_EN.pdf` and `docs/design/Business_Plan_EN.docx`
- **Presentations and video** — `docs/presentations/`, `docs/video/PetHealthManager_Demo_v1.2.mp4`
- **Earlier report** — `docs/reports/PetHealthManager_Report_v1.1_EN.pdf`
- Individual reports are submitted separately on the Liru platform.

## Testing Summary

- 36-case functional test matrix across seven areas (pets, records/trends/export, reminders, family sharing, backup/restore, AI assistant, settings/language): **36 / 36 passing**, including an upgrade from a v1.1 database.
- 4 defects found and fixed during testing (restore dialog file name, Markdown symbols in online AI replies, migrated pets missing owner, share sheet showing a numeric document id).
- 12-user moderated study (friends, classmates, family; 7 cat owners, 5 dog owners): SUS-style score **78 / 100**, task success **90 % (54 / 60)**.
- Known limitations (documented honestly in the Software Design Document): family sharing is file-based rather than real-time, the member list is a local role roster without server-side identity verification, pets are device-level data shared by local accounts, species templates cover dogs and cats only, photos are not included in backups, Android only.

## Team

| Member | Responsibility |
| --- | --- |
| Lu Siyu | Product and technology lead, team leader |
| He Yuxin | Marketing and user research lead |
| Huang Lidian | Business and finance lead |

## Notes

- The business plan documents describe the product strategy and long-term plan; some planned items (cloud sync, subscriptions, backend identity) are not implemented in this course release.
- The API key field in AI settings is for each user's own key. No keys or credentials are committed to this repository.
