# SA TACC – Translations SDK

SDK de tradução automática para aplicações Spring Boot, integrado à **Google Cloud Translation API v3**.  
Detecta campos anotados em entidades JPA, persiste as traduções em banco de dados e as expõe dinamicamente via serialização Jackson, respeitando o `Locale` da requisição.

---

## Sumário

- [Visão Geral](#visão-geral)
- [Comparação de Abordagens](#comparação-de-abordagens)
- [Requisitos](#requisitos)
- [Instalação](#instalação)
- [Configuração](#configuração)
  - [Propriedades](#propriedades)
  - [Glossário](#glossário)
  - [Adaptive MT](#adaptive-mt)
  - [Credenciais Google](#credenciais-google)
  - [Schema do Banco de Dados](#schema-do-banco-de-dados)
- [Como Usar](#como-usar)
  - [@Translatable – Captura na persistência](#translatable--captura-na-persistência)
  - [@Translate – Serialização automática](#translate--serialização-automática)
- [Fluxo Interno](#fluxo-interno)
- [Cache](#cache)
- [Idiomas Suportados](#idiomas-suportados)
- [Build](#build)

---

## Comparação de Abordagens

A tabela abaixo ilustra como cada abordagem se comporta na prática com termos do agronegócio:

| Termo original (pt) | Cloud Translation | + Glossário | + Adaptive MT |
|---|---|---|---|
| *Milho verde* | Sweet Corn ❌ | **Green Corn** ✅ | **Green Corn** ✅ |
| *Comprador de Café Crú* | Buyer of Raw Coffee ❌ | Buyer of Raw Coffee ❌ | **Green Coffee Buyer** ✅ |

> **Cloud Translation** — tradução genérica, sem contexto de domínio.  
> **Cloud Translation + Glossário** — aplica mapeamentos fixos de termos, corrigindo vocabulário específico como *milho verde → green corn*.  
> **Adaptive MT** — aprende com o corpus validado do negócio, produzindo traduções contextualmente corretas como *café crú → green coffee*.

---

## Visão Geral

O SDK realiza dois papéis complementares:

| Papel | Mecanismo | Quando ocorre |
|---|---|---|
| **Captura de termos** | `@Translatable` + `TranslatableEntityListener` (JPA) | `@PostPersist` / `@PostUpdate` |
| **Entrega da tradução** | `@Translate` + `TranslateSerializer` (Jackson) | Serialização JSON |

Ao persistir uma entidade, os campos marcados com `@Translatable` são enviados em paralelo à Google Translate API para os idiomas **en**, **es** e **pt-BR** e armazenados na tabela `translations`. Na serialização, o campo anotado com `@Translate` é substituído pela tradução correspondente ao `Locale` da requisição HTTP atual.

---

## Requisitos

| Dependência | Versão mínima |
|---|---|
| Java | 21 |
| Spring Boot | 3.3.x |
| Spring Data JPA | (incluso no Spring Boot) |
| Google Cloud Translate | 2.86.0 |
| Banco de dados relacional | PostgreSQL (recomendado) |

---

## Instalação

Adicione a dependência ao `pom.xml` do projeto consumidor:

```xml
<dependency>
    <groupId>example.api</groupId>
    <artifactId>transalate-api-sdk</artifactId>
    <version>1.0.0-SNAPSHOT</version>
</dependency>
```

O SDK utiliza **Spring Boot Auto-configuration**, portanto nenhuma anotação adicional é necessária na aplicação.

---

## Configuração

### Propriedades

Adicione as seguintes propriedades ao `application.yml` da aplicação consumidora:

```yaml
translate:
  enable: true                              # Habilita/desabilita o SDK (padrão: true)
  google:
    project: my-gcp-project-id             # ID do projeto no Google Cloud Platform
    credentials: classpath:google/credentials.json  # Caminho para o arquivo de credenciais
    location: us-central1                  # Região do GCP (padrão: us-central1)
    dataset-id: my-adaptive-mt-dataset     # ID do dataset Adaptive MT
    glossary-id: my-glossary               # ID do glossário de terminologia
    glossary-gcs-uri: gs://my-bucket/translate/glossary.csv   # URI do CSV do glossário no GCS
    adaptive-mt-gcs-uri: gs://my-bucket/translate/corpus.tsv  # URI do TSV do Adaptive MT no GCS
```

| Propriedade | Descrição | Padrão |
|---|---|---|
| `translate.enable` | Habilita ou desabilita toda a funcionalidade de tradução | `true` |
| `translate.google.project` | ID do projeto no Google Cloud Platform | — |
| `translate.google.credentials` | Caminho do arquivo JSON de credenciais. Suporta `classpath:` e `file:` | — |
| `translate.google.location` | Região GCP dos serviços de tradução | `us-central1` |
| `translate.google.dataset-id` | ID do dataset do **Adaptive MT** usado para traduções personalizadas | `""` |
| `translate.google.glossary-id` | ID do **glossário** de terminologia específica do domínio | `""` |
| `translate.google.glossary-gcs-uri` | URI do arquivo **CSV** no GCS utilizado na criação/atualização do glossário | `""` |
| `translate.google.adaptive-mt-gcs-uri` | URI do arquivo **TSV** no GCS utilizado na importação do corpus Adaptive MT | `""` |

> Quando `translate.enable=false`, os campos `@Translate` retornam o valor original sem consultar o banco ou a API.

#### Glossário

O glossário garante consistência na tradução de termos específicos do domínio (ex.: nomes de culturas agrícolas, unidades de medida). O arquivo CSV deve seguir o formato aceito pela Google Translation API:

```
pt,en,es
Milho,Corn,Maíz
Soja,Soybean,Soja
```

Gerencie o glossário via SDK chamando diretamente os métodos de `GoogleTranslateService`:

| Método | Descrição |
|---|---|
| `createGlossary()` | Cria o glossário no GCP a partir do arquivo em `glossary-gcs-uri` |
| `deleteGlossary()` | Remove o glossário do GCP |

#### Adaptive MT

O Adaptive MT permite que a API aprenda com um corpus de traduções já validadas (pares origem/destino em formato TSV), produzindo resultados mais aderentes ao vocabulário do negócio.

| Método | Descrição |
|---|---|
| `createAdaptiveMtDataset()` | Cria o dataset no GCP identificado por `dataset-id` |
| `importAdaptiveMtFile()` | Importa o corpus TSV de `adaptive-mt-gcs-uri` para o dataset |

### Credenciais Google

1. Acesse o [Google Cloud Console](https://console.cloud.google.com/).
2. Crie uma **Service Account** com o papel `Cloud Translation API User`.
3. Gere e baixe a chave no formato JSON.
4. Coloque o arquivo em `src/main/resources/google/credentials.json` (ou em qualquer caminho acessível via `classpath:` / `file:`).

### Schema do Banco de Dados

O SDK espera que a tabela `translations` exista no banco de dados da aplicação:

```sql
CREATE TABLE translations (
    key         VARCHAR(512) PRIMARY KEY,
    english     TEXT,
    spanish     TEXT,
    portuguese  TEXT
);
```

---

## Como Usar

### `@Translatable` – Captura na persistência

Marque os campos da entidade JPA cujos valores devem ser traduzidos automaticamente após cada `INSERT` ou `UPDATE`.  
A entidade deve implementar a interface `TranslatableEntity`.

```java
import jakarta.persistence.Entity;
import jakarta.persistence.Id;

import translate.example.api.Translatable;

@Entity
public class Produto {

    @Id
    private Long id;

    @Translatable
    private String nome;   // valor capturado e enviado para tradução

    private String codigo; // não traduzido
}
```

> **Como funciona:** `TranslatableEntity` registra o `TranslatableEntityListener` via `@EntityListeners`. Após cada persistência, o listener extrai os campos `@Translatable`, verifica quais termos ainda não existem na tabela `translations` e, para os novos, chama a Google Translate API em paralelo para **en**, **es** e **pt-BR**, persistindo os resultados.

---

### `@Translate` – Serialização automática

Marque os campos de DTOs/respostas JSON para que o valor seja substituído pela tradução do `Locale` da requisição HTTP atual.

```java
import translate.example.api.Translate;

public class ProdutoResponse {

    private Long id;

    @Translate
    private String nome;   // traduzido automaticamente na serialização JSON
}
```

O `Locale` é lido via `LocaleContextHolder` (Spring MVC). Para alterar o idioma da resposta, basta enviar o header HTTP:

```
Accept-Language: en
Accept-Language: es
Accept-Language: pt
```

---

## Fluxo Interno

> 📄 Documentação completa do fluxo de comunicação: [TDN – SA Comercialização Translation SDK](https://tdn.totvs.com/pages/viewpage.action?pageId=1054134206)

```
POST/PUT Entidade JPA
        │
        ▼
TranslatableEntityListener (@PostPersist / @PostUpdate)
        │
        ├─ Extrai campos @Translatable
        ├─ Verifica termos ausentes na tabela translations
        │
        └─ GoogleTranslateService (paralelo)
               ├─ translateText(terms, "en")
               ├─ translateText(terms, "es")
               └─ translateText(terms, "pt-BR")
                        │
                        ▼
               Persiste em translations (ON CONFLICT DO NOTHING)

────────────────────────────────────────────────────

GET Serialização JSON
        │
        ▼
TranslateSerializer (@Translate)
        │
        ├─ Lê Locale da requisição (LocaleContextHolder)
        ├─ Busca tradução em cache (Caffeine)
        │    └─ Cache miss → consulta tabela translations
        └─ Retorna valor traduzido (ou original se não encontrado)
```

---

## Cache

O SDK possui cache **in-memory** via **Caffeine** com as seguintes configurações:

| Parâmetro | Valor |
|---|---|
| TTL | 7 dias |
| Tamanho máximo | 500 entradas |
| Cache de registros brutos | `translations-raw-cache` |
| Cache de valores traduzidos | `translations-data-cache` |

Os caches são registrados com o `CacheManager` do próprio SDK (`cacheManager`), evitando conflito com o `CacheManager` da aplicação.

---

## Idiomas Suportados

| Código `Locale` | Idioma |
|---|---|
| `en` | Inglês |
| `es` | Espanhol |
| `pt` | Português (Brasil) |

> Locales não mapeados resultam em retorno vazio, com log de aviso (`WARN`).

---

## Build

```bash
mvn clean install
```

O artefato gerado é:

```
target/sa-taco-translations-sdk-1.0.0-SNAPSHOT.jar
```

---

## Exemplo de Uso
![Exemplo de uso do SDK](docs/usage_exemplo.png)


