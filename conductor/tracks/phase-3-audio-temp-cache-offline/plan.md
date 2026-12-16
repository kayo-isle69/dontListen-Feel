# Phase 3 Plan — Media3 Playback Engine, Eager LRU Temp Cache & Seamless Offline Flow

- [x] **Task 3.1:** Implement `TempCachePlanner` (pure LRU eviction logic) and `TempCacheManager` (atomic background download, Room sync, LRU eviction, clear-on-exit)
- [x] **Task 3.2:** Implement `ConnectivityMonitor`, `OfflineFlowSelector`, and `QueueState` / `PlaybackQueueManager`
- [x] **Task 3.3:** Implement `AudioEffectsController` (Android Equalizer + BassBoost) and `PlaybackService` (`MediaSessionService` + `ExoPlayer`) and register in `AndroidManifest.xml`
- [x] **Task 3.4:** Implement `PlaybackController` orchestrating local-first playback, 3-second eager temp-cache trigger, Seamless Offline Flow fallback, Smart Radio auto-queue, sleep timer, and playback speed
- [x] **Task 3.5:** Wire live controls, Queue sheet, Equalizer/Audio Controls sheet, and subtle Offline Flow pill into `PlayerChrome` & `MainActivity`
- [x] **Task 3.6:** Add JVM unit tests (`TempCachePlannerTest`, `OfflineFlowSelectorTest`, `PlaybackQueueManagerTest`) and commit Phase 3 checkpoint
