package example.api.translate;

import static example.api.config.CacheAutoConfiguration.TRANSLATIONS_CACHE_MANAGER;
import static example.api.config.CacheAutoConfiguration.TRANSLATIONS_RAW_CACHE_NAME;

import java.util.Optional;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Repository
public class TranslateCustomRepositoryImpl implements TranslateCustomRepository {

    private final JdbcClient jdbcClient;

    public TranslateCustomRepositoryImpl(final JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    @Cacheable(
        value = TRANSLATIONS_RAW_CACHE_NAME,
        key = "#key",
        cacheManager = TRANSLATIONS_CACHE_MANAGER,
        unless = "#result != null"
    )
    public Optional<Translation> getTranslation(final String key) {

        log.debug("search translation for key '{}'", key);

        return jdbcClient.sql(
                "SELECT \"key\", english AS en, spanish AS es, portuguese AS pt FROM translations WHERE \"key\" = :key")
            .param("key", key)
            .query(Translation.class)
            .optional();
    }

    @Override
    public void save(final Translation term) {
        String sql = """
            INSERT INTO translations (key, english, spanish, portuguese)
            VALUES (:key, :english, :spanish, :portuguese)
            ON CONFLICT (key) DO NOTHING
            """;

        jdbcClient.sql(sql)
            .param("key", term.key())
            .param("english", term.en())
            .param("spanish", term.es())
            .param("portuguese", term.pt())
            .update();

        log.debug("new term '{}' registered", term.key());
    }
}


