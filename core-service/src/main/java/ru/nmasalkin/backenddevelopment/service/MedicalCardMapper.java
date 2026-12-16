package ru.nmasalkin.backenddevelopment.service;

import org.mapstruct.Mapper;
import org.mapstruct.factory.Mappers;
import ru.nmasalkin.backenddevelopment.dto.MedicalCardResponse;
import ru.nmasalkin.backenddevelopment.entity.MedicalCard;

@Mapper
interface MedicalCardMapper {
    MedicalCardMapper INSTANCE = Mappers.getMapper(MedicalCardMapper.class);
    MedicalCardResponse toResponse(MedicalCard card);
}
