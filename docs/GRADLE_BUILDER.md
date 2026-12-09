# Сборка APK из «сырого» проекта Gradle на телефоне (Строка 1.13)

Меню → **«Собрать APK из Gradle-проекта…»**. Источник: текущий проект, папка (SAF), архив `.zip`
(например, «Download ZIP» с GitHub) или встроенный пример (`app/src/main/assets/gradle-samples`).

## Как это работает (режим A, «лёгкий»)

Gradle на телефоне **не запускается**. Строка сама читает сценарии и повторяет основные шаги AGP:

1. `settings.gradle(.kts)` → модули (`include`, `projectDir`), репозитории, версии плагинов.
2. `build.gradle(.kts)` модулей: `plugins`, `android { namespace, defaultConfig, buildTypes.debug, buildFeatures, sourceSets, compileOptions }`,
   `dependencies`, `ext`/`val`/`def`, `gradle.properties`, каталог версий `gradle/libs.versions.toml` (versions / libraries / bundles / plugins).
3. Зависимости Maven: Google Maven и Maven Central (или `maven { url }` из проекта); POM (parent, properties,
   dependencyManagement, импорт BOM, exclusions, scopes) и Gradle Module Metadata (`.module`: вариант androidJvm/jvm,
   `available-at`, constraints). Конфликты — «побеждает старшая версия», как в Gradle. SHA-1 проверяется, кэш в памяти приложения.
4. AAR распаковываются (кэш), манифесты сливаются (разрешения, компоненты, `${applicationId}`, `tools:` убираются).
5. `aapt2 compile` (кэш на AAR) → `aapt2 link` (namespace, `--extra-packages` для R библиотек, `--rename-manifest-package` для applicationId).
6. BuildConfig (`buildConfigField`, `resValue`, debug-суффиксы), ViewBinding (`<ns>.databinding.*Binding`).
7. ecj (R, BuildConfig, ViewBinding, ваш Java) → kotlinc (Kotlin) → отложенный Java, если он ссылается на Kotlin.
8. D8: dex на каждый jar (кэш) и слияние, multidex при minSdk ≥ 21; Java-ресурсы из jar, `.so` из jniLibs/AAR.
9. zipalign → apksig (v1 при minSdk < 24, v2, v3). Ключ — ключ Строки на телефоне или свой `.p12/.pfx/.bks`.
10. Установка через `PackageInstaller` (сессия, подтверждение пользователя).

## Не поддерживается (честно)

Jetpack Compose (нет плагина компилятора Compose во встроенном kotlinc), kapt / KSP / annotationProcessor
(Room, Hilt, Dagger, Glide-compiler), Data Binding, NDK/CMake (готовые `.so` — можно), Safe Args, google-services,
другие плагины с генерацией кода, product flavors (берётся основной вариант), R8/минификация, ресурсы-шрифты из Google Fonts,
JKS на Android (переведите в PKCS12 через `keytool -importkeystore`). Для таких проектов — шаблон GitHub Actions
`templates/github-actions/gradle-multiplatform.yml` или Android Studio.

**Режим B (настоящий Gradle + JDK 17 на телефоне) не сделан:** при targetSdk 29+ Android запрещает запускать
скачанные исполняемые файлы из памяти приложения (W^X; поэтому AndroidIDE держит targetSdk 28), а JDK + Gradle + AGP
со всеми кэшами — это больше 500 МБ.

## Проверка

`GradleApkBuildTest` собирает три примера тем же кодом и проверяет `apksigner verify` и `aapt2 dump badging`:

| Пример | Что внутри | Размер APK |
| --- | --- | --- |
| hello-java | Groovy DSL, buildConfigField, layout | ≈ 8 КБ |
| hello-kotlin | KTS, Kotlin, программный UI | ≈ 750 КБ (kotlin-stdlib целиком, без R8) |
| appcompat-kts | каталог версий, AppCompat 1.7, Material 1.12, ConstraintLayout, ViewBinding | ≈ 6,3 МБ (58 библиотек, без R8) |

## Заимствования и лицензии

| Что | Откуда | Лицензия | Как использовано |
| --- | --- | --- | --- |
| aapt2, zipalign | AOSP (сборки lzhiyong/android-sdk-tools) | Apache-2.0 | бинарники, уже были в Строке |
| D8 | R8 (Google) | BSD-3-Clause | библиотека |
| apksig | AOSP | Apache-2.0 | библиотека |
| ECJ 3.18 | Eclipse JDT | EPL-2.0 | библиотека |
| kotlinc-android 2.4 | PranavPurwar/kotlinc-android | Apache-2.0 | библиотека |
| android.jar | Android SDK | Apache-2.0 | classpath |
| Конвейер aapt2 → kotlinc/ecj → d8, Maven-резолвер | Cosmic IDE, Cosmic-Ide/DependencyResolver, AndroidIDE / Code on the Go | GPL-3.0 | только идеи, код написан заново (MIT) |
| Подход к сборке из проекта | Sketchware Pro | без явной лицензии | только идеи |
| Формат Gradle Module Metadata | спецификация Gradle | Apache-2.0 (документация) | реализация своя |
