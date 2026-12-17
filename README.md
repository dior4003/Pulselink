# PulseLink v2.0.0 — 3 Client + 1 Unified Server (MVC)

PulseLink — bitta markaziy Node.js backend serveriga ulangan 3 ta mustaqil mijoz ilovasidan iborat real-time chat, do‘stlik, fayl almashish va WebRTC audio/video qo‘ng‘iroq tizimi.

## Loyiha tuzilmasi (MVC)

- **`server/`** — Yagona Node.js + Express + `ws` + MySQL/MariaDB backend (`models/`, `controllers/`, `routes/`, `middleware/`, `database/`). REST `/api/*`, WebSocket signaling, himoyalangan `/uploads/*` va `web/dist` ni bitta portda ishlatadi.
- **`web/`** — Mustaqil **React.js 18 + Vite + TypeScript + Redux Toolkit** veb ilovasi (`models/`, `store/`, `controllers/`, `views/`). Ekran ulashish (Screen Share), Google Sign-In, WebRTC HD/SD/LOW, RTT ping va yashirin Moderator paneliga ega.
- **`react-native/`** — Mobil **Expo React Native + TypeScript + Redux Toolkit** ilovasi (iOS & Android). Standart tarzda `https://phoneagent.uz` ga ulanadi.
- **`android/`** — Native **Kotlin + Jetpack Compose + WebRTC** Android ilovasi (`com.pulselink.app`). Standart tarzda `https://phoneagent.uz` ga ulanadi.

## Ishga tushirish

1. **Web frontendni build qilish:**
   ```bash
   cd web
   npm install
   npm run build
   ```
   Bu `web/dist/` papkasini yaratadi va `server/` uni avtomatik tarqatadi.

2. **Backend serverni ishga tushirish:**
   ```bash
   cd server
   npm install
   cp .env.example .env
   npm start
   ```

3. **React Native (Expo) mobil ilova:**
   ```bash
   cd react-native
   npm install
   npx expo start
   ```

4. **Android APK:**
   `android/` papkasida `gradle assembleDebug` yoki GitHub Actions (`v2.0.0` tegi bilan) orqali yig‘iladi.
