# BD Studios Virtual (v1.2) — Android

Aplikasi pengelola multi-akun Muse AI & Manus, mirip fungsi Muse Manager Multi Account, dengan tampilan berbeda (tema hijau/gelap JOGLO dan logo BD).

## Fitur
- Banyak akun Muse / Manus, masing-masing dengan sesi WebView terpisah (cookie, localStorage, IndexedDB tidak bocor antar akun, memakai AndroidX WebKit `ProfileStore`).
- Proxy per akun: HTTP/HTTPS/SOCKS5, dengan atau tanpa username/password. WebView diarahkan ke proxy lokal (`Net.LocalProxy`) yang menyisipkan `Proxy-Authorization` / handshake SOCKS5.
- Impor katalog proxy dari teks TXT: `host:port`, `host:port:user:pass`, `user:pass@host:port`, `socks5://...`.
- Bar status IP keluar (api.ipify.org). Jika proxy gagal, tidak jatuh ke IP asli.
- VPN bawaan: WireGuard (impor file `.conf` dari WireGuard/proxy provider, atau tempel teks). Semua trafik HP lewat VPN.
- Download video/gambar: menu ⋮ → "Download video" atau tombol unduh di halaman web, masuk ke **Download/bdstudios**.
- Tutorial dan kredit di menu ⋮.

## Cara membuat APK
1. Install Android Studio (JDK 17) atau Android SDK command line: `compileSdk 36`.
2. Buka folder ini → `./gradlew assembleRelease`.
3. APK: `app/build/outputs/apk/release/app-release.apk`.
4. Signing memakai `joglo-manager.keystore` (password di `app/build.gradle`). Ganti keystore sendiri untuk rilis Play Store.

## Catatan
- Sesi terpisah butuh Android System WebView versi baru (Android 8+). Jika tidak tersedia, aplikasi memberi peringatan dan membersihkan sesi saat ganti akun.
- Folder `/bdstudios`: Android 10+ hanya mengizinkan aplikasi menulis di folder publik standar, jadi file disimpan di `Download/bdstudios` (terlihat di file manager). Tanpa izin `MANAGE_EXTERNAL_STORAGE` (dilarang Play Store) aplikasi tidak bisa menulis ke akar `/storage/emulated/0/bdstudios`.
- Aplikasi tidak mengumpulkan data; akun/proxy hanya tersimpan lokal.

## Kredit
BD Studios · Dibuat dengan AndroidX WebKit & WireGuard Android (GoBackend). Server AI: Meta Muse, Manus.
