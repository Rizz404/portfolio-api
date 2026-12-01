package com.api.rizz.portfolio_api.service;

import com.api.rizz.portfolio_api.dto.request.ProfileRequest;
import com.api.rizz.portfolio_api.dto.request.ProfileTranslationRequest;
import com.api.rizz.portfolio_api.dto.response.ProfileResponse;
import com.api.rizz.portfolio_api.entity.LanguageCode;
import com.api.rizz.portfolio_api.entity.Profile;
import com.api.rizz.portfolio_api.entity.ProfileTranslation;
import com.api.rizz.portfolio_api.mapper.ProfileMapper;
import com.api.rizz.portfolio_api.repository.ProfileRepository;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
/** ProfileService */
public class ProfileService {
  private static final String CACHE_NAME = "profile";

  private final ProfileRepository profileRepository;
  private final ProfileMapper profileMapper;
  private final FileUploadService fileUploadService;

  private Profile load() {
    return profileRepository
        .findById(Profile.SINGLETON_ID)
        .orElseThrow(() -> new NoSuchElementException("Profile not found"));
  }

  @Transactional(readOnly = true)
  @Cacheable(
      cacheNames = CACHE_NAME,
      key = "'v1:' + T(org.springframework.context.i18n.LocaleContextHolder).getLocale()")
  public ProfileResponse getProfile() {
    return profileMapper.toResponse(load());
  }

  // * PUT: semua field diganti dengan isi request. File yang di-upload menang atas URL string
  // * (frontend boleh tetap mengirim avatarUrl/cvUrl lama sambil mengganti file-nya). File
  // * Cloudinary yang tidak dipakai lagi setelah update dihapus.
  @Transactional
  @CacheEvict(cacheNames = CACHE_NAME, allEntries = true)
  public ProfileResponse updateProfile(
      ProfileRequest request,
      MultipartFile avatarFile,
      MultipartFile cvFile,
      List<MultipartFile> galleryFiles) {
    if (hasFile(cvFile) && !isPdf(cvFile)) {
      throw new IllegalArgumentException("CV file must be a PDF");
    }

    Profile profile = load();
    Set<String> previousFiles = fileUrls(profile);

    try {
      profile.setDisplayName(request.displayName());
      profile.setEmail(request.email());
      profile.setAvatarUrl(
          hasFile(avatarFile)
              ? fileUploadService.uploadFile(avatarFile, "portfolio/profile/avatar")
              : request.avatarUrl());
      profile.setCvUrl(
          hasFile(cvFile)
              ? fileUploadService.uploadRawFile(cvFile, "portfolio/profile/cv")
              : request.cvUrl());

      List<String> gallery =
          new ArrayList<>(request.galleryImages() == null ? List.of() : request.galleryImages());
      gallery.addAll(fileUploadService.uploadFiles(galleryFiles, "portfolio/profile/gallery"));
      profile.setGalleryImages(gallery);
    } catch (IOException e) {
      throw new RuntimeException("Error when communicate with cloudinary: " + e.getMessage(), e);
    }

    profile.setSocialLinks(
        request.socialLinks() == null
            ? new ArrayList<>()
            : request.socialLinks().stream()
                .map(l -> new Profile.SocialLink(l.platform(), l.url(), l.label(), l.order()))
                .collect(Collectors.toCollection(ArrayList::new)));

    reconcileTranslations(profile, request.translations());

    Profile saved = profileRepository.save(profile);

    previousFiles.removeAll(fileUrls(saved));
    fileUploadService.deleteFilesByUrls(new ArrayList<>(previousFiles));

    return profileMapper.toResponse(saved);
  }

  private static boolean hasFile(MultipartFile file) {
    return file != null && !file.isEmpty();
  }

  private static boolean isPdf(MultipartFile file) {
    String name = file.getOriginalFilename();
    return "application/pdf".equals(file.getContentType())
        || (name != null && name.toLowerCase(Locale.ROOT).endsWith(".pdf"));
  }

  private static Set<String> fileUrls(Profile profile) {
    return Stream.concat(
            Stream.of(profile.getAvatarUrl(), profile.getCvUrl()),
            profile.getGalleryImages() == null
                ? Stream.empty()
                : profile.getGalleryImages().stream())
        .filter(Objects::nonNull)
        .collect(Collectors.toCollection(java.util.HashSet::new));
  }

  // * Sama seperti resource lain: update locale yang sama in-place (bukan clear()+addAll()) biar
  // * gak tabrakan UNIQUE(profile_id, locale) saat flush.
  private void reconcileTranslations(Profile profile, List<ProfileTranslationRequest> requests) {
    if (profile.getTranslations() == null) {
      profile.setTranslations(new ArrayList<>());
    }
    List<ProfileTranslation> existing = profile.getTranslations();
    Map<LanguageCode, ProfileTranslation> byLocale = new HashMap<>();
    for (ProfileTranslation t : existing) {
      byLocale.put(t.getLocale(), t);
    }

    Set<LanguageCode> requested =
        requests.stream().map(ProfileTranslationRequest::locale).collect(Collectors.toSet());
    existing.removeIf(t -> !requested.contains(t.getLocale()));

    for (ProfileTranslationRequest r : requests) {
      ProfileTranslation t = byLocale.get(r.locale());
      if (t == null) {
        t = ProfileTranslation.builder().profile(profile).locale(r.locale()).build();
        existing.add(t);
      }
      t.setRole(r.role());
      t.setHeroDescription(r.heroDescription());
      t.setAboutTitle(r.aboutTitle());
      t.setAboutHighlight(r.aboutHighlight());
      t.setAboutBody(r.aboutBody());
      t.setAvailability(r.availability());
      t.setLocation(r.location());
      t.setResponseTime(r.responseTime());
      t.setOpenTo(r.openTo());
      t.setFooterDescription(r.footerDescription());
    }
  }
}
