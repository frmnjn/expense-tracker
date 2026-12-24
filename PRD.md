# Expense Tracker PRD

## Overview

Aplikasi web untuk mencatat pengeluaran harian, memantau saldo per budget, dan mengelola riwayat.

Data disimpan di database **MySQL** (berbagi instance dengan WordPress di VPS, memakai database `expense_tracker` terpisah).

Target: sederhana, mudah dijalankan dengan Docker, mudah dikembangkan.

---

## Objectives

* Mencatat pengeluaran.
* Memantau saldo tiap budget (ditambah via top-up, berkurang saat pengeluaran).
* Mengelola budget (tambah, edit, hapus).
* Melihat daftar pengeluaran per periode beserta foto invoice.
* Menjalankan seluruh aplikasi dengan Docker Compose.

---

## Tech Stack

### Frontend

* React 19 + Vite + TypeScript
* React Router
* TanStack Query
* Axios
* Mantine UI

### Backend

* Java 25 + Spring Boot 4
* Spring JDBC (JdbcTemplate)
* Flyway (DB migration)
* JVM (Temurin 25) — default produksi; GraalVM Native Image opsional/legacy

### Storage

* MySQL 8+

### Notifier (email)

* Go (std lib `net/smtp`), microservice terpisah untuk kirim email (SMTP Gmail / fallback Resend), berjalan di STB Armbian.

### Infrastructure

* Docker Compose
* nginx (reverse proxy + SSL)
* WireGuard (VPS → notifier di STB)

---

## Halaman

* `/` — halaman Catat (form pengeluaran + foto invoice).
* `/scan` — **Scan Struk dengan AI** (upload foto/PDF, analisis otomatis, review & assign budget, auto-create banyak expense).
* `/voice` — **Catat dengan Suara** (rekam voice note, AI membuat draft expense, review & simpan, playback dari Riwayat).
* `/inbox` — **Inbox Email** (transaksi dari email notifikasi bank, hasil pembacaan IMAP, review & import jadi expense).
* `/dashboard` — ringkasan saldo per budget, top-up, transfer budget, tabungan, riwayat top-up/transfer, dan tren hingga 24 periode terakhir.
* `/riwayat` — daftar pengeluaran per periode, dengan filter budget & kategori multi-select, sort, pagination, edit, hapus, dan lihat foto (termasuk PDF).
* `/laporan` — daftar semua report PDF periode yang sudah dibuat, dengan tombol unduh (diakses lewat tombol **Laporan** di Dashboard).
* `/catat` — alias halaman Catat.

Saat aplikasi dibuka, user langsung melihat halaman Catat.

### Tutorial In-App

* Panduan singkat berbentuk modal slide di tiap halaman utama (`/catat`, `/scan`, `/voice`, `/inbox`, `/dashboard`, `/riwayat`, `/laporan`).
* Muncul otomatis sekali per halaman per browser (localStorage `expense-tutorial-v1`); tombol bantuan (`?`) di header membuka ulang.
* Navigasi: **Kembali**, **Lanjut**, dan **Lewati/Selesai**. Konten terpusat di `frontend/src/utils/tutorialSteps.ts`.
* Di mode demo, tutorial `/catat` menambahkan satu slide penjelasan mode read-only.
* Tidak membutuhkan backend atau endpoint baru.

---

## Database (MySQL)

Database `expense_tracker` pada instance MySQL yang berbagi dengan WordPress. Skema dikelola oleh **Flyway** (migration versioned di `backend/src/main/resources/db/migration`).

Tabel:

| Tabel | Kolom |
| ----- | ----- |
| `budgets` | `id` PK, `name` UNIQUE, `balance`, `is_active`, `alert_threshold` (0 = nonaktif), `description` (nullable, dipakai AI saat menyarankan budget) |
| `categories` | `id` PK, `budget_id` FK→`budgets`, `name`, `description` (nullable, dipakai AI), `is_active`, `created_at`; UNIQUE(`budget_id`, `name`) |
| `expenses` | `id` PK, `period`, `period_start`, `date_time`, `budget_id` FK→`budgets`, `category_id` FK→`categories` (nullable, NULL = "Uncategorized"), `name`, `amount`, `description` (TEXT), `deleted`, `invoice_id` FK→`invoices` (nullable), `voice_note_id` FK→`voice_notes` (nullable), `created_at` (DATETIME(6), untuk pengurutan deterministik) |
| `invoices` | `id` PK, `period`, `period_start`, `photo_path`, `deleted`, `status` (`ANALYZING`/`TO_REVIEW`/`SUBMITTED`/`ERROR`/`NOT_INVOICE`), `analysis_json`, `error_message`, `scan_flow` |
| `voice_notes` | `id` PK, `period`, `period_start`, `reference_date`, `file_path`, `mime_type`, `duration_ms`, `transcript`, `status` (`ANALYZING`/`TO_REVIEW`/`SUBMITTED`/`ERROR`/`NOT_EXPENSE`), `analysis_json`, `error_message`, `retry_count`, `retry_max`, `ai_provider`, `created_at` |
| `idempotency_keys` | `id_key` PK, `response_json`, `created_at` |
| `top_ups` | `id` PK, `date_time`, `budget_id` FK→`budgets`, `amount`, `description` (TEXT), `deleted_at` (nullable) |
| `budget_transfers` | `id` PK (UUID), `date_time`, `from_budget_id` FK→`budgets`, `to_budget_id` FK→`budgets`, `amount`, `description` (nullable), `deleted_at` (nullable) |
| `savings` | `id` PK, `name` UNIQUE, `balance` (>= 0), `target` (nullable, 0/NULL = tanpa target), `is_active`, `created_at` |
| `savings_transactions` | `id` PK (UUID), `savings_id` FK→`savings`, `date_time`, `period`, `period_start`, `type` (`DEPOSIT`/`WITHDRAW`), `amount` (> 0), `description` (nullable), `deleted_at` (nullable), `created_at` |

Migration saat ini:

* `V1__init.sql` — skema awal.
* `V2__budget_is_active.sql` — kolom `is_active` pada budgets (idempotent).
* `V3__seed_default_budgets.sql` — seed budget default (`INSERT IGNORE`).
* `V4__expense_photo.sql` — kolom `photo_path` pada expenses (sudah digantikan `V5`).
* `V5__invoices.sql` — tabel `invoices`, kolom `expenses.invoice_id`; memindahkan foto lama dari `expenses.photo_path` ke `invoices.photo_path` lalu menghapus `photo_path`.
* `V6__idempotency.sql` — tabel `idempotency_keys` untuk idempotensi request POST.
* `V7__indexes.sql` — index `expenses.invoice_id`, komposit `expenses(period, deleted)` (menggantikan `idx_expenses_period`), dan `idempotency_keys.created_at`.
* `V8__budget_alert_threshold.sql` — kolom `budgets.alert_threshold` (0 = nonaktif) untuk notifikasi "budget menipis".
* `V9__invoices_created_at.sql` — kolom `invoices.created_at` (untuk urutan "foto periode ini").
* `V10__invoice_ai.sql` — kolom `invoices.status`, `analysis_json`, `error_message` (state machine analisis AI).
* `V11__invoice_scan_flow.sql` — kolom `invoices.scan_flow` (menandai invoice hasil alur `/scan`).
* `V12__expenses_created_at.sql` — kolom `expenses.created_at` (pengurutan deterministik).
* `V13__expenses_created_at_fractional.sql` — `created_at` jadi `DATETIME(6)` (mikrodetik, hindari tie dalam satu batch scan).
* `V14__wider_description.sql` — `description` expense & top_up jadi `TEXT` (deskripsi auto-generate scan bisa > 255).
* `V15__invoice_status_uppercase.sql` — normalisasi status invoice ke `UPPERCASE` (default `SUBMITTED`).
* `V16__invoice_original_name.sql` — kolom `invoices.original_name` (nama file asli upload).
* `V17__budget_description.sql` — kolom `budgets.description` (deskripsi budget, dipakai AI saat menyarankan budget).
* `V18__invoice_ai_retry.sql` — kolom `invoices.retry_count`, `invoices.retry_max` (progres retry AI).
* `V19__email_imports.sql` — tabel `email_imports` (antrian transaksi hasil polling IMAP).
* `V20__invoice_ai_provider.sql` — kolom `invoices.ai_provider` (GEMINI/DEEPSEEK).
* `V21__categories.sql` — tabel `categories` (sub-kategori per budget), kolom `expenses.category_id`, kolom `email_imports.suggested_category`.
* `V22__voice_notes.sql` — tabel `voice_notes` (rekaman suara + hasil AI) dan kolom `expenses.voice_note_id`.
* `V23__payday_overrides.sql` — tabel `payday_overrides` (override tanggal gajian per periode).
* `V24__reclassify_periods.sql` — hitung ulang `period` data lama dengan aturan tanggal gajian.
* `V25__period_reports.sql` — tabel `period_reports` (penanda report PDF periode sudah dibuat/dikirim).
* `V26__email_import_body.sql` — kolom `email_imports.body` (LONGTEXT) & `body_format` untuk preview email asli.
* `V27__soft_delete_top_ups.sql` — kolom `top_ups.deleted_at` (soft delete top-up).
* `V28__budget_transfers.sql` — tabel `budget_transfers` (transfer saldo antar budget).
* `V29__savings.sql` — tabel `savings` dan `savings_transactions` (tabungan terpisah dari budget).
* `V30__savings_target.sql` — kolom `savings.target` (target nominal tabungan, nullable).

Index yang ada: `budgets` PK(id) + UNIQUE(name); `expenses` PK(id), `budget_id` FK, `deleted`, `invoice_id`, `voice_note_id`, komposit `(period, deleted)`; `invoices` PK(id) + `period`; `voice_notes` PK(id) + `period` + `status`; `top_ups` PK(id) + `budget_id`; `budget_transfers` PK(id) + index `from_budget_id`, `to_budget_id`, `date_time`; `savings` PK(id) + UNIQUE(name); `savings_transactions` PK(id) + index `savings_id`, `period`, `date_time`; `idempotency_keys` PK(id_key) + `created_at`.

Satu **invoice** adalah pemilik satu file foto/PDF dan dapat dirujuk oleh **banyak** expense (`invoice_id`). Karena itu satu foto invoice bisa dipakai untuk beberapa catatan pengeluaran (mis. satu struk untuk beberapa budget). `hasPhoto` pada respons expense berarti `invoice_id` terisi; `photoType` (`image`/`pdf`) diturunkan dari jenis file. Menghapus foto pada sebuah expense melepas referensi (`invoice_id = NULL`); invoice & file foto **baru dihapus jika tidak ada expense lain yang masih memakainya** — jika masih dipakai expense lain, invoice & file dipertahankan.

Invoice hasil alur `/scan` ditandai `scan_flow = TRUE` dan memiliki state machine analisis AI: `ANALYZING` (upload sukses, AI berjalan async) → `TO_REVIEW` (AI selesai, menunggu konfirmasi user) → `SUBMITTED` (expense dibuat) `ERROR` (analisis gagal, bisa retry), atau `NOT_INVOICE` (bukan struk, terminal). Foto biasa pada form Catat berstatus langsung `SUBMITTED` (bukan alur AI).

Periode (format `YYYY-MON-MON`, contoh `2026-JAN-FEB`) dihitung dari `date_time` dengan aturan tanggal gajian: default tanggal 25, digeser mundur ke hari kerja sebelumnya bila jatuh pada Sabtu/Minggu. Tanggal merah atau gajian yang maju/mundur dapat di-override manual per periode dari Dashboard (bulan berjalan s/d 6 bulan ke depan); override memicu hitung ulang periode data terkait. `period` disimpan untuk filter cepat.

Penghapusan expense dilakukan dengan **soft delete** (`deleted = TRUE`); baris tetap ada di DB dan disaring saat ditampilkan.

`budgets.balance` adalah saldo running dan boleh bernilai negatif.

`categories` adalah sub-kategori **opsional** di bawah budget (mis. `Household Makan` → `Groceries`, `Eating Out`). **Saldo tetap di budget**; category hanya klasifikasi. `expenses.category_id` nullable — `NULL` berarti **"Uncategorized"** (bukan baris khusus). Nama category unik per budget (boleh sama antar budget). Menghapus category = soft delete (`is_active = FALSE`) agar riwayat tetap valid. AI (scan & inbox) menyarankan `suggestedBudget` + `suggestedCategory`; yang kosong = Uncategorized.

---

## Fitur

### Catat Pengeluaran

Field:

| Field | Tipe | Required |
| ----- | ---- | -------- |
| Waktu | Datetime (`yyyy-MM-dd HH:mm`) | Ya |
| Name | String (maks 255) | Ya |
| Budget | Dropdown | Ya |
| Nominal | Number (> 0) | Ya |
| Description | String (maks 10.000) | Tidak |
| Foto invoice | Gambar (opsional) | Tidak |

* Waktu bisa otomatis (waktu sistem) atau manual.
* Budget diambil dari dropdown (budget aktif).
* Saat nominal diisi, muncul preview "Saldo nanti" (sisa saldo dikurangi nominal; hijau jika >= 0, merah jika negatif).
* Foto: tombol membuka pilihan **"Ambil Foto (Kamera)"**, **"Dari Galeri"**, atau **"Pakai Foto Periode Ini"** (memilih foto invoice yang sudah di-upload di periode yang sama, agar satu struk bisa dipakai beberapa catatan), dengan preview.
* Submit: create expense → jika ada foto, upload foto (atau pakai `invoiceId` saat memilih foto yang sudah ada) → reset form + notifikasi sukses.
* Idempotensi: setiap POST mengirim header `Idempotency-Key` (UUID). Backend menyimpan hasilnya selama 24 jam; request dengan key yang sama mengembalikan respons tersimpan tanpa membuat duplikat. Guard `submittingRef` di frontend juga mencegah double-submit.

### Scan Struk dengan AI (`/scan`)

Alur untuk belanja supermarket yang memakai banyak budget dalam satu struk, tanpa harus menghitung manual. AI (Google Gemini Flash) membaca struk gambar/PDF, lalu user tinggal review & assign budget sebelum expense dibuat otomatis.

Alur:

1. **Upload** struk (foto kamera/galeri, atau PDF) → invoice dibuat dengan status `ANALYZING`, AI menganalisis **async** di background.
2. **Menunggu AI** → status berubah otomatis (polling ~3 detik) menjadi `TO_REVIEW` saat selesai, `ERROR` untuk kegagalan teknis (dengan tombol "Coba lagi"), atau `NOT_INVOICE` bila gambar bukan struk (terminal).
3. **Review** (modal): daftar item hasil AI (nama, nominal, **saran budget** + **saran category**). User mengoreksi: ganti nama/nominal, ganti/pilih budget & category tiap item, tambah/hapus item. Category opsional (kosong = "Uncategorized"). Item diskon/promo dibaca sebagai nominal negatif (mengurangi total group).
4. **Group per budget + category** otomatis: item dengan budget & category yang sama dijumlah → 1 expense per group; nama default "Belanja {toko}", deskripsi berisi daftar item. Tampil warning bila jumlah item ≠ total struk.
5. **Buat N Pengeluaran** → `POST /expenses/batch` (satu transaksi) → semua expense dibuat, saldo tiap budget di-adjust, invoice ditandai `SUBMITTED`.

Detail teknis:

* Preview foto struk bisa di-zoom (pinch/wheel/tombol) dan dirotasi 90°.
* List di `/scan` hanya menampilkan invoice `scan_flow = TRUE`, dengan **filter status** (Semua/Menunggu AI/Perlu Review/Selesai/Gagal), **sort** (terbaru/terlama), dan **pagination**.
* Satu struk dipakai sebagai `invoice_id` pada **semua** expense hasil split (satu foto untuk banyak catatan).
* Deskripsi auto-generate bisa melebihi 255 karakter; di-truncate di frontend, dan DB `description` = `TEXT`.
* Pengurutan riwayat pakai `date_time DESC, created_at ASC` (created_at mikrodetik) agar urutan batch scan stabil & urut sesuai urutan item.
* **Retry AI & fallback provider**: analisa di-retry untuk error transien (HTTP 429/5xx) memakai `ai.max-attempts`/`ai.retry-delay-ms` (default 5×, 2 detik), dengan jeda menghormati `Retry-After` provider (dibatasi `ai.retry-after-cap-ms`). Bila semua attempt Gemini habis, fallback **sekali** ke DeepSeek (`DEEPSEEK_API_KEY`, model `AI_DEEPSEEK_MODEL`). Invoice menyimpan `ai_provider` (GEMINI/DEEPSEEK) dan counter retry di-reset saat berpindah provider; frontend menampilkan label provider (mis. "Gemini retry 12×", "DeepSeek 1/1"). Untuk PDF, halaman pertama dirender ke PNG sebelum dikirim ke DeepSeek (DeepSeek tidak menerima PDF).
* **Perlakuan pajak (PPN/PB1)**: prompt AI membedakan dua pola struk. **(A) inklusif** — harga item sudah termasuk pajak (ciri "Termasuk PPN"/"Sub Total (Termasuk PPN)", bagian bawah hanya rekap `DPP/PPN/BTKP/BKP`); PPN **tidak** dijadikan item dan baris rekap diabaikan. **(B) eksklusif** — baris pajak/service terpisah dan grand total = Σ item + pajak; PPN/PB1/service masuk sebagai item positif. Penentu: bila Σ harga item sudah sama dengan grand total → pola A; bila grand total = Σ item + pajak → pola B. Baris ringkasan (`Hemat Produk/Member`, `Total Hemat`, `Total Item`, `Pembayaran`, saldo, kembalian) diabaikan; diskon per-produk tetap item negatif.
* Konfigurasi AI: `GEMINI_API_KEY`, `AI_MODEL` (default `gemini-3.5-flash-lite`), `AI_TIMEOUT`, `DEEPSEEK_API_KEY`, `AI_DEEPSEEK_MODEL` (default `deepseek-flash`), `AI_DEEPSEEK_BASE_URL`.
* **Rate limit endpoint AI**: request pemicu AI (`POST /invoices`, `POST /invoices/{id}/retry`, `POST /voice-notes`, `POST /voice-notes/{id}/retry`, `POST /email-imports/{id}/retry`, `POST /email-imports/poll`) dibatasi per IP (fixed window, in-memory) setelah lolos access code; kelebihan → `429` + header `Retry-After`. Konfigurasi: `AI_RATE_LIMIT_ENABLED` (default true), `AI_RATE_LIMIT_MAX` (default 10), `AI_RATE_LIMIT_WINDOW_SECONDS` (default 60).

### Catat dengan Suara (`/voice`)

Voice assistant untuk mencatat pengeluaran tanpa mengetik. User merekam suara, AI mengekstrak detail pengeluaran, lalu user mereview sebelum menyimpan.

Alur:

1. **Rekam + preview** — tombol rekam memakai `MediaRecorder` (maksimal 60 detik). Setelah stop, rekaman **belum dikirim**; user bisa memutar ulang lewat `<audio>`, lalu memilih **Kirim ke AI** atau **Hapus** untuk merekam ulang.
2. **Upload + analisis** — setelah user menekan Kirim ke AI, file audio disimpan ke `uploads/` dan voice note dibuat dengan status `ANALYZING`; Gemini menganalisis **async** (transkrip + ekstraksi expense dalam satu panggilan).
3. **Review** — status menjadi `TO_REVIEW`. Modal review memakai layout yang sama dengan `/scan`: audio asli + transkrip di bagian sumber, ringkasan **Pengeluaran per budget**, nama item bisa diklik untuk auto-scroll + highlight, tombol kembali ke ringkasan, serta editor item mobile/desktop yang identik. User bisa mengoreksi, menambah/menghapus item, dan mengubah nama pengeluaran per group.
4. **Simpan** — item dikelompokkan per **budget + category** (sama seperti `/scan`). `POST /expenses/batch` dengan `voiceNoteId` membuat satu expense per group, menyesuaikan saldo, mengirim notifikasi, menautkan rekaman ke semua expense group, dan menandai voice note `SUBMITTED`.
5. **Playback di Riwayat** — expense dengan `voiceNoteId` menampilkan ikon mic di Riwayat untuk memutar rekaman aslinya.
6. **Lihat rincian dari `/voice`** — voice note berstatus `SUBMITTED` menampilkan tombol **Lihat rincian** (audio, transkrip, dan detail expense yang dibuat), mirip halaman `/scan` dan `/inbox`.

Detail teknis:

* Satu rekaman bisa berisi **banyak item**. AI memisahkan tiap barang/pos menjadi item sendiri; jika user hanya menyebut satu total, dibuat satu item.
* Item di-group per budget + category menjadi beberapa expense (mirip split struk di `/scan`). Nama group default memakai `storeName` hasil AI (mis. “Tukang Sayur Komplek”); fallback “Belanja” bila tidak disebut. Deskripsi group berisi daftar item + nominal.
* Waktu referensi rekaman (`reference_date`) dikirim frontend agar AI bisa menafsirkan “hari ini”, “kemarin”, atau “jam 3 sore”.
* AI hanya boleh memilih budget/category dari daftar yang tersedia; category kosong berarti Uncategorized.
* Format audio yang didukung: webm, ogg, mp4/m4a, mp3, wav, aac (maksimal 10 MB). Browser Chrome umumnya `audio/webm`, Safari `audio/mp4`.
* Error transien Gemini (429/5xx) di-retry memakai konfigurasi `ai.max-attempts`/`ai.retry-delay-ms` yang sama dengan Scan Struk. Tidak ada fallback DeepSeek karena model tersebut bukan model audio.
* Menghapus expense dari Riwayat: jika masih ada expense aktif lain dari rekaman yang sama, rekaman dipertahankan. Jika expense terakhir yang memakai rekaman dihapus, rekaman + file audio ikut dihapus dan referensi `voice_note_id` pada expense soft-deleted dilepas.
* Voice note `SUBMITTED` boleh dihapus manual hanya jika sudah tidak ada expense aktif yang memakainya.
* Status `NOT_EXPENSE` = rekaman valid tetapi bukan catatan pengeluaran (mis. suara burung/obrolan). Status ini **terminal**: tidak bisa di-retry, tetapi rekamannya bisa dihapus.
* Rekaman `TO_REVIEW`/`ERROR`/`NOT_EXPENSE` bisa dihapus; rekaman yang sudah menjadi expense tidak bisa dihapus.
* Perekaman mikrofon membutuhkan HTTPS atau localhost.

### Dashboard

* Periode terpilih bersifat **global dalam sesi** untuk Dashboard, Scan, Suara, dan Riwayat. Ganti periode di salah satu halaman → halaman lain ikut. Reset ke periode terbaru saat app dibuka ulang atau resume PWA setelah ≥ 30 menit background.
* Daftar saldo per budget — tiap kartu menampilkan:
  * nama budget
  * saldo saat ini (merah jika negatif)
  * ikon `+` untuk top-up (modal nominal + deskripsi, tampil saldo saat ini)
  * ikon `📋` untuk riwayat top-up budget tersebut
  * ikon transfer untuk pindah saldo ke budget lain
  * ikon `✎` untuk edit budget (nama & saldo)
  * ikon `🗑` untuk hapus budget (konfirmasi)
  * saat periode dipilih: jumlah transaksi + pengeluaran periode budget tersebut
* Tombol "+ Budget" (modal: nama + saldo awal opsional).
* Tren "3 Periode per Tampilan" dengan tombol prev/next (hingga 24 periode terakhir; default di periode terbaru).
* Section **Top Up** di bagian paling bawah: riwayat top-up pada periode yang sedang dipilih (read-only).

### Riwayat

* Dropdown periode.
* Search nama dan sort (waktu/nominal) — muncul setelah periode dipilih. Kontrol sort selalu terlihat, tidak di dalam modal.
* Filter **budget** dan **kategori** berupa chip multi-select (bisa pilih lebih dari satu).
* Chip kategori menampilkan gabungan kategori dari budget yang dipilih, plus opsi **Tanpa Kategori**; pilihan kategori yang tidak lagi valid otomatis dibuang saat budget berubah.
* Filter bersifat **OR dalam satu dimensi** (budget A atau B; kategori X atau Y) dan **AND antar dimensi** (budget AND kategori).
* Section **BUDGET** dan **KATEGORI** dipisah dengan heading; chip **wrap ke bawah** di desktop maupun mobile (tanpa scroll horizontal).
* Tabel (desktop) / kartu (mobile) daftar expense aktif.
* Tombol lihat foto (📷) jika expense memiliki foto; viewer mendukung zoom (pinch/wheel/tombol) dan rotate 90°.
* Tombol edit membuka modal (fullscreen di mobile) dengan tombol X, Batal, dan Simpan; hapus (konfirmasi, soft delete).
* Edit bisa **ganti foto** (upload baru / pakai foto periode ini) atau **hapus foto**.
* Preview perubahan saldo saat edit/hapus.
* Tombol **Export** untuk mengunduh pengeluaran yang sedang tampil (mengikuti filter aktif) dalam format **CSV** atau **Excel (.xlsx)**.

### Budget

* Tambah (nama + saldo awal opsional + ambang notifikasi opsional + **deskripsi opsional**).
* Edit (nama + saldo + ambang notifikasi + deskripsi).
* Deskripsi budget menjelaskan kegunaan budget; ditampilkan di kartu budget (ikon info `ⓘ`) dan **dipakai AI** saat menyarankan budget pada analisis struk (`/scan`).
* Kartu budget di Dashboard menampilkan indikator `⚠️ Ambang Rp…` jika `alert_threshold > 0`.
* Hapus (soft delete): nama diubah jadi `DELETED_<nama>_<id>` sehingga nama asli bisa dipakai ulang; expense di bawah budget ikut soft-delete.

### Top-up

* Tambah saldo budget (nominal + deskripsi), tercatat sebagai riwayat.
* Saldo budget bertambah sebesar nominal.
* Hapus top-up dari modal riwayat top-up per budget (konfirmasi); hanya untuk top-up pada periode berjalan. Saldo budget berkurang sebesar nominal top-up. Top-up dihapus dengan soft delete (`deleted_at`) sehingga tetap tampil di riwayat/laporan sebagai **dihapus** (dicoret).

### Transfer Budget

* Memindahkan saldo dari satu budget ke budget lain (nominal + deskripsi + waktu opsional), tercatat di riwayat transfer.
* Saldo budget asal berkurang, budget tujuan bertambah sebesar nominal; budget asal dan tujuan harus berbeda dan nominal > 0.
* Hapus transfer (konfirmasi): hanya untuk transfer pada periode berjalan, saldo dikembalikan; transfer yang dihapus ditandai di riwayat/laporan.
* Tersedia dari Dashboard (ikon transfer pada kartu budget), tampil di section **Transfer Budget** Dashboard dan dirangkum di report PDF (transfer bersih per budget + daftar transfer).

### Tabungan

* Tabungan berdiri sendiri, **terpisah dari budget** (tidak mengurangi saldo budget).
* Tambah tabungan (nama unik + saldo awal opsional + target opsional; saldo awal > 0 tercatat sebagai transaksi setoran "Saldo awal").
* Target tabungan opsional (> 0; kosong/0 = tanpa target). Kartu tabungan menampilkan progress bar + persentase (`Rp saldo / Rp target`) atau label "Tercapai" bila saldo >= target.
* Edit tabungan (nama + saldo + target; selisih saldo otomatis dicatat sebagai setoran/penarikan "Penyesuaian saldo").
* Hapus tabungan (soft delete).
* Setor (`DEPOSIT`) dan tarik (`WITHDRAW`) dengan nominal + deskripsi + waktu; penarikan ditolak bila saldo tabungan tidak cukup. Riwayat mutasi per tabungan bisa difilter per periode.
* Hapus transaksi tabungan: hanya pada periode berjalan, saldo tabungan dikembalikan; transaksi yang dihapus ditandai di riwayat.
* Kartu Tabungan di Dashboard menampilkan saldo, total setoran/penarikan periode terpilih, serta aksi setor, tarik, riwayat mutasi, edit, dan hapus; ikut diringkas di report PDF (bagian **Tabungan**).

### Dark Mode

Mode terang/gelap, toggle tersimpan di perangkat (localStorage), default gelap.

### Notifikasi (email)

Notifikasi dikirim via **microservice `notifier`** (Go) yang memakai **Gmail SMTP** (App Password). Backend memanggil notifier via HTTP (JDK HttpClient), **fire-and-log**: kalau gagal kirim hanya dicatat di log, tidak menggagalkan operasi utama. Penerima diambil dari env `NOTIFY_EMAILS` (comma-separated, mis. 2 alamat).

Pemicu realtime (selain report periode terjadwal):

* **Expense tercatat** → konfirmasi pengeluaran.
* **Budget menipis** → setelah saldo berubah, jika `budgets.alert_threshold > 0` dan `balance < alert_threshold`. Threshold diset per budget **dari UI** (modal Tambah/Edit Budget, input "Ambang notifikasi"); nilai `0` = nonaktif.
* **Top-up** dibuat → konfirmasi.
* **Budget** dibuat → konfirmasi.

Konfigurasi (env): di sisi backend `NOTIFIER_URL`, `NOTIFIER_TOKEN`, `NOTIFY_EMAILS`; di sisi notifier `MAIL_PROVIDER` (`smtp`/`resend`) + kredensial provider. Notifier mendukung dua jalur pengiriman:
* **Autentikasi**: backend mengirim header `X-Notifier-Token`; notifier menolak request tanpa token yang cocok (`NOTIFIER_TOKEN`).
* **SMTP (Gmail)** — `SMTP_HOST/PORT/USER/APP_PASSWORD/FROM`. Di produksi, notifier berjalan di **STB Armbian** (menyala 24/7) dan diakses backend via **WireGuard** (`10.8.0.4:8081`), karena SMTP keluar dari VPS (Linode) diblokir.
* **Resend** — `RESEND_API_KEY`/`RESEND_FROM`, dipakai sebagai **fallback** (`RESEND_FALLBACK=true`) bila SMTP gagal. Jika limit Resend tercapai (respons `429`), email **dilewati** (tidak dikirim, tidak retry).

Email dikirim sebagai **HTML** (inline-style, aksen `#863bff`), dengan nominal terformat Rupiah (mis. `Rp35.000`), body menampilkan sisa saldo budget, dan bahasa **Inggris**. Subjek singkat dengan emoji subtil per jenis notifikasi. Pengiriman dijalankan **async** (thread pool) sehingga tidak memperlambat request.

Notifier juga mendukung **lampiran** (`attachments: [{ filename, contentBase64 }]`) untuk mengirim report PDF. Batas body request dinaikkan menjadi 20MB (maksimal 10MB per lampiran, total 15MB, maksimal 5 lampiran). SMTP mengirim `multipart/mixed` (HTML + attachment); Resend memakai field `attachments`.

### Reminder Tagihan Bulanan

Scheduler harian (`BILL_REMINDER_CRON`, default `0 0 8 * * *`, zona `BILL_REMINDER_ZONE`, default `Asia/Jakarta`) mengecek tagihan bulanan mulai **tanggal 3** setiap bulan.

* Daftar tagihan diatur lewat env `BILL_REMINDER_BUDGETS` (comma-separated, default `Listrik,WIFI,IPL`); nama dicocokkan case-insensitive dengan nama budget. Jika daftar kosong atau `BILL_REMINDER_ENABLED=false`, reminder nonaktif.
* Tagihan dianggap sudah dibayar bila ada expense aktif **bulan kalender berjalan** (`date_time`) pada budget tersebut. Expense bulan lalu dan expense soft-deleted tidak dihitung; pengecekan tidak memakai periode gajian.
* Setiap hari mulai tanggal 3, jika ada tagihan yang belum tercatat, backend mengirim **satu email gabungan** berisi daftar tagihan yang belum ada. Tagihan yang sudah diinput tidak ikut di hari berikutnya; jika semua sudah tercatat, tidak ada email.
* Pengiriman memakai notifier dan pola fire-and-log yang sama dengan notifikasi lain.

### Report PDF Periode Otomatis

Saat **periode baru dimulai**, backend otomatis membuat report PDF untuk **periode sebelumnya** lalu mengirimkannya ke email.

* Pemicu: scheduler harian (`REPORT_CRON`, default `0 5 0 * * *`) memeriksa pergantian periode berdasarkan tanggal gajian/override. Report hanya dibuat bila awal periode berjalan masih dalam `REPORT_GRACE_DAYS` (default 1 hari) dan periode tersebut belum pernah dicatat di `period_reports`.
* Bahasa **PDF report: Bahasa Indonesia**; **subject + body email report tetap Bahasa Inggris** (sama seperti notifikasi email lain).
* Isi PDF:
  * **Ringkasan Eksekutif** — total pengeluaran, jumlah transaksi, rata-rata per hari, kategori terbesar, ringkasan kondisi budget berupa butir-butir terpisah (saldo minus, saldo menipis, batas pengingat belum diatur, atau semua normal), dan 3–5 temuan utama;
  * **Rincian Pengeluaran** — agregasi per budget + kategori dan peringkat kategori dengan nominal, jumlah transaksi, dan persentase;
  * **Ringkasan Budget** — ringkasan jumlah budget dengan saldo minus/nol atau lebih, total uang ditambahkan, total transfer budget, dan uang dipakai periode, lalu tabel: nama budget, saldo awal periode, uang yang ditambahkan periode, uang yang dipakai periode, transfer bersih selama periode, sisa saldo akhir periode, dan kondisi budget (`Saldo Minus`/`Saldo Menipis`/`Saldo Tersedia`, dengan keterangan `Batas pengingat belum diatur` bila threshold tidak dikonfigurasi); budget minus diurutkan paling atas;
  * **Tabungan** — ringkasan total saldo tabungan, total setoran & penarikan periode, lalu tabel per tabungan: nama, saldo awal periode, setoran, penarikan, saldo akhir periode (disembunyikan bila tidak ada tabungan);
  * **Analisis Keuangan** — rekomendasi dan transaksi terbesar;
  * **Lampiran A: Daftar Transaksi** — seluruh transaksi periode (tanggal, nama, deskripsi, budget, kategori, nominal);
  * **Lampiran B: Uang yang Ditambahkan** — seluruh top-up periode;
  * **Lampiran Transfer Budget** — daftar transfer budget periode (tanggal, asal, tujuan, deskripsi, nominal; transfer terhapus ditandai).
* Budget tanpa kategori adalah kondisi normal. Transaksi tanpa kategori tetap ditampilkan sebagai **"Tanpa Kategori"** di tabel agar total tetap akurat, tetapi tidak dijadikan temuan khusus, rekomendasi, atau section tersendiri.
* Saldo awal periode sama dengan saldo akhir periode sebelumnya. Karena `budgets.balance` adalah saldo running yang dapat diedit dan tidak ada ledger riwayat saldo, saldo awal dan akhir periode direkonstruksi dari saldo tersimpan saat ini dan transaksi setelah cutoff; penyesuaian saldo manual tidak dapat dilacak. Sisa saldo akhir periode tidak menghitung top-up dan pengeluaran periode berikutnya. Budget utilization tidak tersedia karena tidak ada field limit budget; `alert_threshold` hanya peringatan saldo rendah.
* Report memakai **HTML/CSS → PDF** via Flying Saucer + OpenPDF (open source) dan tetap memakai PDFBox untuk stempel nomor halaman; tabel header berulang antar halaman, nominal right-aligned, persentase, dan deskripsi panjang di-wrap.
* Report menampilkan status rekonsiliasi total/count terhadap database serta peringatan bila ada transaksi di luar rentang periode atau period tidak cocok.
* PDF disimpan di `$UPLOAD_DIR/reports/report-<periode>.pdf` dan dilampirkan ke email (`NOTIFY_EMAILS`) dengan subject `📊 Period report: <periode>`.
* Report dilewati bila periode sebelumnya tidak punya expense maupun top-up.
* Bisa diunduh ulang lewat `GET /reports/{period}` (memakai kode akses seperti endpoint lain).
* Pengiriman mengikuti pola **fire-and-log** notifikasi lain; jika notifier gagal, PDF tetap tersimpan.
* Zona waktu report memakai `REPORT_ZONE` (default `Asia/Jakarta`); container produksi juga memakai `TZ=Asia/Jakarta`.

Mode testing: jika `NOTIFY_TEST_MODE=true`, email hanya dikirim ke `NOTIFY_TEST_EMAIL` (mengabaikan `NOTIFY_EMAILS`). Default `false`.

> Catatan Gmail: butuh **App Password** (aktifkan 2FA dulu), bukan password biasa. Batas ±500 email/hari — jauh di atas kebutuhan 2 penerima realtime.

### Import Transaksi dari Email (`/inbox`)

Transaksi dari email notifikasi bank dibaca **backend** via **IMAP Gmail** (App Password yang sama dengan notifier) secara **polling** (default tiap 5 menit), lalu disimpan sebagai antrian **PENDING_REVIEW**. User memeriksa lalu meng-import menjadi expense dari halaman `/inbox`.

* Sumber yang didukung: **BCA Credit Card**, **BCA Internet Transaction Journal (myBCA/QRIS)**, **D-Bank PRO QRIS**.
* Parsing **hibrida**: regex per format bank lebih dulu; bila field penting tidak terbaca → fallback **Gemini** (jika `GEMINI_API_KEY` ada).
* Dedup memakai `Message-ID` email; folder IMAP dibuka **READ_ONLY** sehingga status baca email di Gmail tidak berubah.
* Anti-loop: email difilter berdasarkan **whitelist domain pengirim** (`INBOX_SENDERS`), jadi email notifikasi milik aplikasi sendiri tidak ikut diproses.
* Import expense memakai jalur yang sama dengan pencatatan manual (`ExpenseService.createExpense`) sehingga saldo budget & notifikasi tetap konsisten.
* **Deteksi duplikat**: saat import, bila sudah ada expense aktif dengan **nominal persis sama** di **periode yang sama**, import ditolak dengan konfirmasi (HTTP 409). User tetap bisa melanjutkan dengan `force=true` (nominal sama bisa saja transaksi berbeda).
* **Retry AI**: fallback Gemini di-retry untuk error transien (HTTP 429/5xx) memakai `ai.max-attempts`/`ai.retry-delay-ms` (default 5×, 2 detik, menghormati `Retry-After`), sama seperti Scan Struk. Bila semua attempt habis, fallback sekali ke DeepSeek.
* **Status**: email transaksi → `PENDING_REVIEW`; bukan transaksi pengeluaran (mis. promo) → `DISCARDED`; gagal parse/error teknis → `FAILED`; email dengan lampiran yang di-auto-scan → `SCANNED` (terminal, lihat di `/scan`).
* **Retry manual**: baris `FAILED` bisa diproses ulang lewat `POST /email-imports/{id}/retry` (email diambil ulang dari IMAP berdasarkan Message-ID, lalu parse lagi).
* **Preview email asli**: body email (HTML/teks) disimpan saat ingest dan bisa dilihat dari modal Impor maupun Rincian lewat `GET /email-imports/{id}/body`. Email lama yang belum punya body diambil ulang dari IMAP (by Message-ID) lalu di-cache. HTML dirender di iframe `sandbox` tanpa script; gambar remote diizinkan.
* **Custom discard rule**: merchant yang cocok dengan keyword di `INBOX_DISCARD_MERCHANTS` otomatis ditandai `DISCARDED` (case-insensitive, toleran spasi/tanda baca — mis. `superindo` menangkap `SUPERINDO CNE` & `SUPER INDO`).
* **Auto-scan attachment**: email dari pengirim di `INBOX_SCAN_SENDERS` (mis. e-receipt `do-not-reply@superindo.co.id`) yang punya lampiran `pdf/jpg/jpeg/png` otomatis dibuatkan invoice scan (status `ANALYZING`, `scan_flow=TRUE`) lalu dianalisis AI — jadi struk langsung siap direview di `/scan`, tanpa lewat `/inbox`. Lampiran dideteksi dari **ekstensi nama file** (bukan content-type, karena Superindo memakai `application/octet-stream`). Bila email Superindo **tanpa** lampiran (mis. notifikasi BCA "SUPERINDO CNE"), tetap diproses seperti biasa (parse → discard). Baris dicatat di `email_imports` (status `SCANNED`, catatan "Auto-scan") untuk dedup `Message-ID`.

> Catatan: IMAP keluar dari VPS (Linode) tidak diblokir (port 993), berbeda dengan SMTP keluar. Fitur ini berjalan di backend Java (image JVM); notifier tetap khusus kirim email.

---

## API

Semua respons:

```json
{ "success": true, "message": "...", "data": { } }
```

Error menggunakan HTTP status yang sesuai dan `{ "success": false, "message": "..." }`.

Aturan status HTTP v1:

* `POST` yang membuat resource baru → `201 Created` (`/budgets`, `/categories`, `/topups`, `/expenses`, `/expenses/batch`, `/invoices`, `/voice-notes`, `/email-imports/{id}/import`).
* `GET`/`PUT`/`DELETE` sukses → `200 OK`.
* Resource tidak ditemukan → `404 Not Found` (termasuk media foto/audio/report).
* Validasi input → `400 Bad Request`.
* Duplikat/state conflict (sudah diproses, sudah dipakai) → `409 Conflict`.
* Poll email async → `202 Accepted`.

### GET /health

Pengecekan status.

### GET /options

Daftar budget aktif beserta saldonya + daftar category tiap budget.

```json
{
  "success": true,
  "data": {
    "budgets": [
      {
        "name": "Daily",
        "balance": 500000,
        "alertThreshold": 0,
        "description": "Makan harian",
        "categories": [
          { "id": 1, "name": "Groceries", "description": "Bahan makanan" },
          { "id": 2, "name": "Eating Out", "description": "Makan di luar" }
        ]
      }
    ]
  }
}
```

### Category endpoints

* `GET /categories?budget=<nama>` — daftar category aktif pada satu budget.
* `POST /categories` — body `{ budgetName, name, description? }`; nama unik per budget.
* `PUT /categories/{id}` — body `{ name, description? }`.
* `DELETE /categories/{id}` — soft delete.
* Expense (`POST/PUT /expenses`, `POST /expenses/batch`) menerima field opsional `category` (nama category milik budget terpilih); jika kosong → `category_id = NULL` (Uncategorized).

### GET /periods

Daftar periode (hanya yang masih punya expense aktif), diurutkan terbaru.

### GET /expenses?period=YYYY-MON-MON

Daftar expense aktif pada periode.

```json
{
  "success": true,
  "data": {
    "expenses": [
      {
        "id": "abc123",
        "dateTime": "2026-08-06 14:30",
        "name": "Makan Siang",
        "budget": "Daily",
        "amount": 35000,
        "description": "Catatan",
        "hasPhoto": false
      }
    ]
  }
}
```

### POST /expenses

Membuat expense.

```json
{
  "dateTime": "2026-08-06 14:30",
  "name": "Makan Siang",
  "budget": "Daily",
  "amount": 35000,
  "description": "Catatan",
  "invoiceId": "inv-abc123",
  "voiceNoteId": "vn-abc123"
}
```

`invoiceId` opsional — mengaitkan expense ke invoice yang sudah ada (untuk memakai ulang foto). Invoice harus berada di periode yang sama dengan `dateTime`, jika tidak → `Invoice is not in the same period as the expense`.

`voiceNoteId` opsional — mengaitkan expense ke rekaman suara yang sudah selesai dianalisis (`TO_REVIEW`). Satu rekaman hanya bisa dipakai sekali. Rekaman ditandai `SUBMITTED` dan periodenya mengikuti tanggal expense.

Response:

```json
{
  "success": true,
  "data": { "id": "abc123" }
}
```

`data.id` dipakai untuk mengunggah foto.

### PUT /expenses/{id}

Mengedit expense (body sama seperti `POST /expenses`, `invoiceId` opsional). Saldo disesuaikan ulang. Mengirim `invoiceId` mengganti referensi foto expense ke invoice tersebut (harus periode yang sama).

### DELETE /expenses/{id}

Menghapus (soft delete) expense dan mengembalikan saldo budget.

### POST /expenses/{id}/photo

Mengunggah/mengganti foto invoice (multipart `file`). Membuat invoice baru (atau mengganti referensi jika expense sudah punya foto). Opsional.

* Hanya gambar: jpeg, png, webp, gif.
* Maksimal 10MB.

### DELETE /expenses/{id}/photo

Menghapus foto expense (melepas `invoice_id`). Jika invoice tersebut tidak lagi dipakai expense mana pun, baris invoice **dan file foto** di disk ikut dihapus; jika masih dipakai expense lain, invoice & file dipertahankan.

### GET /expenses/{id}/photo

Mengembalikan file foto invoice. `404` jika tidak ada.

### GET /invoices?date=yyyy-MM-dd HH:mm

Daftar id invoice yang punya foto pada periode dari `date` (untuk fitur "Pakai Foto Periode Ini").

```json
{
  "success": true,
  "data": { "invoices": [ { "id": "inv-abc123" } ] }
}
```

### GET /invoices/{id}/photo

Mengembalikan file foto sebuah invoice. `404` jika tidak ada. Mendukung `application/pdf`.

### POST /invoices

Membuat invoice **alur Scan AI** dari file upload (multipart `file` + `date` `yyyy-MM-dd HH:mm`), menandai `scan_flow`, mengatur status `ANALYZING`, lalu memicu analisis AI **async**. Mengembalikan `{ "invoiceId": "..." }`.

* Hanya gambar (jpg/png/webp/gif) atau **PDF**, maksimal 10MB.

### GET /invoices/{id}

Detail sebuah invoice: `{ id, type, status, errorMessage?, analysis? }`. Saat status `TO_REVIEW`, `analysis` berisi hasil AI `{ storeName, total, items: [{ name, amount, suggestedBudget, suggestedCategory }] }`.

### POST /invoices/{id}/retry

Mengulang analisis AI untuk invoice berstatus `ERROR` (reset ke `ANALYZING` + jalankan ulang).

### POST /expenses/batch

Membuat banyak expense hasil split struk dalam **satu transaksi** (alur `/scan`).

```json
{
  "dateTime": "2026-08-06 14:30",
  "invoiceId": "inv-abc123",
  "voiceNoteId": "vn-abc123",
  "groups": [
    { "name": "Belanja Superindo", "budget": "Alana", "amount": 65000, "description": "Popok; Kopi" }
  ]
}
```

Semua group memakai `dateTime` yang sama; saldo di-adjust **agregat per budget**; `invoiceId`/`voiceNoteId` (opsional) ditautkan ke semua group dan sumbernya ditandai `SUBMITTED`; mengirim **1 email ringkasan** (bukan per expense). Respons `{ "count": N }`. Idempotensi via `Idempotency-Key`.

### GET /invoices?date=...&scan=...

Daftar id invoice per periode (untuk "Pakai Foto Periode Ini"). Dengan `scan=true`, hanya invoice alur `/scan` yang dikembalikan. Setiap item: `{ id, createdAt, status, type }`.

### Voice Note endpoints

* `POST /voice-notes` — upload rekaman (multipart `file`, `date` `yyyy-MM-dd HH:mm`, `durationMs`) dan memicu analisis AI async. Response `{ "voiceNoteId": "..." }`. Mendukung `Idempotency-Key`.
* `GET /voice-notes?period=YYYY-MON-MON` — daftar rekaman pada periode (status, durasi, progres retry).
* `GET /voice-notes/{id}` — detail: `{ id, status, errorMessage?, analysis?, retryCount, retryMax, provider, durationMs, expenses? }`. Saat `TO_REVIEW`, `analysis` berisi `{ transcript, isExpense, storeName, dateTime, items: [{ name, amount, suggestedBudget, suggestedCategory }] }`. Saat `SUBMITTED`, `expenses` berisi expense yang tertaut ke rekaman.
* `GET /voice-notes/{id}/audio` — file audio untuk playback (mendukung query `access_code`).
* `POST /voice-notes/{id}/retry` — ulang analisis rekaman `ERROR`. Ditolak untuk `NOT_EXPENSE` (bukan pengeluaran) dan `SUBMITTED`.
* `DELETE /voice-notes/{id}` — hapus rekaman `TO_REVIEW`/`ERROR`/`NOT_EXPENSE` yang belum dipakai expense.

### Idempotensi

Semua endpoint `POST` (`/expenses`, `/expenses/batch`, `/expenses/{id}/photo`, `/topups`, `/transfers`, `/savings`, `/savings/{id}/transactions`, `/budgets`, `/categories`, `/invoices`, `/voice-notes`) menerima header `Idempotency-Key` opsional. Key di-scope per endpoint (key yang sama di endpoint berbeda dianggap independen), disimpan **24 jam**, dan request ulang dengan key yang sama mengembalikan respons tersimpan (mencegah duplikat saat retry). Baris lama dibersihkan otomatis saat penyimpanan baru.

### GET /summary?period=YYYY-MON-MON

Ringkasan periode: total, jumlah transaksi, dan pengeluaran per budget (urut terbesar).

```json
{
  "success": true,
  "data": {
    "period": "2026-JUL-AUG",
    "total": 80000,
    "count": 3,
    "byBudget": [
      { "budget": "Weekly", "amount": 50000, "count": 1 }
    ]
  }
}
```

### GET /trend?months=3

Ringkasan `N` periode terakhir (default 3, maksimal 24) dari periode berjalan, urut terlama ke terbaru. Periode tanpa transaksi tetap disertakan dengan `total=0` dan `count=0`.

### GET /topups

Daftar riwayat top-up.

### POST /topups

Menambah saldo budget.

```json
{ "budget": "Daily", "amount": 50000, "description": "Gaji" }
```

`dateTime` opsional (default waktu sekarang).

### DELETE /topups/{id}

Menghapus top-up dan mengurangi saldo budget sebesar nominal top-up. Hanya top-up pada periode berjalan yang boleh dihapus; top-up periode lain ditolak `409 Conflict`. `404` bila top-up tidak ditemukan. Top-up di-soft-delete (`deleted_at`) dan tetap tampil sebagai riwayat dihapus.

### GET /transfers

Daftar riwayat transfer budget (termasuk yang sudah dihapus, dengan `deletedAt`).

```json
{
  "success": true,
  "data": {
    "transfers": [
      {
        "id": "tr-abc123",
        "dateTime": "2026-08-06 14:30",
        "fromBudget": "Daily",
        "toBudget": "Tabungan Rumah",
        "amount": 100000,
        "description": "Sisa budget",
        "deletedAt": null
      }
    ]
  }
}
```

### POST /transfers

Memindahkan saldo antar budget.

```json
{ "dateTime": "2026-08-06 14:30", "fromBudget": "Daily", "toBudget": "Weekly", "amount": 100000, "description": "Opsional" }
```

`dateTime` opsional (default waktu sekarang). Budget asal dan tujuan harus berbeda, nominal > 0. Respons `201 Created`. Mendukung `Idempotency-Key`.

### DELETE /transfers/{id}

Menghapus transfer (soft delete) dan mengembalikan saldo ke budget asal. Hanya transfer pada periode berjalan yang boleh dihapus; periode lain ditolak `409 Conflict`. `404` bila tidak ditemukan.

### Savings endpoints

* `GET /savings` — daftar tabungan aktif `{ id, name, balance, target }` (`target` nullable).
* `POST /savings` — body `{ name, balance?, target? }`; saldo awal >= 0 (default 0), target >= 0 (0/null = tanpa target), nama unik. Saldo awal > 0 tercatat sebagai transaksi `DEPOSIT` "Saldo awal". `201 Created`; mendukung `Idempotency-Key`.
* `PUT /savings/{id}` — body `{ name, balance?, target? }`; selisih saldo dicatat sebagai transaksi penyesuaian; `target` menimpa target lama (null/0 menghapus target).
* `DELETE /savings/{id}` — soft delete tabungan (`is_active = FALSE`).
* `GET /savings/{id}/transactions?period=YYYY-MON-MON` — riwayat mutasi tabungan (termasuk yang dihapus dengan `deletedAt`).
* `POST /savings/{id}/transactions` — body `{ type: "DEPOSIT"|"WITHDRAW", amount, dateTime?, description? }`; nominal > 0, penarikan ditolak (`409 Conflict`) bila saldo kurang. `201 Created`; mendukung `Idempotency-Key`.
* `DELETE /savings/{id}/transactions/{transactionId}` — menghapus mutasi (soft delete) dan mengembalikan saldo; hanya untuk periode berjalan (`409 Conflict` untuk periode lain).

### POST /budgets

Menambah budget.

```json
{ "name": "Gadget", "balance": 100000, "alertThreshold": 50000, "description": "Elektronik & aksesori" }
```

`balance` opsional (default 0). `alertThreshold` opsional (default 0 = nonaktif, memicu notifikasi "budget menipis" saat `balance < alertThreshold`). `description` opsional (nullable). Duplikat nama → `Budget already exists`.

### PUT /budgets/{name}

Mengedit budget (nama, saldo, `alertThreshold`, dan/atau `description`). `balance`, `alertThreshold`, dan `description` opsional (jika null, tidak diubah).

### DELETE /budgets/{name}

Menghapus budget (soft delete, rename `DELETED_<nama>_<id>`, expense-nya ikut soft-delete).

### GET /email-imports?status=PENDING_REVIEW

Daftar transaksi hasil import email. `status` opsional: `PENDING_REVIEW` (default), `IMPORTED`, `DISCARDED`, `FAILED`, atau `ALL` (semua status).

### GET /email-imports/{id}/body

Mengembalikan `{ body, format }` untuk preview email asli (`format` = `HTML`/`TEXT`). Bila body belum tersimpan, backend mengambil ulang email dari IMAP dan menyimpannya. `404` bila email sudah tidak ada di inbox.

### POST /email-imports/{id}/import

Mengubah satu baris email menjadi expense. Body sama dengan `POST /expenses` (`ExpenseRequest`). Baris ditandai `IMPORTED` bila berhasil.

Bila sudah ada expense aktif dengan nominal persis sama di periode yang sama, respons **409 Conflict** dengan pesan konfirmasi. Kirim ulang dengan query `?force=true` untuk tetap import.

### POST /email-imports/{id}/discard

Membuang baris email (hanya yang masih `PENDING_REVIEW` atau `FAILED`).

### POST /email-imports/{id}/retry

Memproses ulang baris `FAILED`: ambil ulang email dari inbox (IMAP, by Message-ID) lalu parse lagi. Hasil: `PENDING_REVIEW` bila transaksi, `DISCARDED` bila bukan pengeluaran / kena discard rule, atau tetap `FAILED` bila masih gagal.

### POST /email-imports/poll

Memicu pembacaan inbox IMAP secara manual (dipakai tombol Refresh). Berjalan async dan mengembalikan HTTP 202 `{ "started": true }`; progres dicek lewat `GET /email-imports/poll/status`.

### GET /reports

Daftar report PDF yang sudah dibuat, urut periode terbaru (bukan tanggal generate). Setiap item: `{ period, fileName, sizeBytes, generatedAt }` (waktu WIB).

### GET /reports/{period}

Mengambil report PDF periode yang sudah dibuat (`application/pdf`). Default `Content-Disposition: attachment` (unduh); tambahkan `?inline=true` untuk membuka PDF langsung di browser. `404` bila report belum ada. Mendukung query `access_code` seperti endpoint media lain.

### POST /reports/regenerate

Merender ulang seluruh PDF report yang sudah tercatat di `period_reports` memakai data terbaru, lalu menimpa file dan memperbarui `size_bytes`/`generated_at`. Tidak mengirim email ulang dan tidak membuat periode baru. Saldo budget dihitung pada akhir periode masing-masing report (transaksi periode berikutnya tidak dihitung). Respons berisi daftar periode berhasil (`regenerated`) dan gagal (`failed`). Tombol **Regenerate semua** tersedia di halaman Laporan (disembunyikan di mode demo); regenerate tidak mengirim email ulang.

### Traceability (X-Trace-Id)

Setiap request membawa header `X-Trace-Id` (UUID) untuk menelusuri satu request end-to-end di log (frontend → backend → notifier). Detail di `AGENTS.md` → *Trace ID end-to-end*. Header bersifat opsional dari sisi client (backend & notifier generate sendiri bila kosong), dan selalu dikembalikan sebagai response header `X-Trace-Id`.

---

## Environment Variables

### Backend (`backend/.env`)

```text
PORT=8080
DB_URL=jdbc:mysql://host.docker.internal:33060/expense_tracker?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC
DB_USER=expense_tracker_user
DB_PASSWORD=password-kuat
UPLOAD_DIR=/app/uploads
ACCESS_CODE=123456                 # shared access code; wajib di produksi
ACCESS_ALLOW_BLANK=false           # true hanya untuk dev (mematikan auth)
GEMINI_API_KEY=AIza...            # untuk Scan Struk dengan AI
AI_MODEL=gemini-3.5-flash-lite    # opsional, default; dipakai scan & inbox
AI_VOICE_MODEL=gemini-3.5-flash-lite  # opsional, model khusus analisis voice note
AI_TIMEOUT=60                     # opsional, detik
AI_RATE_LIMIT_ENABLED=true        # opsional, rate limit endpoint AI per IP
AI_RATE_LIMIT_MAX=10              # opsional, maks request per window per IP
AI_RATE_LIMIT_WINDOW_SECONDS=60   # opsional, panjang window rate limit (detik)
INBOX_ENABLED=true                # aktifkan baca email (default false)
INBOX_HOST=imap.gmail.com         # opsional
INBOX_PORT=993                    # opsional
INBOX_USER=                       # opsional; fallback ke SMTP_USER
INBOX_APP_PASSWORD=               # opsional; fallback ke SMTP_APP_PASSWORD
INBOX_FOLDER=INBOX                # opsional
INBOX_POLL_MS=300000              # opsional, interval polling (ms)
INBOX_SENDERS=klikbca.com,bca.co.id,danamon.co.id  # opsional, whitelist domain
INBOX_LOOKBACK_DAYS=3             # opsional
INBOX_MAX_PER_POLL=50             # opsional
INBOX_DISCARD_MERCHANTS=superindo # opsional, keyword merchant auto-discard (comma-separated)
INBOX_SCAN_SENDERS=superindo.co.id # opsional, sender yang lampirannya auto dikirim ke Scan Struk
NOTIFIER_URL=http://10.8.0.4:8081  # backend -> notifier (WireGuard)
NOTIFIER_TOKEN=<random-panjang>   # shared secret backend -> notifier
REPORT_ENABLED=true               # opsional, aktifkan report PDF periode (default true)
REPORT_CRON=0 5 0 * * *           # opsional, jadwal cek pergantian periode (default 00:05)
REPORT_GRACE_DAYS=1               # opsional, toleransi hari setelah periode baru mulai
REPORT_ZONE=Asia/Jakarta          # opsional, zona waktu report (default Asia/Jakarta)
BILL_REMINDER_ENABLED=true        # opsional, aktifkan reminder tagihan bulanan (default true)
BILL_REMINDER_CRON=0 0 8 * * *    # opsional, jadwal reminder harian (default 08:00)
BILL_REMINDER_ZONE=Asia/Jakarta   # opsional, zona waktu reminder (default Asia/Jakarta)
BILL_REMINDER_BUDGETS=Listrik,WIFI,IPL  # opsional, daftar nama budget yang diingatkan
TZ=Asia/Jakarta                   # zona waktu container (batas periode & scheduler)
```

### Frontend

```text
VITE_API_URL=/api
```

---

## Docker

```bash
docker compose up --build
```

Frontend: http://localhost:3000 · Backend: http://localhost:8080

Untuk **lokal**, `docker-compose.yml` menyertakan service `mysql` sendiri (self-contained); skema & seed budget dibuat otomatis oleh Flyway. Foto tersimpan di direktori `./uploads` (bind mount).

Untuk **produksi**, `docker-compose.prod.yml` memakai MySQL VPS dan image backend **JVM** (`expense-tracker-backend-jvm:latest`). Image dibuild langsung di VPS via `./deploy-prod-on-this-vps.sh` (di VPS itu sendiri) atau `./deploy-prod-to-vps-from-other-machine.sh` (remote via SSH); untuk dev lokal ada `docker-compose.local.yml` (build dari `backend/Dockerfile`). GraalVM Native (`Dockerfile.native`) hanya opsional/legacy.

---

## Acceptance Criteria

* User dapat membuka aplikasi dari browser.
* User dapat mencatat pengeluaran (dengan/ tanpa foto invoice).
* User dapat melihat saldo per budget dan menambah saldo (top-up).
* User dapat mengelola budget (tambah/edit/hapus).
* User dapat melihat riwayat per periode, filter budget & kategori multi-select, sort, edit, hapus, lihat foto, dan export CSV/Excel.
* User dapat transfer saldo antar budget dan mengelola tabungan terpisah (setor/tarik/riwayat).
* User dapat mencatat pengeluaran dengan rekaman suara, mereview hasil AI, dan memutar kembali rekamannya dari Riwayat.
* Data tersimpan di MySQL.
* Aplikasi dapat dijalankan dengan Docker Compose.

---

## Out of Scope (v1)

* Multi-user / akun per pengguna
* Login berbasis username/password (v1 memakai satu shared access code)
* Grafik detail
* Export PDF manual (report PDF otomatis per periode sudah tersedia; export CSV/Excel pengeluaran per periode sudah tersedia)
* Notifikasi via WhatsApp (email sudah ada; WhatsApp bisa ditambahkan via Twilio/Meta Cloud API bila diperlukan)

Catatan: kategori/tag, PWA/offline, dan konversi mata uang asing sudah diimplementasikan meski tidak ada di draft awal; fitur tersebut termasuk dalam scope v1.

---

## Future Improvements

* Authentication & multi-user
* Grafik tren yang lebih detail
* Ringkasan notifikasi harian/mingguan terjadwal
* Notifikasi via WhatsApp (Twilio / Meta Cloud API)
