# AdBlock

Pemblokir iklan, judi online, situs dewasa, dan situs berbahaya untuk Android. Tanpa root, tanpa akun, tanpa server. Cukup satu tombol.

*Lightweight, no-root, system-wide ad blocker for Android. [English summary](#english) below.*

**[Unduh APK terbaru](https://github.com/cahrur/adblock/releases/latest)** · Android 8.0 ke atas · 1,8 MB · [Donasi lewat Saweria](https://saweria.co/cahrur)

<p>
  <img src="docs/screenshot-light.png" width="260" alt="Layar utama AdBlock, mode terang">
  <img src="docs/screenshot-report.png" width="260" alt="Laporan jumlah yang diblokir per jenis">
  <img src="docs/screenshot-dark.png" width="260" alt="Layar utama AdBlock, mode gelap">
</p>

## Fitur

- **Berlaku untuk semua aplikasi dan browser**: AdMob, Google Ads, Unity Ads, AppLovin, Meta Audience Network, dan ratusan ribu domain iklan serta pelacak lain.
- **Blokir judi online** (opsional): lebih dari 700 ribu situs judi dan slot. Daftarnya diunduh saat dinyalakan, sekitar 3 MB.
- **Blokir situs berbahaya**: lebih dari 270 ribu situs penipuan, phishing, dan malware. Menyala sejak awal dan bisa dimatikan.
- **Blokir situs dewasa** (opsional): sekitar 100 ribu situs pornografi dan kencan.
- **Mode fokus**: blokir Instagram, TikTok, Facebook, X, dan media sosial lain selama 30 menit sampai 4 jam, atau sampai dimatikan. WhatsApp tetap jalan.
- **Pelacak bawaan HP** Xiaomi, Oppo, Vivo, dan Samsung ikut diblokir.
- **Kunci PIN** (opsional): PIN diminta sebelum blokir dimatikan atau dilonggarkan.
- **Laporan** jumlah yang diblokir hari ini per jenis.
- **Ringan**: RAM sekitar 6 MB di latar belakang (30 sampai 40 MB setelah layarnya dibuka) dengan semua kategori menyala, dan CPU tidak terpakai saat HP menganggur. Diukur di emulator Android 14.
- **Daftar diperbarui otomatis** lewat Wi-Fi: situs berbahaya setiap hari, daftar lain setiap 3 hari.
- **Izinkan domain** dengan sekali ketuk bila ada situs atau aplikasi yang bermasalah.
- **Kecualikan aplikasi** tertentu, misalnya m-banking.
- **DNS terenkripsi** (DNS over TLS) sebagai pilihan: Cloudflare, Google, atau Quad9.
- **Menyala sendiri** setelah HP dinyalakan ulang.
- **Situs resmi tetap terbuka**: dashboard seperti AdMob dan AdSense bisa diakses, server iklannya tetap diblokir.

## Cara pasang

1. Unduh file `.apk` dari [halaman rilis](https://github.com/cahrur/adblock/releases/latest).
2. Buka filenya. Bila diminta, izinkan pemasangan dari sumber ini.
3. Buka AdBlock, ketuk tombol perisai, lalu setujui izin VPN.

Di HP yang sering mematikan aplikasi latar belakang (Xiaomi, Oppo, Vivo), ketuk **Selalu aktif** di dalam aplikasi, lalu nyalakan VPN selalu aktif.

## Apa yang tidak bisa diblokir

AdBlock bekerja di tingkat domain. Iklan yang dikirim dari server yang sama dengan kontennya akan tetap muncul:

- YouTube, Instagram, Facebook, dan TikTok
- iklan teks di hasil pencarian Google
- produk promosi di marketplace

Selain itu:

- Situs judi dan penipuan baru bermunculan setiap hari, jadi sebagian bisa lolos sebelum masuk daftar. Tetap berhati-hati.
- Gambar dan video dewasa di hasil pencarian atau media sosial tetap bisa muncul.
- Kunci PIN tidak mencegah aplikasi dihapus atau VPN diputus dari setelan Android. Bila PIN lupa, aplikasi harus dipasang ulang.
- Ruang kosong bekas iklan kadang masih terlihat di situs web.
- Iklan berhadiah di game ikut tidak muncul, jadi hadiahnya tidak bisa diambil.
- Android hanya mengizinkan satu VPN aktif, jadi AdBlock tidak bisa dipakai bersamaan dengan VPN lain.
- DNS Pribadi dengan server khusus harus dimatikan. Aplikasi akan memberi tahu bila fitur itu aktif.

## Cara kerja

```mermaid
flowchart LR
    A[Aplikasi / browser] -->|permintaan DNS| B[AdBlock di HP]
    B -->|domain di daftar blokir| C[Dijawab 0.0.0.0]
    B -->|domain lain| D[DNS jaringan atau DNS terenkripsi]
    A -->|semua trafik lain| E[Internet]
```

Ikon VPN muncul karena AdBlock memakai `VpnService` Android untuk menerima permintaan DNS. VPN ini hanya ada di dalam HP: isi trafik seperti halaman web, video, dan unduhan tidak melewati AdBlock.

Yang membuatnya ringan:

- Satu thread menunggu di `poll()`, tanpa timer dan tanpa thread per permintaan.
- Daftar domain disimpan sebagai hash 64-bit terurut (2 MB untuk iklan, sekitar 10 MB bila semua kategori menyala) yang dipetakan langsung dari file.
- UI memakai komponen bawaan Android, tanpa library pihak ketiga.

## Privasi

- Tidak ada analitik, akun, atau server milik proyek ini.
- Daftar domain yang baru diblokir hanya ada di memori dan hilang saat aplikasi berhenti. Yang disimpan hanya jumlahnya dan pengaturan Anda.
- Domain yang tidak diblokir diteruskan ke DNS jaringan Anda. Bila DNS itu tidak menjawab, dipakai Cloudflare (`1.1.1.1`) atau Google (`8.8.8.8`). Jalur ini tidak terenkripsi, jadi operator atau pemilik Wi-Fi bisa melihat domain yang Anda buka.
- Nyalakan **DNS terenkripsi** untuk menutup jalur itu. Yang melihat permintaan DNS Anda kemudian hanya penyedia yang Anda pilih. Bila penyedia tidak bisa dihubungi, aplikasi memberi peringatan dan tidak diam-diam kembali ke jalur biasa.
- PIN disimpan sebagai hash di HP Anda, tidak pernah dikirim.
- Satu-satunya unduhan adalah daftar domain dari GitHub, tanpa mengirim model HP atau versi Android.

## Keamanan daftar domain

Daftar domain diunduh dari pihak luar, jadi aplikasi tidak mempercayainya begitu saja:

- Isinya hanya dibaca sebagai teks. Baris yang bukan nama domain dibuang, dan tidak ada yang dijalankan.
- Daftar hanya bisa memblokir domain, tidak bisa mengarahkannya ke alamat lain.
- Daftar yang memblokir layanan penting (bank, WhatsApp, Google, situs pemerintah) ditolak seluruhnya, dan daftar lama tetap dipakai.
- Unduhan lewat HTTPS dan dihentikan bila melebihi 32 MB.

Unduh APK hanya dari [halaman rilis](https://github.com/cahrur/adblock/releases) repo ini.

## Build sendiri

Perlu Android SDK 36 dan JDK 17 atau lebih baru. Letak SDK diatur lewat `ANDROID_HOME` atau `local.properties`.

```sh
git clone https://github.com/cahrur/adblock.git
cd adblock
./gradlew testDebugUnitTest assembleDebug
```

Hasilnya ada di `app/build/outputs/apk/debug/`.

<details>
<summary>Membuat APK rilis yang ditandatangani</summary>

Buat keystore, lalu tulis `keystore.properties` di folder utama (keduanya sudah dikecualikan dari git):

```properties
storeFile=release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Lalu jalankan:

```sh
./scripts/update-blocklist.sh   # opsional: perbarui daftar bawaan
./gradlew assembleRelease
```

Simpan keystore baik-baik. Tanpa kunci yang sama, versi baru tidak bisa dipasang sebagai pembaruan.

</details>

### Struktur kode

| Lokasi | Isi |
|---|---|
| `dns/` | Membaca dan menulis paket IPv4, UDP, dan DNS |
| `filter/` | Blocklist: kompilasi, pencarian, pembaruan |
| `vpn/` | Service VPN dan proxy DNS |
| `security/` | Kunci PIN |
| `data/`, `ui/` | Pengaturan, statistik, dan layar |
| `app/src/main/assets/blocklist-extra.txt` | Domain iklan tambahan |
| `app/src/main/assets/allowed-sites.txt` | Situs resmi yang tetap bisa dibuka |
| `app/src/main/assets/list-exceptions.txt` | Situs umum yang salah masuk daftar selain iklan |
| `app/src/main/assets/essential-domains.txt` | Layanan penting yang tidak boleh diblokir oleh daftar unduhan |
| `gradle.properties` | Alamat daftar domain, pilihan DNS, dan link di aplikasi |

## Kontribusi

Laporan dan pull request diterima.

- **Iklan masih lolos?** [Buat issue](https://github.com/cahrur/adblock/issues) berisi nama aplikasi atau alamat situsnya. Bila tahu domainnya, tambahkan ke `blocklist-extra.txt`.
- **Situs atau aplikasi rusak?** Sertakan domain yang Anda izinkan sampai normal kembali.

Jalankan `./gradlew testDebugUnitTest lintRelease` sebelum mengirim pull request.

## Dukung proyek ini

AdBlock gratis dan tanpa iklan. Bila terbantu, Anda bisa [berdonasi lewat Saweria](https://saweria.co/cahrur).

## Kredit dan lisensi

Daftar domain berasal dari [HaGeZi DNS Blocklists](https://github.com/hagezi/dns-blocklists) (Multi PRO, Gambling, NSFW, Social, dan Threat Intelligence Feeds Medium, GPL-3.0). AdBlock dirilis dengan lisensi [GPL-3.0](LICENSE).

Proyek ini tidak berafiliasi dengan perusahaan iklan atau produk pemblokir iklan lain yang bernama serupa.

## English

AdBlock is a small (1.8 MB), open source ad blocker for Android 8.0+. It runs a local VPN that only receives DNS queries: ad and tracker domains get `0.0.0.0`, everything else goes to your network's own DNS, or to an encrypted DNS provider (DoT) of your choice. No root, no account, no analytics, and no traffic leaves your phone through a third-party tunnel.

Scam, phishing, and malware sites are blocked by default. Gambling sites, adult sites, and social media (focus mode with a timer) are optional, and a PIN can lock the settings.

It works across apps and browsers, but like any DNS-based blocker it cannot remove ads served from the same domain as the content, such as YouTube, Instagram, Facebook, or TikTok. The interface is currently in Indonesian.

[Download the latest APK](https://github.com/cahrur/adblock/releases/latest), open it, tap the shield, and accept the VPN prompt.
