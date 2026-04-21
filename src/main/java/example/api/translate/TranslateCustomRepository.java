package example.api.translate;

import java.util.Optional;

public interface TranslateCustomRepository {

    Optional<Translation> getTranslation(String key);

    void save(Translation key);
}
