-- Profil publik pemilik portfolio: satu baris saja (id = 1), hanya di-update lewat PUT /profile.
-- Sengaja terpisah dari users (akun login) supaya konten publik tidak bercampur dengan data akun.
CREATE TABLE profiles (
  id BIGINT PRIMARY KEY CHECK (id = 1),
  display_name VARCHAR(255) NOT NULL,
  email VARCHAR(255),
  avatar_url VARCHAR(512),
  cv_url VARCHAR(512),
  -- [url]
  gallery_images JSONB,
  -- [{platform, url, label, order}]
  social_links JSONB,
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE profile_translations (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  profile_id BIGINT NOT NULL REFERENCES profiles (id) ON DELETE CASCADE,
  locale VARCHAR(10) NOT NULL CHECK (locale IN ('en', 'id')),
  role VARCHAR(255),
  hero_description TEXT,
  about_title VARCHAR(255),
  about_highlight VARCHAR(255),
  about_body TEXT,
  availability TEXT,
  location VARCHAR(255),
  response_time VARCHAR(255),
  open_to VARCHAR(255),
  footer_description TEXT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE (profile_id, locale)
);

-- Isi awal = teks yang sebelumnya hardcoded di locale JSON frontend, supaya tampilan tidak
-- berubah setelah frontend pindah ke GET /profile. Ditaruh di migration (bukan seeder) karena
-- seeder hanya jalan di profile dev, sedangkan baris ini wajib ada di production.
INSERT INTO profiles (id, display_name, email, social_links) VALUES (
  1,
  'Rizqiansyah Ramadhan',
  'rizqiansyah404@gmail.com',
  '[
    {"platform": "GITHUB", "url": "https://github.com/rizz404", "label": "GitHub", "order": 1},
    {"platform": "LINKEDIN", "url": "https://www.linkedin.com/in/rizqiansyah-ramadhan-37b0b9313", "label": "LinkedIn", "order": 2},
    {"platform": "WHATSAPP", "url": "https://wa.me/+6287778206856", "label": "WhatsApp", "order": 3},
    {"platform": "INSTAGRAM", "url": "https://www.instagram.com/better_call_rizz", "label": "Instagram", "order": 4}
  ]'
);

INSERT INTO profile_translations (
  profile_id, locale, role, hero_description, about_title, about_highlight, about_body,
  availability, location, response_time, open_to, footer_description
) VALUES (
  1,
  'en',
  'Software Developer',
  'I build and maintain web and mobile applications, develop backend APIs, and manage production infrastructure. My work includes system integration, deployment, and Linux server administration, with a focus on reliability and maintainability.',
  'Building reliable software,',
  'from development to production.',
  '<p>Hi! I''m Rizqiansyah Ramadhan, a Software Engineer with experience in full-stack development, backend systems, and production infrastructure.</p><p>My interest in software development began with a curiosity about how applications work behind the scenes, particularly how frontend interfaces, backend services, and databases connect. Over time, that curiosity grew into hands-on experience building web and mobile applications, developing APIs, and maintaining production systems.</p><p>My work covers application development, API integration, database management, and deployment. I work with technologies such as <strong>Go, TypeScript, Laravel, Vue.js, and Flutter</strong>, along with PostgreSQL, MySQL, and MongoDB, depending on project requirements.</p><p>Beyond development, I also work with Linux servers and production infrastructure, including monitoring, DNS, SSL/TLS, and troubleshooting. I value maintainable code, practical problem-solving, and continuous learning. I also use AI-assisted development tools to support research, debugging, and development workflows.</p>',
  'Open to software engineering opportunities, freelance projects, and open-source collaborations.',
  'Based in Indonesia (GMT+7)',
  'Usually replies within 24–48 hours',
  'Open to freelance, full-time opportunities, and collaborations',
  'Software Engineer developing web and mobile applications, building backend APIs, and maintaining production systems.'
), (
  1,
  'id',
  'Software Developer',
  'Saya mengembangkan aplikasi web dan mobile, membangun backend API, serta menangani deployment dan maintenance di lingkungan production. Saya juga terbiasa mengelola server Linux, melakukan integrasi sistem, monitoring, dan troubleshooting agar aplikasi tetap stabil dan mudah dikembangkan.',
  'Membangun software yang andal,',
  'dari development hingga production.',
  '<p>Halo! Saya Rizqiansyah Ramadhan, seorang Software Engineer dengan pengalaman di bidang full-stack development, backend systems, dan pengelolaan infrastruktur production.</p><p>Ketertarikan saya pada software development berawal dari rasa penasaran tentang bagaimana sebuah aplikasi bekerja, terutama bagaimana frontend, backend, dan database saling terhubung. Seiring waktu, ketertarikan tersebut berkembang menjadi pengalaman dalam membangun aplikasi web dan mobile, mengembangkan API, serta menangani sistem production.</p><p>Dalam pekerjaan sehari-hari, saya menangani pengembangan aplikasi, integrasi API, pengelolaan database, hingga deployment. Beberapa teknologi yang saya gunakan antara lain <strong>Go, TypeScript, Laravel, Vue.js, dan Flutter</strong>, serta PostgreSQL, MySQL, dan MongoDB sesuai kebutuhan proyek.</p><p>Selain development, saya juga terbiasa mengelola server Linux dan infrastruktur production, termasuk monitoring, DNS, SSL/TLS, dan troubleshooting. Saya mengutamakan kode yang mudah di-maintain, pendekatan praktis dalam menyelesaikan masalah, serta terus mempelajari teknologi baru. Saya juga menggunakan AI tools untuk membantu riset teknis, debugging, dan meningkatkan efisiensi workflow development.</p>',
  'Terbuka untuk peluang software engineering, proyek freelance, dan kolaborasi open-source.',
  'Berbasis di Indonesia (GMT+7)',
  'Biasanya membalas dalam 24–48 jam',
  'Terbuka untuk freelance, full-time, dan kolaborasi',
  'Software Engineer yang mengembangkan aplikasi web dan mobile, membangun backend API, serta mengelola sistem production.'
);
