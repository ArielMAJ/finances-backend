package tech.artadevs.finances.dtos;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern.Flag;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UserUpdateRequestDto {
	@NotBlank(message = "The full name is required.")
	@Size(min = 2, max = 100, message = "The length of full name must be between 2 and 100 characters.")
	@Pattern(regexp = "\\P{Cntrl}*", message = "The full name has characters that are not allowed.")
	private String name;

	@NotNull(message = "The age is required.")
	@Min(value = 18, message = "Age must be at least 18.")
	@Max(value = 120, message = "Age must not exceed 120.")
	private Integer age;

	@NotBlank(message = "The email address is required.")
	@Size(max = 100, message = "The length of email must be at most 100 characters.")
	@Email(message = "The email address is invalid.", flags = { Flag.CASE_INSENSITIVE })
	private String email;

	@NotNull(message = "The account number is required.")
	@Min(value = 1, message = "Account number should be greater than zero.")
	@Max(value = 999_999_999_999_999L, message = "Account number should have at most 15 digits.")
	private Long accountNumber;

	/** Without it, who finds a computer that is logged in could take the account */
	@NotBlank(message = "The current password is required.")
	@Size(max = 200, message = "The current password is wrong.")
	private String currentPassword;

	/** Empty keeps the current one */
	@Size(min = 8, max = 72, message = "The length of password must be between 8 and 72 characters.")
	private String newPassword;

	public UserUpdateRequestDto() {
	}

	public String getName() {
		return name;
	}

	public UserUpdateRequestDto setName(String name) {
		this.name = name;
		return this;
	}

	public Integer getAge() {
		return age;
	}

	public UserUpdateRequestDto setAge(Integer age) {
		this.age = age;
		return this;
	}

	public String getEmail() {
		return email;
	}

	public UserUpdateRequestDto setEmail(String email) {
		this.email = email;
		return this;
	}

	public Long getAccountNumber() {
		return accountNumber;
	}

	public UserUpdateRequestDto setAccountNumber(Long accountNumber) {
		this.accountNumber = accountNumber;
		return this;
	}

	public String getCurrentPassword() {
		return currentPassword;
	}

	public UserUpdateRequestDto setCurrentPassword(String currentPassword) {
		this.currentPassword = currentPassword;
		return this;
	}

	public String getNewPassword() {
		return newPassword;
	}

	public UserUpdateRequestDto setNewPassword(String newPassword) {
		this.newPassword = newPassword;
		return this;
	}
}
