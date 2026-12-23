# Contributing to PhotoCleaner

Thank you for wanting to help! PhotoCleaner is free software (GPL-3.0-or-later) and will stay that way. Suggestions
and bug reports are welcome as GitHub issues; code is welcome as pull requests.

*Resumo em português no fim deste arquivo.*

## License of your contribution

By contributing you agree that your work is released under the project's license, the **GNU General Public License,
version 3 or later** (see [`LICENSE`](LICENSE)), with the additional permission for Google Play Services and ML Kit in
[`ADDITIONAL-PERMISSION.md`](ADDITIONAL-PERMISSION.md). We use the Developer Certificate of Origin (<https://developercertificate.org>):
sign every commit with `git commit -s`, which adds a `Signed-off-by: Your Name <you@example.com>` line saying you wrote
the change or have the right to submit it.

Every source file starts with these two lines; keep them, and add them to new `.kt`/`.kts` files:

```kotlin
// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio
```

You keep the copyright of your own changes; no copyright assignment is needed.

## Building and testing

You need the Android SDK and JDK 17 or newer (see the README, "Ferramentas necessárias").

```shell
./gradlew assembleDebug          # debug APK in app/build/outputs/apk/debug/
./gradlew testDebugUnitTest      # the JVM tests (JUnit, Robolectric, in-memory Room)
./gradlew compileReleaseKotlin   # the release build must compile too
```

Instrumented tests (`connectedAndroidTest`) are not used: Gradle would uninstall the app and erase its database.

## Rules the tests enforce

- **Texts:** English is the default language. Write new text in `app/src/main/res/values/strings.xml` and translate it
  in the same change in `values-pt/strings.xml` (used for any Portuguese). `StringsParityTest` fails when a string, a
  plural or a `%1$s` placeholder is missing. Numbers and dates go through `Fmt`, never fixed formats.
- **Layers:** `domain/` is plain Kotlin (no Android), `feature/` never imports `data/`, and so on. `ArchitectureTest`
  fails if a layer imports one it should not.
- **Database:** Room schema changes need a migration; never enable destructive migration (it would erase the user's
  review progress). Keep the exported schemas in `app/schemas/`.

## Pull requests

- Keep a pull request to one change, and say what it does and why. Add or update tests with it.
- Commit messages in English, in the imperative ("Add ...", "Fix ...").
- Never commit keystores, passwords, `local.properties` or APKs. Signing keys live outside the repository.
- No photos of real people in the repository, screenshots or tests; use the generated test pictures of the debug build.

## Resumo em português

O PhotoCleaner é software livre (GPL-3.0 ou posterior, com a permissão adicional de `ADDITIONAL-PERMISSION.md` para o Google Play Services e o ML Kit). Contribuições entram sob a mesma licença, com `git commit -s`
(DCO). Rode `./gradlew testDebugUnitTest` antes de abrir o pull request; textos novos em inglês em `res/values/` e
tradução em `res/values-pt/` no mesmo commit; não versione chaves, senhas nem fotos de pessoas.
