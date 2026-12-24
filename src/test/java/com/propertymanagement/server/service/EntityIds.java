package com.propertymanagement.server.service;

import com.propertymanagement.server.domain.BaseEntity;
import java.lang.reflect.Field;
import java.time.Instant;

/**
 * Test-only helper: assigns the audit values that JPA would normally set
 * at persist time — the surrogate id and the created_at timestamp. Service
 * tests build real entities (never mocks) so domain invariants stay
 * exercised, but stubbed repositories never run the lifecycle callbacks:
 * without this, entity.getId() is null and strict stubbing reports
 * argument mismatches, and entity.getCreatedAt() is null for anything
 * that sorts on it.
 */
final class EntityIds {

    private static final Field ID_FIELD;
    private static final Field CREATED_AT_FIELD;

    static {
        try {
            ID_FIELD = BaseEntity.class.getDeclaredField("id");
            ID_FIELD.setAccessible(true);
            CREATED_AT_FIELD = BaseEntity.class.getDeclaredField("createdAt");
            CREATED_AT_FIELD.setAccessible(true);
        } catch (NoSuchFieldException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private EntityIds() {
        // static helper.
    }

    static <T extends BaseEntity> T withId(T entity, Long id) {
        try {
            ID_FIELD.set(entity, id);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Failed to assign id to " + entity, e);
        }
        return entity;
    }

    /**
     * Stamps the created_at audit timestamp, for fixtures that flow into
     * queries sorting on it (e.g. ApplicationService.findAll). Ids alone
     * are not enough there: createdAt is null unless set.
     */
    static <T extends BaseEntity> T withCreatedAt(T entity, Instant createdAt) {
        try {
            CREATED_AT_FIELD.set(entity, createdAt);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Failed to assign createdAt to " + entity, e);
        }
        return entity;
    }
}
