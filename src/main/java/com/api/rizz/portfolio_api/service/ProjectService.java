package com.api.rizz.portfolio_api.service;

import com.api.rizz.portfolio_api.dto.request.ProjectRequest;
import com.api.rizz.portfolio_api.dto.request.ProjectTranslationRequest;
import com.api.rizz.portfolio_api.dto.request.filter.ProjectFilter;
import com.api.rizz.portfolio_api.dto.response.ProjectResponse;
import com.api.rizz.portfolio_api.entity.LanguageCode;
import com.api.rizz.portfolio_api.entity.Project;
import com.api.rizz.portfolio_api.entity.Project.ProjectStatus;
import com.api.rizz.portfolio_api.entity.ProjectTranslation;
import com.api.rizz.portfolio_api.mapper.ProjectMapper;
import com.api.rizz.portfolio_api.repository.ProjectRepository;
import com.api.rizz.portfolio_api.util.QueryFilters;
import com.api.rizz.portfolio_api.util.QuerySorting;
import com.api.rizz.portfolio_api.util.ResourceSort;
import com.api.rizz.portfolio_api.util.SnowflakeGenerator;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor // * Otomatis buatin Dependency Injection buat variabel "final"
/** ProjectService */
public class ProjectService {
  private final ProjectRepository projectRepository;
  private final ProjectMapper projectMapper;
  private final SnowflakeGenerator snowflakeGenerator;
  private final FileUploadService fileUploadService;

  // * Nama cache Redis buat domain project (lihat CacheConfig). Query dievict semua (allEntries)
  // * tiap ada mutasi (create/update/delete) -- daripada invalidate parsial per kombinasi
  // * filter/sort/page yang gak kebayang jumlahnya.
  private static final String CACHE_NAME = "projects";

  // * Slug selalu dibuat dari nama locale 'en' (default/fallback), bukan dari locale
  // * request-time, biar slug stabil gak berubah tergantung Accept-Language header
  private String generateSlug(ProjectRequest projectRequest) {
    String enName =
        projectRequest.translations().stream()
            .filter(t -> t.locale() == LanguageCode.en)
            .findFirst()
            .map(ProjectTranslationRequest::name)
            .orElseThrow(
                () -> new IllegalArgumentException("Default locale (en) translation is required"));
    return enName.toLowerCase().replaceAll("[^a-z0-9]+", "-");
  }

  // * pinnedAt diisi saat pinned berubah jadi true (yang terakhir di-pin tampil paling atas) dan
  // * dikosongkan saat unpin. null = tidak berubah; pin ulang project yang sudah di-pin juga no-op
  // * biar urutannya gak lompat.
  private void applyPinned(Project project, Boolean pinned) {
    if (pinned == null || pinned == project.isPinned()) return;
    project.setPinned(pinned);
    project.setPinnedAt(pinned ? OffsetDateTime.now() : null);
  }

  private List<ProjectTranslation> buildTranslations(
      List<ProjectTranslationRequest> requests, Project project) {
    List<ProjectTranslation> translations = new ArrayList<>();
    for (ProjectTranslationRequest t : requests) {
      translations.add(
          ProjectTranslation.builder()
              .project(project)
              .locale(t.locale())
              .name(t.name())
              .description(t.description())
              .build());
    }
    return translations;
  }

  // * Update translations locale yang sama in-place (bukan clear()+addAll()) - clear+addAll bikin
  // * Hibernate insert baris baru SEBELUM delete baris lama di flush yang sama, jadi tabrakan
  // * UNIQUE(project_id, locale) kalau locale-nya gak berubah (kasus paling umum saat update).
  private void reconcileTranslations(Project project, List<ProjectTranslationRequest> requests) {
    List<ProjectTranslation> existing = project.getTranslations();
    java.util.Map<LanguageCode, ProjectTranslation> byLocale = new java.util.HashMap<>();
    for (ProjectTranslation t : existing) {
      byLocale.put(t.getLocale(), t);
    }

    java.util.Set<LanguageCode> requestedLocales = new java.util.HashSet<>();
    for (ProjectTranslationRequest r : requests) {
      requestedLocales.add(r.locale());
    }
    // * Locale yang udah gak diminta lagi dihapus (orphanRemoval yang handle DELETE-nya)
    existing.removeIf(t -> !requestedLocales.contains(t.getLocale()));

    for (ProjectTranslationRequest r : requests) {
      ProjectTranslation match = byLocale.get(r.locale());
      if (match != null) {
        match.setName(r.name());
        match.setDescription(r.description());
      } else {
        existing.add(
            ProjectTranslation.builder()
                .project(project)
                .locale(r.locale())
                .name(r.name())
                .description(r.description())
                .build());
      }
    }
  }

  @Transactional
  @CacheEvict(cacheNames = CACHE_NAME, allEntries = true)
  public ProjectResponse createProject(
      ProjectRequest projectRequest, MultipartFile logoFile, List<MultipartFile> imageFiles) {
    try {
      long newId = snowflakeGenerator.nextId();

      String generatedSlug = generateSlug(projectRequest);
      Project project = projectMapper.toEntity(projectRequest);

      project.setId(newId);
      project.setSlug(generatedSlug);
      project.setTranslations(buildTranslations(projectRequest.translations(), project));
      applyPinned(project, projectRequest.pinned());

      boolean hasLogoString =
          projectRequest.logoUrl() != null && !projectRequest.logoUrl().isBlank();
      boolean hasLogoFile = logoFile != null && !logoFile.isEmpty();

      if (hasLogoString && hasLogoFile) {
        // * Gak bisa keduanya
        throw new IllegalArgumentException(
            "Cannot accept both 'logoUrl' string and 'logoFileFile'. Choose one.");
      }

      if (hasLogoFile) {
        String logoUrl = fileUploadService.uploadFile(logoFile, "portfolio/projects/logo");
        project.setLogoUrl(logoUrl);
      } else if (hasLogoString) {
        project.setLogoUrl(projectRequest.logoUrl());
      }

      boolean hasImageStrings =
          projectRequest.imageUrls() != null && !projectRequest.imageUrls().isEmpty();
      boolean hasImageFiles = imageFiles != null && !imageFiles.isEmpty();

      if (hasImageFiles) {
        List<String> imageUrls =
            fileUploadService.uploadFiles(imageFiles, "portfolio/projects/image");
        project.setImageUrls(imageUrls);
      } else if (hasImageStrings) {
        project.setImageUrls(projectRequest.imageUrls());
      }

      // * Set timestamp manual karena pakai snowflakes jadi ada write behind pada hibernate
      OffsetDateTime now = OffsetDateTime.now();
      project.setCreatedAt(now);
      project.setUpdatedAt(now);

      Project savedProject = projectRepository.save(project);

      return projectMapper.toResponse(savedProject);
    } catch (IOException e) {
      throw new RuntimeException("Error when communicate with cloudinary: " + e.getMessage(), e);
    }
  }

  // * Create banyak project (beserta translations-nya) sekaligus dalam 1 transaksi: kalau ada satu
  // * yang gagal, semuanya di-rollback (all-or-nothing). JSON only - upload file gak didukung di
  // * batch, logo/image pakai URL string. createProject dipanggil via this (bukan proxy) jadi
  // * @CacheEvict-nya gak jalan per item, cukup evict sekali di method ini.
  @Transactional
  @CacheEvict(cacheNames = CACHE_NAME, allEntries = true)
  public List<ProjectResponse> createProjectBatch(List<ProjectRequest> requests) {
    // * Slug diturunkan dari nama 'en' dan UNIQUE di DB, jadi tolak duplikat dalam 1 batch di awal
    // * dengan pesan yang jelas, bukan nunggu constraint violation di flush.
    Set<String> seenSlugs = new java.util.HashSet<>();
    for (int i = 0; i < requests.size(); i++) {
      String slug = generateSlug(requests.get(i));
      if (!seenSlugs.add(slug)) {
        throw new IllegalArgumentException(
            "Duplicate project name (slug '%s') in batch at index %d".formatted(slug, i));
      }
    }

    List<ProjectResponse> responses = new ArrayList<>();
    for (ProjectRequest request : requests) {
      responses.add(createProject(request, null, null));
    }
    return responses;
  }

  // * @Transactional wajib: mapper resolve translations (LAZY @OneToMany) di toResponse(),
  // * butuh session Hibernate masih terbuka; open-in-view=false jadi gak otomatis
  @Transactional(readOnly = true)
  @Cacheable(
      cacheNames = CACHE_NAME,
      key =
          "'list:v5:' + T(org.springframework.context.i18n.LocaleContextHolder).getLocale() + ':' + #search"
              + " + ':' + #status + ':' + #cursor + ':' + #page + ':' + #size + ':' + #sortBy"
              + " + ':' + #sortDir + ':' + #filter")
  public Object findAllProjects(
      String search,
      String status,
      Long cursor,
      int page,
      int size,
      String sortBy,
      String sortDir,
      ProjectFilter filter) {
    QueryFilters.validatePaging(page, size);
    QuerySorting.Plan sorting = QuerySorting.plan(ResourceSort.PROJECT, cursor, sortBy, sortDir);
    List<ProjectStatus> statuses = QueryFilters.enums(status, ProjectStatus.class, "status");
    List<String> projectTypes =
        QueryFilters.enums(filter.getProjectTypes(), Project.ProjectType.class, "projectTypes")
            .stream()
            .map(Enum::name)
            .toList();
    List<String> linkTypes =
        QueryFilters.enums(filter.getLinkTypes(), Project.LinkType.class, "linkTypes").stream()
            .map(Enum::name)
            .toList();
    List<String> techStack = QueryFilters.values(filter.getTechStack());
    Specification<Project> spec =
        (root, query, cb) -> {
          // * 1. Siapkan Filter (Where Clause Dinamis)
          List<Predicate> predicates = new ArrayList<>();

          // * Pencarian translation hanya pada bahasa request, tanpa fallback.
          if (search != null && !search.isBlank()) {
            Join<Project, ProjectTranslation> t = QueryFilters.currentTranslation(root, cb);
            predicates.add(
                cb.like(
                    cb.lower(t.get("name")),
                    "%" + search.toLowerCase(java.util.Locale.ROOT) + "%"));
          }

          // * Kalau mau filter berdasarkan status (active/development)
          if (!statuses.isEmpty()) {
            predicates.add(root.get("status").in(statuses));
          }
          if (QueryFilters.hasText(filter.getSlug())) {
            predicates.add(cb.equal(root.get("slug"), filter.getSlug()));
          }
          if (!projectTypes.isEmpty()) {
            predicates.add(QueryFilters.jsonContainsAny(root, cb, "projectTypes", projectTypes));
          }
          if (!linkTypes.isEmpty()) {
            predicates.add(QueryFilters.jsonContainsAny(root, cb, "projectLinks", linkTypes));
          }
          if (!techStack.isEmpty()) {
            predicates.add(QueryFilters.jsonContainsAny(root, cb, "techStack", techStack));
          }
          if (filter.getPinned() != null) {
            predicates.add(cb.equal(root.get("pinned"), filter.getPinned()));
          }

          // * Kalau pakai Cursor Pagination (Cari ID yang lebih kecil dari cursor)
          if (cursor != null) {
            predicates.add(cb.lessThan(root.get("id"), cursor));
          }
          return cb.and(predicates.toArray(Predicate[]::new));
        };

    spec = spec.and(QueryFilters.common(filter)).and(sorting.specification());

    // * 3. Eksekusi Pencarian!
    if (cursor != null) {
      // * LOGIKA CURSOR: Ambil 'size + 1' untuk mengecek apakah masih ada sisa data untuk next page
      Pageable limitOnly = PageRequest.of(0, size + 1);
      Page<Project> result = projectRepository.findAll(spec, limitOnly);
      return result.getContent().stream().map(projectMapper::toResponse).toList();
    } else {
      // * LOGIKA OFFSET (Default): Butuh info total halaman dan total data
      // * Kurangi 1 biar gak minus page nya
      int actualPage = page > 0 ? page - 1 : 0;
      Pageable pageable = PageRequest.of(actualPage, size);
      Page<Project> result = projectRepository.findAll(spec, pageable);
      return result.map(projectMapper::toResponse);
    }
  }

  @Transactional(readOnly = true)
  @Cacheable(
      cacheNames = CACHE_NAME,
      key =
          "'v2:' + T(org.springframework.context.i18n.LocaleContextHolder).getLocale() + ':' + #id")
  public ProjectResponse findProjectById(Long id) {
    Project project =
        projectRepository
            .findById(id)
            .orElseThrow(
                () -> new NoSuchElementException("Project with ID: %d not found".formatted(id)));

    return projectMapper.toResponse(project);
  }

  @Transactional
  @CacheEvict(cacheNames = CACHE_NAME, allEntries = true)
  public ProjectResponse updateProject(
      Long id,
      ProjectRequest projectRequest,
      MultipartFile logoFile,
      List<MultipartFile> projectImageFiles) {
    try {
      Project project =
          projectRepository
              .findById(id)
              .orElseThrow(
                  () -> new NoSuchElementException("Project with ID: %d not found".formatted(id)));

      // * Update data entity lama pakai data request baru
      projectMapper.updateEntityFromRequest(projectRequest, project);

      // * PENTING: gak boleh project.setTranslations(newList) - collection ini managed +
      // * orphanRemoval=true, replace reference-nya bikin HibernateException. Reconcile in-place
      // * (update locale yang sama, bukan delete+insert) biar gak tabrakan UNIQUE constraint.
      reconcileTranslations(project, projectRequest.translations());
      applyPinned(project, projectRequest.pinned());

      boolean hasStringUrl =
          projectRequest.logoUrl() != null && !projectRequest.logoUrl().isBlank();
      boolean hasFile = logoFile != null && !logoFile.isEmpty();

      if (hasStringUrl && hasFile) {
        throw new IllegalArgumentException(
            "Cannot accept both 'logoUrl' string and 'logoFile'. Choose one.");
      }

      if (hasFile) {
        // Hapus file lama di Cloudinary jika ada
        if (project.getLogoUrl() != null) {
          String oldPublicId = fileUploadService.extractCloudinaryPublicId(project.getLogoUrl());
          if (oldPublicId != null) {
            try {
              fileUploadService.deleteFile(oldPublicId);
            } catch (Exception ignored) {
            }
          }
        }
        String uploadedUrl = fileUploadService.uploadFile(logoFile, "portfolio/projects/logo");
        project.setLogoUrl(uploadedUrl);
      } else if (hasStringUrl) {
        project.setLogoUrl(projectRequest.logoUrl());
      }

      if (projectRequest.deletedImageUrls() != null
          && !projectRequest.deletedImageUrls().isEmpty()) {
        // Hapus fisik di Cloudinary
        fileUploadService.deleteFilesByUrls(projectRequest.deletedImageUrls());
        // Hapus string URL dari List Entity Database
        if (project.getImageUrls() != null) {
          project.getImageUrls().removeAll(projectRequest.deletedImageUrls());
        }
      }

      if (projectImageFiles != null && !projectImageFiles.isEmpty()) {
        List<String> newUrls =
            fileUploadService.uploadFiles(projectImageFiles, "portfolio/projects/image");

        // Jaga-jaga jika array di DB masih null
        if (project.getImageUrls() == null) {
          project.setImageUrls(new ArrayList<>());
        }
        // Gabungkan array baru dengan array yang tersisa
        project.getImageUrls().addAll(newUrls);
      }

      Project updatedProject = projectRepository.save(project);
      return projectMapper.toResponse(updatedProject);
    } catch (IOException e) {
      throw new RuntimeException("Error during update mutation: " + e.getMessage(), e);
    }
  }

  @Transactional
  @CacheEvict(cacheNames = CACHE_NAME, allEntries = true)
  public ProjectResponse pinProject(Long id) {
    return setPinned(id, true);
  }

  @Transactional
  @CacheEvict(cacheNames = CACHE_NAME, allEntries = true)
  public ProjectResponse unpinProject(Long id) {
    return setPinned(id, false);
  }

  private ProjectResponse setPinned(Long id, boolean pinned) {
    Project project =
        projectRepository
            .findById(id)
            .orElseThrow(
                () -> new NoSuchElementException("Project with ID: %d not found".formatted(id)));
    applyPinned(project, pinned);
    return projectMapper.toResponse(projectRepository.save(project));
  }

  @Transactional
  @CacheEvict(cacheNames = CACHE_NAME, allEntries = true)
  public void deleteProject(Long id) {
    Project project =
        projectRepository
            .findById(id)
            .orElseThrow(
                () -> new NoSuchElementException("Blog with ID: %d not found".formatted(id)));

    if (!projectRepository.existsById(id)) {
      throw new NoSuchElementException("Project with ID: %d not found".formatted(id));
    }

    if (project.getLogoUrl() != null) {
      String logoPublicId = fileUploadService.extractCloudinaryPublicId(project.getLogoUrl());
      if (logoPublicId != null) {
        try {
          fileUploadService.deleteFile(logoPublicId);
        } catch (Exception ignored) {
        }
      }
    }

    if (project.getImageUrls() != null && !project.getImageUrls().isEmpty()) {
      fileUploadService.deleteFilesByUrls(project.getImageUrls());
    }

    projectRepository.deleteById(id);
  }

  @Transactional
  @CacheEvict(cacheNames = CACHE_NAME, allEntries = true)
  public void deleteProjectBatch(List<Long> ids) {
    // * Ambil semua entity sekaligus dalam 1 query, bukan findById satu-satu
    List<Project> projects = projectRepository.findAllById(ids);

    if (projects.size() != ids.size()) {
      List<Long> foundIds = projects.stream().map(Project::getId).toList();
      List<Long> missingIds = ids.stream().filter(id -> !foundIds.contains(id)).toList();
      throw new NoSuchElementException("Project(s) with ID: %s not found".formatted(missingIds));
    }

    for (Project project : projects) {
      if (project.getLogoUrl() != null) {
        String logoPublicId = fileUploadService.extractCloudinaryPublicId(project.getLogoUrl());
        if (logoPublicId != null) {
          try {
            fileUploadService.deleteFile(logoPublicId);
          } catch (Exception ignored) {
          }
        }
      }

      if (project.getImageUrls() != null && !project.getImageUrls().isEmpty()) {
        fileUploadService.deleteFilesByUrls(project.getImageUrls());
      }
    }

    // * deleteAll (bukan deleteAllInBatch) supaya cascade/orphanRemoval JPA tetap jalan
    projectRepository.deleteAll(projects);
  }
}
