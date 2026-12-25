
package tech.artadevs.finances.services;

import java.util.Locale;
import tech.artadevs.finances.dtos.UserUpdateRequestDto;
import java.util.Date;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import tech.artadevs.finances.dtos.UserRegisterRequestDto;
import tech.artadevs.finances.dtos.UserResponseDto;
import tech.artadevs.finances.dtos.ValueAlreadyInUseResponseDto;
import tech.artadevs.finances.exception.ResourceConflictException;
import tech.artadevs.finances.models.User;
import tech.artadevs.finances.repositories.UserRepository;

@Service
public class UserService {
    private static final Logger logger = LoggerFactory.getLogger(UserService.class);

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuthenticationService authenticationService;

    @Autowired
    private SessionService sessionService;

    public ValueAlreadyInUseResponseDto checkEmail(String email) {
        return new ValueAlreadyInUseResponseDto().setAlreadyInUse(userRepository.existsByEmailIgnoreCase(email));
    }

    public ValueAlreadyInUseResponseDto checkAccountNumber(Long accountNumber) {
        Optional<User> existingUserOpt = userRepository.findByAccountNumber(accountNumber);

        return new ValueAlreadyInUseResponseDto().setAlreadyInUse(existingUserOpt.isPresent());
    }

    public UserResponseDto signup(UserRegisterRequestDto userDTO) {
        validateEmailNotAlreadyInUse(userDTO.getEmail());
        validateAccountNumberNotAlreadyInUse(userDTO.getAccountNumber());

        User newUser = new User()
                .setName(userDTO.getName())
                .setAge(userDTO.getAge())
                .setEmail(normalize(userDTO.getEmail()))
                .setAccountNumber(userDTO.getAccountNumber())
                .setPassword(authenticationService.encodePassword(userDTO.getPassword()));

        newUser = userRepository.save(newUser);
        logger.info("User {} signed up", newUser.getId());
        return getUserResponseDto(newUser);
    }

    private void validateAccountNumberNotAlreadyInUse(Long accountNumber) {
        if (checkAccountNumber(accountNumber).isAlreadyInUse()) {
            throw new ResourceConflictException("Account number already in use.");
        }
    }

    private void validateEmailNotAlreadyInUse(String email) {
        if (checkEmail(email).isAlreadyInUse()) {
            throw new ResourceConflictException("Email already in use.");
        }
    }

    /** So that nobody creates an account that looks the same as another */
    private String normalize(String email) {
        return email == null ? null : email.toLowerCase(Locale.ROOT);
    }

    public UserResponseDto getUserResponseDto(User user) {
        UserResponseDto responseDto = new UserResponseDto()
                .setId(user.getId())
                .setName(user.getName())
                .setAge(user.getAge())
                .setEmail(user.getEmail())
                .setAccountNumber(user.getAccountNumber())
                .setCreatedAt(user.getCreatedAt());
        return responseDto;
    }

    /** Who calls it has to confirm the current password before */
    public User updateCurrentUser(UserUpdateRequestDto updatedUser) {
        User currentUser = authenticationService.getCurrentUser();

        if (!currentUser.getEmail().equalsIgnoreCase(updatedUser.getEmail())) {
            validateEmailNotAlreadyInUse(updatedUser.getEmail());
        }
        if (!currentUser.getAccountNumber().equals(updatedUser.getAccountNumber())) {
            validateAccountNumberNotAlreadyInUse(updatedUser.getAccountNumber());
        }

        currentUser
                .setName(updatedUser.getName())
                .setAge(updatedUser.getAge())
                .setEmail(normalize(updatedUser.getEmail()))
                .setAccountNumber(updatedUser.getAccountNumber());
        if (updatedUser.getNewPassword() != null)
            currentUser.setPassword(authenticationService.encodePassword(updatedUser.getNewPassword()));
        User savedUser = userRepository.save(currentUser);
        logger.info("User {} updated the account", currentUser.getId());
        return savedUser;
    }

    public void deleteAuthenticatedUser() {
        User currentUser = authenticationService.getCurrentUser();

        currentUser.setDeletedAt(new Date());
        currentUser.setEnabled(false);
        userRepository.save(currentUser);
        sessionService.endAll(currentUser.getId());
        logger.info("User {} deleted the account", currentUser.getId());
    }
}
