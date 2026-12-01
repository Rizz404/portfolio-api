package com.api.rizz.portfolio_api.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "profile_translations")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
/** ProfileTranslation */
public class ProfileTranslation implements HasLocale {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne
  @JoinColumn(name = "profile_id", nullable = false)
  private Profile profile;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 10)
  private LanguageCode locale;

  private String role;

  @Column(name = "hero_description", columnDefinition = "TEXT")
  private String heroDescription;

  @Column(name = "about_title")
  private String aboutTitle;

  @Column(name = "about_highlight")
  private String aboutHighlight;

  // * Rich text (HTML), disanitasi di frontend saat dirender
  @Column(name = "about_body", columnDefinition = "TEXT")
  private String aboutBody;

  @Column(columnDefinition = "TEXT")
  private String availability;

  private String location;

  @Column(name = "response_time")
  private String responseTime;

  @Column(name = "open_to")
  private String openTo;

  @Column(name = "footer_description", columnDefinition = "TEXT")
  private String footerDescription;

  @CreationTimestamp
  @Column(name = "created_at", updatable = false, nullable = false)
  private OffsetDateTime createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private OffsetDateTime updatedAt;
}
