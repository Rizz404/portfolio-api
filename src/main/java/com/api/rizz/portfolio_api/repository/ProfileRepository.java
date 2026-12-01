package com.api.rizz.portfolio_api.repository;

import com.api.rizz.portfolio_api.entity.Profile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
/** ProfileRepository */
public interface ProfileRepository extends JpaRepository<Profile, Long> {}
