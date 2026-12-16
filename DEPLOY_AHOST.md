# PulseLink v2.0.0 — cPanel (`ahost.uz`) Deploy Qo‘llanmasi

1. **MySQL bazani tayyorlash:**
   - cPanel → *MySQL Databases* da baza (`phoneage_pulselink`) va foydalanuvchi yarating.
   - *phpMyAdmin* orqali `server/database/schema.sql` faylini import qiling.

2. **Web ilovani build qilish (kompyuterda yoki Termuxda):**
   ```bash
   cd web
   npm install
   npm run build
   ```
   `web/dist/` papkasini `server/` bilan birga hostingdagi `pulse/` papkasiga yuklang (`pulse/server/` va `pulse/web/dist/`).

3. **cPanel → Setup Node.js App:**
   - **Node.js version:** `20.x` yoki `22.x`
   - **Application mode:** `Production`
   - **Application root:** `pulse/server`
   - **Application URL:** `phoneagent.uz`
   - **Application startup file:** `app.js`
   - **Environment variables:**
     - `NODE_ENV=production`
     - `TRUST_PROXY=1`
     - `DB_HOST=127.0.0.1`
     - `DB_PORT=3306`
     - `DB_NAME=phoneage_pulselink`
     - `DB_USER=phoneage_pulselink`
     - `DB_PASSWORD=...`
     - `DB_AUTO_CREATE=false`
     - `JWT_SECRET=...`
     - `MOD_PASSKEY=...`
     - `CORS_ORIGIN=https://phoneagent.uz,https://www.phoneagent.uz`

4. **Run NPM Install** va **Restart App** tugmalarini bosing.

5. **Tekshirish:**
   - `https://phoneagent.uz/api/health` → `{"ok":true,...}`
   - `https://phoneagent.uz` → Web ilova ochiladi.
   - Android APK va React Native avtomatik ravishda `https://phoneagent.uz` ga ulanadi.
