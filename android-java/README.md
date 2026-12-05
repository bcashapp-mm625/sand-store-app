# SAND store app — actual build sources

These are the exact Java sources, manifest and sound resources used to build the released APKs
(SAND-1.0.5 / SAND-1.0.6 and later). The APK is built without Gradle in this environment:

1. `aapt2 compile --dir res -o res.zip`
2. `aapt2 link -o base.apk -I android.jar --manifest AndroidManifest.xml -R res.zip --java gen --auto-add-overlay`
3. `javac -source 8 -target 8 -bootclasspath android.jar -classpath android.jar -d classes <sources>`
4. `d8 --lib android.jar --min-api 23 --output . classes/**/*.class`, add `classes.dex` into base.apk
5. `zipalign -p 4`, then `apksigner sign` with the release keystore

The Gradle project at the repository root is an older scaffold and is not what produced the APKs.
