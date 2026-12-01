package com.api.rizz.portfolio_api.dto.request;

import com.api.rizz.portfolio_api.entity.LanguageCode;
import com.api.rizz.portfolio_api.entity.Profile.SocialPlatform;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.hibernate.validator.constraints.URL;

/**
 * PUT /profile menggantikan seluruh isi profile. avatarUrl, cvUrl, dan galleryImages adalah nilai
 * akhir yang diinginkan (null = dikosongkan); file Cloudinary yang tidak dipakai lagi dihapus
 * server. File dari multipart menggantikan avatar/CV, dan ditambahkan di akhir gallery.
 */
public record ProfileRequest(
    @NotBlank(message = "Display name must be provided") @Size(max = 255) String displayName,
    @Email(message = "Email must be valid") @Size(max = 255) String email,
    @URL(message = "Avatar URL must be a valid URL") @Size(max = 512) String avatarUrl,
    @URL(message = "CV URL must be a valid URL") @Size(max = 512) String cvUrl,
    List<@URL(message = "Gallery image must be a valid URL") String> galleryImages,
    List<@Valid SocialLinkRequest> socialLinks,
    @NotEmpty(message = "At least the default locale (en) translation must be provided")
        List<@Valid ProfileTranslationRequest> translations) {

  public record SocialLinkRequest(
      @NotNull(message = "Social platform must be provided") SocialPlatform platform,
      @NotBlank(message = "Social URL must be provided") @Size(max = 512) String url,
      @Size(max = 100) String label,
      Integer order) {}

  @AssertTrue(message = "Default locale (en) translation must be provided")
  public boolean isDefaultLocalePresent() {
    return translations == null
        || translations.stream().anyMatch(t -> t != null && t.locale() == LanguageCode.en);
  }

  @AssertTrue(message = "Each locale can only appear once in translations") public boolean isLocaleUnique() {
    if (translations == null) return true;
    long distinctCount =
        translations.stream()
            .filter(t -> t != null && t.locale() != null)
            .map(ProfileTranslationRequest::locale)
            .distinct()
            .count();
    return distinctCount == translations.size();
  }
}
