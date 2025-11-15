package ma.emsi.cherqui.tp4_partieweb_cherqui.llm;

import dev.langchain4j.data.document.loader.FileSystemDocumentLoader;
import dev.langchain4j.data.document.parser.apache.tika.ApacheTikaDocumentParser;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.googleai.GoogleAiEmbeddingModel;
import dev.langchain4j.model.googleai.GoogleAiGeminiChatModel;
import dev.langchain4j.rag.DefaultRetrievalAugmentor;
import dev.langchain4j.rag.RetrievalAugmentor;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.content.retriever.EmbeddingStoreContentRetriever;
import dev.langchain4j.rag.content.retriever.WebSearchContentRetriever;
import dev.langchain4j.rag.query.router.DefaultQueryRouter;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.web.search.tavily.TavilyWebSearchEngine;

import jakarta.enterprise.context.Dependent;

import java.io.InputStream;
import java.io.Serializable;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.List;

@Dependent
public class LlmClientPourGemini implements Serializable {

    public interface Assistant {
        String chat(String prompt);
    }

    private Assistant assistant;
    private ChatMemory chatMemory;
    private String systemRole;

    public LlmClientPourGemini() {

        // ==== 1. API key ====
        String apiKey = System.getenv("GEMINI_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("La clé API Gemini n'est pas définie dans GEMINI_API_KEY");
        }

        // ==== 2. Tavily API key ====
        String tavilyApi = System.getenv("TAVILY_API_KEY");
        if (tavilyApi == null || tavilyApi.isBlank()) {
            throw new IllegalStateException("La clé API Tavily n'est pas définie dans TAVILY_API_KEY");
        }

        // ==== 3. Chat Model ====
        ChatLanguageModel chatModel = GoogleAiGeminiChatModel.builder()
                .apiKey(apiKey)
                .temperature(0.7)
                .modelName("gemini-2.5-flash")
                .timeout(Duration.ofSeconds(60))
                .logRequestsAndResponses(true)
                .build();

        // ==== 4. Embedding Model ====
        EmbeddingModel embeddingModel = GoogleAiEmbeddingModel.builder()
                .apiKey(apiKey)
                .modelName("text-embedding-004")
                .build();

        this.chatMemory = MessageWindowChatMemory.withMaxMessages(10);

        // ==== 5. Ingestion PDF ====
        EmbeddingStore<TextSegment> store1 = new InMemoryEmbeddingStore<>();
        EmbeddingStore<TextSegment> store2 = new InMemoryEmbeddingStore<>();

        ingestPdf("doc/Genie.pdf", store1, embeddingModel);
        ingestPdf("doc/MobileIA.pdf", store2, embeddingModel);


        ContentRetriever retrieverPdf1 = EmbeddingStoreContentRetriever.builder()
                .embeddingStore(store1)
                .embeddingModel(embeddingModel)
                .maxResults(3)
                .build();

        ContentRetriever retrieverPdf2 = EmbeddingStoreContentRetriever.builder()
                .embeddingStore(store2)
                .embeddingModel(embeddingModel)
                .maxResults(3)
                .build();

        // ==== 6. Tavily Web Search ====
        var tavilyEngine = TavilyWebSearchEngine.builder()
                .apiKey(tavilyApi)
                .build();

        ContentRetriever webRetriever = WebSearchContentRetriever.builder()
                .webSearchEngine(tavilyEngine)
                .maxResults(3)
                .build();

        // ==== 7. Router (PDF1 / PDF2 / Web) ====
        var router = new DefaultQueryRouter(
                retrieverPdf1,
                retrieverPdf2,
                webRetriever
        );

        // ==== 8. Retrieval Augmentor ====
        RetrievalAugmentor augmentor = DefaultRetrievalAugmentor.builder()
                .queryRouter(router)
                .build();

        // ==== 9. Assistant RAG ====
        this.assistant = AiServices.builder(Assistant.class)
                .chatLanguageModel(chatModel)
                .chatMemory(chatMemory)
                .retrievalAugmentor(augmentor)
                .build();
    }

    // ==== INGESTION PDF ====
    private void ingestPdf(String classpathLocation,
                           EmbeddingStore<TextSegment> store,
                           EmbeddingModel embModel) {

        try (InputStream is = getClass().getClassLoader().getResourceAsStream(classpathLocation)) {

            if (is == null) {
                throw new IllegalArgumentException("Fichier introuvable dans le classpath : " + classpathLocation);
            }

            // Copier le PDF dans un fichier temporaire
            Path tempFile = Files.createTempFile("pdf_", ".pdf");
            Files.copy(is, tempFile, StandardCopyOption.REPLACE_EXISTING);

            // Charger et splitter le document
            var document = FileSystemDocumentLoader.loadDocument(tempFile, new ApacheTikaDocumentParser());
            var segments = DocumentSplitters.recursive(500, 100).split(document);

            for (TextSegment seg : segments) {
                Embedding emb = embModel.embed(seg.text()).content();
                store.add(emb, seg);
            }

            Files.delete(tempFile);

        } catch (Exception e) {
            throw new RuntimeException("Erreur ingestion PDF : " + classpathLocation, e);
        }
    }


    // === Rôles système ===
    public void setSystemRole(String systemRole) {
        this.systemRole = systemRole;
        this.chatMemory.clear();
        this.chatMemory.add(SystemMessage.from(systemRole));
    }

    public String poserQuestion(String question) {
        return assistant.chat(question);
    }

    public void reinitialiserConversation() {
        this.chatMemory.clear();
        this.systemRole = null;
    }
}



