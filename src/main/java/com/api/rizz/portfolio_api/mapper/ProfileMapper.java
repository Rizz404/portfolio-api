package com.api.rizz.portfolio_api.mapper;

import com.api.rizz.portfolio_api.dto.response.ProfileResponse;
import com.api.rizz.portfolio_api.entity.LanguageCode;
import com.api.rizz.portfolio_api.entity.Profile;
import com.api.rizz.portfolio_api.entity.ProfileTranslation;
import com.api.rizz.portfolio_api.util.TranslationResolver;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.springframework.context.i18n.LocaleContextHolder;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface ProfileMapper {

  // * Field terjemahan diambil dari translation yang di-resolve sesuai Accept-Language
  default ProfileResponse toResponse(Profile entity) {
    return toResponse(
        entity,
        TranslationResolver.resolve(entity.getTranslations(), currentLocale(), LanguageCode.en));
  }

  @Mapping(target = "id", source = "entity.id")
  @Mapping(target = "createdAt", source = "entity.createdAt")
  @Mapping(target = "updatedAt", source = "entity.updatedAt")
  @Mapping(target = "resolvedLocale", source = "translation.locale")
  ProfileResponse toResponse(Profile entity, ProfileTranslation translation);

  default LanguageCode currentLocale() {
    String lang = LocaleContextHolder.getLocale().getLanguage();
    try {
      return LanguageCode.valueOf(lang);
    } catch (IllegalArgumentException e) {
      return LanguageCode.en;
    }
  }
}
