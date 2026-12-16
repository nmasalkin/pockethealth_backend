package ru.nmasalkin.backenddevelopment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Email;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
@lombok.NoArgsConstructor
public class PasswordResetRequest {
    @Email
    @NotBlank
    private String email;
    @NotBlank
    private String password;
    private String code;
}
