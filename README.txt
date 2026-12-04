UGLY PETS

Folders:
  backend   the API (Node.js)
  android   the app (open this folder in Android Studio)

1. START THE BACKEND (needs Node.js 18 or newer)

  Windows:     double-click start-backend.bat
  Mac/Linux:   ./start-backend.sh

  Or by hand:
    cd backend
    npm install
    npm start

  It is running when you see: Ugly Pets API listening on http://localhost:3000
  Leave that window open. To run the tests: cd backend, then npm test

2. RUN THE APP

  1. In Android Studio choose File > Open and select the android folder.
  2. Wait for Gradle sync to finish.
  3. Pick an emulator and press Run.

  The app connects to http://10.0.2.2:3000 (your computer, seen from the emulator),
  so start the backend first (step 1).

  To use a different address, change BASE_URL in
  android/app/src/main/java/com/uglypets/app/ApiConfig.kt
  and the address in android/app/src/main/res/xml/network_security_config.xml
