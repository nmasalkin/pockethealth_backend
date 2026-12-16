package ru.nmasalkin.backenddevelopment.service;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import ru.nmasalkin.backenddevelopment.dto.MedicalCardRequest;
import ru.nmasalkin.backenddevelopment.dto.MedicalCardResponse;
import ru.nmasalkin.backenddevelopment.entity.MedicalCard;
import ru.nmasalkin.backenddevelopment.entity.User;
import ru.nmasalkin.backenddevelopment.repository.MedicalCardRepository;

@Service
@RequiredArgsConstructor
public class MedicalCardService {

    private final MedicalCardRepository medicalCardRepository;
    private final UserService userService;

    public MedicalCardResponse getMedicalCard() {
        String currentUserEmail = getCurrentUserEmail();
        User user = userService.getUserByEmail(currentUserEmail);
        MedicalCard medicalCard = medicalCardRepository.findByUser(user)
                .orElseThrow(() -> new IllegalArgumentException("Medical card not found"));
        return MedicalCardMapper.INSTANCE.toResponse(medicalCard);
    }

    public MedicalCardResponse editMedicalCard(MedicalCardRequest request) {
        String currentUserEmail = getCurrentUserEmail();
        User user = userService.getUserByEmail(currentUserEmail);
        MedicalCard medicalCard = medicalCardRepository.findByUser(user)
                .orElseThrow(() -> new IllegalArgumentException("Medical card not found"));

        medicalCard.setFullName(request.getFullname());
        medicalCard.setHeight(request.getHeight());
        medicalCard.setWeight(request.getWeight());
        medicalCard.setBloodType(request.getBlood_type());
        medicalCard.setAllergies(request.getAllergies());
        medicalCard.setDiseases(request.getDiseases());

        medicalCardRepository.save(medicalCard);
        return MedicalCardMapper.INSTANCE.toResponse(medicalCard);
    }

    private String getCurrentUserEmail() {
        return (String) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }
}
