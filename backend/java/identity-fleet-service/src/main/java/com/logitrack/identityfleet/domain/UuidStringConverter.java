package com.logitrack.identityfleet.domain;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.UUID;

/** Keeps UUID references as strings in the API and as UUIDs in the database. */
@Converter
public class UuidStringConverter implements AttributeConverter<String, UUID> {
    @Override
    public UUID convertToDatabaseColumn(String value) {
        return value == null ? null : UUID.fromString(value);
    }

    @Override
    public String convertToEntityAttribute(UUID value) {
        return value == null ? null : value.toString();
    }
}
