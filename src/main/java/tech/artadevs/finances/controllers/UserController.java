
package tech.artadevs.finances.controllers;

import java.time.Duration;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import tech.artadevs.finances.configs.SessionCookie;
import tech.artadevs.finances.dtos.PasswordConfirmationRequestDto;
import tech.artadevs.finances.dtos.UserUpdateRequestDto;
import tech.artadevs.finances.models.User;
import tech.artadevs.finances.services.JwtService;
import tech.artadevs.finances.services.LoginAttemptService;
import tech.artadevs.finances.services.SignupLimitService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import tech.artadevs.finances.dtos.UserRegisterRequestDto;
import tech.artadevs.finances.dtos.UserResponseDto;
import tech.artadevs.finances.services.AuthenticationService;
import tech.artadevs.finances.services.UserService;

@Validated
@RestController
@RequestMapping("/user")
public class UserController {
    @Autowired
    private UserService userService;

    @Autowired
    private AuthenticationService authenticationService;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private LoginAttemptService loginAttemptService;

    @Autowired
    private SignupLimitService signupLimitService;

    @PostMapping("/signup")
    public UserResponseDto signup(@Valid @RequestBody UserRegisterRequestDto user, HttpServletRequest request) {
        signupLimitService.count(request.getRemoteAddr());
        return userService.signup(user);
    }

    @PutMapping("/me")
    @SecurityRequirement(name = "bearerAuth")
    public ResponseEntity<UserResponseDto> updateCurrentUser(@Valid @RequestBody UserUpdateRequestDto updatedUser,
            HttpServletRequest request) {
        confirmPassword(updatedUser.getCurrentPassword(), request);
        User user = userService.updateCurrentUser(updatedUser);
        // The old token has the old email and password
        ResponseCookie cookie = SessionCookie.create(jwtService.generateToken(user),
                Duration.ofMillis(jwtService.getExpirationTime()));
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(userService.getUserResponseDto(user));
    }

    @ResponseStatus(HttpStatus.NO_CONTENT)
    @DeleteMapping("/me")
    @SecurityRequirement(name = "bearerAuth")
    public void deleteSelf(@Valid @RequestBody PasswordConfirmationRequestDto confirmation,
            HttpServletRequest request) {
        confirmPassword(confirmation.currentPassword(), request);
        userService.deleteAuthenticatedUser();
    }

    @GetMapping("/me")
    @SecurityRequirement(name = "bearerAuth")
    public UserResponseDto authenticatedUser() {
        return userService.getUserResponseDto(authenticationService.getCurrentUser());
    }

    private void confirmPassword(String password, HttpServletRequest request) {
        User user = authenticationService.getCurrentUser();
        loginAttemptService.guard(user.getEmail(), request.getRemoteAddr(),
                () -> authenticationService.confirmPassword(user, password));
    }
}
