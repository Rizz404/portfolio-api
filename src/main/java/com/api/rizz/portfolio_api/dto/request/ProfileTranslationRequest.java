package com.api.rizz.portfolio_api.dto.request;

import com.api.rizz.portfolio_api.entity.LanguageCode;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ProfileTranslationRequest(
    @NotNull(message = "Locale must be provided") LanguageCode locale,
    @Size(max = 255) String role,
    String heroDescription,
    @Size(max = 255) String aboutTitle,
    @Size(max = 255) String aboutHighlight,
    String aboutBody,
    String availability,
    @Size(max = 255) String location,
    @Size(max = 255) String responseTime,
    @Size(max = 255) String openTo,
    String footerDescription) {}
