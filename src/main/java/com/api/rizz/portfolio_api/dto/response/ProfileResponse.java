package com.api.rizz.portfolio_api.dto.response;

import com.api.rizz.portfolio_api.entity.Profile.SocialPlatform;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.OffsetDateTime;
import java.util.List;

public record ProfileResponse(
    @JsonFormat(shape = JsonFormat.Shape.STRING) String id,
    String displayName,
    String email,
    String avatarUrl,
    String cvUrl,
    List<String> galleryImages,
    List<SocialLinkResponse> socialLinks,
    String resolvedLocale,
    String role,
    String heroDescription,
    String aboutTitle,
    String aboutHighlight,
    String aboutBody,
    String availability,
    String location,
    String responseTime,
    String openTo,
    String footerDescription,
    OffsetDateTime createdAt,
    OffsetDateTime updatedAt) {

  // * Bukan entity Profile.SocialLink: cache Redis hanya mengizinkan tipe dari package dto.response
  public record SocialLinkResponse(
      SocialPlatform platform, String url, String label, Integer order) {}
}
