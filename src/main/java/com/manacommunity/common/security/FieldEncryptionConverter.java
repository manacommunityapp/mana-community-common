package com.manacommunity.common.security;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * JPA AttributeConverter that automatically encrypts entity columns before writing to PostgreSQL
 * and decrypts on retrieval.
 */
@Component
@Converter
public class FieldEncryptionConverter implements AttributeConverter<String, String> {

    private static AesGcmEncryptionService staticEncryptionService;

    public FieldEncryptionConverter() {
    }

    @Autowired
    public void setEncryptionService(AesGcmEncryptionService encryptionService) {
        FieldEncryptionConverter.staticEncryptionService = encryptionService;
    }

    @Override
    public String convertToDatabaseColumn(String attribute) {
        if (attribute == null || attribute.isBlank()) {
            return attribute;
        }
        if (staticEncryptionService == null) {
            staticEncryptionService = new AesGcmEncryptionService();
            staticEncryptionService.init();
        }
        return staticEncryptionService.encrypt(attribute);
    }

    @Override
    public String convertToEntityAttribute(String dbData) {
        if (dbData == null || dbData.isBlank()) {
            return dbData;
        }
        if (staticEncryptionService == null) {
            staticEncryptionService = new AesGcmEncryptionService();
            staticEncryptionService.init();
        }
        return staticEncryptionService.decrypt(dbData);
    }
}
