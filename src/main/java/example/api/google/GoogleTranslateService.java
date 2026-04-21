package example.api.google;

import java.util.List;
import java.util.Map;

public interface GoogleTranslateService {

    Map<String, String> translateText(List<String> terms, String sourceLang, String targetLang);
}
