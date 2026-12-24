package tech.artadevs.finances.services;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import tech.artadevs.finances.dtos.UserLoginRequestDto;
import tech.artadevs.finances.models.User;

@Service
public class AuthenticationService {
    private final PasswordEncoder passwordEncoder;

    private final AuthenticationManager authenticationManager;

    public AuthenticationService(
            AuthenticationManager authenticationManager,
            PasswordEncoder passwordEncoder) {
        this.authenticationManager = authenticationManager;
        this.passwordEncoder = passwordEncoder;
    }

    public String encodePassword(String password) {
        try {
            return passwordEncoder.encode(password);
        } catch (IllegalArgumentException exception) {
            // BCrypt takes up to 72 bytes, and letters with accents use more than one
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The password is too long.", exception);
        }
    }

    public User authenticate(UserLoginRequestDto input) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        input.getEmail(),
                        input.getPassword()));
        return (User) authentication.getPrincipal();
    }

    public User getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        User currentUser = (User) authentication.getPrincipal();
        if (currentUser.getDeletedAt() != null || !currentUser.getEnabled())
            throw new BadCredentialsException("User deleted or disabled.");
        return currentUser;
    }
}
