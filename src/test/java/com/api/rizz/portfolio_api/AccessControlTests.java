package com.api.rizz.portfolio_api;

import static org.junit.jupiter.api.Assertions.*;

import com.api.rizz.portfolio_api.entity.LanguageCode;
import com.api.rizz.portfolio_api.entity.User;
import com.api.rizz.portfolio_api.entity.UserTranslation;
import com.api.rizz.portfolio_api.repository.UserRepository;
import com.api.rizz.portfolio_api.service.JwtService;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
@ActiveProfiles("test")
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "spring.cache.type=none",
      "app.rate-limit.capacity=10000",
      "app.jwt.secret=dGVzdC1vbmx5LXNpZ25pbmcta2V5LW5vdC11c2VkLWFueXdoZXJlLWVsc2U="
    })
class AccessControlTests {

  private static final String PASSWORD = "initial-password";
  private static final long ADMIN_ID = 1;
  private static final long USER_ID = 2;

  @Container
  static final PostgreSQLContainer postgres =
      new PostgreSQLContainer("postgres:18-alpine")
          .withDatabaseName("portfolio_test")
          .withUsername("portfolio_test")
          .withPassword("portfolio_test_password");

  @LocalServerPort private int port;
  @Autowired private UserRepository userRepository;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JwtService jwtService;

  @Autowired
  @Qualifier("requestMappingHandlerMapping") private RequestMappingHandlerMapping handlerMapping;

  private String adminToken;
  private String userToken;

  @DynamicPropertySource
  static void configureDatabase(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", postgres::getJdbcUrl);
    registry.add("spring.datasource.username", postgres::getUsername);
    registry.add("spring.datasource.password", postgres::getPassword);
  }

  @BeforeEach
  void setUp() {
    userRepository.deleteAll();
    adminToken = jwtService.generateToken(saveUser(ADMIN_ID, "admin", User.Role.ADMIN));
    userToken = jwtService.generateToken(saveUser(USER_ID, "user", User.Role.USER));
  }

  @Test
  void everyWriteEndpointRequiresAdmin() {
    int checked = 0;
    for (var entry : handlerMapping.getHandlerMethods().entrySet()) {
      Set<RequestMethod> methods = entry.getKey().getMethodsCondition().getMethods();
      Set<String> paths = entry.getKey().getPatternValues();
      if (!entry.getValue().getBeanType().getPackageName().endsWith(".controller")
          || methods.contains(RequestMethod.GET)
          || paths.stream().anyMatch(p -> p.startsWith("/auth/") || p.equals("/users/me"))) {
        continue;
      }
      PreAuthorize rule = entry.getValue().getMethodAnnotation(PreAuthorize.class);
      assertNotNull(rule, () -> "No access rule on " + entry.getKey());
      assertEquals("hasRole('ADMIN')", rule.value(), () -> "Wrong rule on " + entry.getKey());
      checked++;
    }
    assertTrue(checked > 30, "Only " + checked + " write endpoints found");
  }

  @ParameterizedTest
  @CsvSource({
    "GET,/users",
    "GET,/users/1",
    "DELETE,/users/1",
    "DELETE,/projects/1",
    "PATCH,/projects/1/pin"
  })
  void restrictedEndpointsRejectVisitorsAndRegularUsers(String method, String path)
      throws Exception {
    assertEquals(401, send(method, path, null, null).statusCode());
    assertEquals(403, send(method, path, userToken, null).statusCode());
    assertTrue(userRepository.existsById(ADMIN_ID));
  }

  @Test
  void publicContentStaysReadable() throws Exception {
    assertEquals(200, send("GET", "/projects", null, null).statusCode());
    assertEquals(200, send("GET", "/profile", null, null).statusCode());
  }

  @Test
  void registrationIsClosed() throws Exception {
    String body =
        """
        {"nickname":"new","email":"new@example.com",
         "password":"some-password","confirmPassword":"some-password"}
        """;
    assertFalse(send("POST", "/auth/register", null, body).statusCode() < 400);
    assertTrue(userRepository.findByEmail("new@example.com").isEmpty());
  }

  @Test
  void responsesNeverContainThePassword() throws Exception {
    var login =
        send(
            "POST",
            "/auth/login",
            null,
            "{\"email\":\"admin@example.com\",\"password\":\"" + PASSWORD + "\"}");
    for (var response :
        List.of(
            login,
            send("GET", "/users", adminToken, null),
            send("GET", "/users/2", adminToken, null),
            send("GET", "/users/me", userToken, null))) {
      assertEquals(200, response.statusCode());
      assertFalse(response.body().contains("\"password\""));
      assertFalse(response.body().contains("$2a$"));
    }
  }

  @Test
  void createdUserPasswordIsHashed() throws Exception {
    var response = send("POST", "/users", adminToken, userBody("new", "new-user-password"));

    assertEquals(201, response.statusCode());
    String stored = userRepository.findByEmail("new@example.com").orElseThrow().getPassword();
    assertTrue(passwordEncoder.matches("new-user-password", stored));
  }

  @Test
  void updateHashesNewPasswordAndKeepsTheOldOneWhenOmitted() throws Exception {
    assertEquals(200, send("PATCH", "/users/2", adminToken, userBody("user", null)).statusCode());
    assertTrue(passwordEncoder.matches(PASSWORD, storedPassword()));

    assertEquals(
        200,
        send("PATCH", "/users/me", userToken, userBody("user", "changed-password")).statusCode());
    assertTrue(passwordEncoder.matches("changed-password", storedPassword()));
  }

  @Test
  void regularUserCannotPromoteThemselves() throws Exception {
    String body = userBody("user", null).replace("\"USER\"", "\"ADMIN\"");

    assertEquals(200, send("PATCH", "/users/me", userToken, body).statusCode());
    assertEquals(User.Role.USER, userRepository.findById(USER_ID).orElseThrow().getRole());
  }

  private String storedPassword() {
    return userRepository.findById(USER_ID).orElseThrow().getPassword();
  }

  private User saveUser(long id, String name, User.Role role) {
    OffsetDateTime now = OffsetDateTime.now();
    User user =
        User.builder()
            .id(id)
            .nickname(name)
            .email(name + "@example.com")
            .password(passwordEncoder.encode(PASSWORD))
            .role(role)
            .provider(User.AuthProvider.LOCAL)
            .createdAt(now)
            .updatedAt(now)
            .build();
    user.setTranslations(
        List.of(UserTranslation.builder().user(user).locale(LanguageCode.en).build()));
    return userRepository.save(user);
  }

  private String userBody(String name, String password) {
    String passwordField = password == null ? "" : "\"password\":\"" + password + "\",";
    return """
    {"nickname":"%s","email":"%s@example.com",%s"role":"USER","provider":"LOCAL",
     "translations":[{"locale":"en"}]}
    """
        .formatted(name, name, passwordField);
  }

  private HttpResponse<String> send(String method, String path, String token, String body)
      throws Exception {
    try (var client = HttpClient.newHttpClient()) {
      var request =
          HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1" + path))
              .timeout(Duration.ofSeconds(15))
              .header("Content-Type", "application/json")
              .method(
                  method,
                  body == null
                      ? HttpRequest.BodyPublishers.noBody()
                      : HttpRequest.BodyPublishers.ofString(body));
      if (token != null) {
        request.header("Authorization", "Bearer " + token);
      }
      return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
  }
}
