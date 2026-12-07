# Architecture

Dependencies point inwards, towards `domain`. `ArchitectureTest` fails if a layer imports one it must not.

```
dev.photocleaner/
  domain/      Plain Kotlin: no android.*, androidx.* or other layers.
    model/       MediaItem, MediaType, Decision, MediaFilter/Category, GalleryStats, TrashItem
    repository/  MediaRepository, TrashRepository, MediaSource (interfaces)
    write/       WriteCoordinator (splits a delete into system requests, counts what really changed), SelectionState
  data/        Implementations: db/ (Room), media/ (MediaStore), *RepositoryImpl. Knows domain only.
  platform/    Android helpers shared by screens and data: MediaUris, WriteRequests (system confirmation dialogs).
  feature/     One folder per screen: home, months, review, trash, permission, stats. ViewModel + Compose. Knows domain, platform, ui.
  ui/          common/ (shared composables, formatting) and theme/. Knows domain.
  navigation/  AppNavHost wires the features.
  PhotoCleanerApp.kt  AppContainer: the one place that builds Room and MediaStore.
```

Rules of thumb
- A ViewModel never imports Android. It exposes state and takes plain events; the screen talks to the system
  (permission prompts, delete requests) and reports back. That is what keeps the logic testable on the JVM.
- Anything that changes files in MediaStore goes through `WriteCoordinator` (today: delete) and is confirmed
  by the Android dialog; the coordinator records only what the gallery confirms really changed.
- Test fakes (`app/src/test/.../testing/Fakes.kt`) stand in for `MediaSource` and `DecisionDao`.
