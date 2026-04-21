package example.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Propriedades de configuração do SDK de traduções.
 *
 * <p>Exemplo de configuração no {@code application.yml}:
 * <pre>
 * sdk:
 *   translate:
 *     project-id: my-gcp-project
 *     location: us-central1
 *     credentials-path: classpath:google/credentials.json
 *     location: us-central1
 * </pre>
 */
@ConfigurationProperties(prefix = "translate.google")
public record GoogleProperties(

    // ID do projeto no Google Cloud Platform.
    String project,

    // Caminho para o arquivo de credenciais JSON do Google Service Account.
    // Suporta prefixos classpath: e file:.
    String credentials,

    // Localização para os serviços de tradução. O valor padrão é "us-central1".
    @DefaultValue("us-central1")
    String location,

    // ID do dataset do Adaptive MT utilizado para traduções personalizadas.
    @DefaultValue("")
    String datasetId,

    // ID do glossário utilizado para traduções com terminologia específica.
    @DefaultValue("")
    String glossaryId,

    // URI do arquivo CSV no GCS utilizado para criação do glossário.
    @DefaultValue("")
    String glossaryGcsUri,

    // URI do arquivo TSV no GCS utilizado para importação do Adaptive MT.
    @DefaultValue("")
    String adaptiveMtGcsUri

) {
}
