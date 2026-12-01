name: Build APK

on:
  push:
    branches: [ "main" ]
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest

    steps:
      - name: Checkout code
        uses: actions/checkout@v4

      - name: Arrange Android Project Structure
        run: |
          mkdir -p app/src/main/java/com/jpwreach/lsposed
          mkdir -p app/src/main/res/values
          mkdir -p app/src/main/assets

          if [ -f "build.gradle (1).kts" ]; then
            cp -f "build.gradle (1).kts" app/build.gradle.kts
          elif [ -f "app/build.gradle.kts" ]; then
            cp -f app/build.gradle.kts app/build.gradle.kts
          fi

          if [ -f "AndroidManifest.xml" ]; then
            cp -f AndroidManifest.xml app/src/main/AndroidManifest.xml
          elif [ -f "AndroidManifest (2).xml" ]; then
            cp -f "AndroidManifest (2).xml" app/src/main/AndroidManifest.xml
          fi

          [ -f JpwHook.kt ] && cp -f JpwHook.kt app/src/main/java/com/jpwreach/lsposed/JpwHook.kt
          [ -f MainActivity.kt ] && cp -f MainActivity.kt app/src/main/java/com/jpwreach/lsposed/MainActivity.kt
          [ -f strings.xml ] && cp -f strings.xml app/src/main/res/values/strings.xml
          [ -f arrays.xml ] && cp -f arrays.xml app/src/main/res/values/arrays.xml
          [ -f xposed_init ] && cp -f xposed_init app/src/main/assets/xposed_init

      - name: Set up JDK 17
        uses: actions/setup-java@v4
        with:
          java-version: '17'
          distribution: 'temurin'
          cache: 'gradle'

      - name: Setup Gradle
        uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: '8.7'

      - name: Build Debug APK
        run: gradle assembleDebug --stacktrace

      - name: Upload APK
        uses: actions/upload-artifact@v4
        with:
          name: jpw-lsposed-debug-apk
          path: app/build/outputs/apk/debug/*.apk
