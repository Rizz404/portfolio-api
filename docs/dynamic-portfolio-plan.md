# Rencana: portfolio full dinamis + pin project

Status: **diimplementasikan** di branch `feat/dynamic-portfolio` (kedua repo). Perbedaan dari
rencana awal:

- Baris profile beserta isi awalnya (teks dari locale JSON frontend) dibuat oleh migration
  V15, bukan `ProfileSeeder`. Seeder hanya jalan di profile `dev`, sedangkan baris ini wajib
  ada di production. `cvUrl` dan `avatarUrl` masih kosong sampai di-upload dari admin.
- CV di-upload ke Cloudinary dengan `resource_type=raw` (`FileUploadService.uploadRawFile`).
- `PUT /profile` mengganti seluruh isi profile. `avatarUrl`, `cvUrl`, dan `galleryImages`
  dikirim sebagai nilai akhir, lalu file Cloudinary yang tidak dipakai lagi dihapus server.
- Home tetap memakai `page=1&size=4` tanpa `pinned=true`. Mode page sudah menaruh project
  yang di-pin di atas dan mengisi sisa slot dengan project terbaru, jadi fallback tidak
  butuh query kedua.
- Cache by-id project diberi prefix `v2:` karena bentuk response berubah.

Mencakup dua repo:

- Backend: `portfolio-api` (repo ini)
- Frontend: `my-own-portfolio` (Vue 3 + TanStack Query + i18n en/id)

Tujuannya, semua konten portfolio bisa diatur dari admin panel tanpa redeploy
frontend. Label UI seperti teks tombol dan judul section tetap di locale JSON.

## Kondisi sekarang

Resource yang **sudah dinamis** (sudah ada API dan halaman admin): Projects, Blogs,
Blog Attachments, Experiences, Skills, Uses, Users.

Konten yang **masih ditulis langsung di frontend**:

| Lokasi frontend | Konten hardcoded |
| --- | --- |
| `views/user/HomeView.vue` + `locales/*/views/user/HomeView.json` | Nama, role, deskripsi hero, foto profil (`myPicture = null`), CV (`assets/docs/cv-rizqiansyah-ramadhan.pdf`) |
| `views/user/AboutView.vue` + `AboutView.json` | Judul, paragraf 1–3, teks tech stack, 3 foto galeri (masih placeholder), tombol "Download Resume" yang belum ada aksinya |
| `views/user/ContactView.vue` + `ContactView.json` | Email, Quick Facts (waktu balas, open to, lokasi), Availability |
| `components/user/SocialsWidget.vue` | Link GitHub, LinkedIn, WhatsApp, Instagram |
| `locales/*/components/user/UserFooter.json` | Deskripsi singkat di footer |
| `views/user/ColophonView.vue` | Stack dan palet warna website. **Tetap statis**, karena isinya tentang website itu sendiri |

Section "Latest Projects" di Home hanya mengambil 4 project terbaru
(`page=1&size=4`). Belum ada cara memilih project mana yang ditampilkan.

## Bagian 1: Pin project (backend)

### Database

`V14__add_pinned_to_projects.sql`:

```sql
ALTER TABLE projects
  ADD COLUMN pinned BOOLEAN NOT NULL DEFAULT false,
  ADD COLUMN pinned_at TIMESTAMPTZ;

CREATE INDEX idx_projects_pinned ON projects (pinned, pinned_at DESC);
```

`pinned_at` menentukan urutan antar project yang di-pin: yang terakhir di-pin
tampil paling atas. Nilainya diatur oleh service, tidak dikirim oleh client.

### Perubahan kode

| File | Perubahan |
| --- | --- |
| `entity/Project.java` | Tambah field `pinned` dan `pinnedAt` |
| `dto/request/ProjectRequest.java` | Tambah `Boolean pinned` (opsional; `null` = tidak berubah) |
| `dto/response/ProjectResponse.java` + `mapper/ProjectMapper.java` | Tambah `pinned` dan `pinnedAt` |
| `dto/request/filter/ProjectFilter.java` | Tambah filter `Boolean pinned` |
| `service/ProjectService.java` | Saat create/update: `pinned` berubah jadi `true` → isi `pinnedAt = now`; jadi `false` → `pinnedAt = null`. Tambah `pinProject`/`unpinProject` |
| `controller/ProjectController.java` | `PATCH /projects/{id}/pin` dan `PATCH /projects/{id}/unpin`, keduanya `@PreAuthorize("isAuthenticated()")` |
| `util/ResourceSort.java` | Daftarkan `pinnedAt` sebagai field yang bisa dipakai untuk sort |
| `seeder/ProjectSeeder.java` | Pin beberapa project contoh |

### Aturan urutan list

- **Mode page** (tanpa `cursor`): project yang di-pin selalu tampil duluan
  (`pinned desc, pinned_at desc`), lalu diikuti urutan `sortBy`/`sortDir` pilihan
  user. Order tambahan ini dipasang di `QuerySorting.Plan` khusus untuk
  `ResourceSort.PROJECT`, sebelum order utama.
- **Mode cursor**: tidak diubah, tetap `id desc`. Cursor saat ini berbasis `id`;
  kalau pinned-first dipaksakan di sini, halaman berikutnya bisa melompati atau
  mengulang data. Untuk mengambil project yang di-pin, pakai `?pinned=true`.
- Filter `pinned=true|false` bisa digabung dengan filter lain (AND).
- Cache key list (`list:v4:...`) dinaikkan ke `v5`, karena bentuk response
  berubah. `#filter` sudah masuk ke key lewat `toString()`, jadi filter `pinned`
  ikut otomatis.

### Contoh

```http
GET  /api/v1/projects?pinned=true&size=4
PATCH /api/v1/projects/123/pin
PATCH /api/v1/projects/123/unpin
```

Update `docs/advanced-filtering.md` di bagian filter project setelah fitur ini jadi.

## Bagian 2: Resource `profile` (backend)

Satu baris berisi profil publik pemilik portfolio. Sengaja **tidak** memakai
entity `User`, karena `User` menyimpan akun login (password, role, provider),
sedangkan profile adalah konten publik. Kalau digabung, konten publik dan data
akun jadi bercampur.

### Endpoint

| Method | Path | Auth | Keterangan |
| --- | --- | --- | --- |
| `GET` | `/profile` | Publik | Field terjemahan mengikuti locale request, sama seperti resource lain |
| `PUT` | `/profile` | Login | JSON |
| `PUT` | `/profile` | Login | Multipart: part `data` + `avatarFile`, `cvFile`, `galleryFiles` (opsional) |

Tidak ada create/delete. Barisnya dibuat oleh migration/seeder, lalu hanya
di-update.

### Database

`V15__create_profile_tables.sql`:

| Tabel | Kolom |
| --- | --- |
| `profiles` | `id`, `display_name`, `email`, `avatar_url`, `cv_url`, `gallery_images` (JSONB `[url]`), `social_links` (JSONB `[{platform, url, label, order}]`), `created_at`, `updated_at` |
| `profile_translations` | `id`, `profile_id`, `locale`, `role`, `hero_description`, `about_title`, `about_highlight`, `about_body` (TEXT, rich text), `availability`, `location`, `response_time`, `open_to`, `footer_description`, timestamp. Unique `(profile_id, locale)` |

`platform` di `social_links` berupa enum: `GITHUB`, `LINKEDIN`, `WHATSAPP`,
`INSTAGRAM`, `X`, `EMAIL`, `WEBSITE`, `OTHER`. Ikonnya dipetakan di frontend.

### Kode

Ikuti pola resource yang sudah ada (contoh: `Use` + `UseTranslation`):

- `entity/Profile.java`, `entity/ProfileTranslation.java` (implements `HasLocale`)
- `dto/request/ProfileRequest.java`, `ProfileTranslationRequest.java`, `dto/response/ProfileResponse.java`
- `mapper/ProfileMapper.java` (pakai `TranslationResolver`)
- `repository/ProfileRepository.java`
- `service/ProfileService.java`: `@Cacheable`/`@CacheEvict`, upload lewat
  `FileUploadService`, file Cloudinary lama dihapus saat diganti
- `controller/ProfileController.java`
- `seeder/ProfileSeeder.java`: isi dengan teks yang sekarang ada di locale JSON
  frontend (en/id), supaya tampilan tidak berubah setelah migrasi

### Risiko

- **Upload PDF CV**: cek dulu apakah `FileUploadService` bisa meng-upload PDF.
  Cloudinary mungkin butuh `resource_type=raw`/`auto`, dan delivery PDF bisa
  diblokir di setelan akun Cloudinary. Alternatifnya, `cvUrl` diisi URL manual saja.
- `about_body` berupa rich text dan dirender sebagai HTML. Pakai sanitasi yang
  sama seperti konten blog (`utils/richText.ts` di frontend).

## Bagian 3: Frontend (`my-own-portfolio`)

### Pin

- `types/project.ts`, `schemas/project.schema.ts`: tambah `pinned`, `pinnedAt`, dan query param `pinned`
- `services/projectService.ts` + `composables/queries/useProjects.ts`: mutation pin/unpin, lalu invalidate query project
- `components/admin/AdminProjectCard.vue`: tombol pin/unpin dan badge
- `views/admin/ProjectFormView.vue`: checkbox `pinned`
- `components/user/ProjectCard.vue`: badge kecil untuk project yang di-pin (opsional)
- `views/user/HomeView.vue`: section project mengambil `?pinned=true&size=4`.
  Kalau hasilnya kosong, pakai 4 project terbaru. Judul section diganti, misalnya
  "Featured Projects", di locale en/id

### Profile

- Baru: `types/profile.ts`, `schemas/profile.schema.ts`, `services/profileService.ts`, `composables/queries/useProfile.ts`
- `HomeView.vue`: nama, role, deskripsi, avatar, dan link CV dari profile. Hapus import PDF
- `AboutView.vue`: judul, isi (rich text), dan galeri dari profile. Tombol "Download Resume" diarahkan ke `cvUrl`
- `ContactView.vue`: email, quick facts, dan availability dari profile
- `SocialsWidget.vue`: link dari `profile.socialLinks`, ikon dipetakan dari `platform`
- `UserFooter.vue`: deskripsi dari profile
- Admin: `views/admin/ProfileFormView.vue` + route + menu di `AdminSidebar.vue`
- Hapus key konten yang sudah dipindah dari `locales/{en,id}`, dan hapus
  `assets/docs/cv-rizqiansyah-ramadhan.pdf`
- Loading/error: tampilkan skeleton saat loading, dan pastikan halaman tetap
  layak tampil kalau `GET /profile` gagal

## Di luar cakupan

- Contact form tetap memakai `mailto:`. Belum ada endpoint untuk menyimpan pesan masuk.
- `ColophonView` tetap statis.
- Pin untuk resource lain (blog, uses) belum dibuat. Polanya bisa ditiru dari project kalau nanti dibutuhkan.

## Urutan pengerjaan

1. Backend pin: migration, entity/DTO/filter, sorting, endpoint, test
2. Frontend pin: types, admin toggle, Home pakai project yang di-pin
3. Backend profile: migration, entity sampai controller, seeder, test
4. Frontend profile: query, ganti konten hardcoded, halaman admin, bersihkan locale

Setiap tahap bisa di-commit dan di-deploy sendiri. Tahap 1 tidak merusak
frontend lama karena field barunya hanya tambahan. Tahap 3 harus deploy sebelum
tahap 4.

## Verifikasi per tahap

- Backend: `./mvnw test`. Tambah test untuk urutan pinned-first di mode page,
  filter `pinned`, cursor tetap `id desc`, pin/unpin mengisi/mengosongkan
  `pinnedAt`, dan `GET /profile` mengikuti locale
- Frontend: `bun run build` + lint, lalu cek manual halaman Home, About, Contact,
  dan admin
