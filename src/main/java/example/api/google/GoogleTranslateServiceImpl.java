package example.api.google;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;

import com.google.api.gax.core.FixedCredentialsProvider;
import com.google.api.gax.longrunning.OperationFuture;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.cloud.translate.v3.AdaptiveMtDataset;
import com.google.cloud.translate.v3.AdaptiveMtTranslateRequest;
import com.google.cloud.translate.v3.AdaptiveMtTranslation;
import com.google.cloud.translate.v3.CreateAdaptiveMtDatasetRequest;
import com.google.cloud.translate.v3.CreateGlossaryMetadata;
import com.google.cloud.translate.v3.CreateGlossaryRequest;
import com.google.cloud.translate.v3.DeleteGlossaryMetadata;
import com.google.cloud.translate.v3.DeleteGlossaryRequest;
import com.google.cloud.translate.v3.DeleteGlossaryResponse;
import com.google.cloud.translate.v3.GcsInputSource;
import com.google.cloud.translate.v3.GcsSource;
import com.google.cloud.translate.v3.Glossary;
import com.google.cloud.translate.v3.GlossaryInputConfig;
import com.google.cloud.translate.v3.GlossaryName;
import com.google.cloud.translate.v3.ImportAdaptiveMtFileRequest;
import com.google.cloud.translate.v3.ImportAdaptiveMtFileResponse;
import com.google.cloud.translate.v3.LocationName;
import com.google.cloud.translate.v3.TranslateTextGlossaryConfig;
import com.google.cloud.translate.v3.TranslateTextRequest;
import com.google.cloud.translate.v3.TranslateTextResponse;
import com.google.cloud.translate.v3.Translation;
import com.google.cloud.translate.v3.TranslationServiceClient;
import com.google.cloud.translate.v3.TranslationServiceSettings;

import lombok.extern.slf4j.Slf4j;

import example.api.config.GoogleProperties;

@Slf4j
public class GoogleTranslateServiceImpl implements GoogleTranslateService, AutoCloseable {

    private final GoogleProperties properties;
    private TranslationServiceClient client;

    public GoogleTranslateServiceImpl(final GoogleProperties properties) {
        this.properties = properties;
    }

    @Override
    public Map<String, String> translateText(List<String> terms, String sourceLang, String targetLang) {

        Map<String, String> result = new HashMap<>();

        if (sourceLang.equals(targetLang)) {
            terms.forEach(term -> result.put(term, term));
            return result;
        }

        try {

            // create Glossary
            // this.deleteGlossary();
            // this.createGlossary();

            // Configuração do Adaptive MT
            // this.createAdaptiveMtDataset(getClient());
            // this.importAdaptiveMtFile(getClient());

            translateWithAdaptativePtToEn(terms, targetLang, sourceLang, result);

            translateWithGrossary(terms, targetLang, sourceLang, result);

            return result;

        } catch (Exception e) {
            log.error("error invoking Google Translate for targetLang='{}'", targetLang, e);
        }

        return result;
    }

    private void translateWithGrossary(final List<String> terms, final String targetLang, final String sourceLang,
        final Map<String, String> result)
        throws IOException {

        final LocationName parent = LocationName.of(properties.project(), this.properties.location());

        GlossaryName glossaryName = GlossaryName.of(properties.project(), this.properties.location(), properties.glossaryId());
        TranslateTextGlossaryConfig glossaryConfig =
            TranslateTextGlossaryConfig.newBuilder()
                .setGlossary(glossaryName.toString())
                .setIgnoreCase(true)
                .build();

        TranslateTextRequest request = TranslateTextRequest.newBuilder()
            .setParent(parent.toString())
            .setMimeType("text/plain")
            .setTargetLanguageCode(targetLang)
            .setSourceLanguageCode(sourceLang)
            .addAllContents(terms)
            .setGlossaryConfig(glossaryConfig)
            .build();

        TranslateTextResponse response = getClient().translateText(request);
        final List<Translation> translations = response.getTranslationsList();
        final List<Translation> glossaryTranslations = response.getGlossaryTranslationsList();

        if (translations.size() != terms.size()) {

            log.warn("Number of translations received ({}) does not match number of texts sent ({}).", translations.size(),
                terms.size());

            return;
        }

        if (glossaryTranslations.isEmpty()) {

            for (int i = 0; i < terms.size(); i++) {

                final String originalText = terms.get(i);
                final String translateText = translations.get(i).getTranslatedText();

                addTerm(targetLang, result, originalText, translateText);
            }
        } else {
            for (int i = 0; i < terms.size(); i++) {

                final String originalText = terms.get(i);
                final String translateText = glossaryTranslations.get(i).getTranslatedText();

                addTerm(targetLang, result, originalText, translateText);
            }
        }

    }

    private static void addTerm(final String targetLang, final Map<String, String> result, final String originalText,
        final String translateText) {
        if (result.containsKey(originalText)) {
            log.warn("Term '{}' already has a translation for targetLang '{}', skipping.", originalText, targetLang);
            return;
        }

        result.put(originalText, translateText);

        log.debug("target {} - Original text: '{}', Translated text: '{}'", targetLang, originalText, translateText);
    }

    private synchronized TranslationServiceClient getClient() throws IOException {
        if (client == null || client.isShutdown()) {
            log.info("Initializing TranslationServiceClient [GoogleTranslateService]");
            client = buildClient();
        }
        return client;
    }

    private TranslationServiceClient buildClient() throws IOException {
        Resource resource = new DefaultResourceLoader().getResource(properties.credentials());

        if (resource.isFile()) {
            GoogleCredentials credentials = GoogleCredentials.fromStream(new FileInputStream(resource.getFile()));

            return buildTranslationServiceClient(credentials);
        }

        try (InputStream inputStream = resource.getInputStream()) {

            return buildTranslationServiceClient(GoogleCredentials.fromStream(inputStream));
        }
    }

    private static TranslationServiceClient buildTranslationServiceClient(GoogleCredentials googleCredentials)
        throws IOException {
        TranslationServiceSettings settings = TranslationServiceSettings.newBuilder()
            .setCredentialsProvider(FixedCredentialsProvider.create(googleCredentials))
            .build();

        return TranslationServiceClient.create(settings);
    }

    @Override
    public void close() {
        if (client != null && !client.isShutdown()) {
            log.info("Closing TranslationServiceClient [GoogleTranslateService]");
            client.close();
        }
    }

    // criado para demonstrar o uso do Adaptive MT, de pt->en
    private void translateWithAdaptativePtToEn(final List<String> terms, final String targetLang,
        final String sourceLang, final Map<String, String> result) throws IOException {

        if (sourceLang.equals("pt") && targetLang.equals("en")) {

            log.info("Translating with Adaptive MT from '{}' to '{}'", sourceLang, targetLang);

            LocationName parent = LocationName.of(properties.project(), this.properties.location());

            AdaptiveMtTranslateRequest request1 = AdaptiveMtTranslateRequest.newBuilder()
                .setParent(parent.toString())
                .setDataset(String.format("projects/%s/locations/%s/adaptiveMtDatasets/%s",
                    properties.project(), properties.location(), properties.datasetId()))
                .addAllContent(terms)
                .build();

            final List<AdaptiveMtTranslation> translationsList = getClient().adaptiveMtTranslate(request1)
                .getTranslationsList();

            for (int i = 0; i < terms.size(); i++) {

                final String originalText = terms.get(i);
                final String translateText = translationsList.get(i).getTranslatedText();

                addTerm(targetLang, result, originalText, translateText);
            }

        }
    }

    // use for testing purposes, to create a glossary with the CSV file in GCS
    public void createGlossary() throws Exception {

        try (TranslationServiceClient client = buildClient()) {
            LocationName parent = LocationName.of(properties.project(), properties.location());
            GlossaryName name = GlossaryName.of(properties.project(), properties.location(), properties.glossaryId());

            // 1. Configurar a origem no GCS
            GcsSource gcsSource = GcsSource.newBuilder()
                .setInputUri(properties.glossaryGcsUri())
                .build();
            GlossaryInputConfig inputConfig = GlossaryInputConfig.newBuilder()
                .setGcsSource(gcsSource)
                .build();

            // 2. Configurar para Multilingue (Equivalente)
            // Como seu CSV tem [milho, maíz, corn], usamos languageCodesSet
            Glossary.LanguageCodesSet languageCodesSet = Glossary.LanguageCodesSet.newBuilder()
                .addLanguageCodes("pt")
                .addLanguageCodes("en")
                .addLanguageCodes("es")
                .build();

            Glossary glossary = Glossary.newBuilder()
                .setName(name.toString())
                .setLanguageCodesSet(languageCodesSet)
                .setInputConfig(inputConfig)
                .build();

            CreateGlossaryRequest request = CreateGlossaryRequest.newBuilder()
                .setParent(parent.toString())
                .setGlossary(glossary)
                .build();

            // 3. Executar a operação (é assíncrona no Google)
            System.out.println("Criando glossário... aguarde.");
            OperationFuture<Glossary, CreateGlossaryMetadata> future = client.createGlossaryAsync(request);

            // Espera a conclusão
            Glossary response = future.get();
            System.out.println("Glossário criado com sucesso: " + response.getName());
        }
    }

    // use for testing purposes, to delete the glossary created with the method above
    public void deleteGlossary() throws Exception {

        try (TranslationServiceClient client = buildClient()) {
            GlossaryName name = GlossaryName.of(properties.project(), properties.location(), properties.glossaryId());

            DeleteGlossaryRequest request = DeleteGlossaryRequest.newBuilder()
                .setName(name.toString())
                .build();

            System.out.println("Deletando glossário... aguarde.");
            OperationFuture<DeleteGlossaryResponse, DeleteGlossaryMetadata> future = client.deleteGlossaryAsync(request);

            DeleteGlossaryResponse response = future.get();
            System.out.println("Glossário deletado com sucesso: " + response.getName());
        }
    }

    /**
     * Creates an AdaptiveMtDataset.
     */
    private void createAdaptiveMtDataset(
        TranslationServiceClient translationServiceClient) {
        String adaptiveMtDatasetName =
            String.format(
                "projects/%s/locations/%s/adaptiveMtDatasets/%s", properties.project(), properties.location(),
                properties.datasetId());
        AdaptiveMtDataset adaptiveMtDataset =
            AdaptiveMtDataset.newBuilder()
                .setName(adaptiveMtDatasetName)
                .setDisplayName("DATASET_DISPLAY_NAME")
                .setSourceLanguageCode("pt")
                .setTargetLanguageCode("en")
                .build();
        CreateAdaptiveMtDatasetRequest request =
            CreateAdaptiveMtDatasetRequest.newBuilder()
                .setParent(LocationName.of(properties.project(), properties.location()).toString())
                .setAdaptiveMtDataset(adaptiveMtDataset)
                .build();
        AdaptiveMtDataset dataset = translationServiceClient.createAdaptiveMtDataset(request);
        System.out.println("Created dataset");
        System.out.println(dataset);
    }

    private void importAdaptiveMtFile(
        TranslationServiceClient translationServiceClient) {

        String adaptiveMtDatasetName =
            String.format(
                "projects/%s/locations/%s/adaptiveMtDatasets/%s", properties.project(), properties.location(),
                properties.datasetId());
        ImportAdaptiveMtFileRequest importAdaptiveMtFileRequest =
            ImportAdaptiveMtFileRequest.newBuilder()
                .setParent(adaptiveMtDatasetName)
                .setGcsInputSource(
                    GcsInputSource.newBuilder()
                        .setInputUri(properties.adaptiveMtGcsUri())
                        .build())
                .build();
        ImportAdaptiveMtFileResponse response =
            translationServiceClient.importAdaptiveMtFile(importAdaptiveMtFileRequest);

        System.out.println("Importing file");
        System.out.println(response);
    }
}
