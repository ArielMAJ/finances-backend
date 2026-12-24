package tech.artadevs.finances.dtos;

import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;

public class UserLoginRequestDto {

	@NotBlank(message = "The email address is required.")
	@Size(max = 100, message = "The length of email must be at most 100 characters.")
	private String email;

	@NotBlank(message = "The password is required.")
	@Size(max = 200, message = "The password is too long.")
	private String password;

	public UserLoginRequestDto() {
	}

	public String getEmail() {
		return email;
	}

	public UserLoginRequestDto setEmail(String email) {
		this.email = email;
		return this;
	}

	public String getPassword() {
		return password;
	}

	public UserLoginRequestDto setPassword(String password) {
		this.password = password;
		return this;
	}
}