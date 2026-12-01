package com.api.rizz.portfolio_api.controller;

import com.api.rizz.portfolio_api.dto.request.ProfileRequest;
import com.api.rizz.portfolio_api.dto.response.ProfileResponse;
import com.api.rizz.portfolio_api.dto.response.SuccessResponse;
import com.api.rizz.portfolio_api.service.ProfileService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Profil publik pemilik portfolio. Tidak ada create/delete: barisnya dibuat migration. */
@RestController
@RequestMapping("/profile")
@RequiredArgsConstructor
public class ProfileController {
  final ProfileService profileService;

  @GetMapping("")
  public ResponseEntity<SuccessResponse<ProfileResponse>> getProfile() {
    return ResponseEntity.ok(
        new SuccessResponse<>("Profile retrieved", profileService.getProfile()));
  }

  @PreAuthorize("isAuthenticated()")
  @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<SuccessResponse<ProfileResponse>> updateProfileJson(
      @Valid @RequestBody ProfileRequest request) {
    return ResponseEntity.ok(
        new SuccessResponse<>(
            "Profile updated", profileService.updateProfile(request, null, null, null)));
  }

  @PreAuthorize("isAuthenticated()")
  @PutMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<SuccessResponse<ProfileResponse>> updateProfileMultipart(
      @Valid @RequestPart("data") ProfileRequest request,
      @RequestPart(value = "avatarFile", required = false) MultipartFile avatarFile,
      @RequestPart(value = "cvFile", required = false) MultipartFile cvFile,
      @RequestPart(value = "galleryFiles", required = false) List<MultipartFile> galleryFiles) {
    return ResponseEntity.ok(
        new SuccessResponse<>(
            "Profile updated",
            profileService.updateProfile(request, avatarFile, cvFile, galleryFiles)));
  }
}
