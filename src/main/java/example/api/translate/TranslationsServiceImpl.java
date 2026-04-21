package example.api.translate;

import static example.api.config.CacheAutoConfiguration.TRANSLATIONS_CACHE_MANAGER;
import static example.api.config.CacheAutoConfiguration.TRANSLATIONS_CACHE_NAME;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.extern.slf4j.Slf4j;

import example.api.google.GoogleTranslateService;

@Slf4j
public class TranslationsServiceImpl implements TranslationsService {

    private final GoogleTranslateService googleTranslateService;
    private final TranslateCustomRepository repository;

    public TranslationsServiceImpl(final GoogleTranslateService googleTranslateService,
        final TranslateCustomRepository repository) {
        this.googleTranslateService = googleTranslateService;
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @Override
    public void translate(Set<String> terms) {

        final String sourceLocale = LocaleContextHolder.getLocale().getLanguage();

        log.debug("starting process {} translate terms", terms.size());

        List<String> missingTerms = new ArrayList<>();

        for (String term : terms) {

            Optional<Translation> translation = repository.getTranslation(term);

            if (translation.isEmpty()) {
                missingTerms.add(term);
            } else {
                log.debug("term '{}' already exists in translations table, skipping.", term);

            }
        }

        if (missingTerms.isEmpty()) {
            return;
        }

        CompletableFuture<Map<String, String>> englishTask = CompletableFuture.supplyAsync(
            () -> googleTranslateService.translateText(missingTerms, sourceLocale, "en"));
        CompletableFuture<Map<String, String>> spanishTask = CompletableFuture.supplyAsync(
            () -> googleTranslateService.translateText(missingTerms, sourceLocale, "es"));
        CompletableFuture<Map<String, String>> portugueseTask = CompletableFuture.supplyAsync(
            () -> googleTranslateService.translateText(missingTerms, sourceLocale, "pt"));

        CompletableFuture.allOf(englishTask, spanishTask, portugueseTask).join();

        Map<String, String> enResults = englishTask.join();
        Map<String, String> esResults = spanishTask.join();
        Map<String, String> ptResults = portugueseTask.join();

        for (String term : missingTerms) {

            final String enText = enResults.getOrDefault(term, "");
            final String esText = esResults.getOrDefault(term, "");
            final String ptText = ptResults.getOrDefault(term, "");

            if (enText.isEmpty() && esText.isEmpty() && ptText.isEmpty()) {
                log.warn("No translation found for term '{}', skipping.", term);
                continue;
            }

            Translation translation = new Translation(term, enText, esText, ptText);
            repository.save(translation);
        }

    }

    @Cacheable(value = TRANSLATIONS_CACHE_NAME, key = "#key + '_' + #locale.language", cacheManager = TRANSLATIONS_CACHE_MANAGER)
    @Transactional(readOnly = true)
    @Override
    public Optional<String> translation(String key, Locale locale) {

        log.debug("Cache miss for key: '{}', locale: '{}'", key, locale.getLanguage());

        final Optional<Translation> translation = repository.getTranslation(key);

        if (translation.isEmpty()) {
            return Optional.empty();
        }

        final Translation value = translation.get();

        return switch (locale.getLanguage()) {
            case "en" -> Optional.ofNullable(value.en());
            case "es" -> Optional.ofNullable(value.es());
            case "pt" -> Optional.ofNullable(value.pt());
            default -> {
                log.warn("Locale '{}' not supported for translation key '{}', returning empty.", locale.getLanguage(), key);
                yield Optional.empty();
            }
        };
    }
}


