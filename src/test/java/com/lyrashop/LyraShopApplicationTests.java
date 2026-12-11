package com.lyrashop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsStringIgnoringCase;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.StreamSupport;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.MigrationState;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lyrashop.auth.controller.AuthController;
import com.lyrashop.auth.entity.RefreshSession;
import com.lyrashop.auth.entity.RefreshTokenDigest;
import com.lyrashop.auth.repository.RefreshSessionRepository;
import com.lyrashop.auth.service.AccessTokenService;
import com.lyrashop.auth.service.RefreshCookieService;
import com.lyrashop.auth.service.IssuedAuthentication;
import com.lyrashop.auth.service.RefreshTokenService;
import com.lyrashop.catalog.category.entity.Category;
import com.lyrashop.catalog.category.repository.CategoryRepository;
import com.lyrashop.catalog.product.entity.Product;
import com.lyrashop.catalog.product.repository.ProductRepository;
import com.lyrashop.catalog.variant.entity.ProductVariant;
import com.lyrashop.catalog.variant.repository.ProductVariantRepository;
import com.lyrashop.review.entity.Review;
import com.lyrashop.review.repository.ReviewRepository;
import com.lyrashop.config.SecurityConfig;
import com.lyrashop.exception.InvalidRefreshTokenException;
import com.lyrashop.security.AccessTokenClaimsValidator;
import com.lyrashop.user.entity.User;
import com.lyrashop.user.entity.UserRole;
import com.lyrashop.user.repository.UserRepository;
import com.lyrashop.order.service.OrderService;
import com.lyrashop.order.service.SepayApiTransaction;
import com.lyrashop.order.service.SepayPaymentService;
import com.lyrashop.order.service.SepayReconciliationService;
import com.lyrashop.order.service.SepayReconciliationService.Source;
import com.lyrashop.order.dto.ResolveSepayReconciliationRequest;
import com.lyrashop.order.dto.ResolveSepayReconciliationRequest.Action;
import com.lyrashop.order.entity.ShopOrder;
import com.lyrashop.order.entity.PaymentMethod;
import com.lyrashop.order.entity.DeliveryAction;
import com.lyrashop.order.repository.ShopOrderRepository;

import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;

@Testcontainers
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                "app.security.cors.allowed-origins=https://shop.example.test",
                "app.support-chat.enabled=false",
                "app.support-chat.provider=gemini",
                "app.sepay.bank-code=VCB",
                "app.sepay.account-number=1017588888",
                "app.sepay.account-name=LYRA TEST",
                "app.sepay.webhook-secret=integration-test-sepay-secret",
                "app.sepay.api-token=integration-test-not-a-real-token",
                "app.sepay.api-mode=sandbox",
                "app.sepay.api-poll-initial-delay=24h",
                "app.order.expiration-sweep-initial-delay=24h",
                "app.mail-outbox.initial-delay=24h",
                "management.health.mail.enabled=false",
                "app.order-notifications.frontend-url=https://shop.example.test",
                "app.uploads.cleanup-initial-delay=24h",
                "app.security.jwt.secret-base64="
                        + "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
        }
)
@AutoConfigureMockMvc
class LyraShopApplicationTests {
    @Autowired
    private com.lyrashop.support.SupportChatKnowledge supportChatKnowledge;

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"quần tây", "áo sơ mi"})
    @org.springframework.transaction.annotation.Transactional
    void supportSearchAcceptsVietnameseNamesWithoutComparingUnicodeAgainstAsciiSlugs(String keyword) throws Exception {
        String unique = UUID.randomUUID().toString();
        String categorySlug = "support-unicode-" + unique;
        Category category = categoryRepository.saveAndFlush(Category.create("Support Unicode " + unique, categorySlug, "", null));
        Product wanted = productRepository.saveAndFlush(Product.create(keyword + " hồi quy", "unicode-product-" + unique,
                "", new BigDecimal("100000"), category.getId()));
        productVariantRepository.saveAndFlush(ProductVariant.create(wanted.getId(), "unicode-sku-" + unique,
                "M", "Đen", new BigDecimal("650000"), 2));
        Product descriptionOnly = productRepository.saveAndFlush(Product.create("Khăn phối đồ", "unicode-decoy-" + unique,
                "Phối cùng " + keyword, new BigDecimal("700000"), category.getId()));
        productVariantRepository.saveAndFlush(ProductVariant.create(descriptionOnly.getId(), "unicode-decoy-sku-" + unique,
                "M", "Đen", new BigDecimal("700000"), 2));

        assertThat(jdbcTemplate.queryForObject("SELECT COLLATION_NAME FROM information_schema.COLUMNS "
                + "WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='products' AND COLUMN_NAME='slug'", String.class))
                .isEqualTo("ascii_bin");
        var query = objectMapper.createObjectNode().put("keyword", keyword).put("category", categorySlug).put("minPrice", 500000.01);
        var result = supportChatKnowledge.search(query);
        assertThat(result).extracting(com.lyrashop.support.SupportChatResponse.ProductCard::id).containsExactly(wanted.getId());
        assertThat(result.getFirst().variants().getFirst().price()).isEqualByComparingTo("650000");
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void supportSearchStillMatchesAsciiSlugsWhenNamesDoNotContainTheKeyword() {
        String unique = UUID.randomUUID().toString();
        String categorySlug = "support-ascii-" + unique;
        String productSlug = "quan-ascii-" + unique;
        Category category = categoryRepository.saveAndFlush(Category.create("Support ASCII " + unique, categorySlug, "", null));
        Product wanted = productRepository.saveAndFlush(Product.create("Phiên bản giới hạn", productSlug,
                "", new BigDecimal("650000"), category.getId()));
        productVariantRepository.saveAndFlush(ProductVariant.create(wanted.getId(), "ascii-sku-" + unique,
                "M", "Đen", new BigDecimal("650000"), 2));
        var query = objectMapper.createObjectNode().put("keyword", productSlug).put("category", categorySlug);
        assertThat(supportChatKnowledge.search(query)).extracting(com.lyrashop.support.SupportChatResponse.ProductCard::id)
                .containsExactly(wanted.getId());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void supportSearchFindsPantsAboveBudgetBeforePaginationAndIgnoresShirtDescriptions() throws Exception {
        String unique = UUID.randomUUID().toString();
        String slug = "support-budget-" + unique;
        Category category = categoryRepository.saveAndFlush(Category.create("Support budget " + unique, slug, "", null));
        Product pants = productRepository.saveAndFlush(Product.create("Quần tây hồi quy", "quan-tay-" + unique,
                "Quần đi làm", new BigDecimal("100000"), category.getId()));
        productVariantRepository.saveAndFlush(ProductVariant.create(pants.getId(), "pants-" + unique, "M", "Đen", new BigDecimal("650000"), 2));
        productVariantRepository.saveAndFlush(ProductVariant.create(pants.getId(), "pants-low-" + unique, "L", "Đen", new BigDecimal("450000"), 3));
        Product shirt = productRepository.saveAndFlush(Product.create("Áo sơ mi hồi quy", "ao-so-mi-" + unique,
                "Rất hợp để phối cùng quần", new BigDecimal("800000"), category.getId()));
        productVariantRepository.saveAndFlush(ProductVariant.create(shirt.getId(), "shirt-" + unique, "M", "Đen", new BigDecimal("800000"), 3));
        for (int i = 0; i < 25; i++) {
            Product cheap = productRepository.saveAndFlush(Product.create("Quần rẻ " + i, "quan-re-" + i + "-" + unique,
                    "", new BigDecimal("900000"), category.getId()));
            productVariantRepository.saveAndFlush(ProductVariant.create(cheap.getId(), "cheap-" + i + "-" + unique,
                    "M", "Đen", new BigDecimal("200000"), 2));
        }
        var result = supportChatKnowledge.search(objectMapper.readTree("{\"keyword\":\"quan\",\"category\":\"" + slug + "\",\"minPrice\":500000.01}"));
        assertThat(result).hasSize(1);
        assertThat(result.getFirst().id()).isEqualTo(pants.getId());
        assertThat(result.getFirst().variants()).hasSize(1);
        assertThat(result.getFirst().variants().getFirst().price()).isEqualByComparingTo("650000");
    }

    @Test
    void supportChatIsPublicButDisabledWithoutAServerKeyAndBoundsItsBody() throws Exception {
        mockMvc.perform(get("/api/v1/support-chat/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("available").value(false))
                .andExpect(jsonPath("provider").value("gemini"))
                .andExpect(header().string("Cache-Control", "no-store"));
        mockMvc.perform(post("/api/v1/support-chat").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Xin chào\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("code").value("AI_UNAVAILABLE"));
        mockMvc.perform(post("/api/v1/support-chat").contentType(MediaType.APPLICATION_JSON)
                        .content("x".repeat(32769)))
                .andExpect(status().isPayloadTooLarge());
    }


    private static final DockerImageName MYSQL_IMAGE = DockerImageName.parse(
            "mysql:8.0.46@sha256:7dcddc01f13bab2f15cde676d44d01f61fc9f99fe7785e86196dfc07d358ae2b"
    ).asCompatibleSubstituteFor("mysql");

    private static final String PASSWORD_HASH =
            "$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy";

    @Container
    @ServiceConnection(name = "mysql")
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(MYSQL_IMAGE)
            .withDatabaseName("lyrashop_test")
            .withUsername("lyrashop")
            .withPassword("integration-test-password")
            .withCommand(
                    "--character-set-server=utf8mb4",
                    "--collation-server=utf8mb4_0900_ai_ci",
                    "--default-time-zone=+00:00"
            );

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private Flyway flyway;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshSessionRepository refreshSessionRepository;

    @Autowired
    private RefreshTokenService refreshTokenService;

    @Autowired
    private AccessTokenService accessTokenService;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductVariantRepository productVariantRepository;

    @Autowired
    private ReviewRepository reviewRepository;

    @Autowired
    private OrderService orderService;

    @Autowired
    private SepayPaymentService sepayPaymentService;

    @Autowired
    private SepayReconciliationService sepayReconciliationService;

    @Autowired
    private ShopOrderRepository shopOrderRepository;

    @Autowired
    private com.lyrashop.dashboard.service.DashboardService dashboardService;

    @Autowired
    private com.lyrashop.order.service.OrderExpirationJob orderExpirationJob;

    @Autowired
    private com.lyrashop.messaging.service.EmailOutboxService emailOutboxService;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private org.springframework.mail.javamail.JavaMailSender orderMailSender;

    @Autowired
    private PlatformTransactionManager transactionManager;


    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Test
    void registersAnonymousCustomerWithoutChangingPasswordMaterial() throws Exception {
        String submittedEmail = " Registration." + UUID.randomUUID() + "@Example.COM ";
        String canonicalEmail = submittedEmail.strip().toLowerCase(Locale.ROOT);
        String rawPassword = "  correct horse battery staple  ";

        var result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationJson(
                                submittedEmail,
                                rawPassword,
                                "  Registration Customer  ",
                                " 0901234567 "
                        )))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.email").value(canonicalEmail))
                .andExpect(jsonPath("$.fullName").value("Registration Customer"))
                .andExpect(jsonPath("$.phone").value("0901234567"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(cookie().doesNotExist("JSESSIONID"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                .andReturn();

        User storedUser = userRepository.findByEmail(canonicalEmail).orElseThrow();
        assertThat(storedUser.getRole()).isEqualTo(UserRole.CUSTOMER);
        assertThat(storedUser.isActive()).isTrue();
        assertThat(storedUser.getPasswordHash()).isNotEqualTo(rawPassword);
        assertThat(storedUser.getPasswordHash()).startsWith("{bcrypt}$2b$12$");
        assertThat(passwordEncoder.matches(rawPassword, storedUser.getPasswordHash())).isTrue();
        assertThat(passwordEncoder.matches(rawPassword.strip(), storedUser.getPasswordHash())).isFalse();
        assertThat(result.getResponse().getContentAsString())
                .doesNotContain(rawPassword, storedUser.getPasswordHash(), "passwordHash");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM refresh_sessions WHERE user_id = ?",
                Integer.class,
                uuidBytes(storedUser.getId())
        )).isZero();
    }

    @Test
    void returnsSafeFieldErrorsForInvalidRegistration() throws Exception {
        String rejectedPassword = "short";

        var result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationJson(
                                "not-an-email",
                                rejectedPassword,
                                " ",
                                "1".repeat(21)
                        )))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists())
                .andExpect(jsonPath("$.fieldErrors.fullName").exists())
                .andExpect(jsonPath("$.fieldErrors.phone").exists())
                .andReturn();

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain(rejectedPassword, "not-an-email", "1".repeat(21));
    }

    @Test
    void enforcesBcryptUtf8BoundaryBeforePersistence() throws Exception {
        String acceptedEmail = "utf8-accepted-" + UUID.randomUUID() + "@example.com";
        String threeByteCharacter = String.valueOf((char) 0x20ac);
        String acceptedPassword = threeByteCharacter.repeat(24);
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationJson(
                                acceptedEmail,
                                acceptedPassword,
                                "UTF-8 Accepted",
                                null
                        )))
                .andExpect(status().isCreated());

        User acceptedUser = userRepository.findByEmail(acceptedEmail).orElseThrow();
        assertThat(passwordEncoder.matches(acceptedPassword, acceptedUser.getPasswordHash())).isTrue();

        String rejectedEmail = "utf8-rejected-" + UUID.randomUUID() + "@example.com";
        String rejectedPassword = threeByteCharacter.repeat(25);
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationJson(
                                rejectedEmail,
                                rejectedPassword,
                                "UTF-8 Rejected",
                                null
                        )))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.password").exists());

        assertThat(userRepository.findByEmail(rejectedEmail)).isEmpty();
    }

    @Test
    void rejectsPrivilegeFieldsOutsideTheRegistrationContract() throws Exception {
        String email = "mass-assignment-" + UUID.randomUUID() + "@example.com";
        Map<String, Object> request = registrationPayload(
                email,
                "valid password for customer",
                "Mass Assignment",
                null
        );
        request.put("role", "ADMIN");
        request.put("active", false);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));

        assertThat(userRepository.findByEmail(email)).isEmpty();
    }

    @Test
    void returnsConflictForCanonicalDuplicateEmailWithoutLeakingDatabaseDetails() throws Exception {
        String email = "duplicate-registration-" + UUID.randomUUID() + "@example.com";
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationJson(
                                email,
                                "first valid customer password",
                                "First Registration",
                                null
                        )))
                .andExpect(status().isCreated());

        var duplicate = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationJson(
                                " " + email.toUpperCase(Locale.ROOT) + " ",
                                "second valid customer password",
                                "Second Registration",
                                null
                        )))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"))
                .andReturn();

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE email = ?",
                Integer.class,
                email
        )).isEqualTo(1);
        assertThat(duplicate.getResponse().getContentAsString())
                .doesNotContain("uk_users_email", "Duplicate entry", "DataIntegrityViolationException");
    }

    @Test
    void allowsOnlyOneConcurrentRegistrationForCanonicalEmail() throws Exception {
        String email = "concurrent-registration-" + UUID.randomUUID() + "@example.com";
        String firstRequest = registrationJson(
                email,
                "first concurrent password",
                "Concurrent First",
                null
        );
        String secondRequest = registrationJson(
                email.toUpperCase(Locale.ROOT),
                "second concurrent password",
                "Concurrent Second",
                null
        );
        CyclicBarrier startBarrier = new CyclicBarrier(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            var firstAttempt = executor.submit(() -> registerAfterBarrier(firstRequest, startBarrier));
            var secondAttempt = executor.submit(() -> registerAfterBarrier(secondRequest, startBarrier));

            assertThat(List.of(
                    firstAttempt.get(30, TimeUnit.SECONDS),
                    secondAttempt.get(30, TimeUnit.SECONDS)
            )).containsExactlyInAnyOrder(201, 409);
        } finally {
            executor.shutdownNow();
        }

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE email = ?",
                Integer.class,
                email
        )).isEqualTo(1);
    }

    @Test
    void logsInAnActiveCustomerAndReturnsOnlyAValidatedAccessToken() throws Exception {
        String submittedEmail = " Login." + UUID.randomUUID() + "@Example.COM ";
        String canonicalEmail = submittedEmail.strip().toLowerCase(Locale.ROOT);
        String rawPassword = "  login password stays opaque  ";
        User user = userRepository.saveAndFlush(User.createCustomer(
                canonicalEmail,
                passwordEncoder.encode(rawPassword),
                "Login Customer",
                null
        ));

        var result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(submittedEmail, rawPassword)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string(HttpHeaders.PRAGMA, "no-cache"))
                .andExpect(header().string(AuthController.XSRF_HEADER_NAME, not(emptyString())))
                .andExpect(cookie().exists(RefreshCookieService.COOKIE_NAME))
                .andExpect(cookie().httpOnly(RefreshCookieService.COOKIE_NAME, true))
                .andExpect(cookie().secure(RefreshCookieService.COOKIE_NAME, true))
                .andExpect(cookie().path(
                        RefreshCookieService.COOKIE_NAME,
                        RefreshCookieService.COOKIE_PATH
                ))
                .andExpect(cookie().maxAge(RefreshCookieService.COOKIE_NAME, 604_800))
                .andExpect(cookie().exists(SecurityConfig.XSRF_COOKIE_NAME))
                .andExpect(cookie().httpOnly(SecurityConfig.XSRF_COOKIE_NAME, true))
                .andExpect(cookie().secure(SecurityConfig.XSRF_COOKIE_NAME, true))
                .andExpect(cookie().doesNotExist("JSESSIONID"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andReturn();

        var response = objectMapper.readTree(result.getResponse().getContentAsByteArray());
        String accessToken = response.path("accessToken").asText();
        var decoded = jwtDecoder.decode(accessToken);
        assertThat(decoded.getSubject()).isEqualTo(user.getId().toString());
        assertThat(decoded.getClaimAsString(
                AccessTokenClaimsValidator.TOKEN_USE_CLAIM
        )).isEqualTo(AccessTokenClaimsValidator.ACCESS_TOKEN_USE);
        assertThat(decoded.getClaimAsStringList(
                AccessTokenClaimsValidator.ROLES_CLAIM
        )).containsExactly(UserRole.CUSTOMER.name());
        assertThat(decoded.getClaims()).doesNotContainKeys(
                "email",
                "fullName",
                "phone",
                "password",
                "passwordHash"
        );
        assertThat(result.getResponse().getContentAsString())
                .doesNotContain(
                        rawPassword,
                        user.getPasswordHash(),
                        canonicalEmail,
                        result.getResponse()
                                .getCookie(RefreshCookieService.COOKIE_NAME)
                                .getValue()
                );
        assertThat(result.getResponse()
                .getCookie(RefreshCookieService.COOKIE_NAME)
                .getAttribute("SameSite")).isEqualTo("Strict");
        assertThat(result.getResponse()
                .getCookie(SecurityConfig.XSRF_COOKIE_NAME)
                .getAttribute("SameSite")).isEqualTo("Strict");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM refresh_sessions WHERE user_id = ?",
                Integer.class,
                uuidBytes(user.getId())
        )).isOne();
        String rawRefreshToken = result.getResponse()
                .getCookie(RefreshCookieService.COOKIE_NAME)
                .getValue();
        assertThat(refreshSessionRepository.findByTokenDigest(
                RefreshTokenDigest.fromRawToken(rawRefreshToken)
        )).isPresent();
    }

    @Test
    void protectsRefreshWithCsrfRotatesTokensAndRevokesTheFamilyOnReplay() throws Exception {
        String email = "refresh-flow-" + UUID.randomUUID() + "@example.com";
        String password = "refresh flow password";
        User user = userRepository.saveAndFlush(User.createCustomer(
                email,
                passwordEncoder.encode(password),
                "Refresh Customer",
                null
        ));

        var login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(email, password)))
                .andExpect(status().isOk())
                .andReturn();
        Cookie originalRefresh = login.getResponse().getCookie(RefreshCookieService.COOKIE_NAME);
        Cookie csrfCookie = login.getResponse().getCookie(SecurityConfig.XSRF_COOKIE_NAME);
        String csrfToken = login.getResponse().getHeader(AuthController.XSRF_HEADER_NAME);
        assertThat(originalRefresh).isNotNull();
        assertThat(csrfCookie).isNotNull();
        assertThat(csrfToken).isNotBlank();

        mockMvc.perform(get("/api/v1/auth/csrf").cookie(csrfCookie))
                .andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string(AuthController.XSRF_HEADER_NAME, csrfToken));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(originalRefresh, csrfCookie))
                .andExpect(status().isForbidden())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.code").value("CSRF_REQUIRED"));

        RefreshSession originalSession = refreshSessionRepository.findByTokenDigest(
                RefreshTokenDigest.fromRawToken(originalRefresh.getValue())
        ).orElseThrow();
        assertThat(originalSession.getConsumedAt()).isNull();

        var refresh = mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(originalRefresh, csrfCookie)
                        .header(AuthController.XSRF_HEADER_NAME, csrfToken))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string(AuthController.XSRF_HEADER_NAME, csrfToken))
                .andExpect(cookie().exists(RefreshCookieService.COOKIE_NAME))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andReturn();
        Cookie rotatedRefresh = refresh.getResponse().getCookie(RefreshCookieService.COOKIE_NAME);
        assertThat(rotatedRefresh.getValue()).isNotEqualTo(originalRefresh.getValue());

        entityManager.clear();
        RefreshSession consumedSession = refreshSessionRepository.findByTokenDigest(
                RefreshTokenDigest.fromRawToken(originalRefresh.getValue())
        ).orElseThrow();
        RefreshSession successor = refreshSessionRepository.findByTokenDigest(
                RefreshTokenDigest.fromRawToken(rotatedRefresh.getValue())
        ).orElseThrow();
        assertThat(consumedSession.getConsumedAt()).isNotNull();
        assertThat(successor.getFamilyId()).isEqualTo(consumedSession.getFamilyId());
        assertThat(successor.getExpiresAt()).isEqualTo(consumedSession.getExpiresAt());
        assertThat(successor.getUser().getId()).isEqualTo(user.getId());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(originalRefresh, csrfCookie)
                        .header(AuthController.XSRF_HEADER_NAME, csrfToken))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(cookie().maxAge(RefreshCookieService.COOKIE_NAME, 0))
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(rotatedRefresh, csrfCookie)
                        .header(AuthController.XSRF_HEADER_NAME, csrfToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));

        entityManager.clear();
        assertThat(refreshSessionRepository.findByTokenDigest(
                RefreshTokenDigest.fromRawToken(rotatedRefresh.getValue())
        ).orElseThrow().getRevokedAt()).isNotNull();
    }

    @Test
    void logsOutTheAuthenticatedRefreshFamilyAndClearsAuthenticationCookies() throws Exception {
        String email = "logout-flow-" + UUID.randomUUID() + "@example.com";
        String password = "logout flow password";
        userRepository.saveAndFlush(User.createCustomer(
                email,
                passwordEncoder.encode(password),
                "Logout Customer",
                null
        ));

        var login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(email, password)))
                .andExpect(status().isOk())
                .andReturn();
        String accessToken = objectMapper.readTree(login.getResponse().getContentAsByteArray())
                .path("accessToken")
                .asText();
        Cookie refreshCookie = login.getResponse().getCookie(RefreshCookieService.COOKIE_NAME);
        Cookie csrfCookie = login.getResponse().getCookie(SecurityConfig.XSRF_COOKIE_NAME);
        String csrfToken = login.getResponse().getHeader(AuthController.XSRF_HEADER_NAME);

        mockMvc.perform(post("/api/v1/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .cookie(refreshCookie, csrfCookie)
                        .header(AuthController.XSRF_HEADER_NAME, csrfToken))
                .andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(cookie().maxAge(RefreshCookieService.COOKIE_NAME, 0))
                .andExpect(cookie().maxAge(SecurityConfig.XSRF_COOKIE_NAME, 0));

        assertThatThrownBy(() -> refreshTokenService.refresh(refreshCookie.getValue()))
                .isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void concurrentRefreshReplayRevokesTheWinningSuccessor() throws Exception {
        String email = "concurrent-refresh-" + UUID.randomUUID() + "@example.com";
        String password = "concurrent refresh password";
        userRepository.saveAndFlush(User.createCustomer(
                email,
                passwordEncoder.encode(password),
                "Concurrent Refresh Customer",
                null
        ));
        var login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(email, password)))
                .andExpect(status().isOk())
                .andReturn();
        String rawToken = login.getResponse()
                .getCookie(RefreshCookieService.COOKIE_NAME)
                .getValue();
        RefreshSession original = refreshSessionRepository.findByTokenDigest(
                RefreshTokenDigest.fromRawToken(rawToken)
        ).orElseThrow();

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CyclicBarrier barrier = new CyclicBarrier(2);
        try {
            Future<IssuedAuthentication> first =
                    executor.submit(() -> rotateAfterBarrier(rawToken, barrier));
            Future<IssuedAuthentication> second =
                    executor.submit(() -> rotateAfterBarrier(rawToken, barrier));
            List<IssuedAuthentication> results = Arrays.asList(
                    first.get(20, TimeUnit.SECONDS),
                    second.get(20, TimeUnit.SECONDS)
            );

            assertThat(results).filteredOn(result -> result != null).hasSize(1);
            IssuedAuthentication winner = results.stream()
                    .filter(result -> result != null)
                    .findFirst()
                    .orElseThrow();
            entityManager.clear();
            assertThat(refreshSessionRepository.findByTokenDigest(
                    RefreshTokenDigest.fromRawToken(winner.refreshToken().value())
            ).orElseThrow().getRevokedAt()).isNotNull();
            assertThat(jdbcTemplate.queryForObject(
                    """
                            SELECT COUNT(*)
                            FROM refresh_sessions
                            WHERE family_id = ?
                              AND consumed_at IS NULL
                              AND revoked_at IS NULL
                              AND expires_at > UTC_TIMESTAMP(6)
                            """,
                    Integer.class,
                    uuidBytes(original.getFamilyId())
            )).isZero();
        } finally {
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void returnsTheSameSafeFailureForUnknownWrongAndInactiveCredentials() throws Exception {
        String rawPassword = "generic login password";
        String activeEmail = "active-login-" + UUID.randomUUID() + "@example.com";
        String inactiveEmail = "inactive-login-" + UUID.randomUUID() + "@example.com";
        userRepository.saveAndFlush(User.createCustomer(
                activeEmail,
                passwordEncoder.encode(rawPassword),
                "Active Login",
                null
        ));
        User inactiveUser = userRepository.saveAndFlush(User.createCustomer(
                inactiveEmail,
                passwordEncoder.encode(rawPassword),
                "Inactive Login",
                null
        ));
        inactiveUser.deactivate();
        userRepository.saveAndFlush(inactiveUser);

        List<Map.Entry<String, String>> attempts = List.of(
                Map.entry("missing-" + UUID.randomUUID() + "@example.com", rawPassword),
                Map.entry(activeEmail, "wrong login password"),
                Map.entry(inactiveEmail, rawPassword)
        );
        ObjectNode expectedProblemContract = null;
        for (Map.Entry<String, String> attempt : attempts) {
            var result = mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginJson(attempt.getKey(), attempt.getValue())))
                    .andExpect(status().isUnauthorized())
                    .andExpect(content().contentTypeCompatibleWith(
                            MediaType.APPLICATION_PROBLEM_JSON
                    ))
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                    .andExpect(header().string(HttpHeaders.PRAGMA, "no-cache"))
                    .andExpect(jsonPath("$.status").value(401))
                    .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                    .andExpect(jsonPath("$.message").value("Invalid email or password"))
                    .andExpect(jsonPath("$.path").value("/api/v1/auth/login"))
                    .andExpect(jsonPath("$.fieldErrors").isMap())
                    .andExpect(jsonPath("$.accessToken").doesNotExist())
                    .andReturn();

            assertThat(result.getResponse().getContentAsString())
                    .doesNotContain(
                            attempt.getKey(),
                            attempt.getValue(),
                            inactiveUser.getPasswordHash()
                    );
            ObjectNode problem = (ObjectNode) objectMapper.readTree(
                    result.getResponse().getContentAsByteArray()
            );
            problem.remove("timestamp");
            if (expectedProblemContract == null) {
                expectedProblemContract = problem;
            } else {
                assertThat(problem).isEqualTo(expectedProblemContract);
            }
        }
    }

    @Test
    void rejectsUnsafeLoginBodiesBeforeAuthentication() throws Exception {
        Map<String, Object> unexpectedField = new LinkedHashMap<>();
        unexpectedField.put("email", "login@example.com");
        unexpectedField.put("password", "valid login password");
        unexpectedField.put("role", "ADMIN");

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(unexpectedField)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));

        String oversizedPassword = "x".repeat(8_300);
        var oversized = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("oversized-login@example.com", oversizedPassword)))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.code").value("PAYLOAD_TOO_LARGE"))
                .andExpect(jsonPath("$.path").value("/api/v1/auth/login"))
                .andReturn();

        assertThat(oversized.getResponse().getContentAsString())
                .doesNotContain(oversizedPassword, "oversized-login@example.com");
    }

    @Test
    void authenticatesValidBearerTokensWhileKeepingUnknownRoutesDenied() throws Exception {
        String email = "bearer-login-" + UUID.randomUUID() + "@example.com";
        String password = "bearer token password";
        userRepository.saveAndFlush(User.createCustomer(
                email,
                passwordEncoder.encode(password),
                "Bearer Customer",
                null
        ));
        var login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(email, password)))
                .andExpect(status().isOk())
                .andReturn();
        String accessToken = objectMapper.readTree(login.getResponse().getContentAsByteArray())
                .path("accessToken")
                .asText();

        mockMvc.perform(get("/api/v1/private"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/v1/private")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/v1/private")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isForbidden())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void keepsRegistrationPublicAndAllOtherRoutesFailClosed() throws Exception {
        mockMvc.perform(get("/api/v1/auth/register"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(header().doesNotExist(HttpHeaders.LOCATION))
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));

        mockMvc.perform(post("/api/v1/private")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(post("/api/v1/private")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void appliesExactOriginCorsAllowlist() throws Exception {
        mockMvc.perform(options("/api/v1/auth/register")
                        .header(HttpHeaders.ORIGIN, "https://shop.example.test")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, HttpMethod.POST.name())
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, HttpHeaders.CONTENT_TYPE))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                        "https://shop.example.test"
                ))
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS,
                        containsStringIgnoringCase(HttpHeaders.CONTENT_TYPE)
                ))
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS,
                        "true"
                ));

        mockMvc.perform(options("/api/v1/auth/refresh")
                        .header(HttpHeaders.ORIGIN, "https://shop.example.test")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, HttpMethod.POST.name())
                        .header(
                                HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS,
                                AuthController.XSRF_HEADER_NAME
                        ))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                        "https://shop.example.test"
                ))
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS,
                        containsStringIgnoringCase(AuthController.XSRF_HEADER_NAME)
                ))
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS,
                        "true"
                ));

        mockMvc.perform(options("/api/v1/auth/register")
                        .header(HttpHeaders.ORIGIN, "https://attacker.example.test")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, HttpMethod.POST.name()))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    void returnsSafeErrorsForMalformedAndUnsupportedBodies() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("not-json"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    @Test
    void rejectsOversizedRegistrationBeforeJsonParsingAndPersistence() throws Exception {
        String email = "oversized-registration-" + UUID.randomUUID() + "@example.com";
        String rejectedPassword = "x".repeat(8_300);

        var result = mockMvc.perform(post("/api/v1/auth/register")
                        .header(HttpHeaders.ORIGIN, "https://shop.example.test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationJson(
                                email,
                                rejectedPassword,
                                "Oversized Registration",
                                null
                        )))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                        "https://shop.example.test"
                ))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.code").value("PAYLOAD_TOO_LARGE"))
                .andExpect(jsonPath("$.path").value("/api/v1/auth/register"))
                .andReturn();

        assertThat(userRepository.findByEmail(email)).isEmpty();
        assertThat(result.getResponse().getContentAsString())
                .doesNotContain(email, rejectedPassword);
    }

    @Test
    void exposesOnlyActiveCategoriesToAnonymousClients() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category active = categoryRepository.saveAndFlush(Category.create(
                "Active Category " + suffix,
                "active-" + suffix,
                "Visible category",
                null
        ));
        Category inactive = categoryRepository.saveAndFlush(Category.create(
                "Inactive Category " + suffix,
                "inactive-" + suffix,
                "Hidden category",
                null
        ));
        inactive.deactivate();
        categoryRepository.saveAndFlush(inactive);

        var list = mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn();
        assertThat(list.getResponse().getContentAsString())
                .contains(active.getSlug())
                .doesNotContain(inactive.getSlug());

        mockMvc.perform(get("/api/v1/categories/{id}", active.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(active.getId()))
                .andExpect(jsonPath("$.name").value(active.getName()))
                .andExpect(jsonPath("$.slug").value(active.getSlug()))
                .andExpect(jsonPath("$.description").value("Visible category"))
                .andExpect(jsonPath("$.active").doesNotExist());

        mockMvc.perform(get("/api/v1/categories/{id}", inactive.getId()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CATEGORY_NOT_FOUND"))
                .andExpect(jsonPath("$.path").value(
                        "/api/v1/categories/" + inactive.getId()
                ));
    }

    @Test
    void enforcesCategoryAdminAuthorizationWithoutBusinessCsrf() throws Exception {
        String suffix = UUID.randomUUID().toString();
        String requestBody = categoryJson(
                "Authorized Category " + suffix,
                "authorized-" + suffix,
                "Created by an administrator",
                null
        );

        mockMvc.perform(post("/api/v1/admin/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(post("/api/v1/admin/categories")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + accessTokenForRole(UserRole.CUSTOMER)
                        )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        var created = mockMvc.perform(post("/api/v1/admin/categories")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + accessTokenForRole(UserRole.ADMIN)
                        )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Authorized Category " + suffix))
                .andExpect(jsonPath("$.slug").value("authorized-" + suffix))
                .andExpect(jsonPath("$.active").doesNotExist())
                .andReturn();

        long categoryId = objectMapper.readTree(created.getResponse().getContentAsByteArray())
                .path("id")
                .asLong();
        assertThat(categoryRepository.findByIdAndActiveTrue(categoryId)).isPresent();

        mockMvc.perform(get("/api/v1/admin/not-implemented")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + accessTokenForRole(UserRole.CUSTOMER)
                        ))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get("/api/v1/not-implemented")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + accessTokenForRole(UserRole.ADMIN)
                        ))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void validatesCategoryInputAndMapsSlugConflictsSafely() throws Exception {
        String suffix = UUID.randomUUID().toString();
        String adminToken = accessTokenForRole(UserRole.ADMIN);
        String slug = "duplicate-" + suffix;

        mockMvc.perform(post("/api/v1/admin/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(categoryJson(
                                "First Category",
                                slug,
                                null,
                                null
                        )))
                .andExpect(status().isCreated());

        var duplicate = mockMvc.perform(post("/api/v1/admin/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(categoryJson(
                                "Duplicate Category",
                                slug.toUpperCase(Locale.ROOT),
                                null,
                                null
                        )))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CATEGORY_SLUG_ALREADY_EXISTS"))
                .andReturn();
        assertThat(duplicate.getResponse().getContentAsString())
                .doesNotContain("uk_categories_slug", "Duplicate entry");

        mockMvc.perform(post("/api/v1/admin/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Unknown Field",
                                  "slug": "unknown-field",
                                  "role": "ADMIN"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));

        mockMvc.perform(post("/api/v1/admin/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(categoryJson(
                                "Missing Parent",
                                "missing-parent-" + suffix,
                                null,
                                Long.MAX_VALUE
                        )))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CATEGORY_NOT_FOUND"));
    }

    @Test
    void updatesCategoryForAdminsWithoutReactivating() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category parent = categoryRepository.saveAndFlush(Category.create(
                "Parent Category " + suffix, "parent-category-" + suffix, null, null
        ));
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Original Category " + suffix, "original-category-" + suffix, "Before", null
        ));
        String path = "/api/v1/admin/categories/" + category.getId();
        String body = categoryJson(
                "Renamed Category " + suffix,
                "renamed-category-" + suffix,
                "After",
                parent.getId()
        );
        String adminToken = accessTokenForRole(UserRole.ADMIN);

        mockMvc.perform(put(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.CUSTOMER))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(put(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace("}", ",\"sku\":\"MASS-ASSIGN\"}")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Renamed Category " + suffix))
                .andExpect(jsonPath("$.slug").value("renamed-category-" + suffix))
                .andExpect(jsonPath("$.parentId").value(parent.getId()))
                .andExpect(jsonPath("$.active").doesNotExist());

        category.deactivate();
        categoryRepository.saveAndFlush(category);
        mockMvc.perform(put(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(categoryJson(
                                "Still Inactive " + suffix,
                                "still-inactive-" + suffix,
                                null,
                                null
                        )))
                .andExpect(status().isOk());
        entityManager.clear();
        assertThat(categoryRepository.findById(category.getId()).orElseThrow().isActive()).isFalse();
        mockMvc.perform(get("/api/v1/categories/{id}", category.getId()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CATEGORY_NOT_FOUND"));
        mockMvc.perform(put("/api/v1/admin/categories/{id}", category.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(categoryJson("Self Parent", "self-parent-" + suffix, null, category.getId())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CATEGORY_NOT_FOUND"));
    }

    @Test
    void deactivatesCategoriesForAdminsAndHidesThemIdempotently() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Hide Category " + suffix, "hide-category-" + suffix, null, null
        ));
        String path = "/api/v1/admin/categories/" + category.getId() + "/deactivate";
        String adminToken = accessTokenForRole(UserRole.ADMIN);

        mockMvc.perform(patch(path))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.CUSTOMER)))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent())
                .andExpect(content().string(emptyString()));
        entityManager.clear();
        assertThat(categoryRepository.findById(category.getId()).orElseThrow().isActive()).isFalse();
        mockMvc.perform(get("/api/v1/categories/{id}", category.getId()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CATEGORY_NOT_FOUND"));
        mockMvc.perform(patch(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(patch("/api/v1/admin/categories/not-a-number/deactivate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CATEGORY_NOT_FOUND"));
        mockMvc.perform(patch("/api/v1/admin/categories/0/deactivate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CATEGORY_NOT_FOUND"));
    }

    @Test
    void listsInactiveCategoriesForAdminsAndActivatesThem() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category hidden = categoryRepository.saveAndFlush(Category.create(
                "Hidden Admin Category " + suffix, "hidden-admin-category-" + suffix, null, null
        ));
        hidden.deactivate();
        hidden = categoryRepository.saveAndFlush(hidden);
        String adminToken = accessTokenForRole(UserRole.ADMIN);

        mockMvc.perform(get("/api/v1/admin/categories"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.CUSTOMER)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id==" + hidden.getId() + ")].active").value(false));
        mockMvc.perform(patch("/api/v1/admin/categories/{id}/activate", hidden.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());
        entityManager.clear();
        assertThat(categoryRepository.findById(hidden.getId()).orElseThrow().isActive()).isTrue();
        mockMvc.perform(get("/api/v1/categories/{id}", hidden.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(hidden.getId()));
        mockMvc.perform(patch("/api/v1/admin/categories/{id}/activate", hidden.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(patch("/api/v1/admin/categories/not-a-number/activate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void mapsConcurrentCategorySlugRaceToOneCreatedAndOneConflict() throws Exception {
        String suffix = UUID.randomUUID().toString();
        String slug = "concurrent-category-" + suffix;
        String requestBody = categoryJson(
                "Concurrent Category",
                slug,
                null,
                null
        );
        String adminToken = accessTokenForRole(UserRole.ADMIN);
        CyclicBarrier startBarrier = new CyclicBarrier(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Integer> first = executor.submit(() -> createCategoryAfterBarrier(
                    requestBody,
                    adminToken,
                    startBarrier
            ));
            Future<Integer> second = executor.submit(() -> createCategoryAfterBarrier(
                    requestBody,
                    adminToken,
                    startBarrier
            ));

            assertThat(List.of(
                    first.get(30, TimeUnit.SECONDS),
                    second.get(30, TimeUnit.SECONDS)
            )).containsExactlyInAnyOrder(201, 409);
        } finally {
            executor.shutdownNow();
        }

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM categories WHERE slug = ?",
                Integer.class,
                slug
        )).isOne();
    }

    @Test
    void enforcesProductAdminAuthorizationAndCreatesOnlyAnAllowlistedProduct() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Admin Product Category " + suffix,
                "admin-product-category-" + suffix,
                null,
                null
        ));
        String requestBody = productJson(
                "Admin Product " + suffix,
                "admin-product-" + suffix,
                "Created product",
                "199.90",
                category.getId()
        );

        mockMvc.perform(post("/api/v1/admin/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(post("/api/v1/admin/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.CUSTOMER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        var created = mockMvc.perform(post("/api/v1/admin/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Admin Product " + suffix))
                .andExpect(jsonPath("$.slug").value("admin-product-" + suffix))
                .andExpect(jsonPath("$.basePrice").value(199.90))
                .andExpect(jsonPath("$.active").doesNotExist())
                .andExpect(jsonPath("$.version").doesNotExist())
                .andReturn();

        UUID productId = UUID.fromString(objectMapper.readTree(
                created.getResponse().getContentAsByteArray()
        ).path("id").asText());
        assertThat(productRepository.findById(productId)).isPresent();
    }

    @Test
    void validatesProductCategoryAndSlugConflictsWithoutLeakingDetails() throws Exception {
        String suffix = UUID.randomUUID().toString();
        String adminToken = accessTokenForRole(UserRole.ADMIN);
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Product Validation Category " + suffix,
                "product-validation-category-" + suffix,
                null,
                null
        ));
        String slug = "validated-product-" + suffix;

        mockMvc.perform(post("/api/v1/admin/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("First Product", slug, null, "10.00", category.getId())))
                .andExpect(status().isCreated());

        var duplicate = mockMvc.perform(post("/api/v1/admin/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("Duplicate Product", slug.toUpperCase(Locale.ROOT), null, "10.00", category.getId())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PRODUCT_SLUG_ALREADY_EXISTS"))
                .andReturn();
        assertThat(duplicate.getResponse().getContentAsString())
                .doesNotContain("uk_products_slug", "Duplicate entry");

        mockMvc.perform(post("/api/v1/admin/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("Missing Category", "missing-category-" + suffix, null, "10.00", Long.MAX_VALUE)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_CATEGORY_NOT_FOUND"));

        category.deactivate();
        categoryRepository.saveAndFlush(category);
        mockMvc.perform(post("/api/v1/admin/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("Invalid Price", "invalid-price-" + suffix, null, "10.123", category.getId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.basePrice").exists());
    }

    @Test
    @Transactional
    void persistsProductsWithBinaryUuidsAndCategoryReferences() {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Persistence Category " + suffix,
                "persistence-category-" + suffix,
                null,
                null
        ));
        Product product = productRepository.saveAndFlush(Product.create(
                "  Persistence Product " + suffix + "  ",
                "PERSISTENCE-PRODUCT-" + suffix.toUpperCase(Locale.ROOT),
                "  Stored product description  ",
                new BigDecimal("199.90"),
                category.getId()
        ));
        UUID productId = product.getId();
        entityManager.clear();

        Product stored = productRepository.findById(productId).orElseThrow();
        assertThat(stored.getId()).isEqualTo(productId);
        assertThat(stored.getName()).isEqualTo("Persistence Product " + suffix);
        assertThat(stored.getSlug()).isEqualTo("persistence-product-" + suffix);
        assertThat(stored.getDescription()).isEqualTo("Stored product description");
        assertThat(stored.getBasePrice()).isEqualByComparingTo("199.90");
        assertThat(stored.getCategoryId()).isEqualTo(category.getId());
        assertThat(stored.isActive()).isTrue();
        assertThat(stored.getVersion()).isZero();
        assertThat(stored.getCreatedAt()).isNotNull();
        assertThat(stored.getUpdatedAt()).isNotNull();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT OCTET_LENGTH(id) FROM products WHERE slug = ?",
                Integer.class,
                stored.getSlug()
        )).isEqualTo(16);
    }

    @Test
    void createsProductVariantsForAdminsAndRejectsDuplicateSkus() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Variant API Category " + suffix, "variant-api-category-" + suffix, null, null
        ));
        Product product = productRepository.saveAndFlush(Product.create(
                "Variant API Product " + suffix, "variant-api-product-" + suffix, null,
                new BigDecimal("50.00"), category.getId()
        ));
        String path = "/api/v1/admin/products/" + product.getId() + "/variants";
        String body = objectMapper.writeValueAsString(Map.of(
                "sku", "api-" + suffix, "size", " M ", "color", " Black ",
                "price", new BigDecimal("55.00"), "stock", 8
        ));

        mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.CUSTOMER))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        String adminToken = accessTokenForRole(UserRole.ADMIN);
        mockMvc.perform(post(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value("API-" + suffix.toUpperCase(Locale.ROOT)))
                .andExpect(jsonPath("$.size").value("M"))
                .andExpect(jsonPath("$.active").doesNotExist())
                .andExpect(jsonPath("$.version").value(0));
        mockMvc.perform(post(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VARIANT_SKU_ALREADY_EXISTS"));
    }

    @Test
    void updatesVariantCatalogWithoutChangingOwnershipStockOrState() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Variant Update Category " + suffix, "variant-update-category-" + suffix, null, null
        ));
        Product product = productRepository.saveAndFlush(Product.create(
                "Variant Update Product " + suffix, "variant-update-product-" + suffix, null,
                new BigDecimal("50.00"), category.getId()
        ));
        ProductVariant variant = productVariantRepository.saveAndFlush(ProductVariant.create(
                product.getId(), "BEFORE-" + suffix, "S", "White", new BigDecimal("51.00"), 7
        ));
        String path = "/api/v1/admin/products/" + product.getId() + "/variants/" + variant.getId();
        String body = objectMapper.writeValueAsString(Map.of(
                "sku", "after-" + suffix, "size", " M ", "color", " Black ",
                "price", new BigDecimal("60.00"), "version", variant.getVersion()
        ));
        String adminToken = accessTokenForRole(UserRole.ADMIN);

        mockMvc.perform(put(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("AFTER-" + suffix.toUpperCase(Locale.ROOT)))
                .andExpect(jsonPath("$.stock").value(7))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.active").doesNotExist());

        entityManager.clear();
        ProductVariant updated = productVariantRepository.findById(variant.getId()).orElseThrow();
        assertThat(updated.getProductId()).isEqualTo(product.getId());
        assertThat(updated.getStock()).isEqualTo(7);
        assertThat(updated.isActive()).isTrue();
        mockMvc.perform(put(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VARIANT_VERSION_CONFLICT"));
    }

    @Test
    void adjustsVariantInventoryForAdminsWithoutChangingCatalogFields() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Inventory Category " + suffix, "inventory-category-" + suffix, null, null
        ));
        Product product = productRepository.saveAndFlush(Product.create(
                "Inventory Product " + suffix, "inventory-product-" + suffix, null,
                new BigDecimal("50.00"), category.getId()
        ));
        ProductVariant variant = productVariantRepository.saveAndFlush(ProductVariant.create(
                product.getId(), "INVENTORY-" + suffix, "M", "Black", new BigDecimal("55.00"), 4
        ));
        String path = "/api/v1/admin/products/" + product.getId()
                + "/variants/" + variant.getId() + "/inventory";
        String body = objectMapper.writeValueAsString(Map.of(
                "stock", 17, "version", variant.getVersion(), "reason", "Stock count correction"));
        String adminToken = accessTokenForRole(UserRole.ADMIN);

        mockMvc.perform(patch(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.CUSTOMER))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variantId").value(variant.getId().toString()))
                .andExpect(jsonPath("$.stock").value(17))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.updatedAt").exists())
                .andExpect(jsonPath("$.productId").doesNotExist())
                .andExpect(jsonPath("$.sku").doesNotExist())
                .andExpect(jsonPath("$.active").doesNotExist());

        entityManager.clear();
        ProductVariant updated = productVariantRepository.findById(variant.getId()).orElseThrow();
        assertThat(updated.getStock()).isEqualTo(17);
        assertThat(updated.getSku()).isEqualTo(variant.getSku());
        assertThat(updated.getPrice()).isEqualByComparingTo(variant.getPrice());
        assertThat(updated.isActive()).isTrue();
        mockMvc.perform(patch(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VARIANT_VERSION_CONFLICT"));
    }

    @Test
    void validatesInventoryOwnershipAndAllowsInactiveCatalogRecords() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Inventory Mapping Category " + suffix, "inventory-mapping-category-" + suffix, null, null
        ));
        Product product = productRepository.saveAndFlush(Product.create(
                "Inventory Mapping Product " + suffix, "inventory-mapping-product-" + suffix, null,
                new BigDecimal("50.00"), category.getId()
        ));
        Product otherProduct = productRepository.saveAndFlush(Product.create(
                "Other Inventory Product " + suffix, "other-inventory-product-" + suffix, null,
                new BigDecimal("45.00"), category.getId()
        ));
        ProductVariant variant = productVariantRepository.saveAndFlush(ProductVariant.create(
                product.getId(), "INVENTORY-MAPPING-" + suffix, "M", "Black", new BigDecimal("55.00"), 4
        ));
        String adminToken = accessTokenForRole(UserRole.ADMIN);
        String path = "/api/v1/admin/products/" + product.getId()
                + "/variants/" + variant.getId() + "/inventory";

        mockMvc.perform(patch("/api/v1/admin/products/{productId}/variants/{variantId}/inventory",
                        otherProduct.getId(), variant.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stock\":3,\"version\":0,\"reason\":\"Stock count correction\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("VARIANT_NOT_FOUND"));
        mockMvc.perform(patch("/api/v1/admin/products/not-a-uuid/variants/{variantId}/inventory", variant.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stock\":3,\"version\":0,\"reason\":\"Stock count correction\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("VARIANT_PRODUCT_NOT_FOUND"));
        mockMvc.perform(patch("/api/v1/admin/products/{productId}/variants/not-a-uuid/inventory", product.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stock\":3,\"version\":0,\"reason\":\"Stock count correction\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("VARIANT_NOT_FOUND"));
        mockMvc.perform(patch("/api/v1/admin/products/00000000-0000-0000-0000-000000000000/variants/{variantId}/inventory", variant.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stock\":3,\"version\":0,\"reason\":\"Stock count correction\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("VARIANT_PRODUCT_NOT_FOUND"));
        mockMvc.perform(patch(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stock\":-1,\"version\":0,\"reason\":\"Stock count correction\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stock\":3,\"version\":0,\"reason\":\"Stock count correction\",\"sku\":\"MASS-ASSIGNMENT\"}"))
                .andExpect(status().isBadRequest());

        variant.deactivate();
        product.deactivate();
        productVariantRepository.saveAndFlush(variant);
        productRepository.saveAndFlush(product);
        mockMvc.perform(patch(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stock\":9,\"version\":1,\"reason\":\"Stock count correction\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stock").value(9))
                .andExpect(jsonPath("$.version").value(2));
    }

    @Test
    void serializesConcurrentInventoryAdjustmentsWithExpectedVersion() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Concurrent Inventory Category " + suffix, "concurrent-inventory-category-" + suffix, null, null
        ));
        Product product = productRepository.saveAndFlush(Product.create(
                "Concurrent Inventory Product " + suffix, "concurrent-inventory-product-" + suffix, null,
                new BigDecimal("50.00"), category.getId()
        ));
        ProductVariant variant = productVariantRepository.saveAndFlush(ProductVariant.create(
                product.getId(), "CONCURRENT-INVENTORY-" + suffix, "M", "Black", new BigDecimal("55.00"), 4
        ));
        String path = "/api/v1/admin/products/" + product.getId()
                + "/variants/" + variant.getId() + "/inventory";
        String adminToken = accessTokenForRole(UserRole.ADMIN);
        CyclicBarrier barrier = new CyclicBarrier(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Integer> first = executor.submit(() -> patchInventoryAfterBarrier(path, adminToken, 0, 10, barrier));
            Future<Integer> second = executor.submit(() -> patchInventoryAfterBarrier(path, adminToken, 0, 20, barrier));
            assertThat(List.of(
                    first.get(30, TimeUnit.SECONDS),
                    second.get(30, TimeUnit.SECONDS)
            )).containsExactlyInAnyOrder(200, 409);
        } finally {
            executor.shutdownNow();
        }

        entityManager.clear();
        ProductVariant updated = productVariantRepository.findById(variant.getId()).orElseThrow();
        assertThat(updated.getStock()).isIn(10, 20);
        assertThat(updated.getVersion()).isEqualTo(1L);
    }

    private int patchInventoryAfterBarrier(
            String path,
            String adminToken,
            long version,
            int stock,
            CyclicBarrier barrier
    ) throws Exception {
        barrier.await(30, TimeUnit.SECONDS);
        return mockMvc.perform(patch(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "stock", stock,
                                "version", version,
                                "reason", "Concurrent stock count correction"
                        ))))
                .andReturn()
                .getResponse()
                .getStatus();
    }

    @Test
    void deactivatesVariantsForAdminsAndKeepsTheOperationIdempotent() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Variant Deactivate Category " + suffix,
                "variant-deactivate-category-" + suffix,
                null,
                null
        ));
        Product product = productRepository.saveAndFlush(Product.create(
                "Variant Deactivate Product " + suffix,
                "variant-deactivate-product-" + suffix,
                null,
                new BigDecimal("50.00"),
                category.getId()
        ));
        ProductVariant variant = productVariantRepository.saveAndFlush(ProductVariant.create(
                product.getId(), "DEACTIVATE-" + suffix, "M", "Black", new BigDecimal("55.00"), 4
        ));
        String path = "/api/v1/admin/products/" + product.getId()
                + "/variants/" + variant.getId() + "/deactivate";

        mockMvc.perform(patch(path))
                .andExpect(status().isUnauthorized());
        String adminToken = accessTokenForRole(UserRole.ADMIN);
        mockMvc.perform(patch(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.CUSTOMER)))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent())
                .andExpect(content().string(emptyString()));

        entityManager.clear();
        ProductVariant deactivated = productVariantRepository.findById(variant.getId()).orElseThrow();
        Instant deactivatedAt = deactivated.getUpdatedAt();
        assertThat(deactivated.isActive()).isFalse();
        assertThat(deactivated.getVersion()).isEqualTo(1L);
        mockMvc.perform(get("/api/v1/products/{id}", product.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variants").isEmpty());

        mockMvc.perform(patch(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());
        entityManager.clear();
        ProductVariant stillDeactivated = productVariantRepository.findById(variant.getId()).orElseThrow();
        assertThat(stillDeactivated.isActive()).isFalse();
        assertThat(stillDeactivated.getVersion()).isEqualTo(1L);
        assertThat(stillDeactivated.getUpdatedAt()).isEqualTo(deactivatedAt);
    }

    @Test
    void activatesDeactivatedVariantsForAdminsAndShowsThemPublicly() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Variant Activate Category " + suffix,
                "variant-activate-category-" + suffix,
                null,
                null
        ));
        Product product = productRepository.saveAndFlush(Product.create(
                "Variant Activate Product " + suffix,
                "variant-activate-product-" + suffix,
                null,
                new BigDecimal("50.00"),
                category.getId()
        ));
        ProductVariant variant = productVariantRepository.saveAndFlush(ProductVariant.create(
                product.getId(), "ACTIVATE-" + suffix, "M", "Black", new BigDecimal("55.00"), 4
        ));
        variant.deactivate();
        productVariantRepository.saveAndFlush(variant);
        String path = "/api/v1/admin/products/" + product.getId()
                + "/variants/" + variant.getId() + "/activate";
        String adminToken = accessTokenForRole(UserRole.ADMIN);

        mockMvc.perform(patch(path))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.CUSTOMER)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/products/{id}", product.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variants").isEmpty());
        mockMvc.perform(patch(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());
        entityManager.clear();
        assertThat(productVariantRepository.findById(variant.getId()).orElseThrow().isActive()).isTrue();
        mockMvc.perform(get("/api/v1/products/{id}", product.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variants[0].id").value(variant.getId().toString()));
        mockMvc.perform(patch(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());
    }

    @Test
    void protectsVariantDeactivationOwnershipAndIdMapping() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Variant Deactivate Mapping Category " + suffix,
                "variant-deactivate-mapping-category-" + suffix,
                null,
                null
        ));
        Product product = productRepository.saveAndFlush(Product.create(
                "Variant Deactivate Mapping Product " + suffix,
                "variant-deactivate-mapping-product-" + suffix,
                null,
                new BigDecimal("50.00"),
                category.getId()
        ));
        Product otherProduct = productRepository.saveAndFlush(Product.create(
                "Other Variant Deactivate Product " + suffix,
                "other-variant-deactivate-product-" + suffix,
                null,
                new BigDecimal("45.00"),
                category.getId()
        ));
        ProductVariant variant = productVariantRepository.saveAndFlush(ProductVariant.create(
                product.getId(), "MAPPING-" + suffix, "M", "Black", new BigDecimal("55.00"), 4
        ));
        String adminToken = accessTokenForRole(UserRole.ADMIN);
        String basePath = "/api/v1/admin/products/" + product.getId()
                + "/variants/" + variant.getId() + "/deactivate";

        mockMvc.perform(patch("/api/v1/admin/products/{productId}/variants/{variantId}/deactivate",
                        otherProduct.getId(), variant.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("VARIANT_NOT_FOUND"));
        mockMvc.perform(patch("/api/v1/admin/products/not-a-uuid/variants/{variantId}/deactivate", variant.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("VARIANT_PRODUCT_NOT_FOUND"));
        mockMvc.perform(patch("/api/v1/admin/products/{productId}/variants/not-a-uuid/deactivate", product.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("VARIANT_NOT_FOUND"));
        mockMvc.perform(patch("/api/v1/admin/products/00000000-0000-0000-0000-000000000000/variants/{variantId}/deactivate", variant.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("VARIANT_PRODUCT_NOT_FOUND"));
        product.deactivate();
        productRepository.saveAndFlush(product);
        mockMvc.perform(patch(basePath)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());
    }

    @Test
    void concurrentlyDeactivatesVariantOnlyOnce() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Concurrent Variant Deactivate Category " + suffix,
                "concurrent-variant-deactivate-category-" + suffix,
                null,
                null
        ));
        Product product = productRepository.saveAndFlush(Product.create(
                "Concurrent Variant Deactivate Product " + suffix,
                "concurrent-variant-deactivate-product-" + suffix,
                null,
                new BigDecimal("50.00"),
                category.getId()
        ));
        ProductVariant variant = productVariantRepository.saveAndFlush(ProductVariant.create(
                product.getId(), "CONCURRENT-DEACTIVATE-" + suffix, "M", "Black", new BigDecimal("55.00"), 4
        ));
        String path = "/api/v1/admin/products/" + product.getId()
                + "/variants/" + variant.getId() + "/deactivate";
        String adminToken = accessTokenForRole(UserRole.ADMIN);
        CyclicBarrier barrier = new CyclicBarrier(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Integer> first = executor.submit(() -> patchAfterBarrier(path, adminToken, barrier));
            Future<Integer> second = executor.submit(() -> patchAfterBarrier(path, adminToken, barrier));
            assertThat(List.of(
                    first.get(30, TimeUnit.SECONDS),
                    second.get(30, TimeUnit.SECONDS)
            )).containsExactly(204, 204);
        } finally {
            executor.shutdownNow();
        }

        entityManager.clear();
        ProductVariant deactivated = productVariantRepository.findById(variant.getId()).orElseThrow();
        assertThat(deactivated.isActive()).isFalse();
        assertThat(deactivated.getVersion()).isEqualTo(1L);
    }

    private int patchAfterBarrier(String path, String adminToken, CyclicBarrier barrier) throws Exception {
        barrier.await(30, TimeUnit.SECONDS);
        return mockMvc.perform(patch(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andReturn()
                .getResponse()
                .getStatus();
    }

    @Test
    @Transactional
    void persistsProductVariantsWithBinaryUuidsAndProductReferences() {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Variant Category " + suffix, "variant-category-" + suffix, null, null
        ));
        Product product = productRepository.saveAndFlush(Product.create(
                "Variant Product " + suffix, "variant-product-" + suffix, null,
                new BigDecimal("99.90"), category.getId()
        ));
        ProductVariant variant = productVariantRepository.saveAndFlush(ProductVariant.create(
                product.getId(), " sku-" + suffix + " ", " M ", " Black ",
                new BigDecimal("109.90"), 12
        ));
        UUID variantId = variant.getId();
        entityManager.clear();

        ProductVariant stored = productVariantRepository.findById(variantId).orElseThrow();
        assertThat(stored.getProductId()).isEqualTo(product.getId());
        assertThat(stored.getSku()).isEqualTo("SKU-" + suffix.toUpperCase(Locale.ROOT));
        assertThat(stored.getSize()).isEqualTo("M");
        assertThat(stored.getColor()).isEqualTo("Black");
        assertThat(stored.getPrice()).isEqualByComparingTo("109.90");
        assertThat(stored.getStock()).isEqualTo(12);
        assertThat(stored.isActive()).isTrue();
        assertThat(stored.getVersion()).isZero();
        assertThat(stored.getCreatedAt()).isNotNull();
        assertThat(stored.getUpdatedAt()).isNotNull();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT OCTET_LENGTH(id) FROM product_variants WHERE sku = ?",
                Integer.class, stored.getSku()
        )).isEqualTo(16);
        assertThatThrownBy(() -> ProductVariant.create(
                product.getId(), "ß".repeat(51), "M", "Black", new BigDecimal("10.00"), 0
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("100 characters");
    }

    @Test
    void updatesProductsForAdminsWithOptimisticVersioning() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Update Category " + suffix, "update-category-" + suffix, null, null
        ));
        Product product = productRepository.saveAndFlush(Product.create(
                "Before " + suffix, "before-" + suffix, null,
                new BigDecimal("10.00"), category.getId()
        ));
        String path = "/api/v1/admin/products/" + product.getId();
        String body = updateProductJson(
                "After " + suffix, "after-" + suffix, "Updated",
                "20.00", category.getId(), product.getVersion()
        );

        mockMvc.perform(put(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.CUSTOMER))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        String adminToken = accessTokenForRole(UserRole.ADMIN);
        mockMvc.perform(put(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("After " + suffix))
                .andExpect(jsonPath("$.version").doesNotExist());

        entityManager.clear();
        Product updated = productRepository.findById(product.getId()).orElseThrow();
        assertThat(updated.getVersion()).isEqualTo(1L);
        assertThat(updated.getBasePrice()).isEqualByComparingTo("20.00");
        mockMvc.perform(put(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PRODUCT_VERSION_CONFLICT"));
    }

    @Test
    void deactivatesProductsForAdminsAndHidesThemIdempotently() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Deactivate Category " + suffix,
                "deactivate-category-" + suffix,
                null,
                null
        ));
        Product product = productRepository.saveAndFlush(Product.create(
                "Deactivate Product " + suffix,
                "deactivate-product-" + suffix,
                "To be hidden",
                new BigDecimal("20.00"),
                category.getId()
        ));
        String path = "/api/v1/admin/products/" + product.getId() + "/deactivate";

        mockMvc.perform(patch(path))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(patch(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.CUSTOMER)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        String adminToken = accessTokenForRole(UserRole.ADMIN);
        mockMvc.perform(patch(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent())
                .andExpect(content().string(emptyString()));

        entityManager.clear();
        Product deactivated = productRepository.findById(product.getId()).orElseThrow();
        assertThat(deactivated.isActive()).isFalse();
        assertThat(deactivated.getVersion()).isEqualTo(1L);
        mockMvc.perform(get("/api/v1/products/" + product.getId()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
        mockMvc.perform(patch(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());
        assertThat(productRepository.findById(product.getId()).orElseThrow().isActive()).isFalse();
    }

    @Test
    void returnsProductNotFoundForMalformedOrMissingDeactivateIds() throws Exception {
        String adminToken = accessTokenForRole(UserRole.ADMIN);
        mockMvc.perform(patch("/api/v1/admin/products/not-a-uuid/deactivate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
        mockMvc.perform(patch("/api/v1/admin/products/00000000-0000-0000-0000-000000000000/deactivate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
    }

    @Test
    void activatesDeactivatedProductsForAdminsAndShowsThemPublicly() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Activate Product Category " + suffix,
                "activate-product-category-" + suffix,
                null,
                null
        ));
        Product product = productRepository.saveAndFlush(Product.create(
                "Activate Product " + suffix,
                "activate-product-" + suffix,
                "To be restored",
                new BigDecimal("20.00"),
                category.getId()
        ));
        product.deactivate();
        productRepository.saveAndFlush(product);
        String path = "/api/v1/admin/products/" + product.getId() + "/activate";

        mockMvc.perform(get("/api/v1/products/" + product.getId()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
        mockMvc.perform(patch(path))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(patch(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.CUSTOMER)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        String adminToken = accessTokenForRole(UserRole.ADMIN);
        mockMvc.perform(patch(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent())
                .andExpect(content().string(emptyString()));
        entityManager.clear();
        assertThat(productRepository.findById(product.getId()).orElseThrow().isActive()).isTrue();
        mockMvc.perform(get("/api/v1/products/" + product.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(product.getId().toString()))
                .andExpect(jsonPath("$.name").value("Activate Product " + suffix));
        mockMvc.perform(patch(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(patch("/api/v1/admin/products/not-a-uuid/activate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
        mockMvc.perform(patch("/api/v1/admin/products/00000000-0000-0000-0000-000000000000/activate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
    }

    @Test
    void listsActiveAndInactiveProductsForAdminsOnly() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Admin List Category " + suffix,
                "admin-list-category-" + suffix,
                null,
                null
        ));
        Product active = productRepository.saveAndFlush(Product.create(
                "Admin List Active " + suffix,
                "admin-list-active-" + suffix,
                null,
                new BigDecimal("21.00"),
                category.getId()
        ));
        Product hidden = productRepository.saveAndFlush(Product.create(
                "Admin List Hidden " + suffix,
                "admin-list-hidden-" + suffix,
                null,
                new BigDecimal("22.00"),
                category.getId()
        ));
        hidden.deactivate();
        productRepository.saveAndFlush(hidden);

        mockMvc.perform(get("/api/v1/admin/products"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.CUSTOMER)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        var listed = mockMvc.perform(get("/api/v1/admin/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andReturn();
        var products = objectMapper.readTree(listed.getResponse().getContentAsByteArray());
        var activeRow = StreamSupport.stream(products.spliterator(), false)
                .filter(node -> active.getId().toString().equals(node.path("id").asText()))
                .findFirst()
                .orElseThrow();
        var hiddenRow = StreamSupport.stream(products.spliterator(), false)
                .filter(node -> hidden.getId().toString().equals(node.path("id").asText()))
                .findFirst()
                .orElseThrow();
        assertThat(activeRow.path("active").asBoolean()).isTrue();
        assertThat(activeRow.path("version").asLong()).isEqualTo(active.getVersion());
        assertThat(hiddenRow.path("active").asBoolean()).isFalse();
        assertThat(hiddenRow.path("name").asText()).isEqualTo("Admin List Hidden " + suffix);
        mockMvc.perform(get("/api/v1/products").param("keyword", suffix))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(active.getId().toString()))
                .andExpect(jsonPath("$.content[0].active").doesNotExist());
    }

    @Test
    void returnsAdminProductDetailWithHiddenVariantsAndVersion() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Admin Detail Category " + suffix,
                "admin-detail-category-" + suffix,
                null,
                null
        ));
        Product product = productRepository.saveAndFlush(Product.create(
                "Admin Detail Product " + suffix,
                "admin-detail-product-" + suffix,
                "Hidden catalog still readable",
                new BigDecimal("33.00"),
                category.getId()
        ));
        product.deactivate();
        product = productRepository.saveAndFlush(product);
        ProductVariant activeVariant = productVariantRepository.saveAndFlush(ProductVariant.create(
                product.getId(), "DET-A-" + suffix, "M", "Black", new BigDecimal("34.00"), 4
        ));
        ProductVariant hiddenVariant = productVariantRepository.saveAndFlush(ProductVariant.create(
                product.getId(), "DET-H-" + suffix, "L", "White", new BigDecimal("35.00"), 2
        ));
        hiddenVariant.deactivate();
        productVariantRepository.saveAndFlush(hiddenVariant);

        mockMvc.perform(get("/api/v1/admin/products/{id}", product.getId()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/products/{id}", product.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.CUSTOMER)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/admin/products/{id}", product.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(product.getId().toString()))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.version").value((int) product.getVersion()))
                .andExpect(jsonPath("$.variants.length()").value(2))
                .andExpect(jsonPath("$.variants[0].sku").value(activeVariant.getSku()))
                .andExpect(jsonPath("$.variants[0].active").value(true))
                .andExpect(jsonPath("$.variants[0].version").isNumber())
                .andExpect(jsonPath("$.variants[1].sku").value(hiddenVariant.getSku()))
                .andExpect(jsonPath("$.variants[1].active").value(false));
        mockMvc.perform(get("/api/v1/admin/products/not-a-uuid")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.ADMIN)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
        mockMvc.perform(get("/api/v1/products/{id}", product.getId()))
                .andExpect(status().isNotFound());
    }

    @Test
    void exposesOnlyActiveProductsAndActiveDetailsToAnonymousClients() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Public Product Category " + suffix,
                "public-product-category-" + suffix,
                null,
                null
        ));

        Product visible = productRepository.saveAndFlush(Product.create(
                "Visible Product " + suffix,
                "visible-product-" + suffix,
                "Public catalog item",
                new BigDecimal("49.99"),
                category.getId()
        ));

        Product hidden = Product.create(
                "Hidden Product " + suffix,
                "hidden-product-" + suffix,
                "Inactive catalog item",
                new BigDecimal("39.99"),
                category.getId()
        );
        hidden.deactivate();
        hidden = productRepository.saveAndFlush(hidden);

        mockMvc.perform(get("/api/v1/products")
                        .param("keyword", suffix)
                        .param("sort", "name,asc"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(visible.getId().toString()))
                .andExpect(jsonPath("$.content[0].slug").value(visible.getSlug()))
                .andExpect(jsonPath("$.content[0].basePrice").value(49.99))
                .andExpect(jsonPath("$.content[0].categoryId").value(category.getId()))
                .andExpect(jsonPath("$.content[0].active").doesNotExist())
                .andExpect(jsonPath("$.content[0].variants").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/v1/products/{id}", visible.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(visible.getId().toString()))
                .andExpect(jsonPath("$.name").value(visible.getName()))
                .andExpect(jsonPath("$.description").value("Public catalog item"))
                .andExpect(jsonPath("$.active").doesNotExist())
                .andExpect(jsonPath("$.variants").isEmpty());

        mockMvc.perform(get("/api/v1/products/{id}", hidden.getId()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));


        UUID missingId = UUID.randomUUID();
        mockMvc.perform(get("/api/v1/products/{id}", missingId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"))
                .andExpect(jsonPath("$.path").value("/api/v1/products/" + missingId));

        mockMvc.perform(get("/api/v1/products/not-a-uuid"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
    }

    @Test
    void exposesOnlyActiveVariantsForTheRequestedPublicProduct() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Public Variant Category " + suffix,
                "public-variant-category-" + suffix,
                null,
                null
        ));
        Product product = productRepository.saveAndFlush(Product.create(
                "Public Variant Product " + suffix,
                "public-variant-product-" + suffix,
                null,
                new BigDecimal("50.00"),
                category.getId()
        ));
        Product otherProduct = productRepository.saveAndFlush(Product.create(
                "Other Variant Product " + suffix,
                "other-variant-product-" + suffix,
                null,
                new BigDecimal("40.00"),
                category.getId()
        ));
        ProductVariant medium = productVariantRepository.saveAndFlush(ProductVariant.create(
                product.getId(), "PUBLIC-M-" + suffix, "M", "White", new BigDecimal("55.00"), 8
        ));
        ProductVariant large = productVariantRepository.saveAndFlush(ProductVariant.create(
                product.getId(), "PUBLIC-L-" + suffix, "L", "Black", new BigDecimal("56.00"), 3
        ));
        ProductVariant inactive = productVariantRepository.saveAndFlush(ProductVariant.create(
                product.getId(), "PUBLIC-S-" + suffix, "S", "Blue", new BigDecimal("54.00"), 5
        ));
        productVariantRepository.saveAndFlush(ProductVariant.create(
                otherProduct.getId(), "OTHER-" + suffix, "XS", "Green", new BigDecimal("45.00"), 4
        ));
        inactive.deactivate();
        productVariantRepository.saveAndFlush(inactive);
        entityManager.clear();

        mockMvc.perform(get("/api/v1/products/{id}", product.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(product.getId().toString()))
                .andExpect(jsonPath("$.variants.length()").value(2))
                .andExpect(jsonPath("$.variants[0].id").value(large.getId().toString()))
                .andExpect(jsonPath("$.variants[0].sku").value(large.getSku()))
                .andExpect(jsonPath("$.variants[0].size").value(large.getSize()))
                .andExpect(jsonPath("$.variants[0].color").value(large.getColor()))
                .andExpect(jsonPath("$.variants[0].price").value(large.getPrice().doubleValue()))
                .andExpect(jsonPath("$.variants[0].stock").value(large.getStock()))
                .andExpect(jsonPath("$.variants[1].id").value(medium.getId().toString()))
                .andExpect(jsonPath("$.variants[0].productId").doesNotExist())
                .andExpect(jsonPath("$.variants[0].active").doesNotExist())
                .andExpect(jsonPath("$.variants[0].version").doesNotExist())
                .andExpect(jsonPath("$.variants[0].createdAt").doesNotExist())
                .andExpect(jsonPath("$.variants[0].updatedAt").doesNotExist());
    }

    @Test
    void attachesHttpsProductImagesForAdminsAndExposesThemOnPublicDetail() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Image Category " + suffix, "image-category-" + suffix, null, null
        ));
        Product product = productRepository.saveAndFlush(Product.create(
                "Image Product " + suffix, "image-product-" + suffix, null,
                new BigDecimal("50.00"), category.getId()
        ));
        ProductVariant variant = productVariantRepository.saveAndFlush(ProductVariant.create(
                product.getId(), "IMAGE-" + suffix, "M", "Black", new BigDecimal("55.00"), 4
        ));
        String path = "/api/v1/admin/products/" + product.getId() + "/images";
        String adminToken = accessTokenForRole(UserRole.ADMIN);
        String body = objectMapper.writeValueAsString(Map.of(
                "url", "https://cdn.example.test/" + suffix + ".jpg",
                "variantId", variant.getId(),
                "primary", true,
                "sortOrder", 1
        ));

        mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.CUSTOMER))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"http://cdn.example.test/x.jpg\",\"primary\":false,\"sortOrder\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PRODUCT_IMAGE_URL"));
        mockMvc.perform(post(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.url").value("https://cdn.example.test/" + suffix + ".jpg"))
                .andExpect(jsonPath("$.variantId").value(variant.getId().toString()))
                .andExpect(jsonPath("$.primary").value(true))
                .andExpect(jsonPath("$.productId").doesNotExist());

        mockMvc.perform(get("/api/v1/products/{id}", product.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.images.length()").value(1))
                .andExpect(jsonPath("$.images[0].url").value("https://cdn.example.test/" + suffix + ".jpg"))
                .andExpect(jsonPath("$.images[0].primary").value(true));
        mockMvc.perform(get("/api/v1/products").param("keyword", suffix))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].images[0].url")
                        .value("https://cdn.example.test/" + suffix + ".jpg"));
    }

    @Test
    void uploadsProductImageFilesAndServesThemPublicly() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Upload Category " + suffix, "upload-category-" + suffix, null, null
        ));
        Product product = productRepository.saveAndFlush(Product.create(
                "Upload Product " + suffix, "upload-product-" + suffix, null,
                new BigDecimal("50.00"), category.getId()
        ));
        String path = "/api/v1/admin/products/" + product.getId() + "/images";
        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01};
        MockMultipartFile file = new MockMultipartFile("file", "shirt.jpg", "image/jpeg", jpeg);
        String adminToken = accessTokenForRole(UserRole.ADMIN);

        mockMvc.perform(multipart(path).file(file))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(multipart(path)
                        .file(file)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.CUSTOMER)))
                .andExpect(status().isForbidden());
        mockMvc.perform(multipart(path)
                        .file(new MockMultipartFile("file", "note.txt", "text/plain", "hello".getBytes()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PRODUCT_IMAGE"));

        var created = mockMvc.perform(multipart(path)
                        .file(file)
                        .param("primary", "true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.url").value(matchesPattern(
                        "/api/v1/files/[0-9a-f-]{36}\\.jpg"
                )))
                .andExpect(jsonPath("$.primary").value(true))
                .andReturn();
        String url = objectMapper.readTree(created.getResponse().getContentAsByteArray())
                .path("url")
                .asText();

        mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andExpect(content().bytes(jpeg));
        mockMvc.perform(get("/api/v1/files/not-a-uuid.jpg"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PRODUCT_IMAGE"));
        mockMvc.perform(get("/api/v1/products/{id}", product.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.images[0].url").value(url));
    }

    @Test
    void rejectsReviewUntilTheCustomerHasADeliveredOrder() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Review Category " + suffix, "review-category-" + suffix, null, null
        ));
        Product product = productRepository.saveAndFlush(Product.create(
                "Review Product " + suffix, "review-product-" + suffix, null,
                new BigDecimal("50.00"), category.getId()
        ));
        String customerToken = accessTokenForRole(UserRole.CUSTOMER);
        mockMvc.perform(post("/api/v1/products/{id}/reviews", product.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":5,\"comment\":\"Nice\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("REVIEW_NOT_ALLOWED"));
        mockMvc.perform(get("/api/v1/products/{id}/reviews", product.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        mockMvc.perform(get("/api/v1/admin/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].email").exists())
                .andExpect(jsonPath("$[0].passwordHash").doesNotExist());
    }

    @Test
    void returnsAndUpdatesTheSignedInCustomerProfile() throws Exception {
        String token = accessTokenForRole(UserRole.CUSTOMER);
        mockMvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized());
        var profile = mockMvc.perform(get("/api/v1/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").exists())
                .andExpect(jsonPath("$.fullName").value("Role Boundary"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn();
        String email = objectMapper.readTree(profile.getResponse().getContentAsByteArray())
                .path("email")
                .asText();
        mockMvc.perform(put("/api/v1/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Updated Name\",\"phone\":\"0912345678\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Updated Name"))
                .andExpect(jsonPath("$.phone").value("0912345678"))
                .andExpect(jsonPath("$.email").value(email));
        mockMvc.perform(put("/api/v1/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(get("/api/v1/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void promotesACustomerToAdminAndRefusesDemotingTheLastAdmin() throws Exception {
        String adminToken = accessTokenForRole(UserRole.ADMIN);
        User customer = userRepository.saveAndFlush(User.createCustomer(
                "promote-" + UUID.randomUUID() + "@example.com",
                PASSWORD_HASH,
                "Soon Admin",
                null
        ));
        mockMvc.perform(put("/api/v1/admin/users/{id}/role", customer.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.CUSTOMER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/admin/users/{id}/role", customer.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(customer.getId().toString()))
                .andExpect(jsonPath("$.role").value("ADMIN"));
        mockMvc.perform(put("/api/v1/admin/users/not-a-uuid/role")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
        java.util.ArrayList<User> admins = new java.util.ArrayList<>(
                userRepository.findAll().stream()
                        .filter(user -> user.getRole() == UserRole.ADMIN)
                        .toList()
        );
        User remainingAdmin = admins.remove(0);
        for (User extra : admins) {
            extra.assignRole(UserRole.CUSTOMER);
            userRepository.saveAndFlush(extra);
        }
        mockMvc.perform(put("/api/v1/admin/users/{id}/role", remainingAdmin.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"CUSTOMER\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_ADMIN"));
    }

    @Test
    void exposesAverageRatingAndReviewCountOnPublicProductCatalog() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Rated Category " + suffix, "rated-category-" + suffix, null, null
        ));
        Product product = productRepository.saveAndFlush(Product.create(
                "Rated Product " + suffix, "rated-product-" + suffix, null,
                new BigDecimal("50.00"), category.getId()
        ));
        User first = userRepository.saveAndFlush(User.createCustomer(
                "rated-a-" + suffix + "@example.com", PASSWORD_HASH, "Rated A", null
        ));
        User second = userRepository.saveAndFlush(User.createCustomer(
                "rated-b-" + suffix + "@example.com", PASSWORD_HASH, "Rated B", null
        ));
        reviewRepository.saveAndFlush(Review.create(product.getId(), first.getId(), 5, "Great"));
        reviewRepository.saveAndFlush(Review.create(product.getId(), second.getId(), 3, "Ok"));

        mockMvc.perform(get("/api/v1/products/{id}", product.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.averageRating").value(4.00))
                .andExpect(jsonPath("$.reviewCount").value(2));
        mockMvc.perform(get("/api/v1/products").param("keyword", suffix))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(product.getId().toString()))
                .andExpect(jsonPath("$.content[0].averageRating").value(4.00))
                .andExpect(jsonPath("$.content[0].reviewCount").value(2));
        mockMvc.perform(get("/api/v1/products/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound());
        Product unreviewed = productRepository.saveAndFlush(Product.create(
                "Unreviewed Product " + suffix, "unreviewed-product-" + suffix, null,
                new BigDecimal("40.00"), category.getId()
        ));
        mockMvc.perform(get("/api/v1/products/{id}", unreviewed.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.averageRating").value(nullValue()))
                .andExpect(jsonPath("$.reviewCount").value(0));
    }

    @Autowired
    private com.lyrashop.address.service.AddressService addressService;

    @Test
    void defaultAddressSurvivesUnchangedSaveRepeatSelectionAndDeletionOfAnotherDefault() {
        User buyer = completionBuyer();
        var request = new com.lyrashop.address.dto.AddressRequest("Người nhận", "0912345678", "12 Test Street",
                "Phường Bến Nghé", "Quận 1", "TP HCM", true);
        var first = addressService.create(buyer.getId(), request);
        for (int retry = 0; retry < 2; retry++) {
            assertThat(addressService.setDefault(buyer.getId(), first.id()).isDefault()).isTrue();
            assertThat(addressService.update(buyer.getId(), first.id(), request).isDefault()).isTrue();
            assertThat(addressService.list(buyer.getId())).filteredOn(com.lyrashop.address.dto.AddressResponse::isDefault)
                    .extracting(com.lyrashop.address.dto.AddressResponse::id).containsExactly(first.id());
        }
        var second = addressService.create(buyer.getId(), request);
        assertThat(addressService.list(buyer.getId())).filteredOn(com.lyrashop.address.dto.AddressResponse::isDefault)
                .extracting(com.lyrashop.address.dto.AddressResponse::id).containsExactly(second.id());
        var unchecked = new com.lyrashop.address.dto.AddressRequest(request.recipientName(), request.phone(), request.addressLine(),
                request.ward(), request.district(), request.city(), false);
        assertThat(addressService.update(buyer.getId(), second.id(), unchecked).isDefault()).isTrue();
        addressService.delete(buyer.getId(), second.id());
        assertThat(addressService.list(buyer.getId()).getFirst().isDefault()).isTrue();
    }

    @Test
    void concurrentDefaultAddressChangesLeaveExactlyOneDefault() throws Exception {
        User buyer = completionBuyer();
        var start = new java.util.concurrent.CountDownLatch(1);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(4)) {
            var tasks = new java.util.ArrayList<java.util.concurrent.Future<?>>();
            for (int i = 0; i < 4; i++) {
                int number = i;
                tasks.add(pool.submit(() -> {
                    start.await();
                    return addressService.create(buyer.getId(), new com.lyrashop.address.dto.AddressRequest(
                            "Người nhận " + number, "0912345678", "12 Test Street", null, "Quận 1", "TP HCM", true));
                }));
            }
            start.countDown();
            for (var task : tasks) task.get(30, java.util.concurrent.TimeUnit.SECONDS);
        }
        var addresses = addressService.list(buyer.getId());
        assertThat(addresses).hasSize(4);
        assertThat(addresses).filteredOn(com.lyrashop.address.dto.AddressResponse::isDefault).hasSize(1);
    }

    @Test
    void concurrentQrRequestsWithDifferentKeysCreateOnlyOneOrderAndOneReservation() throws Exception {
        var fixture = completionCart();
        var start = new java.util.concurrent.CountDownLatch(1);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(4)) {
            var tasks = new java.util.ArrayList<java.util.concurrent.Future<Boolean>>();
            for (int i = 0; i < 4; i++) tasks.add(pool.submit(() -> {
                start.await();
                try {
                    orderService.create(fixture.buyer().getId(), fixture.request(), UUID.randomUUID().toString());
                    return true;
                } catch (com.lyrashop.order.service.PendingSepayOrderException expected) { return false; }
            }));
            start.countDown();
            int created = 0;
            for (var task : tasks) if (task.get(30, java.util.concurrent.TimeUnit.SECONDS)) created++;
            assertThat(created).isEqualTo(1);
        }
        var orders = orderService.listForUser(fixture.buyer().getId());
        assertThat(orders).hasSize(1);
        assertThat(productVariantRepository.findById(fixture.variantId()).orElseThrow().getStock()).isEqualTo(9);
        assertThat(orderEmailCount(orders.getFirst().id(), "ORDER_PLACED")).isEqualTo(1);
        orderService.cancel(fixture.buyer().getId(), orders.getFirst().id(), "Đặt lại");
        var replacement = orderService.create(fixture.buyer().getId(), fixture.request(), UUID.randomUUID().toString());
        assertThat(replacement.id()).isNotEqualTo(orders.getFirst().id());
        assertThat(productVariantRepository.findById(fixture.variantId()).orElseThrow().getStock()).isEqualTo(9);
    }

    @Test
    void concurrentRetriesWithTheSameKeyReturnTheSameQrOrder() throws Exception {
        var fixture = completionCart();
        String key = UUID.randomUUID().toString();
        var start = new java.util.concurrent.CountDownLatch(1);
        java.util.Set<UUID> ids = new java.util.HashSet<>();
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(4)) {
            var tasks = new java.util.ArrayList<java.util.concurrent.Future<UUID>>();
            for (int i = 0; i < 4; i++) tasks.add(pool.submit(() -> {
                start.await(); return orderService.create(fixture.buyer().getId(), fixture.request(), key).id();
            }));
            start.countDown();
            for (var task : tasks) ids.add(task.get(30, java.util.concurrent.TimeUnit.SECONDS));
        }
        assertThat(ids).hasSize(1);
        assertThat(productVariantRepository.findById(fixture.variantId()).orElseThrow().getStock()).isEqualTo(9);
        assertThat(orderEmailCount(ids.iterator().next(), "ORDER_PLACED")).isEqualTo(1);
    }

    @Test
    void duplicateQrCheckoutReturnsAnExplicitConflictWithoutConsumingOtherCartItems() throws Exception {
        var fixture = expiringSepayCase();
        String body = "{\"shippingAddress\":\"12 Test Street\",\"shippingPhone\":\"0912345678\",\"paymentMethod\":\"SEPAY\"}";
        mockMvc.perform(post("/api/v1/orders").header(HttpHeaders.AUTHORIZATION, "Bearer " + fixture.token())
                        .header("Idempotency-Key", UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PENDING_SEPAY_ORDER"));
        mockMvc.perform(post("/api/v1/orders").header(HttpHeaders.AUTHORIZATION, "Bearer " + fixture.token())
                        .header("Idempotency-Key", fixture.idempotencyKey()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(fixture.orderId().toString()));
        assertThat(productVariantRepository.findById(fixture.variantId()).orElseThrow().getStock()).isEqualTo(2);
    }

    @Test
    void shippingRecipientIsPersistedAndDoesNotFollowLaterProfileChanges() throws Exception {
        var fixture = completionCart();
        var order = orderService.create(fixture.buyer().getId(), fixture.request(), UUID.randomUUID().toString());
        var buyer = userRepository.findById(fixture.buyer().getId()).orElseThrow();
        buyer.updateProfile("Tên chủ tài khoản đã đổi", "0912345678");
        userRepository.saveAndFlush(buyer);
        assertThat(orderService.get(order.id()).shippingRecipientName()).isEqualTo("Người nhận khác");
        assertThat(shopOrderRepository.findById(order.id()).orElseThrow().getShippingRecipientName()).isEqualTo("Người nhận khác");
        orderService.cancel(buyer.getId(), order.id(), "Đặt lại từ client cũ");
        var legacy = new com.lyrashop.order.dto.CreateOrderRequest("12 Test Street", "0912345678", null, "COD", null,
                false, null, 0, fixture.request().cartItemIds(), null);
        var fallback = orderService.create(buyer.getId(), legacy, UUID.randomUUID().toString());
        assertThat(fallback.shippingRecipientName()).isEqualTo("Tên chủ tài khoản đã đổi");
    }

    @Test
    void recipientNameIsValidatedAndReturnedByCustomerAndAdminApis() throws Exception {
        var fixture = completionCart();
        String token = accessTokenService.issue(fixture.buyer()).value();
        var body = new java.util.HashMap<String, Object>();
        body.put("shippingAddress", "12 Test Street");
        body.put("shippingPhone", "0912345678");
        body.put("paymentMethod", "COD");
        body.put("cartItemIds", fixture.request().cartItemIds());
        body.put("shippingRecipientName", "A".repeat(256));
        mockMvc.perform(post("/api/v1/orders").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest());
        assertThat(productVariantRepository.findById(fixture.variantId()).orElseThrow().getStock()).isEqualTo(10);
        body.put("shippingRecipientName", "  Người nhận quà  ");
        var created = mockMvc.perform(post("/api/v1/orders").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.shippingRecipientName").value("Người nhận quà"))
                .andReturn();
        String orderId = objectMapper.readTree(created.getResponse().getContentAsByteArray()).path("id").asText();
        mockMvc.perform(get("/api/v1/orders/{id}", orderId).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.shippingRecipientName").value("Người nhận quà"));
        mockMvc.perform(get("/api/v1/admin/orders/{id}", orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.ADMIN)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.shippingRecipientName").value("Người nhận quà"));
    }

    private User completionBuyer() {
        return userRepository.saveAndFlush(User.createCustomer("completion-" + UUID.randomUUID() + "@example.test",
                PASSWORD_HASH, "Chủ tài khoản", null));
    }

    private CompletionCart completionCart() throws Exception {
        User buyer = completionBuyer();
        String suffix = UUID.randomUUID().toString();
        var category = categoryRepository.saveAndFlush(Category.create("Completion", "completion-" + suffix, null, null));
        var product = productRepository.saveAndFlush(Product.create("Completion", "completion-" + suffix, null,
                new BigDecimal("100000"), category.getId()));
        var variant = productVariantRepository.saveAndFlush(ProductVariant.create(product.getId(), "COMPLETION-" + suffix,
                "M", "Black", new BigDecimal("100000"), 10));
        var cart = new org.springframework.transaction.support.TransactionTemplate(transactionManager).execute(status -> {
            var row = com.lyrashop.cart.entity.Cart.create(buyer.getId());
            entityManager.persist(row);
            entityManager.flush();
            var item = com.lyrashop.cart.entity.CartItem.create(row.getId(), variant.getId(), 1);
            entityManager.persist(item);
            entityManager.flush();
            return item.getId();
        });
        var request = new com.lyrashop.order.dto.CreateOrderRequest("12 Test Street", "0912345678", null, "SEPAY", null,
                false, null, 0, List.of(cart), "  Người nhận khác  ");
        return new CompletionCart(buyer, variant.getId(), request);
    }

    private record CompletionCart(User buyer, UUID variantId, com.lyrashop.order.dto.CreateOrderRequest request) {}

    @Test
    void createsCodOrderFromCartDecrementsStockAndRestoresItOnCancel() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Order Category " + suffix, "order-category-" + suffix, null, null
        ));
        Product product = productRepository.saveAndFlush(Product.create(
                "Order Product " + suffix, "order-product-" + suffix, null,
                new BigDecimal("50.00"), category.getId()
        ));
        ProductVariant variant = productVariantRepository.saveAndFlush(ProductVariant.create(
                product.getId(), "ORDER-" + suffix, "M", "Black", new BigDecimal("55.00"), 4
        ));
        String customerToken = accessTokenForRole(UserRole.CUSTOMER);
        mockMvc.perform(post("/api/v1/cart/items")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "variantId", variant.getId(),
                                "quantity", 2
                        ))))
                .andExpect(status().isCreated());
        var created = mockMvc.perform(post("/api/v1/orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "shippingAddress", "12 Test Street",
                                "shippingPhone", "0900000000",
                                "paymentMethod", "COD"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.paymentMethod").value("COD"))
                .andExpect(jsonPath("$.paymentStatus").value("UNPAID"))
                .andExpect(jsonPath("$.paymentUrl").doesNotExist())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andReturn();
        String orderId = objectMapper.readTree(created.getResponse().getContentAsByteArray()).path("id").asText();
        entityManager.clear();
        assertThat(productVariantRepository.findById(variant.getId()).orElseThrow().getStock()).isEqualTo(2);
        mockMvc.perform(get("/api/v1/cart")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(jsonPath("$.items").isEmpty());
        mockMvc.perform(put("/api/v1/orders/{id}/cancel", orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Customer changed their mind\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        entityManager.clear();
        assertThat(productVariantRepository.findById(variant.getId()).orElseThrow().getStock()).isEqualTo(4);
        mockMvc.perform(post("/api/v1/cart/items")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "variantId", variant.getId(),
                                "quantity", 1
                        ))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "shippingAddress", "12 Test Street",
                                "shippingPhone", "0900000000",
                                "paymentMethod", "VNPAY"
                        ))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void qrCheckoutKeepsCartUntilEveryPaymentConfirmationPathAndPreservesLaterAdditions() throws Exception {
        for (String route : List.of("MANUAL", "WEBHOOK", "API", "RECONCILIATION")) {
            var fixture = expiringSepayCase();
            mockMvc.perform(get("/api/v1/cart").header(HttpHeaders.AUTHORIZATION, "Bearer " + fixture.token()))
                    .andExpect(jsonPath("$.items.length()").value(1))
                    .andExpect(jsonPath("$.items[0].quantity").value(1));
            mockMvc.perform(post("/api/v1/orders").header(HttpHeaders.AUTHORIZATION, "Bearer " + fixture.token())
                            .header("Idempotency-Key", fixture.idempotencyKey()).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"shippingAddress\":\"12 Test Street\",\"shippingPhone\":\"0900000000\",\"paymentMethod\":\"SEPAY\"}"))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(fixture.orderId().toString()));
            assertThat(productVariantRepository.findById(fixture.variantId()).orElseThrow().getStock()).isEqualTo(2);

            var original = productVariantRepository.findById(fixture.variantId()).orElseThrow();
            var laterVariant = productVariantRepository.saveAndFlush(ProductVariant.create(original.getProductId(),
                    "LATER-" + UUID.randomUUID(), "L", "White", new BigDecimal("100000.00"), 5));
            for (UUID variantId : List.of(fixture.variantId(), laterVariant.getId())) {
                mockMvc.perform(post("/api/v1/cart/items").header(HttpHeaders.AUTHORIZATION, "Bearer " + fixture.token())
                                .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(
                                        Map.of("variantId", variantId, "quantity", 1))))
                        .andExpect(status().isCreated());
            }
            if ("MANUAL".equals(route)) orderService.confirmSepayPayment(fixture.orderId());
            else if ("API".equals(route)) {
                var transaction = new SepayApiTransaction(UUID.randomUUID(), fixture.code(), fixture.code(),
                        "1017588888", fixture.amount(), "in", Instant.now());
                sepayPaymentService.confirmFromApi(fixture.orderId(), transaction);
                sepayPaymentService.confirmFromApi(fixture.orderId(), transaction);
            } else {
                long transactionId = java.util.concurrent.ThreadLocalRandom.current().nextLong(1000000, Long.MAX_VALUE);
                String body = objectMapper.writeValueAsString(Map.of("id", transactionId,
                        "code", "WEBHOOK".equals(route) ? fixture.code() : "LYRA0000000000000000",
                        "accountNumber", "1017588888", "transferAmount", fixture.amount().longValueExact(), "transferType", "in"));
                String timestamp = Long.toString(Instant.now().getEpochSecond());
                for (int retry = 0; retry < 2; retry++) {
                    sepayPaymentService.receive(body.getBytes(java.nio.charset.StandardCharsets.UTF_8), timestamp, sepaySignature(timestamp, body));
                }
                if ("RECONCILIATION".equals(route)) {
                    UUID adminId = UUID.fromString(jwtDecoder.decode(accessTokenForRole(UserRole.ADMIN)).getSubject());
                    var request = new ResolveSepayReconciliationRequest(Action.CONFIRM_PAYMENT, fixture.orderId(), "Checked incoming transfer", null);
                    for (int retry = 0; retry < 2; retry++) {
                        sepayReconciliationService.resolve(Source.WEBHOOK, Long.toString(transactionId), adminId, request);
                    }
                }
            }
            assertThat(shopOrderRepository.findById(fixture.orderId()).orElseThrow().getPaymentStatus().name()).as(route).isEqualTo("PAID");
            mockMvc.perform(get("/api/v1/cart").header(HttpHeaders.AUTHORIZATION, "Bearer " + fixture.token()))
                    .andExpect(jsonPath("$.items.length()").value(2))
                    .andExpect(jsonPath("$.items[0].variantId").value(fixture.variantId().toString()))
                    .andExpect(jsonPath("$.items[0].quantity").value(1))
                    .andExpect(jsonPath("$.items[1].variantId").value(laterVariant.getId().toString()))
                    .andExpect(jsonPath("$.items[1].quantity").value(1));
        }
    }

    @Test
    void qrPaymentDoesNotRemoveAnItemDeletedAndAddedAgainAfterCheckout() throws Exception {
        var fixture = expiringSepayCase();
        mockMvc.perform(delete("/api/v1/cart").header(HttpHeaders.AUTHORIZATION, "Bearer " + fixture.token()))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/v1/cart/items").header(HttpHeaders.AUTHORIZATION, "Bearer " + fixture.token())
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(
                                Map.of("variantId", fixture.variantId(), "quantity", 1))))
                .andExpect(status().isCreated());
        orderService.confirmSepayPayment(fixture.orderId());
        mockMvc.perform(get("/api/v1/cart").header(HttpHeaders.AUTHORIZATION, "Bearer " + fixture.token()))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].quantity").value(1));
    }

    @Test
    void cancellingAnUnpaidQrCheckoutKeepsItsCartAndReleasesStock() throws Exception {
        var fixture = expiringSepayCase();
        orderService.cancel(fixture.userId(), fixture.orderId(), "Return to cart");
        mockMvc.perform(get("/api/v1/cart").header(HttpHeaders.AUTHORIZATION, "Bearer " + fixture.token()))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].quantity").value(1));
        assertThat(productVariantRepository.findById(fixture.variantId()).orElseThrow().getStock()).isEqualTo(3);
    }

    @Test
    void adminCanConfirmSepayTransferAfterCheckingBankAccount() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Manual SePay " + suffix, "manual-sepay-" + suffix, null, null));
        Product product = productRepository.saveAndFlush(Product.create(
                "Manual SePay product " + suffix, "manual-sepay-product-" + suffix, null,
                new BigDecimal("100000.00"), category.getId()));
        ProductVariant variant = productVariantRepository.saveAndFlush(ProductVariant.create(
                product.getId(), "MANUAL-SEPAY-" + suffix, "M", "Black", new BigDecimal("100000.00"), 2));
        String customerToken = accessTokenForRole(UserRole.CUSTOMER);
        mockMvc.perform(post("/api/v1/cart/items")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("variantId", variant.getId(), "quantity", 1))))
                .andExpect(status().isCreated());
        var created = mockMvc.perform(post("/api/v1/orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "shippingAddress", "12 Test Street", "shippingPhone", "0900000000",
                                "paymentMethod", "SEPAY"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.expiresAt").isNotEmpty())
                .andExpect(jsonPath("$.sepay.paymentCode").isNotEmpty())
                .andReturn();
        String orderId = objectMapper.readTree(created.getResponse().getContentAsByteArray()).path("id").asText();
        mockMvc.perform(post("/api/v1/admin/orders/{id}/sepay/confirm-payment", orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isForbidden());
        String adminToken = accessTokenForRole(UserRole.ADMIN);
        mockMvc.perform(get("/api/v1/admin/orders/{id}", orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(jsonPath("$.sepay.paymentCode").isNotEmpty());
        mockMvc.perform(post("/api/v1/admin/orders/{id}/sepay/confirm-payment", orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("PAID"));
        mockMvc.perform(post("/api/v1/admin/orders/{id}/sepay/confirm-payment", orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isConflict());
    }

    @Test
    @Transactional
    void sepayExpiryMigrationGrantsGraceAndPreservesExistingDeadlinesAndPaidOrders() {
        User user = userRepository.saveAndFlush(User.createCustomer("expiry-migration-" + UUID.randomUUID()
                + "@example.com", PASSWORD_HASH, "Migration buyer", null));
        ShopOrder legacy = ShopOrder.create(user.getId(), new BigDecimal("130000.00"), PaymentMethod.SEPAY,
                "12 Test Street", "0900000000", null);
        ShopOrder paid = ShopOrder.create(user.getId(), new BigDecimal("130000.00"), PaymentMethod.SEPAY,
                "12 Test Street", "0900000000", null);
        paid.markPaid();
        paid.assignExpiration(Instant.now().minusSeconds(3600));
        ShopOrder existing = ShopOrder.create(user.getId(), new BigDecimal("130000.00"), PaymentMethod.SEPAY,
                "12 Test Street", "0900000000", null);
        Instant existingDeadline = Instant.now().plusSeconds(600).truncatedTo(ChronoUnit.MICROS);
        existing.assignExpiration(existingDeadline);
        shopOrderRepository.saveAllAndFlush(List.of(legacy, paid, existing));
        Instant before = Instant.now();
        new org.springframework.jdbc.datasource.init.ResourceDatabasePopulator(
                new org.springframework.core.io.ClassPathResource("db/migration/V47__expire_unpaid_sepay_orders.sql"))
                .execute(jdbcTemplate.getDataSource());
        entityManager.clear();
        assertThat(shopOrderRepository.findById(legacy.getId()).orElseThrow().getExpiresAt())
                .isBetween(before.plusSeconds(1799), Instant.now().plusSeconds(1801));
        var paidAfter = shopOrderRepository.findById(paid.getId()).orElseThrow();
        assertThat(paidAfter.getExpiresAt()).isNull();
        assertThat(paidAfter.getPaymentStatus().name()).isEqualTo("PAID");
        assertThat(shopOrderRepository.findById(existing.getId()).orElseThrow().getExpiresAt())
                .isEqualTo(existingDeadline);
    }

    @Test
    void sepayReservationExpiresAndRestoresStockVoucherAndCoinsOnlyOnce() throws Exception {
        var fixture = expiringSepayCase();
        assertThat(fixture.deadline()).isBetween(Instant.now().plusSeconds(1750), Instant.now().plusSeconds(1810));
        assertThat(productVariantRepository.findById(fixture.variantId()).orElseThrow().getStock()).isEqualTo(2);
        jdbcTemplate.update("UPDATE orders SET expires_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND WHERE id = ?",
                uuidBytes(fixture.orderId()));
        orderExpirationJob.expirePendingOrders();
        orderService.expirePending(fixture.orderId(), Instant.now());

        var expired = shopOrderRepository.findById(fixture.orderId()).orElseThrow();
        assertThat(expired.getStatus().name()).isEqualTo("CANCELLED");
        assertThat(expired.getPaymentStatus().name()).isEqualTo("UNPAID");
        assertThat(productVariantRepository.findById(fixture.variantId()).orElseThrow().getStock()).isEqualTo(3);
        assertThat(jdbcTemplate.queryForObject("SELECT coin_balance FROM loyalty_accounts WHERE user_id = ?",
                Long.class, uuidBytes(fixture.userId()))).isEqualTo(100L);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM voucher_redemptions WHERE order_id = ?",
                Integer.class, uuidBytes(fixture.orderId()))).isZero();
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM inventory_adjustments WHERE order_id = ? AND movement_type = 'ORDER_EXPIRED'
                """, Integer.class, uuidBytes(fixture.orderId()))).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM loyalty_transactions WHERE order_id = ? AND transaction_type = 'ORDER_REFUND'
                """, Integer.class, uuidBytes(fixture.orderId()))).isEqualTo(1);
        mockMvc.perform(get("/api/v1/orders/{id}", fixture.orderId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fixture.token()))
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.sepay").doesNotExist());
        mockMvc.perform(get("/api/v1/cart").header(HttpHeaders.AUTHORIZATION, "Bearer " + fixture.token()))
                .andExpect(jsonPath("$.items.length()").value(1));
    }

    @Test
    void paidSepayOrdersStayReservedUntilFulfilledInsteadOfExpiring() throws Exception {
        var fixture = expiringSepayCase();
        String adminToken = accessTokenForRole(UserRole.ADMIN);
        mockMvc.perform(post("/api/v1/admin/orders/{id}/sepay/confirm-payment", fixture.orderId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.expiresAt").value(nullValue()));
        orderService.expirePending(fixture.orderId(), Instant.now().plus(2, ChronoUnit.DAYS));

        // Defensive query filtering also protects legacy paid orders with a stale deadline.
        jdbcTemplate.update("UPDATE orders SET expires_at = UTC_TIMESTAMP(6) - INTERVAL 1 DAY WHERE id = ?",
                uuidBytes(fixture.orderId()));
        assertThat(shopOrderRepository.findExpiredPendingIds(Instant.now(), org.springframework.data.domain.PageRequest.of(0, 1000)))
                .doesNotContain(fixture.orderId());
        assertThat(shopOrderRepository.findById(fixture.orderId()).orElseThrow().getPaymentStatus().name()).isEqualTo("PAID");
        assertThat(productVariantRepository.findById(fixture.variantId()).orElseThrow().getStock()).isEqualTo(2);
    }

    @Test
    void manualConfirmationCannotReviveAnOverdueSepayOrder() throws Exception {
        var fixture = expiringSepayCase();
        jdbcTemplate.update("UPDATE orders SET expires_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND WHERE id = ?",
                uuidBytes(fixture.orderId()));
        mockMvc.perform(post("/api/v1/admin/orders/{id}/sepay/confirm-payment", fixture.orderId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.ADMIN)))
                .andExpect(status().isConflict());
        assertThat(shopOrderRepository.findById(fixture.orderId()).orElseThrow().getPaymentStatus().name()).isEqualTo("UNPAID");
        orderService.expirePending(fixture.orderId(), Instant.now());
        assertThat(productVariantRepository.findById(fixture.variantId()).orElseThrow().getStock()).isEqualTo(3);
    }

    @Test
    void lateWebhooksRemainUnappliedAndVisibleForReconciliation() throws Exception {
        var fixture = expiringSepayCase();
        jdbcTemplate.update("UPDATE orders SET expires_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND WHERE id = ?",
                uuidBytes(fixture.orderId()));
        long transactionId = java.util.concurrent.ThreadLocalRandom.current().nextLong(9007199254740992L, Long.MAX_VALUE);
        String body = objectMapper.writeValueAsString(Map.of("id", transactionId, "code", fixture.code(),
                "accountNumber", "1017588888", "transferAmount", fixture.amount().longValueExact(), "transferType", "in"));
        String timestamp = Long.toString(Instant.now().getEpochSecond());
        mockMvc.perform(post("/api/v1/payments/sepay/webhook").contentType(MediaType.APPLICATION_JSON)
                        .header("X-SePay-Timestamp", timestamp).header("X-SePay-Signature", sepaySignature(timestamp, body))
                        .content(body)).andExpect(status().isCreated());
        assertThat(jdbcTemplate.queryForObject("SELECT reason FROM sepay_webhook_transactions WHERE transaction_id = ?",
                String.class, transactionId)).isEqualTo("ORDER_EXPIRED");
        String adminToken = accessTokenForRole(UserRole.ADMIN);
        mockMvc.perform(get("/api/v1/admin/payments/sepay/reconciliation")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.transactionId == '" + transactionId + "')].reason")
                        .value(org.hamcrest.Matchers.hasItem("ORDER_EXPIRED")));
        orderService.expirePending(fixture.orderId(), Instant.now());
        assertThat(shopOrderRepository.findById(fixture.orderId()).orElseThrow().getPaymentStatus().name()).isEqualTo("UNPAID");
        assertThat(productVariantRepository.findById(fixture.variantId()).orElseThrow().getStock()).isEqualTo(3);
    }

    @Test
    void apiPollingRetainsRecentCancelledOrdersForLateTransferReconciliation() throws Exception {
        var fixture = expiringSepayCase();
        jdbcTemplate.update("UPDATE orders SET expires_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND WHERE id = ?",
                uuidBytes(fixture.orderId()));
        orderService.expirePending(fixture.orderId(), Instant.now());
        assertThat(sepayPaymentService.pendingApiPollTargets(1000, Instant.now().minusSeconds(30)))
                .anyMatch(target -> target.orderId().equals(fixture.orderId()));
        UUID transactionId = UUID.randomUUID();
        sepayPaymentService.confirmFromApi(fixture.orderId(), new SepayApiTransaction(transactionId,
                fixture.code(), fixture.code(), "1017588888", fixture.amount(), "in", Instant.now()));
        assertThat(jdbcTemplate.queryForObject("SELECT reason FROM sepay_api_transactions WHERE transaction_id = ?",
                String.class, transactionId.toString())).isEqualTo("ORDER_NOT_PAYABLE");
        jdbcTemplate.update("UPDATE orders SET updated_at = UTC_TIMESTAMP(6) - INTERVAL 2 DAY WHERE id = ?",
                uuidBytes(fixture.orderId()));
        assertThat(sepayPaymentService.pendingApiPollTargets(1000, Instant.now().minusSeconds(30)))
                .noneMatch(target -> target.orderId().equals(fixture.orderId()));
    }

    @Test
    void concurrentExpirationAndManualPaymentDoNotReleasePaidStockOrRestoreItTwice() throws Exception {
        var fixture = expiringSepayCase();
        CyclicBarrier barrier = new CyclicBarrier(2);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            var payment = executor.submit(() -> {
                await(barrier);
                try { orderService.confirmSepayPayment(fixture.orderId()); }
                catch (com.lyrashop.order.service.InvalidOrderStatusException ignored) { }
            });
            var expiration = executor.submit(() -> {
                await(barrier);
                orderService.expirePending(fixture.orderId(), fixture.deadline().plusSeconds(1));
            });
            payment.get(15, TimeUnit.SECONDS);
            expiration.get(15, TimeUnit.SECONDS);
        }
        var order = shopOrderRepository.findById(fixture.orderId()).orElseThrow();
        int stock = productVariantRepository.findById(fixture.variantId()).orElseThrow().getStock();
        if ("PAID".equals(order.getPaymentStatus().name())) {
            assertThat(order.getStatus().name()).isEqualTo("PENDING");
            assertThat(stock).isEqualTo(2);
        } else {
            assertThat(order.getStatus().name()).isEqualTo("CANCELLED");
            assertThat(stock).isEqualTo(3);
        }
    }

    @Test
    void failedCodDeliveryCanBeRetriedWithoutRestockingOrPrematurelyTakingPayment() throws Exception {
        var fixture = shippingDeliveryCase(PaymentMethod.COD);
        String admin = accessTokenForRole(UserRole.ADMIN);
        postDelivery(admin, fixture.orderId(), "fail", "Không liên hệ được khách", "DELIVERY_FAILED");
        assertThat(productVariantRepository.findById(fixture.variantId()).orElseThrow().getStock()).isEqualTo(2);
        assertThat(shopOrderRepository.findById(fixture.orderId()).orElseThrow().getPaymentStatus().name()).isEqualTo("UNPAID");
        assertThat(jdbcTemplate.queryForObject("SELECT coin_balance FROM loyalty_accounts WHERE user_id = ?",
                Long.class, uuidBytes(fixture.userId()))).isEqualTo(50L);
        mockMvc.perform(put("/api/v1/orders/{id}/confirm-received", fixture.orderId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fixture.token()))
                .andExpect(status().isConflict());
        postDelivery(admin, fixture.orderId(), "retry", "Khách đã hẹn nhận", "SHIPPING");
        postDelivery(admin, fixture.orderId(), "fail", "Khách vắng nhà", "DELIVERY_FAILED");
        assertThat(shopOrderRepository.findById(fixture.orderId()).orElseThrow().getDeliveryFailureCount()).isEqualTo(2);
        postDelivery(admin, fixture.orderId(), "retry", "Hẹn lần cuối", "SHIPPING");
        mockMvc.perform(put("/api/v1/admin/orders/{id}/status", fixture.orderId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DELIVERED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.paymentStatus").value("PAID"))
                .andExpect(jsonPath("$.returnEligible").value(true));
        assertThat(productVariantRepository.findById(fixture.variantId()).orElseThrow().getStock()).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM loyalty_transactions WHERE order_id = ? AND transaction_type = 'ORDER_EARN'
                """, Integer.class, uuidBytes(fixture.orderId()))).isEqualTo(1);
    }

    @Test
    void returnedCodShipmentReleasesInventoryVoucherAndCoinsOnlyWhenWarehouseReceivesIt() throws Exception {
        var fixture = shippingDeliveryCase(PaymentMethod.COD);
        String admin = accessTokenForRole(UserRole.ADMIN);
        postDelivery(admin, fixture.orderId(), "fail", "x".repeat(400), "DELIVERY_FAILED");
        postDelivery(admin, fixture.orderId(), "return-to-shop", "Khách từ chối nhận", "RETURNING_TO_SHOP");
        assertThat(productVariantRepository.findById(fixture.variantId()).orElseThrow().getStock()).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM voucher_redemptions WHERE order_id = ?",
                Integer.class, uuidBytes(fixture.orderId()))).isEqualTo(1);
        postDelivery(admin, fixture.orderId(), "receive-return", "Kho đã kiểm đếm đủ hàng", "RETURNED_TO_SHOP");
        var returned = shopOrderRepository.findById(fixture.orderId()).orElseThrow();
        assertThat(returned.getPaymentStatus().name()).isEqualTo("UNPAID");
        assertThat(returned.getReturnedToShopAt()).isNotNull();
        assertThat(returned.getReturnStatus()).isNull();
        assertThat(productVariantRepository.findById(fixture.variantId()).orElseThrow().getStock()).isEqualTo(3);
        assertThat(jdbcTemplate.queryForObject("SELECT coin_balance FROM loyalty_accounts WHERE user_id = ?",
                Long.class, uuidBytes(fixture.userId()))).isEqualTo(100L);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM voucher_redemptions WHERE order_id = ?",
                Integer.class, uuidBytes(fixture.orderId()))).isZero();
        mockMvc.perform(post("/api/v1/admin/orders/{id}/refunds", fixture.orderId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":1,\"reference\":\"COD-UNPAID-REFUND\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/v1/orders/{id}", fixture.orderId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fixture.token()))
                .andExpect(jsonPath("$.status").value("RETURNED_TO_SHOP"))
                .andExpect(jsonPath("$.returnToShopReason").value("Khách từ chối nhận"))
                .andExpect(jsonPath("$.returnEligible").value(false));
    }

    @Test
    void paidShipmentReturnRequiresASeparateRefundAndIsExcludedFromRevenueAndTierSpend() throws Exception {
        var fixture = shippingDeliveryCase(PaymentMethod.SEPAY);
        String admin = accessTokenForRole(UserRole.ADMIN);
        postDelivery(admin, fixture.orderId(), "fail", "Khách từ chối nhận", "DELIVERY_FAILED");
        postDelivery(admin, fixture.orderId(), "return-to-shop", "Đơn vị vận chuyển đang hoàn về", "RETURNING_TO_SHOP");
        mockMvc.perform(post("/api/v1/admin/orders/{id}/refunds", fixture.orderId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("amount", fixture.amount(), "reference", "EARLY-" + fixture.orderId()))))
                .andExpect(status().isConflict());
        postDelivery(admin, fixture.orderId(), "receive-return", "Đã nhận đủ hàng hoàn", "RETURNED_TO_SHOP");
        assertThat(shopOrderRepository.findById(fixture.orderId()).orElseThrow().getPaymentStatus().name()).isEqualTo("PAID");
        assertThat(shopOrderRepository.sumPaidTotalByUserId(fixture.userId())).isZero();
        assertThat(shopOrderRepository.findActionableForAdmin(org.springframework.data.domain.PageRequest.of(0, 1000)))
                .anyMatch(order -> order.getId().equals(fixture.orderId()));
        BigDecimal firstRefund = new BigDecimal("20000.00");
        for (var amount : List.of(firstRefund, fixture.amount().subtract(firstRefund))) {
            mockMvc.perform(post("/api/v1/admin/orders/{id}/refunds", fixture.orderId())
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("amount", amount, "reference", "REF-" + UUID.randomUUID()))))
                    .andExpect(status().isOk());
        }
        var refunded = shopOrderRepository.findById(fixture.orderId()).orElseThrow();
        assertThat(refunded.getStatus().name()).isEqualTo("RETURNED_TO_SHOP");
        assertThat(refunded.getPaymentStatus().name()).isEqualTo("REFUNDED");
        assertThat(refunded.getRefundedAmount()).isEqualByComparingTo(fixture.amount());
        assertThat(productVariantRepository.findById(fixture.variantId()).orElseThrow().getStock()).isEqualTo(3);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM loyalty_transactions WHERE order_id = ? AND transaction_type = 'ORDER_REFUND'
                """, Integer.class, uuidBytes(fixture.orderId()))).isEqualTo(1);
        assertThat(shopOrderRepository.findActionableForAdmin(org.springframework.data.domain.PageRequest.of(0, 1000)))
                .noneMatch(order -> order.getId().equals(fixture.orderId()));
    }

    @Test
    void deliveryReturnCannotBeBypassedByStatusUpdatesOrCustomerActions() throws Exception {
        var fixture = shippingDeliveryCase(PaymentMethod.COD);
        String admin = accessTokenForRole(UserRole.ADMIN);
        mockMvc.perform(put("/api/v1/admin/orders/{id}/status", fixture.orderId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RETURNED_TO_SHOP\"}"))
                .andExpect(status().isConflict());
        for (String action : List.of("fail", "retry", "return-to-shop", "receive-return")) {
            mockMvc.perform(post("/api/v1/admin/orders/{id}/delivery/" + action, fixture.orderId())
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + fixture.token()).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"reason\":\"Customer action\"}"))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(post("/api/v1/admin/orders/{id}/delivery/receive-return", fixture.orderId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Không được nhảy bước\"}"))
                .andExpect(status().isConflict());
        assertThat(productVariantRepository.findById(fixture.variantId()).orElseThrow().getStock()).isEqualTo(2);
    }

    @Test
    void concurrentWarehouseReceiptsRestoreStockAndLoyaltyOnlyOnce() throws Exception {
        var fixture = shippingDeliveryCase(PaymentMethod.SEPAY);
        orderService.updateDelivery(fixture.orderId(), DeliveryAction.FAIL, "Không giao được");
        orderService.updateDelivery(fixture.orderId(), DeliveryAction.RETURN_TO_SHOP, "Hoàn về kho");
        CyclicBarrier barrier = new CyclicBarrier(2);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Boolean> receive = () -> {
                await(barrier);
                try {
                    orderService.updateDelivery(fixture.orderId(), DeliveryAction.RECEIVE_RETURN, "Đã nhận đủ");
                    return true;
                } catch (com.lyrashop.order.service.InvalidOrderStatusException expected) { return false; }
            };
            var first = executor.submit(receive);
            var second = executor.submit(receive);
            assertThat(List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        }
        assertThat(productVariantRepository.findById(fixture.variantId()).orElseThrow().getStock()).isEqualTo(3);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM inventory_adjustments WHERE order_id = ? AND movement_type = 'SHIPMENT_RETURN_RECEIVED'
                """, Integer.class, uuidBytes(fixture.orderId()))).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT coin_balance FROM loyalty_accounts WHERE user_id = ?",
                Long.class, uuidBytes(fixture.userId()))).isEqualTo(100L);
    }

    private void postDelivery(String admin, UUID orderId, String action, String reason, String expected) throws Exception {
        mockMvc.perform(post("/api/v1/admin/orders/{id}/delivery/" + action, orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", reason))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(expected));
    }

    private ExpiringSepayCase shippingDeliveryCase(PaymentMethod method) throws Exception {
        var fixture = reservingOrder(method.name());
        if (method == PaymentMethod.SEPAY) orderService.confirmSepayPayment(fixture.orderId());
        for (String status : List.of("CONFIRMED", "PROCESSING", "SHIPPING")) {
            orderService.updateStatus(fixture.orderId(), status);
        }
        return fixture;
    }

    private ExpiringSepayCase expiringSepayCase() throws Exception {
        return reservingOrder("SEPAY");
    }

    @Test
    void orderPlacementQueuesOneEmailAndIdempotentReplayDoesNotCreateAnother() throws Exception {
        var fixture = reservingOrder("SEPAY");
        assertThat(orderEmailCount(fixture.orderId())).isEqualTo(1);
        String recipient = userRepository.findById(fixture.userId()).orElseThrow().getEmail();
        var row = jdbcTemplate.queryForMap("""
                SELECT recipient, subject, body, status FROM email_outbox WHERE event_key LIKE ?
                """, "order:" + fixture.orderId() + ":event:%");
        assertThat(row.get("recipient")).isEqualTo(recipient);
        assertThat(row.get("status")).isEqualTo("PENDING");
        assertThat(row.get("body").toString()).contains("https://shop.example.test/orders/" + fixture.orderId(), "Chưa thanh toán");
        mockMvc.perform(post("/api/v1/orders").header(HttpHeaders.AUTHORIZATION, "Bearer " + fixture.token())
                        .header("Idempotency-Key", fixture.idempotencyKey()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("shippingAddress", "12 Test Street",
                                "shippingPhone", "0900000000", "paymentMethod", "SEPAY", "voucherCode", "LYRA10", "loyaltyCoins", 50))))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(fixture.orderId().toString()));
        assertThat(orderEmailCount(fixture.orderId())).isEqualTo(1);
        org.mockito.Mockito.verifyNoInteractions(orderMailSender);
    }

    @Test
    void orderChangeAndNotificationAreRolledBackTogether() throws Exception {
        var fixture = reservingOrder("COD");
        assertThatThrownBy(() -> new TransactionTemplate(transactionManager).executeWithoutResult(transaction -> {
            orderService.updateStatus(fixture.orderId(), "CONFIRMED");
            throw new IllegalStateException("Abort the simulated business transaction");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(shopOrderRepository.findById(fixture.orderId()).orElseThrow().getStatus().name()).isEqualTo("PENDING");
        assertThat(orderEmailCount(fixture.orderId())).isEqualTo(1);
        assertThat(orderEmailCount(fixture.orderId(), "CONFIRMED")).isZero();
    }

    @Test
    void identicalTrackingUpdatesAndRepeatedExpirationDoNotCreateDuplicateEmails() throws Exception {
        var fixture = reservingOrder("COD");
        Instant eta = Instant.now().plusSeconds(86400).truncatedTo(ChronoUnit.MICROS);
        orderService.updateTracking(fixture.orderId(), "Test carrier", "TRACK-001", "https://example.test/track", eta);
        orderService.updateTracking(fixture.orderId(), "Test carrier", "TRACK-001", "https://example.test/track", eta);
        assertThat(orderEmailCount(fixture.orderId(), "TRACKING_ASSIGNED")).isEqualTo(1);
        orderService.expirePending(fixture.orderId(), fixture.deadline().plusSeconds(1));
        orderService.expirePending(fixture.orderId(), fixture.deadline().plusSeconds(1));
        assertThat(orderEmailCount(fixture.orderId(), "EXPIRED")).isEqualTo(1);
        assertThat(orderEmailCount(fixture.orderId())).isEqualTo(3);
    }

    @Test
    void deliveryReturnAndRefundEmailsReflectEachCommittedBusinessEvent() throws Exception {
        var fixture = shippingDeliveryCase(PaymentMethod.SEPAY);
        orderService.updateDelivery(fixture.orderId(), DeliveryAction.FAIL, "Không giao được");
        orderService.updateDelivery(fixture.orderId(), DeliveryAction.RETURN_TO_SHOP, "Khách từ chối nhận");
        orderService.updateDelivery(fixture.orderId(), DeliveryAction.RECEIVE_RETURN, "Kho đã nhận đủ hàng");
        UUID admin = UUID.fromString(jwtDecoder.decode(accessTokenForRole(UserRole.ADMIN)).getSubject());
        orderService.refundOrder(fixture.orderId(), admin, new com.lyrashop.order.dto.RefundOrderRequest(
                fixture.amount(), "MAIL-REF-" + UUID.randomUUID(), "Đã chuyển khoản hoàn"));
        for (String event : List.of("ORDER_PLACED", "PAYMENT_CONFIRMED", "CONFIRMED", "PROCESSING", "SHIPPING",
                "DELIVERY_FAILED", "RETURNING_TO_SHOP", "RETURNED_TO_SHOP", "REFUNDED")) {
            assertThat(orderEmailCount(fixture.orderId(), event)).as(event).isEqualTo(1);
        }
        assertThat(orderEmailCount(fixture.orderId())).isEqualTo(9);
    }

    @Test
    void customerReturnApprovalReceiptAndRefundEachCreateAnOrderEmail() throws Exception {
        var fixture = shippingDeliveryCase(PaymentMethod.COD);
        orderService.updateStatus(fixture.orderId(), "DELIVERED");
        var order = shopOrderRepository.findById(fixture.orderId()).orElseThrow();
        var request = new com.lyrashop.order.dto.ReturnRequest("Không vừa size",
                List.of(new com.lyrashop.order.dto.ReturnRequest.Item(order.getItems().getFirst().getId(), 1)), List.of());
        orderService.requestReturn(fixture.userId(), fixture.orderId(), request);
        orderService.approveReturn(fixture.orderId(), "Chấp nhận trả hàng");
        orderService.receiveReturn(fixture.orderId(), "Đã nhận hàng");
        UUID admin = UUID.fromString(jwtDecoder.decode(accessTokenForRole(UserRole.ADMIN)).getSubject());
        orderService.refundOrder(fixture.orderId(), admin, new com.lyrashop.order.dto.RefundOrderRequest(
                order.getTotalAmount().subtract(order.getShippingFee()).subtract(order.getGiftWrapFee()),
                "MAIL-RETURN-" + UUID.randomUUID(), "Đã hoàn tiền hàng"));
        for (String event : List.of("DELIVERED", "RETURN_REQUESTED", "RETURN_APPROVED", "RETURN_RECEIVED", "REFUNDED")) {
            assertThat(orderEmailCount(fixture.orderId(), event)).as(event).isEqualTo(1);
        }
    }

    @Test
    void cancelledAndResubmittedReturnRequestsAreDistinctNotificationEvents() throws Exception {
        var fixture = shippingDeliveryCase(PaymentMethod.COD);
        orderService.updateStatus(fixture.orderId(), "DELIVERED");
        var order = shopOrderRepository.findById(fixture.orderId()).orElseThrow();
        var request = new com.lyrashop.order.dto.ReturnRequest("Không vừa size",
                List.of(new com.lyrashop.order.dto.ReturnRequest.Item(order.getItems().getFirst().getId(), 1)), List.of());
        orderService.requestReturn(fixture.userId(), fixture.orderId(), request);
        orderService.cancelReturn(fixture.userId(), fixture.orderId());
        orderService.requestReturn(fixture.userId(), fixture.orderId(), request);
        orderService.rejectReturn(fixture.orderId(), "Không đáp ứng điều kiện");
        assertThat(orderEmailCount(fixture.orderId(), "RETURN_REQUESTED")).isEqualTo(2);
        assertThat(orderEmailCount(fixture.orderId(), "RETURN_CANCELLED")).isEqualTo(1);
        assertThat(orderEmailCount(fixture.orderId(), "RETURN_REJECTED")).isEqualTo(1);
    }

    @Test
    void concurrentEmailDeliveryWorkersSendTheSamePendingEmailOnlyOnce() throws Exception {
        var fixture = reservingOrder("COD");
        long id = jdbcTemplate.queryForObject("SELECT id FROM email_outbox WHERE event_key LIKE ?", Long.class,
                "order:" + fixture.orderId() + ":event:%");
        CyclicBarrier barrier = new CyclicBarrier(2);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Runnable deliver = () -> { await(barrier); emailOutboxService.deliver(id); };
            var first = executor.submit(deliver);
            var second = executor.submit(deliver);
            first.get(15, TimeUnit.SECONDS);
            second.get(15, TimeUnit.SECONDS);
        }
        org.mockito.Mockito.verify(orderMailSender, org.mockito.Mockito.times(1))
                .send(org.mockito.ArgumentMatchers.any(org.springframework.mail.SimpleMailMessage.class));
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM email_outbox WHERE id = ?", String.class, id))
                .isEqualTo("SENT");
    }

    @Test
    void smtpOutageKeepsTheOrderIntactAndRespectsBackoffBeforeRetrying() throws Exception {
        var fixture = reservingOrder("COD");
        long id = jdbcTemplate.queryForObject("SELECT id FROM email_outbox WHERE event_key LIKE ?", Long.class,
                "order:" + fixture.orderId() + ":event:%");
        org.mockito.Mockito.doThrow(new org.springframework.mail.MailSendException("SMTP unavailable"))
                .doNothing().when(orderMailSender).send(org.mockito.ArgumentMatchers.any(org.springframework.mail.SimpleMailMessage.class));
        emailOutboxService.deliver(id);
        emailOutboxService.deliver(id);
        org.mockito.Mockito.verify(orderMailSender, org.mockito.Mockito.times(1))
                .send(org.mockito.ArgumentMatchers.any(org.springframework.mail.SimpleMailMessage.class));
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM email_outbox WHERE id = ?", String.class, id))
                .isEqualTo("PENDING");
        jdbcTemplate.update("UPDATE email_outbox SET next_attempt_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND WHERE id = ?", id);
        emailOutboxService.deliver(id);
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM email_outbox WHERE id = ?", String.class, id))
                .isEqualTo("SENT");
        assertThat(shopOrderRepository.findById(fixture.orderId()).orElseThrow().getStatus().name()).isEqualTo("PENDING");
        assertThat(productVariantRepository.findById(fixture.variantId()).orElseThrow().getStock()).isEqualTo(2);
    }

    @Test
    void duplicateEventKeysCannotOverwriteOrRequeueAnAlreadySentEmail() throws Exception {
        String key = "test-order-event:" + UUID.randomUUID();
        emailOutboxService.enqueueOnce(key, "shop@example.test", "buyer@example.test", "Original subject", "Original body");
        long id = jdbcTemplate.queryForObject("SELECT id FROM email_outbox WHERE event_key = ?", Long.class, key);
        emailOutboxService.deliver(id);
        CyclicBarrier barrier = new CyclicBarrier(2);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Runnable retry = () -> {
                await(barrier);
                emailOutboxService.enqueueOnce(key, "other@example.test", "other-buyer@example.test", "Changed subject", "Changed body");
            };
            var first = executor.submit(retry);
            var second = executor.submit(retry);
            first.get(15, TimeUnit.SECONDS);
            second.get(15, TimeUnit.SECONDS);
        }
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM email_outbox WHERE event_key = ?", Integer.class, key)).isEqualTo(1);
        var row = jdbcTemplate.queryForMap("SELECT recipient, subject, body, status FROM email_outbox WHERE id = ?", id);
        assertThat(row.get("recipient")).isEqualTo("buyer@example.test");
        assertThat(row.get("body")).isEqualTo("Original body");
        assertThat(row.get("status")).isEqualTo("SENT");
    }

    private int orderEmailCount(UUID orderId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM email_outbox WHERE event_key LIKE ?", Integer.class,
                "order:" + orderId + ":event:%");
    }

    private int orderEmailCount(UUID orderId, String event) {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM email_outbox e JOIN tracking_events t
                  ON e.event_key = CONCAT('order:', ?, ':event:', t.id)
                WHERE t.order_id = ? AND t.status = ?
                """, Integer.class, orderId.toString(), uuidBytes(orderId), event);
    }

    private ExpiringSepayCase reservingOrder(String paymentMethod) throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create("Expiry " + suffix, "expiry-" + suffix, null, null));
        Product product = productRepository.saveAndFlush(Product.create("Expiry product", "expiry-product-" + suffix,
                null, new BigDecimal("100000.00"), category.getId()));
        ProductVariant variant = productVariantRepository.saveAndFlush(ProductVariant.create(product.getId(),
                "EXPIRY-" + suffix, "M", "Black", new BigDecimal("100000.00"), 3));
        String token = accessTokenForRole(UserRole.CUSTOMER);
        UUID userId = UUID.fromString(jwtDecoder.decode(token).getSubject());
        mockMvc.perform(post("/api/v1/me/loyalty/check-in").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/cart/items").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("variantId", variant.getId(), "quantity", 1))))
                .andExpect(status().isCreated());
        String idempotencyKey = UUID.randomUUID().toString();
        var created = mockMvc.perform(post("/api/v1/orders").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("shippingAddress", "12 Test Street",
                                "shippingPhone", "0900000000", "paymentMethod", paymentMethod, "voucherCode", "LYRA10", "loyaltyCoins", 50))))
                .andExpect(status().isCreated()).andReturn();
        var order = objectMapper.readTree(created.getResponse().getContentAsByteArray());
        return new ExpiringSepayCase(UUID.fromString(order.path("id").asText()), variant.getId(), userId,
                token, order.path("sepay").path("paymentCode").asText(), order.path("totalAmount").decimalValue(),
                Instant.parse(order.path("expiresAt").asText()), idempotencyKey);
    }

    private record ExpiringSepayCase(UUID orderId, UUID variantId, UUID userId, String token,
            String code, BigDecimal amount, Instant deadline, String idempotencyKey) {}

    @Test
    void sepayQrWebhookValidatesSignatureAmountAndDuplicate() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "SePay Category " + suffix, "sepay-category-" + suffix, null, null));
        Product product = productRepository.saveAndFlush(Product.create(
                "SePay Product " + suffix, "sepay-product-" + suffix, null,
                new BigDecimal("100000.00"), category.getId()));
        ProductVariant variant = productVariantRepository.saveAndFlush(ProductVariant.create(
                product.getId(), "SEPAY-" + suffix, "M", "Black", new BigDecimal("100000.00"), 2));
        String customerToken = accessTokenForRole(UserRole.CUSTOMER);
        mockMvc.perform(get("/api/v1/payments/sepay/status"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(true));
        mockMvc.perform(post("/api/v1/cart/items")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("variantId", variant.getId(), "quantity", 1))))
                .andExpect(status().isCreated());
        var created = mockMvc.perform(post("/api/v1/orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "shippingAddress", "12 Test Street", "shippingPhone", "0900000000",
                                "paymentMethod", "SEPAY"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentStatus").value("UNPAID"))
                .andExpect(jsonPath("$.sepay.paymentCode").isNotEmpty())
                .andExpect(jsonPath("$.sepay.qrUrl").value(containsStringIgnoringCase("vietqr.app")))
                .andReturn();
        var order = objectMapper.readTree(created.getResponse().getContentAsByteArray());
        String orderId = order.path("id").asText();
        String code = order.path("sepay").path("paymentCode").asText();
        assertThat(code).matches("LYRA[0-9A-F]{16}");
        mockMvc.perform(get("/api/v1/orders/{id}", orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(jsonPath("$.sepay.paymentCode").value(code));

        String timestamp = Long.toString(Instant.now().getEpochSecond());
        String wrongAmount = objectMapper.writeValueAsString(Map.of(
                "id", 900001, "code", code, "accountNumber", "1017588888",
                "transferAmount", 1, "transferType", "in"));
        mockMvc.perform(post("/api/v1/payments/sepay/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-SePay-Timestamp", timestamp)
                        .header("X-SePay-Signature", "sha256=" + "0".repeat(64))
                        .content(wrongAmount))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/payments/sepay/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-SePay-Timestamp", timestamp)
                        .header("X-SePay-Signature", sepaySignature(timestamp, wrongAmount))
                        .content(wrongAmount))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.success").value(true));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reason FROM sepay_webhook_transactions WHERE transaction_id = 900001", String.class))
                .isEqualTo("AMOUNT_MISMATCH");
        mockMvc.perform(get("/api/v1/cart").header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(jsonPath("$.items.length()").value(1));
        String wrongAccount = objectMapper.writeValueAsString(Map.of(
                "id", 900003, "code", code, "accountNumber", "0000000000",
                "transferAmount", order.path("sepay").path("amount").decimalValue().longValueExact(),
                "transferType", "in"));
        mockMvc.perform(post("/api/v1/payments/sepay/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-SePay-Timestamp", timestamp)
                        .header("X-SePay-Signature", sepaySignature(timestamp, wrongAccount))
                        .content(wrongAccount))
                .andExpect(status().isCreated());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reason FROM sepay_webhook_transactions WHERE transaction_id = 900003", String.class))
                .isEqualTo("ACCOUNT_MISMATCH");
        String paid = objectMapper.writeValueAsString(Map.of(
                "id", 900002, "code", code.substring(0, 12), "content", "Thanh toan " + code,
                "accountNumber", "1017588888",
                "transferAmount", order.path("sepay").path("amount").decimalValue().longValueExact(),
                "transferType", "in"));
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/v1/payments/sepay/webhook")
                            .contentType(MediaType.APPLICATION_JSON)
                            .header("X-SePay-Timestamp", timestamp)
                            .header("X-SePay-Signature", sepaySignature(timestamp, paid))
                            .content(paid))
                    .andExpect(status().isCreated());
        }
        assertThat(jdbcTemplate.queryForObject(
                "SELECT CONCAT(outcome, ':', COALESCE(reason, '')) FROM sepay_webhook_transactions WHERE transaction_id = 900002",
                String.class)).isEqualTo("APPLIED:");
        mockMvc.perform(get("/api/v1/orders/{id}", orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(jsonPath("$.paymentStatus").value("PAID"))
                .andExpect(jsonPath("$.sepay").doesNotExist());
        mockMvc.perform(get("/api/v1/cart").header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(jsonPath("$.items.length()").value(0));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sepay_webhook_transactions WHERE transaction_id = 900002", Integer.class))
                .isEqualTo(1);
        String late = objectMapper.writeValueAsString(Map.of(
                "id", 900004, "code", code, "accountNumber", "1017588888",
                "transferAmount", order.path("sepay").path("amount").decimalValue().longValueExact(),
                "transferType", "in"));
        mockMvc.perform(post("/api/v1/payments/sepay/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-SePay-Timestamp", timestamp)
                        .header("X-SePay-Signature", sepaySignature(timestamp, late))
                        .content(late))
                .andExpect(status().isCreated());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reason FROM sepay_webhook_transactions WHERE transaction_id = 900004", String.class))
                .isEqualTo("ORDER_NOT_PAYABLE");
        assertThat(orderEmailCount(UUID.fromString(orderId), "PAYMENT_CONFIRMED")).isEqualTo(1);
        assertThat(orderEmailCount(UUID.fromString(orderId))).isEqualTo(2);
    }

    private static String sepaySignature(String timestamp, String body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("integration-test-sepay-secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] digest = mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8));
        return "sha256=" + HexFormat.of().formatHex(digest);
    }

    @Test
    void sepayApiReconciliationRequiresMatchingAmountAndDeduplicatesTransaction() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "SePay API Category " + suffix, "sepay-api-category-" + suffix, null, null));
        Product product = productRepository.saveAndFlush(Product.create(
                "SePay API Product " + suffix, "sepay-api-product-" + suffix, null,
                new BigDecimal("100000.00"), category.getId()));
        ProductVariant variant = productVariantRepository.saveAndFlush(ProductVariant.create(
                product.getId(), "SEPAY-API-" + suffix, "M", "Black", new BigDecimal("100000.00"), 2));
        String customerToken = accessTokenForRole(UserRole.CUSTOMER);
        mockMvc.perform(post("/api/v1/cart/items")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("variantId", variant.getId(), "quantity", 1))))
                .andExpect(status().isCreated());
        var created = mockMvc.perform(post("/api/v1/orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("shippingAddress", "12 Test Street",
                                "shippingPhone", "0900000000", "paymentMethod", "SEPAY"))))
                .andExpect(status().isCreated()).andReturn();
        var order = objectMapper.readTree(created.getResponse().getContentAsByteArray());
        UUID orderId = UUID.fromString(order.path("id").asText());
        String code = order.path("sepay").path("paymentCode").asText();
        BigDecimal amount = order.path("sepay").path("amount").decimalValue();
        Instant now = Instant.now();

        UUID wrongId = UUID.randomUUID();
        sepayPaymentService.confirmFromApi(orderId, new SepayApiTransaction(wrongId, code, code,
                "1017588888", BigDecimal.ONE, "in", now));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reason FROM sepay_api_transactions WHERE transaction_id = ?", String.class, wrongId.toString()))
                .isEqualTo("AMOUNT_MISMATCH");
        mockMvc.perform(get("/api/v1/orders/{id}", orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(jsonPath("$.paymentStatus").value("UNPAID"));

        UUID paidId = UUID.randomUUID();
        var transaction = new SepayApiTransaction(paidId, code, code, "1017588888", amount, "in", now);
        sepayPaymentService.confirmFromApi(orderId, transaction);
        sepayPaymentService.confirmFromApi(orderId, transaction);
        mockMvc.perform(get("/api/v1/orders/{id}", orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(jsonPath("$.paymentStatus").value("PAID"));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sepay_api_transactions WHERE transaction_id = ?", Integer.class, paidId.toString()))
                .isEqualTo(1);
        assertThat(orderEmailCount(orderId, "PAYMENT_CONFIRMED")).isEqualTo(1);
    }

    @Test
    void resolvesAnUnknownSepayCodeAndKeepsAnImmutableAuditTrail() throws Exception {
        var fixture = reconciliationCase(Source.WEBHOOK, "UNKNOWN_CODE");
        UUID orderId = fixture.order().getId();
        String adminToken = accessTokenForRole(UserRole.ADMIN);
        String path = "/api/v1/admin/payments/sepay/reconciliation/WEBHOOK/" + fixture.transactionId() + "/resolve";
        String body = objectMapper.writeValueAsString(Map.of("action", "CONFIRM_PAYMENT",
                "orderId", orderId, "note", "Verified bank statement"));

        for (int retry = 0; retry < 2; retry++) {
            mockMvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.action").value("CONFIRM_PAYMENT"))
                    .andExpect(jsonPath("$.orderId").value(orderId.toString()));
        }
        assertThat(shopOrderRepository.findById(orderId).orElseThrow().getPaymentStatus().name()).isEqualTo("PAID");
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM tracking_events WHERE order_id = ? AND status = 'PAYMENT_CONFIRMED'
                """, Integer.class, uuidBytes(orderId))).isEqualTo(1);
        assertThat(orderEmailCount(orderId, "PAYMENT_CONFIRMED")).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT CONCAT(outcome, ':', reason) FROM sepay_webhook_transactions WHERE transaction_id = ?
                """, String.class, fixture.transactionId())).isEqualTo("RESOLVED:UNKNOWN_CODE");
        assertThat(sepayPaymentService.reconciliation()).noneMatch(row ->
                fixture.transactionId().equals(String.valueOf(row.get("transactionId"))));
        mockMvc.perform(get("/api/v1/admin/payments/sepay/reconciliation/resolved")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.transactionId == '" + fixture.transactionId() + "')].resolvedBy")
                        .value(org.hamcrest.Matchers.hasItem(jwtDecoder.decode(adminToken).getSubject())));
        mockMvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"DISMISS\",\"note\":\"Changed decision\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void recordsApiReconciliationRefundWithoutChangingAnUnpaidOrder() throws Exception {
        var fixture = reconciliationCase(Source.API, "AMOUNT_MISMATCH");
        String adminToken = accessTokenForRole(UserRole.ADMIN);
        String path = "/api/v1/admin/payments/sepay/reconciliation/API/" + fixture.transactionId() + "/resolve";
        mockMvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"REFUND_RECORDED\",\"note\":\"Bank refund sent\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"REFUND_RECORDED\",\"note\":\"Bank refund sent\",\"reference\":\"BANK-REF-001\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reference").value("BANK-REF-001"));
        assertThat(shopOrderRepository.findById(fixture.order().getId()).orElseThrow().getPaymentStatus().name())
                .isEqualTo("UNPAID");
        assertThat(jdbcTemplate.queryForObject("SELECT outcome FROM sepay_api_transactions WHERE transaction_id = ?",
                String.class, fixture.transactionId())).isEqualTo("RESOLVED");
    }

    @Test
    void reconciliationCannotOverrideWrongAmountsOrResolveMissingTransactions() throws Exception {
        var fixture = reconciliationCase(Source.WEBHOOK, "AMOUNT_MISMATCH");
        jdbcTemplate.update("UPDATE sepay_webhook_transactions SET amount = 1 WHERE transaction_id = ?", fixture.transactionId());
        String adminToken = accessTokenForRole(UserRole.ADMIN);
        String base = "/api/v1/admin/payments/sepay/reconciliation/WEBHOOK/";
        mockMvc.perform(post(base + fixture.transactionId() + "/resolve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"CONFIRM_PAYMENT\",\"note\":\"Checked\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(post(base + "9223372036854775807/resolve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"DISMISS\",\"note\":\"Checked\"}"))
                .andExpect(status().isNotFound());
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sepay_reconciliation_resolutions WHERE source = 'WEBHOOK' AND transaction_id = ?
                """, Integer.class, fixture.transactionId())).isZero();
    }

    @Test
    void concurrentReconciliationRetriesApplyPaymentOnlyOnce() throws Exception {
        var fixture = reconciliationCase(Source.API, "ORDER_NOT_PAYABLE");
        UUID adminId = UUID.fromString(jwtDecoder.decode(accessTokenForRole(UserRole.ADMIN)).getSubject());
        var request = new ResolveSepayReconciliationRequest(Action.CONFIRM_PAYMENT, null, "Verified incoming transfer", null);
        CyclicBarrier barrier = new CyclicBarrier(2);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                await(barrier);
                return sepayReconciliationService.resolve(Source.API, fixture.transactionId(), adminId, request);
            });
            var second = executor.submit(() -> {
                await(barrier);
                return sepayReconciliationService.resolve(Source.API, fixture.transactionId(), adminId, request);
            });
            assertThat(first.get(15, TimeUnit.SECONDS)).isEqualTo(second.get(15, TimeUnit.SECONDS));
        }
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM tracking_events WHERE order_id = ? AND status = 'PAYMENT_CONFIRMED'
                """, Integer.class, uuidBytes(fixture.order().getId()))).isEqualTo(1);
        assertThat(orderEmailCount(fixture.order().getId(), "PAYMENT_CONFIRMED")).isEqualTo(1);
    }

    private ReconciliationCase reconciliationCase(Source source, String reason) {
        User user = userRepository.saveAndFlush(User.createCustomer(
                "reconciliation-" + UUID.randomUUID() + "@example.com", PASSWORD_HASH, "Reconciliation buyer", null));
        ShopOrder order = shopOrderRepository.saveAndFlush(ShopOrder.create(user.getId(), new BigDecimal("130000.00"),
                PaymentMethod.SEPAY, "12 Test Street", "0900000000", null));
        var payment = sepayPaymentService.create(order);
        String transactionId = source == Source.API ? UUID.randomUUID().toString()
                : Long.toString(java.util.concurrent.ThreadLocalRandom.current().nextLong(1000000, Long.MAX_VALUE));
        String table = source == Source.API ? "sepay_api_transactions" : "sepay_webhook_transactions";
        jdbcTemplate.update("""
                INSERT INTO %s (transaction_id, payment_code, order_id, account_number, amount, outcome, reason, received_at)
                VALUES (?, ?, ?, '1017588888', 130000, 'RECONCILIATION_REQUIRED', ?, UTC_TIMESTAMP(6))
                """.formatted(table), transactionId, payment.paymentCode(),
                "UNKNOWN_CODE".equals(reason) ? null : uuidBytes(order.getId()), reason);
        return new ReconciliationCase(order, transactionId);
    }

    private record ReconciliationCase(ShopOrder order, String transactionId) {}

    @Test
    @Transactional
    void reportAllocatesVoucherAndLoyaltyDiscountsWithoutLosingCents() {
        var fixture = reportOrder("2.99", "0.00", "0.00", new String[] {"1.00","1.00","1.00"}, new int[] {1,1,1},
                Instant.parse("2040-03-10T01:00:00Z"));
        jdbcTemplate.update("""
                UPDATE orders SET loyalty_coins_used = 1, loyalty_discount_amount = 1,
                    discount_amount = discount_amount + 1, total_amount = total_amount - 1 WHERE id = ?
                """, uuidBytes(fixture.order().getId()));
        var report = dashboardService.report(java.time.LocalDate.parse("2040-03-10"), java.time.LocalDate.parse("2040-03-10"));
        assertThat(report.bestSellers()).hasSize(3);
        assertThat(report.bestSellers().stream().map(com.lyrashop.dashboard.dto.DashboardBestSellerResponse::revenue)
                .reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo("1.99");
        assertThat(report.bestSellers()).extracting(row -> row.revenue().toPlainString())
                .containsExactlyInAnyOrder("0.67", "0.66", "0.66");
        assertThat(report.revenue().paidTotal()).isEqualByComparingTo("1.99");
        assertThat(report.summary().paidOrderCount()).isEqualTo(1);
    }

    @Test
    @Transactional
    void reportSubtractsReceivedUnitsAndAllocatesPartialRefundsToTheReturnedProduct() {
        var fixture = reportOrder("280.00", "30.00", "10.00", new String[] {"100.00","100.00"}, new int[] {2,1},
                Instant.parse("2040-03-10T01:00:00Z"));
        var order = fixture.order();
        UUID requestId = addReportReturn(order, "APPROVED", new int[] {1,0});
        var initial = dashboardService.report(java.time.LocalDate.parse("2040-03-10"), java.time.LocalDate.parse("2040-03-10"));
        assertThat(initial.bestSellers().stream().filter(row -> row.productId().equals(fixture.products().getFirst())).findFirst().orElseThrow().quantitySold())
                .isEqualTo(2);
        jdbcTemplate.update("UPDATE customer_return_requests SET status = 'RECEIVED' WHERE id = ?", uuidBytes(requestId));
        var received = dashboardService.report(java.time.LocalDate.parse("2040-03-10"), java.time.LocalDate.parse("2040-03-10"));
        assertThat(received.bestSellers().stream().filter(row -> row.productId().equals(fixture.products().getFirst())).findFirst().orElseThrow().quantitySold())
                .isEqualTo(1);
        assertThat(received.revenue().paidTotal()).isEqualByComparingTo("280.00");
        jdbcTemplate.update("UPDATE customer_return_requests SET status = 'PARTIALLY_REFUNDED' WHERE id = ?", uuidBytes(requestId));
        jdbcTemplate.update("UPDATE orders SET refunded_amount = 40 WHERE id = ?", uuidBytes(order.getId()));
        var report = dashboardService.report(java.time.LocalDate.parse("2040-03-10"), java.time.LocalDate.parse("2040-03-10"));
        var returned = report.bestSellers().stream().filter(row -> row.productId().equals(fixture.products().getFirst())).findFirst().orElseThrow();
        var retained = report.bestSellers().stream().filter(row -> row.productId().equals(fixture.products().get(1))).findFirst().orElseThrow();
        assertThat(returned.quantitySold()).isEqualTo(1);
        assertThat(returned.revenue()).isEqualByComparingTo("120.00");
        assertThat(retained.quantitySold()).isEqualTo(1);
        assertThat(retained.revenue()).isEqualByComparingTo("80.00");
        assertThat(report.summary().grossPaidTotal()).isEqualByComparingTo("280.00");
        assertThat(report.summary().refundedTotal()).isEqualByComparingTo("40.00");
        assertThat(report.revenue().paidTotal()).isEqualByComparingTo("240.00");
        assertThat(report.series().getFirst().paidTotal()).isEqualByComparingTo("240.00");
    }

    @Test
    @Transactional
    void fullReturnsRemoveProductsButRetainedFeesRemainVisibleUntilRefunded() {
        var fixture = reportOrder("280.00", "30.00", "10.00", new String[] {"100.00","100.00"}, new int[] {2,1},
                Instant.parse("2040-03-10T01:00:00Z"));
        addReportReturn(fixture.order(), "REFUNDED", new int[] {2,1});
        jdbcTemplate.update("UPDATE orders SET refunded_amount = 240 WHERE id = ?", uuidBytes(fixture.order().getId()));
        var report = dashboardService.report(java.time.LocalDate.parse("2040-03-10"), java.time.LocalDate.parse("2040-03-10"));
        assertThat(report.bestSellers()).isEmpty();
        assertThat(report.revenue().paidTotal()).isEqualByComparingTo("40.00");
        jdbcTemplate.update("UPDATE orders SET refunded_amount = total_amount, payment_status = 'REFUNDED' WHERE id = ?",
                uuidBytes(fixture.order().getId()));
        var fullyRefunded = dashboardService.report(java.time.LocalDate.parse("2040-03-10"), java.time.LocalDate.parse("2040-03-10"));
        assertThat(fullyRefunded.summary().grossPaidTotal()).isEqualByComparingTo("280.00");
        assertThat(fullyRefunded.summary().refundedTotal()).isEqualByComparingTo("280.00");
        assertThat(fullyRefunded.revenue().paidTotal()).isZero();
        assertThat(fullyRefunded.revenue().paidOrderCount()).isEqualTo(1);
    }

    @Test
    @Transactional
    void reportsUseVietnameseMidnightBoundariesAndFillEmptyDays() {
        for (String time : List.of("2040-03-09T16:59:59Z", "2040-03-09T17:00:00Z", "2040-03-10T16:59:59Z", "2040-03-10T17:00:00Z")) {
            reportOrder("10.00", "0.00", "0.00", new String[] {"10.00"}, new int[] {1}, Instant.parse(time));
        }
        var legacy = reportOrder("10.00", "0.00", "0.00", new String[] {"10.00"}, new int[] {1}, Instant.parse("2040-03-10T01:00:00Z"));
        jdbcTemplate.update("UPDATE orders SET paid_at = NULL WHERE id = ?", uuidBytes(legacy.order().getId()));
        var earlierOrder = reportOrder("10.00", "0.00", "0.00", new String[] {"10.00"}, new int[] {1}, Instant.parse("2040-03-10T01:00:00Z"));
        jdbcTemplate.update("UPDATE orders SET created_at = ? WHERE id = ?", java.sql.Timestamp.from(Instant.parse("2040-03-09T01:00:00Z")),
                uuidBytes(earlierOrder.order().getId()));
        var day = dashboardService.report(java.time.LocalDate.parse("2040-03-10"), java.time.LocalDate.parse("2040-03-10"));
        assertThat(day.revenue().paidTotal()).isEqualByComparingTo("40.00");
        assertThat(day.revenue().paidOrderCount()).isEqualTo(4);
        assertThat(day.orders().total()).isEqualTo(3);
        assertThat(day.previous().paidTotal()).isEqualByComparingTo("10.00");
        assertThat(day.previous().totalOrders()).isEqualTo(2);
        assertThat(day.series()).hasSize(1);
        var empty = dashboardService.report(java.time.LocalDate.parse("2040-03-12"), java.time.LocalDate.parse("2040-03-14"));
        assertThat(empty.series()).hasSize(3).allSatisfy(row -> assertThat(row.paidTotal()).isZero());
        assertThat(empty.summary().averagePaidOrder()).isNull();
    }

    @Test
    @Transactional
    void cancelledAndWarehouseReturnedPaidOrdersAreExcludedFromReportMoney() {
        for (String status : List.of("CANCELLED", "RETURNED_TO_SHOP")) {
            var fixture = reportOrder("10.00", "0.00", "0.00", new String[] {"10.00"}, new int[] {1}, Instant.parse("2040-03-10T01:00:00Z"));
            jdbcTemplate.update("UPDATE orders SET status = ? WHERE id = ?", status, uuidBytes(fixture.order().getId()));
        }
        var report = dashboardService.report(java.time.LocalDate.parse("2040-03-10"), java.time.LocalDate.parse("2040-03-10"));
        assertThat(report.revenue().paidTotal()).isZero();
        assertThat(report.bestSellers()).isEmpty();
        assertThat(report.orders().total()).isEqualTo(2);
    }

    @Test
    void dashboardReportValidatesDateRangesAndPreservesAuthorization() throws Exception {
        String admin = accessTokenForRole(UserRole.ADMIN);
        mockMvc.perform(get("/api/v1/admin/dashboard").param("from", "2040-03-10").param("to", "2040-03-10"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/dashboard").param("from", "2040-03-10").param("to", "2040-03-10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.CUSTOMER)))
                .andExpect(status().isForbidden());
        for (var range : List.of(new String[] {"2040-03-10", "2040-03-09"}, new String[] {"2040-01-01", "2042-01-01"},
                new String[] {"invalid", "2040-03-10"})) {
            mockMvc.perform(get("/api/v1/admin/dashboard").param("from", range[0]).param("to", range[1])
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin)).andExpect(status().isBadRequest());
        }
        mockMvc.perform(get("/api/v1/admin/dashboard").param("from", "2040-03-10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/admin/dashboard").param("from", "2040-03-10").param("to", "2040-03-10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.period.timezone").value("Asia/Ho_Chi_Minh"))
                .andExpect(jsonPath("$.series.length()").value(1));
    }

    private ReportFixture reportOrder(String total, String shipping, String gift, String[] prices, int[] quantities, Instant paidAt) {
        String suffix = UUID.randomUUID().toString();
        User user = userRepository.saveAndFlush(User.createCustomer("report-" + suffix + "@example.test", PASSWORD_HASH, "Report buyer", null));
        Category category = categoryRepository.saveAndFlush(Category.create("Report category", "report-" + suffix, null, null));
        ShopOrder order = ShopOrder.create(user.getId(), new BigDecimal(total), PaymentMethod.COD, "Report address", "0900000000", null);
        List<UUID> products = new java.util.ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        for (int index = 0; index < prices.length; index++) {
            BigDecimal price = new BigDecimal(prices[index]);
            Product product = productRepository.saveAndFlush(Product.create("Report product " + index, "report-product-" + suffix + "-" + index,
                    null, price, category.getId()));
            ProductVariant variant = productVariantRepository.saveAndFlush(ProductVariant.create(product.getId(),
                    "REPORT-" + suffix + "-" + index, "M", "Black", price, 100));
            BigDecimal amount = price.multiply(BigDecimal.valueOf(quantities[index]));
            order.addItem(com.lyrashop.order.entity.OrderItem.snapshot(variant.getId(), product.getId(), product.getName(),
                    variant.getSku(), "M", "Black", quantities[index], price, amount));
            subtotal = subtotal.add(amount);
            products.add(product.getId());
        }
        order.assignPricing(subtotal, subtotal.add(new BigDecimal(shipping)).add(new BigDecimal(gift)).subtract(new BigDecimal(total)),
                new BigDecimal(shipping), new BigDecimal(gift), new BigDecimal(total), null);
        for (var status : List.of(com.lyrashop.order.entity.OrderStatus.CONFIRMED, com.lyrashop.order.entity.OrderStatus.PROCESSING,
                com.lyrashop.order.entity.OrderStatus.SHIPPING, com.lyrashop.order.entity.OrderStatus.DELIVERED)) order.transitionTo(status);
        order = shopOrderRepository.saveAndFlush(order);
        jdbcTemplate.update("UPDATE orders SET paid_at = ?, created_at = ? WHERE id = ?", java.sql.Timestamp.from(paidAt),
                java.sql.Timestamp.from(paidAt), uuidBytes(order.getId()));
        return new ReportFixture(order, products);
    }

    private UUID addReportReturn(ShopOrder order, String status, int[] quantities) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO customer_return_requests (id, order_id, user_id, status, reason)
                VALUES (?, ?, ?, ?, 'Report test return')
                """, uuidBytes(id), uuidBytes(order.getId()), uuidBytes(order.getUserId()), status);
        for (int index = 0; index < quantities.length; index++) if (quantities[index] > 0) {
            jdbcTemplate.update("INSERT INTO customer_return_items (return_request_id, order_item_id, quantity) VALUES (?, ?, ?)",
                    uuidBytes(id), order.getItems().get(index).getId(), quantities[index]);
        }
        return id;
    }

    private record ReportFixture(ShopOrder order, List<UUID> products) {}

    @Test
    void reportsPaidRevenueOrderCountsAndBestSellersForAdmins() throws Exception {
        String suffix = UUID.randomUUID().toString();
        String adminToken = accessTokenForRole(UserRole.ADMIN);
        mockMvc.perform(get("/api/v1/admin/dashboard"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/dashboard")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenForRole(UserRole.CUSTOMER)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        var beforeResult = mockMvc.perform(get("/api/v1/admin/dashboard")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revenue.paidTotal").exists())
                .andExpect(jsonPath("$.orders.total").exists())
                .andExpect(jsonPath("$.bestSellers").isArray())
                .andReturn();
        var before = objectMapper.readTree(beforeResult.getResponse().getContentAsByteArray());

        Category category = categoryRepository.saveAndFlush(Category.create(
                "Dashboard Category " + suffix, "dashboard-category-" + suffix, null, null
        ));
        Product soldProduct = productRepository.saveAndFlush(Product.create(
                "Dashboard Sold " + suffix, "dashboard-sold-" + suffix, null,
                new BigDecimal("50.00"), category.getId()
        ));
        Product cancelledProduct = productRepository.saveAndFlush(Product.create(
                "Dashboard Cancelled " + suffix, "dashboard-cancelled-" + suffix, null,
                new BigDecimal("80.00"), category.getId()
        ));
        ProductVariant soldVariant = productVariantRepository.saveAndFlush(ProductVariant.create(
                soldProduct.getId(), "DASH-SOLD-" + suffix, "M", "Black", new BigDecimal("55.00"), 10
        ));
        ProductVariant cancelledVariant = productVariantRepository.saveAndFlush(ProductVariant.create(
                cancelledProduct.getId(), "DASH-CANCEL-" + suffix, "L", "White", new BigDecimal("80.00"), 10
        ));

        String buyerToken = accessTokenForRole(UserRole.CUSTOMER);
        mockMvc.perform(post("/api/v1/cart/items")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "variantId", soldVariant.getId(),
                                "quantity", 2
                        ))))
                .andExpect(status().isCreated());
        var delivered = mockMvc.perform(post("/api/v1/orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "shippingAddress", "12 Dashboard Street",
                                "shippingPhone", "0900000001",
                                "paymentMethod", "COD"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String deliveredOrderId = objectMapper.readTree(delivered.getResponse().getContentAsByteArray())
                .path("id")
                .asText();
        for (String status : List.of("CONFIRMED", "PROCESSING", "SHIPPING", "DELIVERED")) {
            mockMvc.perform(put("/api/v1/admin/orders/{id}/status", deliveredOrderId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("status", status))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value(status));
        }

        String cancellingToken = accessTokenForRole(UserRole.CUSTOMER);
        mockMvc.perform(post("/api/v1/cart/items")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cancellingToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "variantId", cancelledVariant.getId(),
                                "quantity", 5
                        ))))
                .andExpect(status().isCreated());
        var cancelled = mockMvc.perform(post("/api/v1/orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cancellingToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "shippingAddress", "34 Dashboard Street",
                                "shippingPhone", "0900000002",
                                "paymentMethod", "COD"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String cancelledOrderId = objectMapper.readTree(cancelled.getResponse().getContentAsByteArray())
                .path("id")
                .asText();
        mockMvc.perform(put("/api/v1/orders/{id}/cancel", cancelledOrderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cancellingToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Customer changed their mind\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        var afterResult = mockMvc.perform(get("/api/v1/admin/dashboard")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn();
        var after = objectMapper.readTree(afterResult.getResponse().getContentAsByteArray());

        assertThat(after.path("revenue").path("paidTotal").decimalValue())
                .isEqualByComparingTo(before.path("revenue").path("paidTotal").decimalValue().add(new BigDecimal("30110.00")));
        assertThat(after.path("revenue").path("paidOrderCount").asLong())
                .isEqualTo(before.path("revenue").path("paidOrderCount").asLong() + 1);
        assertThat(after.path("orders").path("total").asLong())
                .isEqualTo(before.path("orders").path("total").asLong() + 2);
        assertThat(after.path("orders").path("delivered").asLong())
                .isEqualTo(before.path("orders").path("delivered").asLong() + 1);
        assertThat(after.path("orders").path("cancelled").asLong())
                .isEqualTo(before.path("orders").path("cancelled").asLong() + 1);
        assertThat(after.path("orders").path("pending").asLong())
                .isEqualTo(before.path("orders").path("pending").asLong());

        var bestSellers = after.path("bestSellers");
        assertThat(bestSellers.isArray()).isTrue();
        var soldEntry = StreamSupport.stream(bestSellers.spliterator(), false)
                .filter(node -> soldProduct.getId().toString().equals(node.path("productId").asText()))
                .findFirst()
                .orElseThrow();
        assertThat(soldEntry.path("productName").asText()).isEqualTo("Dashboard Sold " + suffix);
        assertThat(soldEntry.path("quantitySold").asLong()).isEqualTo(2);
        assertThat(soldEntry.path("revenue").decimalValue()).isEqualByComparingTo("110.00");
        assertThat(StreamSupport.stream(bestSellers.spliterator(), false)
                .noneMatch(node -> cancelledProduct.getId().toString().equals(node.path("productId").asText())))
                .isTrue();
    }

    @Test
    void resolvesProductSlugOutsideTheFirstCatalogPageAndEnforcesPublicVisibility() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Slug Category " + suffix, "slug-category-" + suffix, null, null));
        Product product = productRepository.saveAndFlush(Product.create(
                "ZZ " + suffix, "slug-target-" + suffix, null, new BigDecimal("55000"), category.getId()));
        ProductVariant variant = productVariantRepository.saveAndFlush(ProductVariant.create(
                product.getId(), "SLUG-" + suffix, "L", "Black", new BigDecimal("55000"), 7));
        var otherProducts = java.util.stream.IntStream.range(0, 101)
                .mapToObj(index -> Product.create("AA " + index + " " + suffix,
                        "slug-other-" + index + "-" + suffix, null, new BigDecimal("50000"), category.getId()))
                .toList();
        productRepository.saveAllAndFlush(otherProducts);
        String firstPage = mockMvc.perform(get("/api/v1/products")
                        .param("keyword", suffix).param("size", "100").param("sort", "name,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(102))
                .andExpect(jsonPath("$.content.length()").value(100))
                .andReturn().getResponse().getContentAsString();
        assertThat(firstPage).doesNotContain(product.getId().toString());
        mockMvc.perform(get("/api/v1/products")
                        .param("keyword", suffix).param("size", "100").param("sort", "name,asc").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(102))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[1].id").value(product.getId().toString()));

        String url = "/api/v1/products/by-slug/" + product.getSlug();
        mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(product.getId().toString()))
                .andExpect(jsonPath("$.name").value(product.getName()))
                .andExpect(jsonPath("$.variants[0].id").value(variant.getId().toString()))
                .andExpect(jsonPath("$.variants[0].stock").value(7));
        mockMvc.perform(get("/api/v1/products/" + product.getId()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/products/by-slug/missing-" + suffix))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/products/by-slug/invalid_slug"))
                .andExpect(status().isNotFound());

        product.deactivate();
        product = productRepository.saveAndFlush(product);
        mockMvc.perform(get(url)).andExpect(status().isNotFound());
        product.activate();
        productRepository.saveAndFlush(product);
        category.deactivate();
        categoryRepository.saveAndFlush(category);
        mockMvc.perform(get(url)).andExpect(status().isNotFound());
    }

    @Test
    void managesCustomerCartQuantityAgainstVariantStock() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Cart Category " + suffix, "cart-category-" + suffix, null, null
        ));
        Product product = productRepository.saveAndFlush(Product.create(
                "Cart Product " + suffix, "cart-product-" + suffix, null,
                new BigDecimal("50.00"), category.getId()
        ));
        ProductVariant variant = productVariantRepository.saveAndFlush(ProductVariant.create(
                product.getId(), "CART-" + suffix, "M", "Black", new BigDecimal("55.00"), 4
        ));
        new TransactionTemplate(transactionManager).executeWithoutResult(ignored ->
                entityManager.persist(com.lyrashop.catalog.product.entity.ProductImage.create(
                        product.getId(), null, "https://example.com/cart-primary.jpg", true, 0)));
        String customerToken = accessTokenForRole(UserRole.CUSTOMER);
        String addBody = objectMapper.writeValueAsString(Map.of(
                "variantId", variant.getId(),
                "quantity", 2
        ));

        mockMvc.perform(get("/api/v1/cart"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/cart/items")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.items[0].sku").value(variant.getSku()))
                .andExpect(jsonPath("$.items[0].productId").value(product.getId().toString()))
                .andExpect(jsonPath("$.items[0].productName").value(product.getName()))
                .andExpect(jsonPath("$.items[0].productSlug").value(product.getSlug()))
                .andExpect(jsonPath("$.items[0].imageUrl").value("https://example.com/cart-primary.jpg"))
                .andExpect(jsonPath("$.items[0].stock").value(4))
                .andExpect(jsonPath("$.totalAmount").value(30110.00));
        mockMvc.perform(post("/api/v1/cart/items")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "variantId", variant.getId(),
                                "quantity", 3
                        ))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));
        variant.adjustInventory(3);
        productVariantRepository.saveAndFlush(variant);
        mockMvc.perform(get("/api/v1/cart")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.items[0].stock").value(3));
        mockMvc.perform(delete("/api/v1/cart")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/cart")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.totalAmount").value(0));
    }

    @Test
    void hidesProductsWhenTheirCategoryIsInactive() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Inactive Parent Category " + suffix,
                "inactive-parent-category-" + suffix,
                null,
                null
        ));
        Product product = productRepository.saveAndFlush(Product.create(
                "Orphaned Public Product " + suffix,
                "orphaned-public-product-" + suffix,
                null,
                new BigDecimal("15.00"),
                category.getId()
        ));
        category.deactivate();
        categoryRepository.saveAndFlush(category);

        mockMvc.perform(get("/api/v1/products").param("keyword", suffix))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(get("/api/v1/products/{id}", product.getId()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
    }

    @Test
    void filtersSortsAndPaginatesThePublicProductCatalog() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category selectedCategory = categoryRepository.saveAndFlush(Category.create(
                "Selected Product Category " + suffix,
                "selected-product-category-" + suffix,
                null,
                null
        ));
        Category otherCategory = categoryRepository.saveAndFlush(Category.create(
                "Other Product Category " + suffix,
                "other-product-category-" + suffix,
                null,
                null
        ));
        Product lowerPrice = productRepository.saveAndFlush(Product.create(
                "Catalog Match Budget " + suffix,
                "catalog-match-budget-" + suffix,
                null,
                new BigDecimal("20.00"),
                selectedCategory.getId()
        ));
        Product higherPrice = productRepository.saveAndFlush(Product.create(
                "Catalog Match Premium " + suffix,
                "catalog-match-premium-" + suffix,
                null,
                new BigDecimal("30.00"),
                selectedCategory.getId()
        ));
        productRepository.saveAndFlush(Product.create(
                "Catalog Match Too Cheap " + suffix,
                "catalog-match-too-cheap-" + suffix,
                null,
                new BigDecimal("10.00"),
                selectedCategory.getId()
        ));
        productRepository.saveAndFlush(Product.create(
                "Catalog Match Other Category " + suffix,
                "catalog-match-other-category-" + suffix,
                null,
                new BigDecimal("25.00"),
                otherCategory.getId()
        ));

        mockMvc.perform(get("/api/v1/products")
                        .param("keyword", "CATALOG MATCH")
                        .param("category", selectedCategory.getSlug().toUpperCase(Locale.ROOT))
                        .param("minPrice", "15.00")
                        .param("maxPrice", "30.00")
                        .param("sort", "price,desc")
                        .param("page", "0")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(higherPrice.getId().toString()))
                .andExpect(jsonPath("$.content[0].basePrice").value(30.0))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2));

        mockMvc.perform(get("/api/v1/products")
                        .param("keyword", "catalog match")
                        .param("category", selectedCategory.getSlug())
                        .param("minPrice", "15")
                        .param("maxPrice", "30")
                        .param("sort", "price,desc")
                        .param("page", "1")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(lowerPrice.getId().toString()))
                .andExpect(jsonPath("$.page").value(1));
    }

    @Test
    void rejectsInvalidPublicProductQueriesWithoutLeakingDetails() throws Exception {
        mockMvc.perform(get("/api/v1/products").param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_PRODUCT_QUERY"))
                .andExpect(jsonPath("$.path").value("/api/v1/products"));

        mockMvc.perform(get("/api/v1/products").param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PRODUCT_QUERY"));

        mockMvc.perform(get("/api/v1/products").param("sort", "id,asc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PRODUCT_QUERY"));

        mockMvc.perform(get("/api/v1/products").param("minPrice", "1e2"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PRODUCT_QUERY"));

        mockMvc.perform(get("/api/v1/products").param("maxPrice", "10000000000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PRODUCT_QUERY"));

        mockMvc.perform(get("/api/v1/products")
                        .param("minPrice", "20.00")
                        .param("maxPrice", "10.00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PRODUCT_QUERY"));

        mockMvc.perform(get("/api/v1/products").param("variantSize", "x".repeat(21)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PRODUCT_QUERY"));

        mockMvc.perform(get("/api/v1/products").param("color", "c".repeat(51)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PRODUCT_QUERY"));
    }

    @Test
    void filtersPublicProductsByActiveVariantSizeAndColor() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Category category = categoryRepository.saveAndFlush(Category.create(
                "Variant Filter Category " + suffix,
                "variant-filter-category-" + suffix,
                null,
                null
        ));
        Product matching = productRepository.saveAndFlush(Product.create(
                "Matching Variant Filter " + suffix,
                "matching-variant-filter-" + suffix,
                null,
                new BigDecimal("40.00"),
                category.getId()
        ));
        Product splitAttributes = productRepository.saveAndFlush(Product.create(
                "Split Variant Filter " + suffix,
                "split-variant-filter-" + suffix,
                null,
                new BigDecimal("41.00"),
                category.getId()
        ));
        Product inactiveVariantOnly = productRepository.saveAndFlush(Product.create(
                "Inactive Variant Filter " + suffix,
                "inactive-variant-filter-" + suffix,
                null,
                new BigDecimal("42.00"),
                category.getId()
        ));
        productVariantRepository.saveAndFlush(ProductVariant.create(
                matching.getId(), "FILTER-M-BLACK-" + suffix, "M", "Black", new BigDecimal("40.00"), 4
        ));
        productVariantRepository.saveAndFlush(ProductVariant.create(
                matching.getId(), "FILTER-L-WHITE-" + suffix, "L", "White", new BigDecimal("41.00"), 2
        ));
        productVariantRepository.saveAndFlush(ProductVariant.create(
                splitAttributes.getId(), "FILTER-M-WHITE-" + suffix, "M", "White", new BigDecimal("41.00"), 3
        ));
        productVariantRepository.saveAndFlush(ProductVariant.create(
                splitAttributes.getId(), "FILTER-L-BLACK-" + suffix, "L", "Black", new BigDecimal("42.00"), 3
        ));
        ProductVariant inactive = productVariantRepository.saveAndFlush(ProductVariant.create(
                inactiveVariantOnly.getId(), "FILTER-M-BLACK-INACTIVE-" + suffix, "M", "Black",
                new BigDecimal("42.00"), 5
        ));
        inactive.deactivate();
        productVariantRepository.saveAndFlush(inactive);

        mockMvc.perform(get("/api/v1/products")
                        .param("keyword", suffix)
                        .param("variantSize", "m")
                        .param("color", "BLACK")
                        .param("sort", "name,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(matching.getId().toString()))
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/v1/products")
                        .param("keyword", suffix)
                        .param("variantSize", "M"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(get("/api/v1/products")
                        .param("keyword", suffix)
                        .param("color", "black")
                        .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.size").value(20));
    }

    @Test
    void startsWithValidatedIdentityMigration() {
        var currentMigration = flyway.info().current();

        assertThat(MYSQL.isRunning()).isTrue();
        assertThat(jdbcTemplate.queryForObject("SELECT 1", Integer.class)).isEqualTo(1);
        assertThat(currentMigration).isNotNull();
        assertThat(currentMigration.getVersion()).isEqualTo(MigrationVersion.fromVersion("54"));
        assertThat(currentMigration.getDescription()).isEqualTo("persist shipping recipient name");
        assertThat(currentMigration.getState()).isEqualTo(MigrationState.SUCCESS);
        assertThat(flyway.validateWithResult().validationSuccessful).isTrue();
        assertThat(flyway.migrate().migrationsExecuted).isZero();

        assertThatThrownBy(flyway::clean)
                .isInstanceOf(FlywayException.class)
                .hasMessageContaining("disabled");

        Integer expectedTables = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM information_schema.tables
                WHERE table_schema = DATABASE()
                  AND table_name IN (
                      'users',
                      'refresh_sessions',
                      'categories',
                      'products',
                      'product_variants',
                      'product_images',
                      'carts',
                      'cart_items',
                      'orders',
                      'order_items',
                      'reviews',
                      'checkout_guards',
                      'flyway_schema_history'
                  )
                """,
                Integer.class
        );
        assertThat(expectedTables).isEqualTo(13);
    }

    @Test
    void additionalVoucherCatalogHasActiveDiscountsAndShippingOffers() {
        var codes = List.of("LYRA20K", "LYRA30K", "LYRA80K", "LYRA100K", "LYRA200K",
                "LYRA5", "LYRA12", "LYRA15", "LYRA20", "SHIP150", "SHIP300", "SHIP500");
        var placeholders = String.join(",", java.util.Collections.nCopies(codes.size(), "?"));
        assertThat(jdbcTemplate.queryForList(
                "SELECT code FROM vouchers WHERE code IN (" + placeholders + ")"
                        + " AND is_active = true AND starts_at <= UTC_TIMESTAMP() AND ends_at > UTC_TIMESTAMP()",
                String.class, codes.toArray())).containsExactlyInAnyOrderElementsOf(codes);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM vouchers WHERE code IN ('LYRA5','LYRA12','LYRA15','LYRA20')"
                        + " AND discount_type = 'PERCENT' AND max_discount_amount > 0",
                Integer.class)).isEqualTo(4);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM vouchers WHERE code IN ('SHIP150','SHIP300','SHIP500')"
                        + " AND voucher_type = 'shipping' AND discount_type = 'FREESHIP' AND discount_value = 0",
                Integer.class)).isEqualTo(3);
    }

    @Test
    @Transactional
    void persistsIdentityEntitiesWithBinaryUuidsAndTokenDigests() {
        String submittedEmail = " Customer." + UUID.randomUUID() + "@Example.COM ";
        String normalizedEmail = submittedEmail.strip().toLowerCase(Locale.ROOT);
        User user = User.createCustomer(submittedEmail, PASSWORD_HASH, " Test Customer ", " ");

        userRepository.saveAndFlush(user);
        UUID userId = user.getId();
        entityManager.clear();

        User storedUser = userRepository.findByEmail(normalizedEmail).orElseThrow();
        assertThat(storedUser.getId()).isEqualTo(userId);
        assertThat(storedUser.getEmail()).isEqualTo(normalizedEmail);
        assertThat(storedUser.getPasswordHash()).isEqualTo(PASSWORD_HASH);
        assertThat(storedUser.getFullName()).isEqualTo("Test Customer");
        assertThat(storedUser.getPhone()).isNull();
        assertThat(storedUser.getRole()).isEqualTo(UserRole.CUSTOMER);
        assertThat(storedUser.isActive()).isTrue();
        assertThat(storedUser.getVersion()).isZero();
        assertThat(storedUser.getCreatedAt()).isNotNull();
        assertThat(storedUser.getUpdatedAt()).isNotNull();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT OCTET_LENGTH(id) FROM users WHERE email = ?",
                Integer.class,
                normalizedEmail
        )).isEqualTo(16);

        String rawToken = rawRefreshToken();
        RefreshTokenDigest tokenDigest = RefreshTokenDigest.fromRawToken(rawToken);
        UUID familyId = UUID.randomUUID();
        Instant expiresAt = Instant.now().plus(7, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MICROS);
        RefreshSession session = RefreshSession.issue(storedUser, familyId, tokenDigest, expiresAt);

        refreshSessionRepository.saveAndFlush(session);
        UUID sessionId = session.getId();
        entityManager.clear();

        RefreshSession storedSession = refreshSessionRepository.findByTokenDigest(tokenDigest).orElseThrow();
        assertThat(storedSession.getId()).isEqualTo(sessionId);
        assertThat(storedSession.getUser().getId()).isEqualTo(userId);
        assertThat(storedSession.getFamilyId()).isEqualTo(familyId);
        assertThat(storedSession.getTokenHash()).containsExactly(tokenDigest.bytes());
        assertThat(storedSession.getExpiresAt()).isEqualTo(expiresAt);
        assertThat(storedSession.getConsumedAt()).isNull();
        assertThat(storedSession.getRevokedAt()).isNull();
        assertThat(storedSession.getCreatedAt()).isNotNull();
        assertThat(storedSession.getVersion()).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT OCTET_LENGTH(id) FROM refresh_sessions WHERE id = ?",
                Integer.class,
                uuidBytes(sessionId)
        )).isEqualTo(16);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT HEX(token_hash) FROM refresh_sessions WHERE id = ?",
                String.class,
                uuidBytes(sessionId)
        )).isEqualTo(HexFormat.of().formatHex(tokenDigest.bytes()).toUpperCase(Locale.ROOT));
    }

    @Test
    @Transactional
    void rejectsCaseInsensitiveDuplicateEmailsAtDatabaseBoundary() {
        String email = "duplicate-" + UUID.randomUUID() + "@example.com";
        userRepository.saveAndFlush(User.createCustomer(email, PASSWORD_HASH, "First Customer", null));

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO users (id, email, password, full_name) VALUES (?, ?, ?, ?)",
                uuidBytes(UUID.randomUUID()),
                email.toUpperCase(Locale.ROOT),
                PASSWORD_HASH,
                "Second Customer"
        ))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_users_email");
    }

    @Test
    @Transactional
    void rejectsUnknownUserRolesAtDatabaseBoundary() {
        assertThatThrownBy(() -> jdbcTemplate.update(
                """
                INSERT INTO users (id, email, password, full_name, role)
                VALUES (?, ?, ?, ?, ?)
                """,
                uuidBytes(UUID.randomUUID()),
                "invalid-role-" + UUID.randomUUID() + "@example.com",
                PASSWORD_HASH,
                "Invalid Role",
                "SUPER_ADMIN"
        ))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("chk_users_role");
    }

    @Test
    void allowsOnlyOneConcurrentRefreshConsumption() throws Exception {
        User user = userRepository.saveAndFlush(User.createCustomer(
                "consume-" + UUID.randomUUID() + "@example.com",
                PASSWORD_HASH,
                "Token Consumer",
                null
        ));
        RefreshTokenDigest tokenDigest = RefreshTokenDigest.fromRawToken(rawRefreshToken());
        RefreshSession session = refreshSessionRepository.saveAndFlush(RefreshSession.issue(
                user,
                UUID.randomUUID(),
                tokenDigest,
                Instant.now().plus(7, ChronoUnit.DAYS)
        ));
        UUID sessionId = session.getId();
        CyclicBarrier startBarrier = new CyclicBarrier(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            var firstAttempt = executor.submit(() -> consumeAfterBarrier(sessionId, startBarrier));
            var secondAttempt = executor.submit(() -> consumeAfterBarrier(sessionId, startBarrier));

            assertThat(List.of(
                    firstAttempt.get(30, TimeUnit.SECONDS),
                    secondAttempt.get(30, TimeUnit.SECONDS)
            )).containsExactlyInAnyOrder(1, 0);
        } finally {
            executor.shutdownNow();
        }

        assertThat(refreshSessionRepository.findActiveByTokenDigest(tokenDigest)).isEmpty();
        RefreshSession consumedSession = refreshSessionRepository.findByTokenDigest(tokenDigest).orElseThrow();
        assertThat(consumedSession.getConsumedAt()).isNotNull();
        assertThat(consumedSession.getConsumedAt()).isAfterOrEqualTo(consumedSession.getCreatedAt());
        assertThat(consumedSession.getVersion()).isEqualTo(1);
    }

    @Test
    @Transactional
    void rejectsDuplicateTokenDigests() {
        User user = userRepository.saveAndFlush(User.createCustomer(
                "duplicate-token-" + UUID.randomUUID() + "@example.com",
                PASSWORD_HASH,
                "Duplicate Token",
                null
        ));
        RefreshTokenDigest tokenDigest = RefreshTokenDigest.fromRawToken(rawRefreshToken());
        Instant expiresAt = Instant.now().plus(7, ChronoUnit.DAYS);

        refreshSessionRepository.saveAndFlush(
                RefreshSession.issue(user, UUID.randomUUID(), tokenDigest, expiresAt)
        );

        assertThatThrownBy(() -> refreshSessionRepository.saveAndFlush(
                RefreshSession.issue(user, UUID.randomUUID(), tokenDigest, expiresAt)
        ))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_refresh_sessions_token_hash");
    }

    @Test
    @Transactional
    void rejectsSessionsThatExpireBeforeCreation() {
        User user = userRepository.saveAndFlush(User.createCustomer(
                "invalid-expiry-" + UUID.randomUUID() + "@example.com",
                PASSWORD_HASH,
                "Invalid Expiry",
                null
        ));

        assertThatThrownBy(() -> refreshSessionRepository.saveAndFlush(RefreshSession.issue(
                user,
                UUID.randomUUID(),
                RefreshTokenDigest.fromRawToken(rawRefreshToken()),
                Instant.now().minus(1, ChronoUnit.MINUTES)
        )))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("chk_refresh_sessions_expiry");
    }

    @Test
    @Transactional
    void excludesExpiredAndInactiveUserSessionsFromActiveOperations() {
        User user = userRepository.saveAndFlush(User.createCustomer(
                "inactive-" + UUID.randomUUID() + "@example.com",
                PASSWORD_HASH,
                "Inactive Customer",
                null
        ));
        RefreshTokenDigest expiredDigest = RefreshTokenDigest.fromRawToken(rawRefreshToken());
        UUID expiredSessionId = UUID.randomUUID();

        assertThat(jdbcTemplate.update(
                """
                INSERT INTO refresh_sessions (
                    id, user_id, family_id, token_hash, created_at, expires_at
                )
                VALUES (
                    ?, ?, ?, ?,
                    TIMESTAMPADD(DAY, -2, CURRENT_TIMESTAMP(6)),
                    TIMESTAMPADD(DAY, -1, CURRENT_TIMESTAMP(6))
                )
                """,
                uuidBytes(expiredSessionId),
                uuidBytes(user.getId()),
                uuidBytes(UUID.randomUUID()),
                expiredDigest.bytes()
        )).isEqualTo(1);
        assertThat(refreshSessionRepository.findActiveByTokenDigest(expiredDigest)).isEmpty();
        assertThat(refreshSessionRepository.consumeIfActive(expiredSessionId)).isZero();

        RefreshTokenDigest inactiveDigest = RefreshTokenDigest.fromRawToken(rawRefreshToken());
        RefreshSession inactiveSession = refreshSessionRepository.saveAndFlush(RefreshSession.issue(
                user,
                UUID.randomUUID(),
                inactiveDigest,
                Instant.now().plus(7, ChronoUnit.DAYS)
        ));
        long initialVersion = user.getVersion();
        Instant initialUpdatedAt = user.getUpdatedAt();

        user.deactivate();
        userRepository.saveAndFlush(user);
        entityManager.clear();

        User inactiveUser = userRepository.findById(user.getId()).orElseThrow();
        assertThat(inactiveUser.isActive()).isFalse();
        assertThat(inactiveUser.getVersion()).isEqualTo(initialVersion + 1);
        assertThat(inactiveUser.getUpdatedAt()).isAfterOrEqualTo(initialUpdatedAt);
        assertThat(refreshSessionRepository.findActiveByTokenDigest(inactiveDigest)).isEmpty();
        assertThat(refreshSessionRepository.consumeIfActive(inactiveSession.getId())).isZero();
    }

    @Test
    @Transactional
    void revokesRefreshFamiliesAndAllUserSessionsAtomically() {
        User user = userRepository.saveAndFlush(User.createCustomer(
                "revoke-" + UUID.randomUUID() + "@example.com",
                PASSWORD_HASH,
                "Revoked Customer",
                null
        ));
        UUID familyId = UUID.randomUUID();
        RefreshTokenDigest firstDigest = RefreshTokenDigest.fromRawToken(rawRefreshToken());
        RefreshTokenDigest secondDigest = RefreshTokenDigest.fromRawToken(rawRefreshToken());
        RefreshTokenDigest otherFamilyDigest =
                RefreshTokenDigest.fromRawToken(rawRefreshToken());
        Instant expiresAt = Instant.now().plus(7, ChronoUnit.DAYS);

        RefreshSession firstFamilySession = refreshSessionRepository.saveAndFlush(
                RefreshSession.issue(user, familyId, firstDigest, expiresAt)
        );
        refreshSessionRepository.saveAndFlush(RefreshSession.issue(user, familyId, secondDigest, expiresAt));
        refreshSessionRepository.saveAndFlush(RefreshSession.issue(
                user,
                UUID.randomUUID(),
                otherFamilyDigest,
                expiresAt
        ));

        assertThat(refreshSessionRepository.revokeFamilyIfActive(familyId)).isEqualTo(2);
        assertThat(refreshSessionRepository.revokeFamilyIfActive(familyId)).isZero();
        assertThat(refreshSessionRepository.findActiveByTokenDigest(firstDigest)).isEmpty();
        assertThat(refreshSessionRepository.findActiveByTokenDigest(secondDigest)).isEmpty();
        assertThat(refreshSessionRepository.consumeIfActive(firstFamilySession.getId())).isZero();
        assertThat(refreshSessionRepository.findActiveByTokenDigest(otherFamilyDigest)).isPresent();

        RefreshSession revokedSession = refreshSessionRepository.findByTokenDigest(firstDigest).orElseThrow();
        assertThat(revokedSession.getRevokedAt()).isNotNull();
        assertThat(revokedSession.getRevokedAt()).isAfterOrEqualTo(revokedSession.getCreatedAt());
        assertThat(revokedSession.getVersion()).isEqualTo(1);

        assertThat(refreshSessionRepository.revokeAllByUserId(user.getId())).isEqualTo(1);
        assertThat(refreshSessionRepository.revokeAllByUserId(user.getId())).isZero();
        assertThat(refreshSessionRepository.findActiveByTokenDigest(otherFamilyDigest)).isEmpty();
    }

    @Test
    @Transactional
    void cascadesSessionsWhenUserIsDeleted() {
        User user = userRepository.saveAndFlush(User.createCustomer(
                "cascade-" + UUID.randomUUID() + "@example.com",
                PASSWORD_HASH,
                "Cascade Customer",
                null
        ));
        byte[] userId = uuidBytes(user.getId());
        RefreshSession validSession = refreshSessionRepository.saveAndFlush(RefreshSession.issue(
                user,
                UUID.randomUUID(),
                RefreshTokenDigest.fromRawToken(rawRefreshToken()),
                Instant.now().plus(7, ChronoUnit.DAYS)
        ));
        byte[] sessionId = uuidBytes(validSession.getId());

        assertThat(jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId)).isEqualTo(1);
        entityManager.clear();

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM refresh_sessions WHERE id = ?",
                Integer.class,
                sessionId
        )).isZero();
    }

    private String registrationJson(
            String email,
            String password,
            String fullName,
            String phone
    ) throws Exception {
        return objectMapper.writeValueAsString(registrationPayload(email, password, fullName, phone));
    }

    private String loginJson(String email, String password) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "email", email,
                "password", password
        ));
    }

    private String categoryJson(
            String name,
            String slug,
            String description,
            Long parentId
    ) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("name", name);
        payload.put("slug", slug);
        payload.put("description", description);
        payload.put("parentId", parentId);
        return objectMapper.writeValueAsString(payload);
    }

    private String updateProductJson(
            String name, String slug, String description, String basePrice,
            Long categoryId, long version
    ) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("name", name);
        payload.put("slug", slug);
        payload.put("description", description);
        payload.put("basePrice", new BigDecimal(basePrice));
        payload.put("categoryId", categoryId);
        payload.put("version", version);
        return objectMapper.writeValueAsString(payload);
    }

    private String productJson(
            String name, String slug, String description, String basePrice, Long categoryId
    ) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("name", name);
        payload.put("slug", slug);
        payload.put("description", description);
        payload.put("basePrice", new BigDecimal(basePrice));
        payload.put("categoryId", categoryId);
        return objectMapper.writeValueAsString(payload);
    }

    private static Map<String, Object> registrationPayload(
            String email,
            String password,
            String fullName,
            String phone
    ) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("email", email);
        payload.put("password", password);
        payload.put("fullName", fullName);
        payload.put("phone", phone);
        return payload;
    }

    private int registerAfterBarrier(String requestBody, CyclicBarrier startBarrier) {
        await(startBarrier);
        try {
            return mockMvc.perform(post("/api/v1/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestBody))
                    .andReturn()
                    .getResponse()
                    .getStatus();
        } catch (Exception exception) {
            throw new IllegalStateException("concurrent registration request failed", exception);
        }
    }

    private int createCategoryAfterBarrier(
            String requestBody,
            String accessToken,
            CyclicBarrier startBarrier
    ) {
        await(startBarrier);
        try {
            return mockMvc.perform(post("/api/v1/admin/categories")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestBody))
                    .andReturn()
                    .getResponse()
                    .getStatus();
        } catch (Exception exception) {
            throw new IllegalStateException("concurrent category request failed", exception);
        }
    }

    private String accessTokenForRole(UserRole role) {
        String email = "role-" + role.name().toLowerCase(Locale.ROOT)
                + "-" + UUID.randomUUID() + "@example.com";
        User user = userRepository.saveAndFlush(User.createCustomer(
                email,
                PASSWORD_HASH,
                "Role Boundary",
                null
        ));
        if (role == UserRole.ADMIN) {
            user.assignRole(UserRole.ADMIN);
            user = userRepository.saveAndFlush(user);
        }
        return accessTokenService.issue(user).value();
    }

    private int consumeAfterBarrier(UUID sessionId, CyclicBarrier startBarrier) {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        Integer result = transaction.execute(status -> {
            await(startBarrier);
            return refreshSessionRepository.consumeIfActive(sessionId);
        });
        if (result == null) {
            throw new IllegalStateException("consume transaction returned no result");
        }
        return result;
    }

    private IssuedAuthentication rotateAfterBarrier(
            String rawToken,
            CyclicBarrier startBarrier
    ) {
        await(startBarrier);
        try {
            return refreshTokenService.refresh(rawToken);
        } catch (InvalidRefreshTokenException exception) {
            return null;
        }
    }

    private static void await(CyclicBarrier barrier) {
        try {
            barrier.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("concurrent consume was interrupted", exception);
        } catch (Exception exception) {
            throw new IllegalStateException("concurrent consume could not start", exception);
        }
    }

    private static byte[] uuidBytes(UUID value) {
        return ByteBuffer.allocate(16)
                .putLong(value.getMostSignificantBits())
                .putLong(value.getLeastSignificantBits())
                .array();
    }

    private static String rawRefreshToken() {
        ByteBuffer entropy = ByteBuffer.allocate(32)
                .putLong(UUID.randomUUID().getMostSignificantBits())
                .putLong(UUID.randomUUID().getLeastSignificantBits())
                .putLong(UUID.randomUUID().getMostSignificantBits())
                .putLong(UUID.randomUUID().getLeastSignificantBits());
        return Base64.getUrlEncoder().withoutPadding().encodeToString(entropy.array());
    }
}
