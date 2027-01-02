package com.api.rizz.portfolio_api.service;

import com.api.rizz.portfolio_api.dto.request.LoginRequest;
import com.api.rizz.portfolio_api.dto.request.RefreshTokenRequest;
import com.api.rizz.portfolio_api.dto.response.AuthResponse;
import com.api.rizz.portfolio_api.entity.User;
import com.api.rizz.portfolio_api.exception.InvalidTokenException;
import com.api.rizz.portfolio_api.mapper.UserMapper;
import com.api.rizz.portfolio_api.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor // * Otomatis buatin Dependency Injection buat variabel "final"
/** AuthService */
public class AuthService {
  private final UserRepository userRepository;
  private final UserMapper userMapper;
  private final JwtService jwtService;
  private final AuthenticationManager authenticationManager;

  @Transactional
  public AuthResponse login(LoginRequest request) {
    authenticationManager.authenticate(
        new UsernamePasswordAuthenticationToken(request.email(), request.password()));

    User user =
        userRepository
            .findByEmail(request.email())
            .orElseThrow(() -> new IllegalArgumentException("User not found"));
    String token = jwtService.generateToken(user);
    String refreshToken = jwtService.generateRefreshToken(user);

    return new AuthResponse(token, refreshToken, userMapper.toResponse(user));
  }

  // * Menukar refresh token yang masih valid jadi access token baru, tanpa user perlu login
  // * ulang pakai password. Refresh token yang dikirim balik APA ADANYA (tidak di-rotasi) -
  // * ini sengaja: karena stateless (bukan DB-backed), tidak ada cara meng-invalidate refresh
  // * token lama, jadi kalau tiap refresh menerbitkan refresh token baru dengan expiry baru,
  // * sesi bisa diperpanjang tanpa batas selama dipakai rutin. Dengan mengembalikan refresh
  // * token yang sama, umur sesi dibatasi keras sampai expiry aslinya (app.jwt.refresh-expiration
  // * sejak login) - setelah itu client wajib login ulang pakai password.
  @Transactional
  public AuthResponse refresh(RefreshTokenRequest request) {
    String refreshToken = request.refreshToken();

    // * Semua kegagalan di sini pakai InvalidTokenException (-> 401), bukan
    // * IllegalArgumentException (-> 400): dari sudut pandang client, "token bukan refresh
    // * token"/"user sudah gak ada"/"expired" itu sama-sama berarti "refresh token gak bisa
    // * dipakai, login ulang" - JwtException (token rusak/signature invalid/expired secara
    // * native) juga berakhir di 401 yang sama lewat GlobalExceptionHandler.
    if (!jwtService.isRefreshToken(refreshToken)) {
      throw new InvalidTokenException("Token is not a refresh token");
    }

    String email = jwtService.extractUsername(refreshToken);
    User user =
        userRepository
            .findByEmail(email)
            .orElseThrow(() -> new InvalidTokenException("User not found"));

    if (!jwtService.isTokenValid(refreshToken, user)) {
      throw new InvalidTokenException("Refresh token is invalid or expired");
    }

    String newToken = jwtService.generateToken(user);

    return new AuthResponse(newToken, refreshToken, userMapper.toResponse(user));
  }
}
