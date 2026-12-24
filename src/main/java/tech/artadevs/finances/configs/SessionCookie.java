package tech.artadevs.finances.configs;

import java.time.Duration;
import java.util.Optional;

import org.springframework.http.ResponseCookie;
import org.springframework.web.util.WebUtils;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Keeps the token of the website where its scripts can't read it. Only pages of the same site send it, and
 * {@link CorsConfig} refuses the ones among them that are not ours.
 */
public final class SessionCookie {
    /** With this prefix, browsers refuse the cookie if another subdomain tries to set it */
    public static final String NAME = "__Host-session";

    private SessionCookie() {
    }

    public static Optional<String> read(HttpServletRequest request) {
        return Optional.ofNullable(WebUtils.getCookie(request, NAME))
                .map(Cookie::getValue)
                .filter(value -> !value.isBlank());
    }

    public static ResponseCookie create(String token, Duration duration) {
        return ResponseCookie.from(NAME, token)
                .httpOnly(true)
                .secure(true)
                .sameSite("Strict")
                .path("/")
                .maxAge(duration)
                .build();
    }

    public static ResponseCookie expired() {
        return create("", Duration.ZERO);
    }
}
