package tech.artadevs.finances.controllers;

import java.time.Duration;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import tech.artadevs.finances.configs.SessionCookie;
import tech.artadevs.finances.dtos.UserLoginRequestDto;
import tech.artadevs.finances.dtos.UserLoginResponseDto;
import tech.artadevs.finances.models.User;
import tech.artadevs.finances.services.AuthenticationService;
import tech.artadevs.finances.services.JwtService;
import tech.artadevs.finances.services.LoginAttemptService;

@RequestMapping("/auth")
@RestController
public class AuthenticationController {
    private final JwtService jwtService;

    private final AuthenticationService authenticationService;

    private final LoginAttemptService loginAttemptService;

    public AuthenticationController(
            JwtService jwtService,
            AuthenticationService authenticationService,
            LoginAttemptService loginAttemptService) {
        this.jwtService = jwtService;
        this.authenticationService = authenticationService;
        this.loginAttemptService = loginAttemptService;
    }

    @PostMapping("/login")
    public ResponseEntity<UserLoginResponseDto> authenticate(
            @Valid @RequestBody UserLoginRequestDto loginUserDto,
            HttpServletRequest request) {
        User authenticatedUser = login(loginUserDto, request.getRemoteAddr());

        String jwtToken = jwtService.generateToken(authenticatedUser);

        UserLoginResponseDto loginResponse = new UserLoginResponseDto().setToken(jwtToken)
                .setExpiresIn(jwtService.getExpirationTime());

        ResponseCookie cookie = SessionCookie.create(jwtToken, Duration.ofMillis(jwtService.getExpirationTime()));
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie.toString()).body(loginResponse);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, SessionCookie.expired().toString())
                .build();
    }

    private User login(UserLoginRequestDto loginUserDto, String address) {
        String email = loginUserDto.getEmail();
        loginAttemptService.checkAllowed(email, address);
        try {
            User user = authenticationService.authenticate(loginUserDto);
            loginAttemptService.recordSuccess(email, address);
            return user;
        } catch (AuthenticationException exception) {
            loginAttemptService.recordFailure(email, address);
            throw exception;
        }
    }
}
