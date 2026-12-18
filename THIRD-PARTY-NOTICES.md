# Third-party notices

TraceDock itself is released under the [MIT License](LICENSE). The release APK also contains the following third-party software. This list is the app's release runtime classpath (`./gradlew :app:dependencies --configuration releaseRuntimeClasspath`), with each license taken from the library's published POM.

| Component | Version | License | Source |
|---|---|---|---|
| ZXing core (`com.google.zxing:core`) — QR codes | 3.5.3 | Apache License 2.0 | https://github.com/zxing/zxing |
| Google Play services Location (`com.google.android.gms:play-services-location`) — driving lock | 21.3.0 | Android Software Development Kit License | https://developer.android.com/studio/terms |
| Google Play services Base / Basement / Tasks (`play-services-base`, `play-services-basement`, `play-services-tasks`) — pulled in by Location | 18.5.0 / 18.4.0 / 18.2.0 | Android Software Development Kit License | https://developer.android.com/studio/terms |
| AndroidX — pulled in by Google Play services: `core` 1.2.0, `fragment` 1.1.0, `activity` 1.0.0, `lifecycle-common` / `-runtime` / `-viewmodel` 2.1.0, `lifecycle-livedata` / `-livedata-core` 2.0.0, `loader` 1.0.0, `viewpager` 1.0.0, `customview` 1.0.0, `collection` 1.1.0, `arch.core:core-common` 2.1.0, `arch.core:core-runtime` 2.0.0, `savedstate` 1.0.0, `versionedparcelable` 1.1.0, `annotation` 1.1.0 | as listed | Apache License 2.0 | https://developer.android.com/jetpack/androidx |
| Kotlin standard library (`org.jetbrains.kotlin:kotlin-stdlib`, `kotlin-stdlib-common`) | 2.0.21 | Apache License 2.0 | https://github.com/JetBrains/kotlin |
| Kotlin standard library JDK 7 / JDK 8 extensions (`kotlin-stdlib-jdk7`, `kotlin-stdlib-jdk8`) | 1.8.20 | Apache License 2.0 | https://github.com/JetBrains/kotlin |
| kotlinx.coroutines (`org.jetbrains.kotlinx:kotlinx-coroutines-core`, `-core-jvm`, `-android`) — pulled in by Google Play services | 1.7.3 | Apache License 2.0 | https://github.com/Kotlin/kotlinx.coroutines |
| JetBrains annotations (`org.jetbrains:annotations`) | 23.0.0 | Apache License 2.0 | https://github.com/JetBrains/java-annotations |

The Apache License 2.0 text: https://www.apache.org/licenses/LICENSE-2.0

Google Play services is not open source; it is redistributed under the Android Software Development Kit License. The driving-lock feature talks to the Google Play services app already on the phone, which is Google's software and follows Google's terms.
