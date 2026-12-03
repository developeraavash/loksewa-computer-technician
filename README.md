# LokSewa Computer Technician Prep (Android · Java + Supabase)

Android exam preparation portal built in **Java** for **Public Service Commission (लोक सेवा आयोग) — Nepal Miscellaneous Service, Non-Gazetted First Class, Computer Technician (कम्प्युटर टेक्निसियन वा सो सरह)** aligned to the **2080/10/22 BS** official syllabus.

## Key Features
- **Supabase Authentication (`SupabaseAuthClient`)**:
  - **Email & Password Sign In / Sign Up** with inline 6-digit Email OTP verification.
  - **Continue with Google (OAuth 2.0 + PKCE `S256`)** via Android Custom Tabs and `loksewa://auth/callback` deep-link handling.
  - **Guest Practice Mode** for instant offline/online practice without mandatory registration.
- **Live Supabase Cloud Sync (`SupabaseSyncClient`)**:
  - Auto-syncs active MCQs from `public.mcq_questions` with offline local JSON caching (**`5,425` strictly `2080/10/22` syllabus-verified MCQs across all 14 official units**: `P1_GA`, `P1_PM`, and `U1`–`U12`).
  - Syncs user mock exam telemetry to `public.exam_attempts` and user profiles to `public.profiles` protected by Row Level Security (RLS).
- **Official Paper I 50-MCQ Exam Simulator**:
  - Exact PSC blueprint: **45-minute countdown timer**, **+2.0 marks** per right answer, **-20% (-0.40 marks)** negative marking per wrong answer, **0.0** for skipped, **40.0/100** pass threshold, and **Capital Letter (`A, B, C, D`)** options.
- **Modern Syllabus Dashboard & Practical Typing Calculator**:
  - Category filter chips (`All Syllabus`, `Loaded MCQs`, `Technical IT`, `GK & Public Mgmt`), live search, bookmarks, mistake revision, and exact PSC Page-15 Devanagari & English typing marks calculator.

## Setup & Build
1. Copy `local.properties.example` to `local.properties` and set `sdk.dir`, `SUPABASE_URL`, and `SUPABASE_ANON_KEY`.
2. Build Debug & Release APKs:
```bash
./gradlew assembleDebug assembleRelease --no-daemon
```
