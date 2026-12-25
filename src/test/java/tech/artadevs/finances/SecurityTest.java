package tech.artadevs.finances;

import java.util.stream.IntStream;
import tech.artadevs.finances.dtos.UserUpdateRequestDto;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import tech.artadevs.finances.dtos.ApiErrorDto;
import tech.artadevs.finances.dtos.FinancialTransactionRequestDto;
import tech.artadevs.finances.dtos.FinancialTransactionResponseDto;
import tech.artadevs.finances.dtos.UserLoginRequestDto;
import tech.artadevs.finances.dtos.UserLoginResponseDto;
import tech.artadevs.finances.dtos.UserRegisterRequestDto;
import tech.artadevs.finances.dtos.UserResponseDto;
import tech.artadevs.finances.repositories.FinancialTransactionRepository;
import tech.artadevs.finances.repositories.UserRepository;

@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SecurityTest extends AbstractIntegrationTest {
    private static final String TRANSACTIONS = "/user/me/transactions";
    private static final String PASSWORD = "password";

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private StringRedisTemplate redis;

    @Autowired
    private FinancialTransactionRepository transactionRepository;

    @BeforeEach
    void setUp() {
        transactionRepository.deleteAll();
        userRepository.deleteAll();
        signUp("first@example.com", 1L);
        signUp("second@example.com", 2L);
    }

    private void signUp(String email, Long accountNumber) {
        ResponseEntity<UserResponseDto> response = restTemplate.postForEntity("/user/signup",
                new UserRegisterRequestDto()
                        .setEmail(email)
                        .setPassword(PASSWORD)
                        .setName("Example User")
                        .setAccountNumber(accountNumber)
                        .setAge(26),
                UserResponseDto.class);
        assertEquals(HttpStatus.OK, response.getStatusCode());
    }

    private <T> ResponseEntity<T> login(String email, String password, Class<T> type) {
        return restTemplate.postForEntity("/auth/login",
                new UserLoginRequestDto().setEmail(email).setPassword(password), type);
    }

    private HttpHeaders authenticate(String email) {
        UserLoginResponseDto response = login(email, PASSWORD, UserLoginResponseDto.class).getBody();
        assertNotNull(response);
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(response.getToken());
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    private Long createTransaction(HttpHeaders headers) {
        FinancialTransactionResponseDto transaction = restTemplate.postForEntity(TRANSACTIONS,
                new HttpEntity<>(new FinancialTransactionRequestDto().setValue(10.0), headers),
                FinancialTransactionResponseDto.class).getBody();
        assertNotNull(transaction);
        return transaction.getId();
    }

    private HttpStatus status(HttpMethod method, String path, Object body, HttpHeaders headers) {
        return HttpStatus.valueOf(restTemplate.exchange(path, method, new HttpEntity<>(body, headers), String.class)
                .getStatusCode().value());
    }

    @Test
    void refusesWhoIsNotLoggedIn() {
        ResponseEntity<ApiErrorDto> response = restTemplate.getForEntity(TRANSACTIONS, ApiErrorDto.class);

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("Authentication required.", response.getBody().getDetail());
    }

    @Test
    void refusesATokenThatIsNotValid() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("not.a.token");

        assertEquals(HttpStatus.UNAUTHORIZED, status(HttpMethod.GET, TRANSACTIONS, null, headers));
    }

    @Test
    void keepsTheLoginOfTheWebsiteInACookieThatScriptsCannotRead() {
        String cookie = login("first@example.com", PASSWORD, String.class).getHeaders()
                .getFirst(HttpHeaders.SET_COOKIE);

        assertNotNull(cookie);
        for (String attribute : new String[] { "HttpOnly", "Secure", "SameSite=Strict", "Path=/", "Max-Age=" }) {
            assertTrue(cookie.contains(attribute), attribute);
        }
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.COOKIE, cookie.split(";")[0]);
        assertEquals(HttpStatus.OK, status(HttpMethod.GET, TRANSACTIONS, null, headers));
    }

    @Test
    void aCookieThatNoLongerWorksDoesNotBlockANewLogin() {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.COOKIE, "__Host-session=not.a.token");

        assertEquals(HttpStatus.UNAUTHORIZED, status(HttpMethod.GET, TRANSACTIONS, null, headers));
        assertEquals(HttpStatus.OK, status(HttpMethod.POST, "/auth/login",
                new UserLoginRequestDto().setEmail("first@example.com").setPassword(PASSWORD), headers));
    }

    @Test
    void removesTheCookieOnLogout() {
        ResponseEntity<Void> response = restTemplate.postForEntity("/auth/logout", null, Void.class);

        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
        String cookie = response.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
        assertNotNull(cookie);
        assertTrue(cookie.startsWith("__Host-session=;") && cookie.contains("Max-Age=0"), cookie);
    }

    @Test
    void hidesTheTransactionsOfOtherUsers() {
        Long id = createTransaction(authenticate("first@example.com"));
        HttpHeaders other = authenticate("second@example.com");
        FinancialTransactionRequestDto change = new FinancialTransactionRequestDto().setValue(1.0);

        assertEquals(HttpStatus.NOT_FOUND, status(HttpMethod.GET, TRANSACTIONS + "/" + id, null, other));
        assertEquals(HttpStatus.NOT_FOUND, status(HttpMethod.PUT, TRANSACTIONS + "/" + id, change, other));
        assertEquals(HttpStatus.NOT_FOUND, status(HttpMethod.DELETE, TRANSACTIONS + "/" + id, null, other));
    }

    @Test
    void hidesDeletedTransactions() {
        HttpHeaders headers = authenticate("first@example.com");
        Long id = createTransaction(headers);

        assertEquals(HttpStatus.NO_CONTENT, status(HttpMethod.DELETE, TRANSACTIONS + "/" + id, null, headers));
        assertEquals(HttpStatus.NOT_FOUND, status(HttpMethod.GET, TRANSACTIONS + "/" + id, null, headers));
        assertEquals(HttpStatus.NOT_FOUND, status(HttpMethod.DELETE, TRANSACTIONS + "/" + id, null, headers));
    }

    @Test
    void blocksTheLoginAfterTooManyFailures() {
        // Not one of the others, as the tests share the count
        signUp("blocked@example.com", 3L);
        for (int i = 0; i < 10; i++) {
            assertEquals(HttpStatus.UNAUTHORIZED,
                    login("blocked@example.com", "wrong password", ApiErrorDto.class).getStatusCode());
        }

        ResponseEntity<ApiErrorDto> blocked = login("blocked@example.com", PASSWORD, ApiErrorDto.class);
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, blocked.getStatusCode());
        assertEquals("900", blocked.getHeaders().getFirst(HttpHeaders.RETRY_AFTER));

        assertEquals(HttpStatus.OK,
                login("second@example.com", PASSWORD, UserLoginResponseDto.class).getStatusCode());
    }

    @Test
    void answersTheRightErrorToBadRequests() {
        HttpHeaders headers = authenticate("second@example.com");

        assertEquals(HttpStatus.BAD_REQUEST, status(HttpMethod.POST, TRANSACTIONS, "{not json", headers));
        assertEquals(HttpStatus.BAD_REQUEST, status(HttpMethod.GET, TRANSACTIONS + "/abc", null, headers));
        assertEquals(HttpStatus.METHOD_NOT_ALLOWED, status(HttpMethod.DELETE, TRANSACTIONS, null, headers));
        assertEquals(HttpStatus.NOT_FOUND, status(HttpMethod.GET, "/nothing-here", null, headers));
    }

    @Test
    void refusesAPasswordThatBcryptCannotTake() {
        UserRegisterRequestDto user = new UserRegisterRequestDto()
                .setEmail("long@example.com")
                .setPassword("ã".repeat(72))
                .setName("Example User")
                .setAccountNumber(3L)
                .setAge(26);

        assertEquals(HttpStatus.BAD_REQUEST, status(HttpMethod.POST, "/user/signup", user, new HttpHeaders()));
    }

    @Test
    void sumsTheValuesWithTwoDecimals() {
        HttpHeaders headers = authenticate("first@example.com");
        for (double value : new double[] { 0.1, 0.2 }) {
            restTemplate.postForEntity(TRANSACTIONS,
                    new HttpEntity<>(new FinancialTransactionRequestDto().setValue(value), headers), String.class);
        }

        ResponseEntity<Double> total = restTemplate.exchange(TRANSACTIONS + "/total", HttpMethod.GET,
                new HttpEntity<>(headers), Double.class);
        assertEquals(0.3, total.getBody());
    }

    @Test
    void onlyAllowsTheKnownWebsites() {
        assertEquals("http://localhost", allowedOrigin("http://localhost"));
        assertNull(allowedOrigin("https://evil.example"));
    }

    private String allowedOrigin(String origin) {
        // The client of Java only sends this header when a system property allows it, so it goes through a raw socket
        return RawHttp.get(restTemplate.getRootUri(), "/health", Map.of("Origin", origin))
                .get("access-control-allow-origin");
    }

    private UserUpdateRequestDto changes(String email, Long accountNumber, String currentPassword) {
        return new UserUpdateRequestDto()
                .setEmail(email)
                .setName("Example User")
                .setAccountNumber(accountNumber)
                .setAge(26)
                .setCurrentPassword(currentPassword);
    }

    @Test
    void anOldTokenDoesNotOpenTheAccountOfWhoTookTheEmail() {
        HttpHeaders old = authenticate("first@example.com");
        assertEquals(HttpStatus.OK,
                status(HttpMethod.PUT, "/user/me", changes("moved@example.com", 1L, PASSWORD), old));
        signUp("first@example.com", 3L);

        assertEquals(HttpStatus.UNAUTHORIZED, status(HttpMethod.GET, "/user/me", null, old));
    }

    @Test
    void aNewPasswordEndsTheOtherLogins() {
        HttpHeaders stolen = authenticate("first@example.com");
        UserUpdateRequestDto update = changes("first@example.com", 1L, PASSWORD).setNewPassword("another password");
        ResponseEntity<String> response = restTemplate.exchange("/user/me", HttpMethod.PUT,
                new HttpEntity<>(update, authenticate("first@example.com")), String.class);
        assertEquals(HttpStatus.OK, response.getStatusCode());

        assertEquals(HttpStatus.UNAUTHORIZED, status(HttpMethod.GET, "/user/me", null, stolen));
        // Who changed it goes on, with the new cookie
        HttpHeaders renewed = new HttpHeaders();
        renewed.add(HttpHeaders.COOKIE, response.getHeaders().getFirst(HttpHeaders.SET_COOKIE).split(";")[0]);
        assertEquals(HttpStatus.OK, status(HttpMethod.GET, "/user/me", null, renewed));
    }

    @Test
    void aTokenDoesNotWorkAfterTheLogout() {
        HttpHeaders headers = authenticate("first@example.com");
        assertEquals(HttpStatus.NO_CONTENT, status(HttpMethod.POST, "/auth/logout", null, headers));
        assertEquals(HttpStatus.UNAUTHORIZED, status(HttpMethod.GET, "/user/me", null, headers));
    }

    @Test
    void asksForThePasswordBeforeChangingOrDeletingTheAccount() {
        HttpHeaders headers = authenticate("first@example.com");
        assertEquals(HttpStatus.BAD_REQUEST,
                status(HttpMethod.PUT, "/user/me", changes("first@example.com", 1L, "wrong password"), headers));
        assertEquals(HttpStatus.BAD_REQUEST,
                status(HttpMethod.DELETE, "/user/me", Map.of("currentPassword", "wrong password"), headers));
        assertEquals(HttpStatus.BAD_REQUEST, status(HttpMethod.DELETE, "/user/me", null, headers));
        assertEquals(HttpStatus.OK, status(HttpMethod.GET, "/user/me", null, headers));
    }

    @Test
    void refusesValuesThatWouldBreakTheTotal() {
        HttpHeaders headers = authenticate("first@example.com");
        for (Object value : new Object[] { "NaN", "Infinity", "-Infinity", 1e308, -1e12 }) {
            assertEquals(HttpStatus.BAD_REQUEST,
                    status(HttpMethod.POST, TRANSACTIONS, Map.of("value", value), headers), value.toString());
        }
        assertEquals(HttpStatus.OK, status(HttpMethod.GET, TRANSACTIONS + "/total", null, headers));
    }

    @Test
    void refusesTextsThatTheDatabaseCannotKeep() {
        UserRegisterRequestDto user = new UserRegisterRequestDto()
                .setEmail("control@example.com").setPassword(PASSWORD).setName("a\u0000b").setAccountNumber(3L)
                .setAge(26);
        assertEquals(HttpStatus.BAD_REQUEST, status(HttpMethod.POST, "/user/signup", user, new HttpHeaders()));
        user.setName("Example").setEmail("a".repeat(60) + "@" + "b".repeat(60) + ".com");
        assertEquals(HttpStatus.BAD_REQUEST, status(HttpMethod.POST, "/user/signup", user, new HttpHeaders()));
    }

    @Test
    void theSameEmailInCapitalsIsNotAnotherAccount() {
        UserRegisterRequestDto user = new UserRegisterRequestDto()
                .setEmail("FIRST@Example.com").setPassword(PASSWORD).setName("Example User").setAccountNumber(3L)
                .setAge(26);
        assertEquals(HttpStatus.CONFLICT, status(HttpMethod.POST, "/user/signup", user, new HttpHeaders()));
        assertEquals(HttpStatus.OK,
                login("First@Example.com", PASSWORD, UserLoginResponseDto.class).getStatusCode());
    }

    @Test
    void aHeaderWithAnotherAddressDoesNotGetPastTheLoginLimit() {
        signUp("spoofed@example.com", 3L);
        UserLoginRequestDto guess = new UserLoginRequestDto().setEmail("spoofed@example.com").setPassword("wrong one");
        HttpStatus last = null;
        for (int i = 0; i < 11; i++) {
            HttpHeaders headers = new HttpHeaders();
            headers.add("X-Forwarded-For", "9.9.9." + i);
            last = status(HttpMethod.POST, "/auth/login", guess, headers);
        }
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, last);
    }

    @Test
    void refusesHugeBodies() {
        UserLoginRequestDto huge = new UserLoginRequestDto().setEmail("a@example.com").setPassword("a".repeat(100_000));
        // In parts, without its size. If it were bigger, the API could hang up before the client ends sending it
        assertEquals(HttpStatus.BAD_REQUEST, status(HttpMethod.POST, "/auth/login", huge, new HttpHeaders()));
    }

    @Test
    void keepsTheLimitOfTransactionsWithSimultaneousRequests() {
        HttpHeaders headers = authenticate("first@example.com");
        long saved = IntStream.range(0, 25).parallel()
                .filter(i -> status(HttpMethod.POST, TRANSACTIONS, Map.of("value", 1), headers) == HttpStatus.OK)
                .count();

        assertEquals(10, saved);
        assertEquals(10, transactionRepository.count());
    }

    @Test
    void doesNotSayHowItLooksForAnAddress() {
        ResponseEntity<ApiErrorDto> response = restTemplate.exchange("/nothing-here", HttpMethod.GET,
                new HttpEntity<>(authenticate("first@example.com")), ApiErrorDto.class);
        assertEquals("Not found.", response.getBody().getDetail());
    }

    private String sessionKey(String email) {
        return "finances:session:" + userRepository.findByEmail(email).orElseThrow().getId();
    }

    private String detail(HttpHeaders headers) {
        return restTemplate.exchange("/user/me", HttpMethod.GET, new HttpEntity<>(headers), ApiErrorDto.class)
                .getBody().getDetail();
    }

    @Test
    void aNewLoginEndsTheOneBefore() {
        HttpHeaders before = authenticate("first@example.com");
        HttpHeaders now = authenticate("first@example.com");
        HttpHeaders someoneElse = authenticate("second@example.com");

        assertEquals("You logged in somewhere else.", detail(before));
        assertEquals(HttpStatus.UNAUTHORIZED, status(HttpMethod.GET, "/user/me", null, before));
        assertEquals(HttpStatus.OK, status(HttpMethod.GET, "/user/me", null, now));
        assertEquals(HttpStatus.OK, status(HttpMethod.GET, "/user/me", null, someoneElse));

        // The old one can't log the new one out
        status(HttpMethod.POST, "/auth/logout", null, before);
        assertEquals(HttpStatus.OK, status(HttpMethod.GET, "/user/me", null, now));
    }

    @Test
    void aLoginEndsWithoutUseAndLastsWhileItIsUsed() {
        HttpHeaders headers = authenticate("first@example.com");
        String key = sessionKey("first@example.com");
        redis.expire(key, Duration.ofSeconds(20));

        assertEquals(HttpStatus.OK, status(HttpMethod.GET, "/user/me", null, headers));
        assertTrue(redis.getExpire(key) > 1700, "using it gives half an hour more");

        redis.expire(key, Duration.ZERO);
        assertEquals("Authentication required.", detail(headers));
    }

    @Test
    void deletingTheAccountEndsTheLogin() {
        HttpHeaders headers = authenticate("first@example.com");
        String key = sessionKey("first@example.com");
        assertEquals(HttpStatus.NO_CONTENT,
                status(HttpMethod.DELETE, "/user/me", Map.of("currentPassword", PASSWORD), headers));
        assertEquals(false, redis.hasKey(key));
    }

    @Test
    void guessesAtTheSameTimeDoNotGetPastTheLimit() {
        signUp("parallel@example.com", 3L);
        long tried = IntStream.range(0, 30).parallel()
                .filter(i -> login("parallel@example.com", "wrong password", ApiErrorDto.class)
                        .getStatusCode() == HttpStatus.UNAUTHORIZED)
                .count();
        assertEquals(10, tried);
    }

    @Test
    void keepsNoEmailOrAddressInRedis() {
        login("first@example.com", "wrong password", ApiErrorDto.class);
        assertTrue(redis.keys("*").stream().noneMatch(key -> key.contains("@") || key.contains("127.0.0.1")));
    }
}
