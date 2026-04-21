package example.api.translate;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Set;

import jakarta.persistence.PostPersist;
import jakarta.persistence.PostUpdate;

import lombok.extern.slf4j.Slf4j;

import example.api.config.ApplicationContextProvider;

@Slf4j
public class TranslatableEntityListener {

    @PostPersist
    @PostUpdate
    public void onPreSave(Object entity) {

        log.info("EntityListener Translatable triggered for entity '{}'", entity.getClass().getSimpleName());

        Set<String> terms = new HashSet<>();
        extractTranslatableFields(entity, terms, Collections.newSetFromMap(new IdentityHashMap<>()));

        if (!terms.isEmpty()) {
            ApplicationContextProvider.getBean(TranslationsServiceImpl.class).translate(terms);
        }

    }

    private static void extractTranslatableFields(final Object entity, final Set<String> terms,
        final Set<Object> visited) {

        if (entity == null || visited.contains(entity)) {
            return;
        }

        visited.add(entity);

        Field[] fields = getAllFields(entity.getClass());

        for (Field field : fields) {
            if (!field.isAnnotationPresent(Translatable.class)) {
                continue;
            }

            field.setAccessible(true);
            try {
                final Object fieldValue = field.get(entity);
                if (fieldValue == null) {
                    continue;
                }

                if (fieldValue instanceof String || fieldValue instanceof Enum<?>) {
                    final String term = fieldValue.toString();
                    log.debug("term to translate: '{}'", term);
                    terms.add(term);
                } else if (fieldValue instanceof java.util.Map<?, ?> map) {
                    extractFromMap(map, terms, visited);
                } else {
                    extractTranslatableFields(fieldValue, terms, visited);
                }
            } catch (IllegalAccessException e) {
                log.error("Failed to access field '{}' on entity '{}'", field.getName(),
                    entity.getClass().getSimpleName(), e);
                throw new RuntimeException(e);
            }
        }
    }

    /**
     * No-code support for extracting translatable terms from Map structures, as used in AdditionalAttributes.
     * Recursively extracts translatable terms from a Map (e.g. AdditionalAttributes extends HashMap).
     *
     * <p>Supported value types per entry:
     * <ul>
     *   <li><b>String</b> — added directly</li>
     *   <li><b>Map with "label"/"value" keys</b> — label and value strings are added</li>
     *   <li><b>Collection</b> — each element is processed recursively</li>
     *   <li><b>Nested Map</b> — recurses into it</li>
     *   <li><b>Boolean / Number / null</b> → ignored</li>
     * </ul>
     */
    @SuppressWarnings("unchecked")
    private static void extractFromMap(final java.util.Map<?, ?> map, final Set<String> terms,
        final Set<Object> visited) {

        if (map == null || visited.contains(map)) {
            return;
        }
        visited.add(map);

        for (final Object value : map.values()) {
            if (value == null) {
                continue;
            }

            if (value instanceof String text) {
                log.debug("term to translate (map text): '{}'", text);
                terms.add(text);

            } else if (value instanceof java.util.Map<?, ?> nested) {
                final java.util.Map<String, Object> nestedMap = (java.util.Map<String, Object>) nested;

                if (nestedMap.containsKey("label")) {
                    addMapTextEntry(nestedMap.get("label"), "label", terms);
                } else {
                    extractFromMap(nested, terms, visited);
                }

            } else if (value instanceof java.util.Collection<?> collection) {
                for (final Object element : collection) {
                    if (element instanceof java.util.Map<?, ?> elementMap) {
                        extractFromMap(elementMap, terms, visited);
                    } else if (element instanceof String text) {
                        log.debug("term to translate (map collection text): '{}'", text);
                        terms.add(text);
                    }
                }
            }
        }
    }

    private static void addMapTextEntry(final Object value, final String fieldName, final Set<String> terms) {
        if (value instanceof String text) {
            log.debug("term to translate (map {}): '{}'", fieldName, text);
            terms.add(text);
        }
    }

    /**
     * Returns all declared fields from the given class and every superclass up to (but not including) {@link Object}.
     */
    private static Field[] getAllFields(Class<?> clazz) {
        final java.util.List<Field> fields = new java.util.ArrayList<>();
        while (clazz != null && clazz != Object.class) {
            fields.addAll(java.util.Arrays.asList(clazz.getDeclaredFields()));
            clazz = clazz.getSuperclass();
        }
        return fields.toArray(Field[]::new);
    }
}



