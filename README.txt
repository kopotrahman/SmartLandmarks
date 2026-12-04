CSE 489 Lab Exam v5 — Smart Geo-Tagged Landmarks (Android)
============================================================

1. PROJECT OVERVIEW
-------------------
An Android app (Kotlin, XML views) that works with the faculty-provided REST API
(https://labs.anontech.info/cse489/exm3/api.php) to view, visit, filter, add,
soft-delete and restore geo-tagged landmarks. It keeps working offline and handles
the asynchronous visit -> job -> poll flow with WorkManager.

Setup
  1. Open the project folder in Android Studio and let Gradle sync.
  2. Put your personal key in:
       app/src/main/java/com/cse489/landmarks/data/ApiConfig.kt  ->  API_KEY
  3. Run on a device or emulator (API 24+). Allow location when asked.

2. FEATURES IMPLEMENTED
-----------------------
Bottom navigation with 4 tabs: Map, Landmarks, Activity, Add/View.

* Landmarks display — fetched from get_landmarks; title, image and score shown.
  Fields are parsed leniently (numbers sent as strings, nulls, missing fields)
  so dynamic data never crashes the app.
* Map — osmdroid (OpenStreetMap, no API key needed), centred on Bangladesh.
  One marker per landmark; tap opens a details sheet (image, score, visits,
  average distance, Visit and Delete buttons). Marker colour goes from red (lowest
  score) through yellow to green (highest score), with a legend on the map.
* Visit — gets the current GPS fix (FusedLocationProvider), saves the visit,
  WorkManager sends visit_landmark, receives job_id, polls get_job_status in the
  background until done, then shows the distance (Snackbar) or a failure dialog.
* Landmarks list — title, score, image, visit count; sort by score (high->low /
  low->high) and filter by minimum score (slider); pull to refresh;
  long-press to delete.
* Activity (visit history) — landmark name, visit time, distance, and live status
  (Queued / Processing / Done / Failed with Retry). "Sync now" button.
* Add landmark — title, latitude/longitude auto-filled from GPS (editable),
  image from Photo Picker or camera. Image is rotated/downscaled/compressed to a
  JPEG under 2 MB and sent as multipart/form-data (Retrofit @Multipart), so the
  server's $_FILES is filled.
* Soft delete — delete_landmark hides it from the map and list; an Undo Snackbar
  and a "Deleted landmarks" section in the Add/View tab call restore_landmark.
  If data changes on the server (landmark removed), the list/map update and an
  open details sheet closes itself instead of crashing.
* Offline support — cached data shown offline, offline banner, visits queued
  offline and synced automatically when the connection returns.
* Error handling — Snackbar/Toast for success, dialogs for errors; HTTP 403
  invalid_or_expired_key, 400, 404 job_not_found, 5xx, timeouts and bad JSON all
  produce readable messages.

3. API USAGE
------------
Base: https://labs.anontech.info/cse489/exm3/api.php
An OkHttp interceptor adds ?key=API_KEY to every request; ?action= selects the
endpoint (see data/remote/ApiService.kt).

  GET  ?action=get_landmarks                -> list of landmarks
  POST ?action=visit_landmark   (JSON body: landmark_id, user_lat, user_lon)
                                            -> {job_id, status:"pending"}
  GET  ?action=get_job_status&job_id=N      -> pending | done (+distance) | failed
  POST ?action=create_landmark  (multipart/form-data: title, lat, lon, image)
  POST ?action=delete_landmark  (form-urlencoded: id)
  POST ?action=restore_landmark (form-urlencoded: id)

Image paths such as "uploads/123.jpg" are resolved against the base URL.

4. OFFLINE STRATEGY
-------------------
Room is the single source of truth. The UI only observes Room (Flow); network
results are written into Room.

* get_landmarks results are cached in the "landmarks" table. A refresh replaces
  the snapshot; landmarks no longer returned are marked inactive (soft-deleted).
  If the refresh fails, the cache stays and is shown with an offline message.
* Every visit is first stored in the "visits" table as QUEUED, online or offline.
* VisitSyncWorker (WorkManager, CONNECTED network constraint, exponential backoff,
  unique work chain with APPEND_OR_REPLACE) does both background jobs:
    1. Drain the queue: QUEUED -> POST visit_landmark -> PENDING with job_id.
    2. Poll get_job_status every 2 s (inside the worker coroutine) for up to 60 s;
       DONE stores the distance, FAILED stores the error. Jobs still pending after
       that return Result.retry(), so WorkManager tries again with backoff.
  WorkManager persists the work, so it survives app restarts and resumes when
  the internet returns. The app also re-enqueues outstanding visits at launch.
* A "notified" flag makes sure each finished visit shows its success/failure
  message exactly once, even if it finished while the app was closed.

5. ARCHITECTURE USED
--------------------
MVVM + Repository (single source of truth).

  ui/          Activity + Fragments (Map, Landmarks, Activity, Add/View),
               ViewModels exposing StateFlow, RecyclerView ListAdapters
  data/        LandmarkRepository (Room + Retrofit)
  data/remote  Retrofit ApiService, DTOs, lenient Gson adapters, error mapping
  data/local   Room database, entities, DAOs
  work/        VisitSyncWorker + SyncScheduler (WorkManager)
  util/        Location, network monitor, image compression, colours, formatting

Libraries: Retrofit 2 + Gson, OkHttp, Room, WorkManager, Kotlin Coroutines/Flow,
Play Services Location, osmdroid, Coil, Material Components.

6. CHALLENGES FACED
-------------------
* Asynchronous visits: the distance is no longer in the visit response, so the
  visit had to become a small state machine (QUEUED -> PENDING -> DONE/FAILED)
  driven by WorkManager instead of a simple request/response.
* One mechanism for two problems: the same worker drains the offline queue and
  polls jobs, with retry/backoff and restart safety.
* Multipart upload: create_landmark needs multipart/form-data; raw JSON leaves
  $_FILES empty. Images also had to be compressed under the 2 MB limit and
  rotated using EXIF data for camera photos.
* Dynamic data from PHP: numbers can arrive as strings and ids can disappear
  (soft delete), so parsing is lenient and the UI reacts to removed items.
* Relative marker colours: scores vary per student key, so colours are computed
  from the current min/max score rather than fixed thresholds.
