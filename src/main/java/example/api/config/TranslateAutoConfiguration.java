package example.api.config;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import lombok.extern.slf4j.Slf4j;

import example.api.google.GoogleTranslateService;
import example.api.google.GoogleTranslateServiceImpl;
import example.api.translate.TranslateCustomRepository;
import example.api.translate.TranslationsService;
import example.api.translate.TranslationsServiceImpl;

@Slf4j
@ConditionalOnProperty(value = "translate.enable", havingValue = "true", matchIfMissing = true)
@AutoConfiguration
@EnableConfigurationProperties(GoogleProperties.class)
public class TranslateAutoConfiguration {

    @Bean(destroyMethod = "close")
    public GoogleTranslateService googleTranslateService(GoogleProperties googleProperties) {
        log.info("Register GoogleTranslateService [translate.api.config.TranslateAutoConfiguration]");
        return new GoogleTranslateServiceImpl(googleProperties);
    }

    @Bean
    public TranslationsService translationsService(TranslateCustomRepository translateCustomRepository,
        GoogleTranslateService googleTranslateService) {
        log.info("Register TranslationsService [translate.api.config.TranslateAutoConfiguration]");
        return new TranslationsServiceImpl(googleTranslateService, translateCustomRepository);
    }
}
