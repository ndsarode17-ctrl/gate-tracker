# Release notes for Claude

- Each push builds `GateTracker.apk` (GitHub Actions) and publishes it as a release here.
- To show "Update available" in the apps, copy the APK into the downloads repo `ndsarode17-ctrl/ndsarode-apps`
  (`apks/` + `latest.json`) with `tools/publish.sh` (needs that repo cloned to /home/claude/ndsarode-apps):
  - GATE Tracker: `tools/publish.sh gate-tracker GateTracker.apk com.ns.gatetracker 0 "notes"`
  - Laptop Guard: `tools/publish.sh laptop-guard LaptopGuard.apk com.ns.laptopguard 100 "notes"`
- versionCode = build run number (+100 for Laptop Guard).
- Claude study page (AI notes, quizzes, weekly plan, Google Calendar): https://claude.ai/artifact/B82ZVHQwFbLLTdini1SAwY
  It writes study blocks to Google Calendar tagged `[GT:KEY]`; the app reads them from the phone calendar.
- Term II 2026-27 (college schedule 15 Dec 2026): term 21 Dec 2026 – 30 Mar 2027, Sundays working, end-sem 1–13 Apr 2027, next term 1 Jun 2027. BEE backlog exam 7 Jan 2027. College 10:00–17:00.
- Dates and weekday subjects are editable in the app (Settings), so date changes need no new build.
- In-app assistant: Gemini (user's own free key in Settings, stored in state.json on the phone), tool calling via TOOLS/runTool in index.html; add a tool there to let the assistant control a new setting. One-day plan overrides live in S.overrides.
- Laptop link: Laptop Guard (repo laptop-guard, laptop/study.py) gets POST /api/study/state from this app (X-PIN, Tailscale address in Settings), counts Unacademy time on the laptop, blocks chosen sites/apps until check-in, shows plan in the tray, and serves a local dashboard at http://127.0.0.1:8765/dashboard.

## Build 16 (18 Dec 2026)
Screen time card (Tracker), daily app limits (warn 80%, then locked till tomorrow), bedtime lock (settings.bedtimeOn/bedFrom/bedTo), Do Not Disturb during focus (focusDnd), home screen widget (TargetsWidget, reads state.widget), nightly summary reminder (remindSummary 21:45). Settings folded into "More" sections.

## Build 17
Parachutes (S.parachutes, settings.parachutesPerWeek=3; Store.parachuteOn skips limit+bed lock, not check-in). AI limits: AiLimits.kt (prefs "ai"), nightly offer with Yes/Not now/Never, Gemini picks start+goal (rule fallback), steps down 15% on Mondays; manual limit wins and clears AI one.

## Build 24 (20 Dec 2026)
Friday default video day = MIX (Surveying on the first Friday of the month, else SA/GEO alternate weeks from startDate; same on the study page). Exam weeks (last 3 days before BEE, prepStart..examEnd): focus-timer minutes count toward the lecture target ("Study"). "Falling behind" balance tip only between beeExam and prepStart.

## College lectures + attendance (21 Dec 2026)
SY-B, batch B2 timetable is COLLEGE_TT in index.html (Sunday = Foreign Language, day not confirmed). Tracker shows today's lectures as a to-do card (tap: attended → missed → cancelled → clear), overall attendance = attended / (attended + missed), attendance calendar sheet (attCal), lectures in daySheet. Marks: S.days[d].att[start]; holidays: S.days[d].noCollege; timetable edits go to settings.collegeTT. Assistant knows the timetable and has tools mark_attendance, set_no_college, set_lecture, remove_lecture. Same lectures are in Google Calendar as plain weekly events (no [GT:] tag, so the app ignores them).

## Build 28: screen time fix
Usage.minutesByApp counts only while the screen is on AND unlocked (SCREEN_*/KEYGUARD_* events), per-activity resumed tracking; apps open at the start of the range count only if their first event is PAUSED. Screen time hides home screens (Usage.notApps) and packages without a launcher icon. screenTime() also returns `cats` (Play Store category). JS likelyDistracting(): category game/video/social or DISTRACT_NAME; counts as distracting; suggestion "Block X?" opens blockSheet(); settings.notDistracting = user said no.

## BEE unit-by-unit plan (23 Dec 2026)
Until beeExam (beePhase) the notes check-in is off: habits() has `bee` instead of `notes`. BEE_UNITS in index.html holds units, steps and last dates (days before exam, so moving beeExam moves them). Ticks in S.bee[stepId]=date. One tick or 45 min BEE in the focus timer sets day.unlocked='bee' (beeUnlock); 'free' = nothing required (before beeStart). Current unit = first unfinished one whose last date has not passed. Old open BEE deadlines/overrides were moved once to S.oldBee. Notes check-in returns by itself the day after the exam. Assistant tool: mark_bee_step.

## Offline AI + waiting questions + Surveying CCE (23 Dec 2026)
- Model: gemma-4-E2B-it.litertlm (2.59 GB, pinned commit in OfflineAi.kt), DownloadManager into externalFiles/models. LocalLlm.kt (no Android code) runs it with LiteRT-LM 0.21.0; AiService is a separate ":ai" process (GPU first, CPU if that fails, quits 3 min after the last question). Same answer shape as Gemini, so askAssistant() shares the code.
- Order when offline: factAnswer (code, from app data) → noteFor (NOTES, checked) → numericals refused and queued → small AI. fixCall/extraCalls correct its dates, times, names against the user's words; checkAnswer hides answers with numbers/rooms/names not in the data; theoryAnswer removes its formulas and adds FORMULAS. Tested Dec 2026: it invents formulas and gets numericals wrong, so keep these guards.
- S.askQueue = questions waiting for internet (flushQueue on reconnect/resume); S.askLog = their answers.
- tools/aitest: runs LocalLlm.kt on a computer with litertlm-jvm (Java 25, gradle 9.2; copy LocalLlm.kt to gen/ and the model to model.litertlm). Use a temporary branch so no release is published.
- Build: AGP 8.13, Gradle 8.13, Kotlin 2.2.21, arm64 only.
- Surveying CCE Division B dates are added once (S.cceSur).

## Ask: no half answers (23 Dec 2026)
factAnswer() may answer only if understands() knows every word of the question (KNOWN + subjects, dates, times); otherwise the whole question goes on to the AI. attendanceAnswer() does targets, what-ifs, bunking, per subject. The small AI never counts or compares; missingPart() names anything asked that the app has no data on. After any change to these, run tools/tests/ask_shortcuts.py and read every answer (does it answer the WHOLE question?). Add each wrong answer the user reports to that list.

## 24 Dec 2026: question guard, knowledge, photo notes, sync
- isQuestion(): a question never changes the app; Gemini gets no tools for it and any call is dropped. groundCall() (Gemini) and fixCall() (offline AI) use only values the user said. Undo also restores AiLimits (A.aiRestore).
- assets/knowledge.js: HELP (about the app, keep in step with the code) and NOTES2 (checked notes). noteFor() picks the note whose topic comes first in the question and refuses if any important word is not covered. syllabusAnswer() reads SYLLABUS by subject and unit.
- Notes from photos: S.photoNotes, flushPhotoNotes() with Gemini when online; S.photos[].name is the file name.
- assets/sync.js: three-way merge through the PRIVATE repo gate-tracker-data (state.json + photos/). S.sync.base = last common version. Counters are per device (day.cnt). Refuses a public repo. Limits, blocked apps, parachutes, laptop PIN and the GitHub key never leave the device; the Gemini key is AES-encrypted with the GitHub key.
- Tests (paths assume /home/claude/test): big.py (about 1,000 questions + a Gemini that always tries to change things), nat_run.py (natural questions, expected note or AI), sync.py <seed> (phone + tablet, random edits, failures), pn.py (photo notes), e2e.py, many_run.py. In headless Chrome, file:// localStorage is sometimes empty after a reload; that is the browser, not the app.

## 28 Dec 2026: bigger offline AI, GATE notes, wider answers
- OfflineAi.kt has two models: SMALL (Gemma 4 E2B) and BIG (Gemma 4 E4B, offered when RAM > 10 GB; the user's phone has 12 GB). The small file is kept until the big one has answered once (worked()); if the big one fails on GPU and CPU, fallBack() returns to the small one. status().dl is the running download, separate from the model in use.
- assets/knowledge2.js: NOTES3, one note per line (regex ~ text ~ key words), levelling instruments + GATE-only subjects (IS 456:2000, IS 800:2007). Shown with "GATE topic".
- Routing: isTopic (names a noted topic, even without "explain"), isGeneral (not about the app or the day: general knowledge, offline AI only), isOrder ("remind me ... to revise X" is a request), bareTopic ("liquid limit" is not a change). fixTypos() corrects spelling only if the question then matches a note, and says so.
- The tutor prompt gets the 3 nearest checked notes (nearNotes) and must answer instead of refusing. It still may not write formulas; numericals still wait for Gemini.
- Tests: tools/tests/routes.py (paths assume /home/claude/test, with make_requests.py copied to gen.py and an empty ci.txt). Real-model tests: temporary branch wip-offline-ai with its own workflow.

## New college timetable + batches (1 Jan 2027)
COLLEGE_TT = Ver.01 sheet, used from TT_FROM (2 Jan 2027); COLLEGE_TT_OLD stays for earlier days so old marks still match. collegeTT(d) picks by date; user edits go to settings.collegeTT2 (synced). Foreign Language: Saturday 13:00-15:00 by college notice, user is in French (B-101), other rooms in FL_ROOMS. BATCH_PRAC holds B1/B3 practicals; "b1/b3/all batches" questions go through batchesIn → batchAnswer, default is B2. Attendance is the user's only. Test: tools/tests/batches.py.

## Offline maths, sorted notes, PDF import (1 Jan 2027)
- calc.js: own expression engine (no eval), mathAnswer() for typed maths, calcSheet() = calculator (button top right, in Ask). Derivatives and integrals are checked numerically before they are shown.
- solve.js: course numericals. PT = topics with variables and relations. It answers only if every number is matched, every word is known and every given value is used; otherwise '' (then Gemini). solveWhy says why it refused. Never loosen these guards; add a topic or words instead, plus a case in tools/tests/solve.js ('-' = must refuse).
- smart.js: shorthand, typos, follow-ups ("and for b3?"), weekly counts, rooms. Entry point smartFact().
- notes.js: S.photoNotes = added files (6 pages a part), S.noteTopics = one page per topic with parts per source. Gemini sorts, then merges; code refuses new numbers and puts lost formulas back. Only own notes count as check-in and get revision dates.
- PdfImport.kt: PdfRenderer to JPG pages (max 60), from the Add PDF button or Share → PDF → GATE Tracker.
- Tests: node tools/tests/calc.js <calc.js>, node tools/tests/solve.js, python3 tools/tests/notes.py [folder], batches.py.
