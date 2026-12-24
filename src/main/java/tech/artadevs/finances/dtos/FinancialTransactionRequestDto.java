package tech.artadevs.finances.dtos;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class FinancialTransactionRequestDto {

	@NotNull(message = "The transaction value is required.")
	// Also refuses NaN and infinity, which would break the total
	@DecimalMin(value = "-999999999999.99", message = "The transaction value is too low.")
	@DecimalMax(value = "999999999999.99", message = "The transaction value is too high.")
	private Double value;

	@Size(max = 100, message = "The length of description must be at most 100 characters.")
	@Pattern(regexp = "\\P{Cntrl}*", message = "The description has characters that are not allowed.")
	private String description;

	public FinancialTransactionRequestDto() {
	}

	public Double getValue() {
		return value;
	}

	public String getDescription() {
		return description;
	}

	public FinancialTransactionRequestDto setValue(Double value) {
		this.value = value;
		return this;
	}

	public FinancialTransactionRequestDto setDescription(String description) {
		this.description = description;
		return this;
	}
}