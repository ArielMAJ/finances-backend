package tech.artadevs.finances.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PasswordConfirmationRequestDto(
        @NotBlank(message = "The current password is required.")
        @Size(max = 200, message = "The current password is wrong.")
        String currentPassword) {
}
