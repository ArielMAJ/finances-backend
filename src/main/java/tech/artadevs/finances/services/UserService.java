
package tech.artadevs.finances.services;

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

    public ValueAlreadyInUseResponseDto checkEmail(String email) {
        Optional<User> existingUserOpt = userRepository.findByEmail(email);

        return new ValueAlreadyInUseResponseDto().setAlreadyInUse(existingUserOpt.isPresent());
    }

    public ValueAlreadyInUseResponseDto checkAccountNumber(Long accountNumber) {
        Optional<User> existingUserOpt = userRepository.findByAccountNumber(accountNumber);

        return new ValueAlreadyInUseResponseDto().setAlreadyInUse(existingUserOpt.isPresent());
    }

    public UserResponseDto signup(UserRegisterRequestDto userDTO) {
        validateEmailNotAlreadyInUse(userDTO);
        validateAccountNumberNotAlreadyInUse(userDTO);

        User newUser = new User()
                .setName(userDTO.getName())
                .setAge(userDTO.getAge())
                .setEmail(userDTO.getEmail())
                .setAccountNumber(userDTO.getAccountNumber())
                .setPassword(authenticationService.encodePassword(userDTO.getPassword()));

        newUser = userRepository.save(newUser);
        logger.info("User {} signed up", newUser.getId());
        return getUserResponseDto(newUser);
    }

    private void validateAccountNumberNotAlreadyInUse(UserRegisterRequestDto userDTO) {
        if (checkAccountNumber(userDTO.getAccountNumber()).isAlreadyInUse()) {
            throw new ResourceConflictException("Account number already in use.");
        }
    }

    private void validateEmailNotAlreadyInUse(UserRegisterRequestDto userDTO) {
        if (checkEmail(userDTO.getEmail()).isAlreadyInUse()) {
            throw new ResourceConflictException("Email already in use.");
        }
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

    public UserResponseDto updateCurrentUser(UserRegisterRequestDto updatedUser) {
        User currentUser = authenticationService.getCurrentUser();

        if (!currentUser.getEmail().equalsIgnoreCase(updatedUser.getEmail())) {
            validateEmailNotAlreadyInUse(updatedUser);
        }
        if (!currentUser.getAccountNumber().equals(updatedUser.getAccountNumber())) {
            validateAccountNumberNotAlreadyInUse(updatedUser);
        }

        currentUser
                .setName(updatedUser.getName())
                .setAge(updatedUser.getAge())
                .setEmail(updatedUser.getEmail())
                .setAccountNumber(updatedUser.getAccountNumber())
                .setPassword(authenticationService.encodePassword(updatedUser.getPassword()));
        User savedUser = userRepository.save(currentUser);
        logger.info("User {} updated the account", currentUser.getId());
        return getUserResponseDto(savedUser);
    }

    public void deleteAuthenticatedUser() {
        User currentUser = authenticationService.getCurrentUser();

        currentUser.setDeletedAt(new Date());
        currentUser.setEnabled(false);
        userRepository.save(currentUser);
        logger.info("User {} deleted the account", currentUser.getId());
    }
}
