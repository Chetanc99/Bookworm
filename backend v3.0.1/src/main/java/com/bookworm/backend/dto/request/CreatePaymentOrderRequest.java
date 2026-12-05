package com.bookworm.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreatePaymentOrderRequest {

    @NotBlank
    @Size(min = 8, max = 100)
    @Pattern(regexp = "[A-Za-z0-9_-]+", message = "idempotencyKey may only contain letters, digits, '-' and '_'")
    private String idempotencyKey;
}
