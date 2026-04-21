package example.api.translate;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;

public interface TranslationsService {

    void translate(Set<String> terms);
    Optional<String> translation(String key, Locale locale);

}
