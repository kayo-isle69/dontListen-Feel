# Phase 2 Plan — Unified Track Database, Streaming Engine & Search

- [x] **Task 2.1:** Expand Room schema with `PlaylistEntity`, `PlaylistTrackCrossRef`, `ListeningHistoryEntity`, DAOs, and `TrackDao` search/history queries
- [x] **Task 2.2:** Implement `InnerTubeClient` (search, home Quick Picks, Smart Radio up-next, player audio stream resolver) with defensive JSON parsing
- [x] **Task 2.3:** Implement `OkHttpNewPipeDownloader`, `NewPipeFallbackResolver`, and cached `StreamResolver`
- [x] **Task 2.4:** Implement `MusicRepository` and wire into `AppContainer`
- [x] **Task 2.5:** Wire live Search (Online + Local), Home Quick Picks, and Coil 3 album art into Compose screens
- [x] **Task 2.6:** Add JVM unit tests (`InnerTubeClientTest`, `StreamResolverTest`, `MusicRepositoryEscapeTest`) and commit Phase 2 checkpoint
