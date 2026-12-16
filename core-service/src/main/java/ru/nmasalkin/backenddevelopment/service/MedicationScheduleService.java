package ru.nmasalkin.backenddevelopment.service;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import ru.nmasalkin.backenddevelopment.dto.MedicationScheduleResponse;
import ru.nmasalkin.backenddevelopment.entity.MedicationSchedule;
import ru.nmasalkin.backenddevelopment.dto.MedicationScheduleRequest;
import ru.nmasalkin.backenddevelopment.entity.User;
import ru.nmasalkin.backenddevelopment.repository.MedicationScheduleRepository;
import ru.nmasalkin.backenddevelopment.repository.UserRepository;

import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MedicationScheduleService {

    private final MedicationScheduleRepository medicationScheduleRepository;
    private final UserRepository userRepository;

    public List<MedicationScheduleResponse> getUserScheduleResponses() {
        String currentUserEmail = getCurrentUserEmail();
        User user = findUserByEmail(currentUserEmail);

        List<MedicationSchedule> schedules = medicationScheduleRepository.findByUser(user);

        return schedules.stream()
                .map(schedule -> new MedicationScheduleResponse(
                        schedule.getId(),
                        schedule.getMedicationName(),
                        schedule.getScheduledDays(),
                        schedule.getScheduledTimes()
                ))
                .toList();
    }

    public MedicationSchedule addSchedule(MedicationScheduleRequest request) {
        String currentUserEmail = getCurrentUserEmail();
        User user = findUserByEmail(currentUserEmail);

        validateRequest(request);

        MedicationSchedule schedule = new MedicationSchedule();
        schedule.setMedicationName(request.getMedication_name());

        List<Integer> scheduledDays = request.getDays();
        schedule.setScheduledDays(scheduledDays);

        List<LocalTime> scheduledTimes = request.getTimes();
        schedule.setScheduledTimes(scheduledTimes);

        schedule.setUser(user);

        return medicationScheduleRepository.save(schedule);
    }

    public MedicationSchedule editSchedule(UUID id, MedicationScheduleRequest newRequest) {
        String currentUserEmail = getCurrentUserEmail();
        User user = findUserByEmail(currentUserEmail);

        validateRequest(newRequest);

        MedicationSchedule medicationSchedule = medicationScheduleRepository.findByIdAndUser(id, user);
        if (medicationSchedule == null) {
            throw new IllegalArgumentException("Schedule not found");
        }

        medicationSchedule.setMedicationName(newRequest.getMedication_name());
        medicationSchedule.setScheduledDays(newRequest.getDays());
        medicationSchedule.setScheduledTimes(newRequest.getTimes());

        return medicationScheduleRepository.save(medicationSchedule);
    }

    public void deleteSchedule(UUID id) {
        String currentUserEmail = getCurrentUserEmail();
        User user = findUserByEmail(currentUserEmail);

        MedicationSchedule schedule = medicationScheduleRepository.findByIdAndUser(id, user);
        if (schedule == null) {
            throw new IllegalArgumentException("Schedule not found or not owned by user");
        }

        medicationScheduleRepository.delete(schedule);
    }

    private String getCurrentUserEmail() {
        return (String) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }

    private User findUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
    }

    private void validateRequest(MedicationScheduleRequest request) {
        if (request.getMedication_name() == null || request.getMedication_name().isBlank()) {
            throw new IllegalArgumentException("Medication name cannot be null or empty");
        }
        if (request.getDays() == null || request.getDays().isEmpty()
                || request.getDays().stream().anyMatch(day -> day == null || day < 0 || day > 7)) {
            throw new IllegalArgumentException("Scheduled days cannot be null or empty");
        }
        if (request.getTimes() == null || request.getTimes().isEmpty() || request.getTimes().stream().anyMatch(java.util.Objects::isNull)) {
            throw new IllegalArgumentException("Scheduled times cannot be null or empty");
        }
    }
}
