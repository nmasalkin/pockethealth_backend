package ru.nmasalkin.backenddevelopment.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
public class MedicationSchedule {
    private UUID id;
    @JsonIgnore
    private User user;
    private String medicationName;
    private List<Integer> scheduledDays;
    private List<LocalTime> scheduledTimes;
}
