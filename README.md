# How to Run Smart Helmet App

**IMPORTANT**: This project is ready to run, but requires **Android Studio** to handle the build process, as your system's global Java version is incompatible with the latest Gradle.

## Steps to Run

1.  **Open Android Studio**
    -   Launch Android Studio from your Start Menu.
    -   Click **Open** and select the folder: `e:\MyApplication\SmartHelmetApp`

2.  **Sync Project**
    -   Android Studio will automatically detect the `build.gradle` files.
    -   It will download the correct Gradle version and JDK automatically.
    -   Wait for the "Sync" to finish (bars at the bottom right).

3.  **Verify Model**
    -   Ensure your file `best_float16.tflite` is located at:
        `app/src/main/assets/best_float16.tflite`

4.  **Connect Device & Run**
    -   Connect your Android phone via USB.
    -   Ensure "USB Debugging" is enabled on your phone.
    -   Click the **Green Play Button** (Run) in the top toolbar of Android Studio.

## Troubleshooting

-   **"Gradle Sync Failed"**: Check your internet connection. Android Studio needs to download dependencies.
-   **"SDK Location not found"**: Android Studio should fix this automatically by creating a `local.properties` file with your SDK path (`C:\Users\ACER\AppData\Local\Android\Sdk`).

## App Features
-   **Rear Camera Feed**: Live preview.
-   **Detection**: Uses `best_float16.tflite` to detect riders without helmets.
-   **Warning**: Shows a red "NO HELMET DETECTED" overlay when detected.
