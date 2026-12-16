package ru.nmasalkin.backenddevelopment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Email;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class MedicalCardDTO {
    @Email
    @NotBlank
    private String email;
    @NotBlank
    private String password;
    @NotBlank
    private String confirmPassword;
    @NotBlank
    private String fullName;
    private Integer height;
    private BigDecimal weight;
    @NotBlank
    private String bloodType;
    private String allergies;
    private String diseases;
}
