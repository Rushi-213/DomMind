# DocMind AI Backend — MySQL + Java 25 Edition

Spring Boot + Spring AI Retrieval-Augmented Generation (RAG) backend configured for **MySQL** (`localhost:3306`) and **Java 25**.

## What Was Changed for MySQL
1. **MySQL Connector (`pom.xml`)**: Replaced `org.postgresql:postgresql` with `com.mysql:mysql-connector-j`.
2. **MySQL Datasource (`application-dev.yml`)**: Configured `jdbc:mysql://localhost:3306/docmind?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC` with username `root` and password `Atharva$311` (auto-creates the `docmind` schema on startup).
3. **Vector Store (`ProjectConfig.java`, `VectorStorePersistenceService.java`, `DocumentMetadataService.java`)**: Replaced PostgreSQL-only `pgvector` with Spring AI's `SimpleVectorStore` (`spring-ai-vector-store`) backed by automatic JSON persistence at `./data/vector-store.json`, preserving full user-level metadata filtering (`user_id`, `document_id`) and filter-based vector deletion without requiring Docker or PostgreSQL.

## Prerequisites
1. **JDK 25** (`java -version` -> 25.x)
2. **Maven 3.9+** (`mvn -version`)
3. **MySQL 8.x** running on `localhost:3306` (e.g., MySQL Server or XAMPP MySQL) with `root` password `Atharva$311`
4. **OpenAI API Key** (`OPENAI_API_KEY`)

## How to Run

### Option A: PowerShell / Terminal
```powershell
$env:OPENAI_API_KEY="sk-your-openai-api-key"
mvn spring-boot:run
```

### Option B: IntelliJ IDEA
1. Open this folder (`docmind-backend`) as a Maven project and ensure Project SDK is set to **Java 25**.
2. Open **Run -> Edit Configurations -> DocMindBackendApplication -> Modify options -> Environment variables** and add:
   `OPENAI_API_KEY=sk-your-openai-api-key`
3. Run `DocMindBackendApplication`.

## Endpoints
- **API Base URL**: `http://localhost:8081/api/v1`
- **Swagger UI**: `http://localhost:8081/swagger-ui.html`
- **OpenAPI JSON**: `http://localhost:8081/v3/api-docs`
