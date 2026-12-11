package sn.isi.msia.service;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.timelimiter.annotation.TimeLimiter;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.ai.ollama.api.OllamaOptions;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.core.io.ResourceLoader;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;
import sn.isi.msia.config.IAProperties;
import sn.isi.msia.dto.CommandeDto;
import sn.isi.msia.dto.DescriptionDTO;
import sn.isi.msia.dto.ProduitDto;
import sn.isi.msia.dto.RecommandationDTO;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class LlmService {

    private static final String RECOMMANDATION_PROMPT = "classpath:prompts/recommandation.st";
    private static final String DESCRIPTION_PROMPT = "classpath:prompts/description.st";

    private static final Map<String, Object> RECOMMANDATION_SCHEMA = Map.of(
            "type", "object",
            "properties", Map.of(
                    "clientId", Map.of("type", "integer"),
                    "produits", Map.of(
                            "type", "array",
                            "maxItems", 3,
                            "items", Map.of(
                                    "type", "object",
                                    "properties", Map.of(
                                            "id", Map.of("type", "integer"),
                                            "nom", Map.of("type", "string"),
                                            "raison", Map.of("type", "string")),
                                    "required", List.of("id", "nom", "raison"),
                                    "additionalProperties", false)),
                    "source", Map.of("type", "string", "enum", List.of("LLM"))),
            "required", List.of("clientId", "produits", "source"),
            "additionalProperties", false);

    private final ChatClient chatClient;
    @Qualifier("llmTaskExecutor")
    private final TaskExecutor executor;
    private final FallbackService fallbackService;
    private final ResourceLoader resourceLoader;
    private final IAProperties properties;
    private final MeterRegistry meterRegistry;

    // ------------------------------------------------------------------
    // Recommandation
    // ------------------------------------------------------------------
    @CircuitBreaker(name = "llm", fallbackMethod = "recommandationFallback")
    @TimeLimiter(name = "llm")
    public CompletableFuture<RecommandationDTO> recommander(
            Integer clientId,
            List<ProduitDto> catalogue,
            List<CommandeDto> historiqueClient,
            List<CommandeDto> toutesCommandes
    ) {
        Map<Integer, Integer> achatsParProduit = sommerQuantites(historiqueClient);
        Map<Integer, Integer> populariteParProduit = sommerQuantites(toutesCommandes);
        String historique = achatsParProduit.isEmpty()
                ? "Aucun achat enregistré."
                : achatsParProduit.toString();
        String popularite = formaterPopularite(catalogue, populariteParProduit);
        String produitsDisponibles = catalogue.stream()
                .filter(ProduitDto::isDisponible)
                .map(this::formaterProduit)
                .collect(Collectors.joining("\n"));

        return CompletableFuture.supplyAsync(() -> measureLlmCall("recommendation", () -> {
            // UN SEUL appel au LLM : responseEntity renvoie la réponse et l'objet converti
            var result = chatClient.prompt()
                    .user(user -> user.text(resourceLoader.getResource(RECOMMANDATION_PROMPT))
                            .param("clientId", clientId)
                            .param("historique", historique)
                            .param("popularite", popularite)
                            .param("produits", produitsDisponibles))
                    .options(
                            OllamaOptions.builder()
                            .format(RECOMMANDATION_SCHEMA)
                            .temperature(0.3)
                            .numPredict(192)
                            .build())
                    .call()
                    .responseEntity(RecommandationDTO.class);
            recordTokenUsage(result.response());
            return result.entity();
        }), executor);
    }

    public CompletableFuture<RecommandationDTO> recommandationFallback(
            Integer clientId,
            List<ProduitDto> catalogue,
            List<CommandeDto> historiqueClient,
            List<CommandeDto> toutesCommandes,
            Throwable cause
    ) {
        return CompletableFuture.completedFuture(
                fallbackService.recommandation(clientId, catalogue, historiqueClient, toutesCommandes));
    }

    // ------------------------------------------------------------------
    // Description produit
    // ------------------------------------------------------------------
    @CircuitBreaker(name = "llm", fallbackMethod = "descriptionFallback")
    @TimeLimiter(name = "llm")
    @Cacheable(
            cacheNames = "product-descriptions",
            key = "#p0.id + ':' + #p0.libelle + ':' + #p0.categorie + ':' + #p0.prix",
            unless = "#result == null || #result.modele == 'fallback'"
    )
    public CompletableFuture<DescriptionDTO> genererDescription(ProduitDto produit) {
        String descriptionExistante = (produit.getDescription() == null
                || produit.getDescription().isBlank()
                || produit.getDescription().equalsIgnoreCase(produit.getCategorie()))
                ? "non renseignée"
                : produit.getDescription();

        return CompletableFuture.supplyAsync(() -> measureLlmCall("description", () -> {
            // UN SEUL appel au LLM : on lit le texte depuis la ChatResponse
            ChatResponse chatResponse = chatClient.prompt()
                    .user(user -> user.text(resourceLoader.getResource(DESCRIPTION_PROMPT))
                            .param("nom", produit.getLibelle())
                            .param("categorie", produit.getCategorie())
                            .param("prix", formaterPrix(produit.getPrix()))
                            .param("description", descriptionExistante))
                    .options(OllamaOptions.builder()
                            .temperature(0.2)
                            .repeatPenalty(1.3)
                            .numPredict(256)
                            .build())
                    .call()
                    .chatResponse();
            recordTokenUsage(chatResponse);

            String texte = (chatResponse == null || chatResponse.getResult() == null)
                    ? null
                    : chatResponse.getResult().getOutput().getText();
            if (texte == null || texte.isBlank()) {
                throw new IllegalStateException("Le modèle n'a retourné aucune description.");
            }
            return new DescriptionDTO(produit.getId(), limiterMots(texte, 80), properties.modele());
        }), executor);
    }

    public CompletableFuture<DescriptionDTO> descriptionFallback(ProduitDto produit, Throwable cause) {
        return CompletableFuture.completedFuture(fallbackService.description(produit, "fallback"));
    }

    // ------------------------------------------------------------------
    // Métriques (Micrometer)
    // ------------------------------------------------------------------
    private <T> T measureLlmCall(String operation, Supplier<T> call) {
        Timer.Sample sample = Timer.start(meterRegistry);
        String outcome = "success";
        try {
            return call.get();
        } catch (RuntimeException exception) {
            outcome = "failure";
            throw exception;
        } finally {
            sample.stop(Timer.builder("llm.request.duration")
                    .tag("operation", operation)
                    .tag("outcome", outcome)
                    .register(meterRegistry));
        }
    }

    private void recordTokenUsage(ChatResponse response) {
        if (response == null || response.getMetadata() == null || response.getMetadata().getUsage() == null) {
            return;
        }
        var usage = response.getMetadata().getUsage();
        recordTokenCount("prompt", usage.getPromptTokens());
        recordTokenCount("completion", usage.getCompletionTokens());
        recordTokenCount("total", usage.getTotalTokens());
    }

    private void recordTokenCount(String type, Number tokenCount) {
        if (tokenCount == null) {
            return;
        }
        Counter.builder("llm.tokens")
                .baseUnit("tokens")
                .tag("type", type)
                .tag("model", properties.modele())
                .register(meterRegistry)
                .increment(tokenCount.doubleValue());
    }

    // ------------------------------------------------------------------
    // Utilitaires
    // ------------------------------------------------------------------
    private String limiterMots(String texte, int limite) {
        String t = texte.replaceAll("[*#_`]+", "")   // retire le Markdown
                .replaceAll("\\s+", " ")              // normalise espaces et sauts de ligne
                .trim();
        String[] mots = t.split(" ");
        if (mots.length > limite) {
            t = String.join(" ", Arrays.copyOf(mots, limite));
        }
        int fin = Math.max(t.lastIndexOf('.'), Math.max(t.lastIndexOf('!'), t.lastIndexOf('?')));
        return fin > 0 ? t.substring(0, fin + 1) : t;   // coupe à la dernière phrase complète
    }

    private String formaterProduit(ProduitDto produit) {
        String description = produit.getDescription() == null
                ? ""
                : produit.getDescription().replaceAll("\\s+", " ").trim();
        if (description.length() > 100) {
            description = description.substring(0, 100);
        }

        return "id=%s, nom=%s, categorie=%s, description=%s".formatted(
                produit.getId(), produit.getLibelle(), produit.getCategorie(), description);
    }

    private Map<Integer, Integer> sommerQuantites(List<CommandeDto> commandes) {
        return commandes.stream()
                .filter(commande -> commande.getProduitId() != null)
                .collect(Collectors.groupingBy(
                        CommandeDto::getProduitId,
                        Collectors.summingInt(commande ->
                                commande.getQuantiteCommande() == null ? 0 : commande.getQuantiteCommande())
                ));
    }

    private String formaterPopularite(
            List<ProduitDto> catalogue,
            Map<Integer, Integer> populariteParProduit
    ) {
        String popularite = catalogue.stream()
                .filter(ProduitDto::isDisponible)
                .filter(produit -> produit.getId() != null)
                .map(produit -> "produitId=%d, quantiteTotale=%d".formatted(
                        produit.getId(), populariteParProduit.getOrDefault(produit.getId(), 0)))
                .collect(Collectors.joining("\n"));
        return popularite.isBlank() ? "Aucune donnée de popularité." : popularite;
    }

    private String formaterPrix(Double prix) {
        if (prix == null) {
            return "non renseigné";
        }
        return String.format(java.util.Locale.ROOT, "%.2f", prix)
                .replaceAll("0+$", "")
                .replaceAll("\\.$", "");
    }
}
