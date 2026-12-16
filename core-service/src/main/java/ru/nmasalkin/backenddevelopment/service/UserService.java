package ru.nmasalkin.backenddevelopment.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.nmasalkin.backenddevelopment.config.JwtTokenProvider;
import ru.nmasalkin.backenddevelopment.dto.JwtResponse;
import ru.nmasalkin.backenddevelopment.dto.MedicalCardDTO;
import ru.nmasalkin.backenddevelopment.dto.UserLoginDTO;
import ru.nmasalkin.backenddevelopment.entity.MedicalCard;
import ru.nmasalkin.backenddevelopment.entity.User;
import ru.nmasalkin.backenddevelopment.repository.MedicalCardRepository;
import ru.nmasalkin.backenddevelopment.repository.UserRepository;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final MedicalCardRepository medicalCardRepository;
    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider jwtTokenProvider;

    @Transactional
    public void registerUserWithMedicalCard(MedicalCardDTO dto) {
        if (!dto.getPassword().equals(dto.getConfirmPassword())) {
            throw new IllegalArgumentException("Passwords do not match");
        }

        if (userRepository.findByEmail(dto.getEmail()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Mail is busy");
        }
        User user = User.builder()
                .email(dto.getEmail())
                .password(passwordEncoder.encode(dto.getPassword()))
                .notificationsEnabled(true)
                .build();

        userRepository.save(user);

        MedicalCard medicalCard = MedicalCard.builder()
                .user(user)
                .fullName(dto.getFullName())
                .height(dto.getHeight())
                .weight(dto.getWeight())
                .bloodType(dto.getBloodType())
                .allergies(dto.getAllergies())
                .diseases(dto.getDiseases())
                .build();

        medicalCardRepository.save(medicalCard);
    }

    public JwtResponse authenticate(UserLoginDTO dto) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(dto.getEmail(), dto.getPassword()));
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }

        User user = userRepository.findByEmail(dto.getEmail())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        return new JwtResponse(
                jwtTokenProvider.generateAccessToken(user),
                jwtTokenProvider.generateRefreshToken(user));
    }

    public User getUserByEmail(String email) {
        return userRepository.findByEmail(email).orElse(null);
    }
}
