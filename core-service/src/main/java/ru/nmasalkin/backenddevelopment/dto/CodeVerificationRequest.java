package ru.nmasalkin.backenddevelopment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Email;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class CodeVerificationRequest {
    @Email
    @NotBlank
    private String email;
    @jakarta.validation.constraints.NotNull
    private Integer code;
}
