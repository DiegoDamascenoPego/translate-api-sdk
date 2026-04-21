package example.api.config;

import java.util.concurrent.TimeUnit;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.cache.CacheManagerCustomizer;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.RemovalCause;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@AutoConfiguration(after = org.springframework.boot.autoconfigure.cache.CacheAutoConfiguration.class)
public class CacheAutoConfiguration {

    /**
     * Bean name of the SDK's own CacheManager.
     * All SDK @Cacheable annotations reference this bean explicitly by name,
     * so there is never any ambiguity with the application's own CacheManager.
     */
    public static final String TRANSLATIONS_CACHE_MANAGER = "cacheManager";

    /**
     * Cache name for translated values (keyed by term + locale, e.g. "MILHO_pt").
     */
    public static final String TRANSLATIONS_CACHE_NAME = "translations-data-cache";

    /**
     * Cache name for raw Translation records from the repository.
     * Kept separate from TRANSLATIONS_CACHE_NAME to avoid type collisions.
     */
    public static final String TRANSLATIONS_RAW_CACHE_NAME = "translations-raw-cache";

    private static final long CACHE_TTL_DAYS = 7;
    private static final long CACHE_MAX_SIZE = 500;

    @Bean
    public CacheManagerCustomizer<CaffeineCacheManager> customerCacheCustomizer() {
        return cacheManager -> {

            final Cache<Object, Object> cache = buildCache();
            cacheManager.registerCustomCache(TRANSLATIONS_CACHE_NAME, cache);
            cacheManager.registerCustomCache(TRANSLATIONS_RAW_CACHE_NAME, cache);

        };
    }

    private static Cache<Object, Object> buildCache() {
        return Caffeine.newBuilder()
            .expireAfterWrite(CACHE_TTL_DAYS, TimeUnit.MINUTES)
            .maximumSize(CACHE_MAX_SIZE)
            .evictionListener((Object key, Object value,
                RemovalCause cause) -> log.debug("Key {} was evicted ({})\n", key, cause))
            .removalListener((Object key, Object value,
                RemovalCause cause) -> log.debug("Key {} was removed ({})\n", key, cause))
            .build();
    }
}











