package com.api.rizz.portfolio_api.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

/**
 * Profile
 *
 * <p>Profil publik pemilik portfolio (hero, about, contact, socials, footer). Hanya ada satu baris
 * (id = {@link #SINGLETON_ID}), dibuat oleh migration V15 dan cuma di-update. Sengaja terpisah dari
 * {@link User} yang menyimpan akun login.
 */
@Entity
@Table(name = "profiles")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Profile {

  public static final long SINGLETON_ID = 1L;

  public enum SocialPlatform {
    GITHUB,
    LINKEDIN,
    WHATSAPP,
    INSTAGRAM,
    X,
    EMAIL,
    WEBSITE,
    OTHER
  }

  public record SocialLink(SocialPlatform platform, String url, String label, Integer order) {}

  @Id private Long id;

  @OneToMany(
      mappedBy = "profile",
      cascade = CascadeType.ALL,
      orphanRemoval = true,
      fetch = FetchType.LAZY)
  private List<ProfileTranslation> translations;

  @Column(name = "display_name", nullable = false)
  private String displayName;

  private String email;

  @Column(name = "avatar_url")
  private String avatarUrl;

  @Column(name = "cv_url")
  private String cvUrl;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "gallery_images", columnDefinition = "jsonb")
  private List<String> galleryImages;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "social_links", columnDefinition = "jsonb")
  private List<SocialLink> socialLinks;

  @CreationTimestamp
  @Column(name = "created_at", updatable = false, nullable = false)
  private OffsetDateTime createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private OffsetDateTime updatedAt;
}
