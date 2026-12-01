# ARCH System v0.2.0
SSH terminal (emulator VT100/xterm, multi-sesi) + SFTP/Samba file manager + browser pribadi, lewat Tailscale.

## Build APK
A) GitHub Actions: push folder ini ke repo, buka tab Actions > "Build APK" > unduh artifact.
B) Android Studio: File > Open > Build > Build APK(s).
C) CLI: gradle assembleDebug  (JDK 17 + Android SDK 34)
Hasil: app/build/outputs/apk/debug/app-debug.apk

## Fitur
- Server: tambah/edit/hapus, data terenkripsi (Android Keystore), kunci biometrik opsional
- Terminal: multi-tab, warna, vim/htop/nano, scrollback, mode LIVE/LINE, tombol ESC/TAB/CTRL/panah
- Files: SFTP & Samba, cari, urut, upload banyak file, unduh, ganti nama, hapus, folder baru, progres
- Browser: multi-tab, preset port, bookmark, mode desktop, hapus data
- Host key SSH: TOFU (percaya saat pertama, tolak jika berubah)
