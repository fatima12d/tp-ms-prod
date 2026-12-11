package sn.isi.msia.service;

import feign.FeignException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ResponseEntity;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.ollama.api.OllamaOptions;
import org.springframework.core.io.DefaultResourceLoader;
import org.mockito.ArgumentMatchers;
import sn.isi.msia.client.ClientFeignClient;
import sn.isi.msia.client.CommandeFeignClient;
import sn.isi.msia.client.ProduitFeignClient;
import sn.isi.msia.config.IAProperties;
import sn.isi.msia.dto.ClientDto;
import sn.isi.msia.dto.CommandeDto;
import sn.isi.msia.dto.ProduitDto;
import sn.isi.msia.dto.RecommandationDTO;
import sn.isi.msia.dto.RecommandationProduitDTO;

import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RecommendationServiceTest {

    private ClientFeignClient clientClient;
    private ProduitFeignClient produitClient;
    private CommandeFeignClient commandeClient;
    private ChatClient chatClient;
    private FallbackService fallbackService;
    private RecommendationService recommendationService;

    private final ClientDto client = new ClientDto(5, "Awa", "Diop", null, null, null);
    private final ProduitDto produit = new ProduitDto(10, "Café", null, "Boisson", 1500.0, 20, true);

    @BeforeEach
    void setUp() {
        clientClient = mock(ClientFeignClient.class);
        produitClient = mock(ProduitFeignClient.class);
        commandeClient = mock(CommandeFeignClient.class);
        chatClient = mock(ChatClient.class, RETURNS_DEEP_STUBS);
        IAProperties properties = new IAProperties("qwen2.5:0.5b", new IAProperties.Analyse(100000));
        fallbackService = new FallbackService(properties);
        LlmService llmService = new LlmService(
                chatClient,
                Runnable::run,
                fallbackService,
                new DefaultResourceLoader(),
                properties,
                new SimpleMeterRegistry()
        );
        recommendationService = new RecommendationService(
                clientClient,
                produitClient,
                commandeClient,
                llmService,
                fallbackService
        );

        when(clientClient.getById(5)).thenReturn(client);
        when(produitClient.getAll()).thenReturn(List.of(produit));
        when(commandeClient.getByClientId(5)).thenReturn(List.of());
        when(commandeClient.getAll()).thenReturn(List.of());
    }

    @Test
    void removesProductsNotPresentInTheCatalogue() {
        RecommandationDTO generated = new RecommandationDTO(5, List.of(
                new RecommandationProduitDTO(10, "Nom inventé", "Produit disponible dans le catalogue actuel."),
                new RecommandationProduitDTO(999, "Hallucination", "Inventé")
        ), RecommandationDTO.Source.LLM);
        when(chatClient.prompt().user(ArgumentMatchers.<Consumer<ChatClient.PromptUserSpec>>any())
                .options(ArgumentMatchers.any(OllamaOptions.class))
                .call().responseEntity(RecommandationDTO.class))
                .thenReturn(new ResponseEntity<ChatResponse, RecommandationDTO>(null, generated));

        RecommandationDTO response = recommendationService.recommander(5).join();

        assertEquals(RecommandationDTO.Source.LLM, response.getSource());
        assertEquals(List.of(new RecommandationProduitDTO(
                10, "Café", "Produit disponible dans le catalogue actuel.")), response.getProduits());
    }

    @Test
    void excludesProductsAlreadyBoughtOrUnavailable() {
        ProduitDto dejaAchete = new ProduitDto(11, "Thé", null, "Boisson", 1200.0, 10, true);
        ProduitDto indisponible = new ProduitDto(12, "Tasse", null, "Accessoire", 800.0, 0, false);
        when(produitClient.getAll()).thenReturn(List.of(produit, dejaAchete, indisponible));
        when(commandeClient.getByClientId(5)).thenReturn(List.of(
                new CommandeDto(1, "CMD-1", 5, 11, 1, 1200, null, "LIVREE")
        ));
        RecommandationDTO generated = new RecommandationDTO(5, List.of(
                new RecommandationProduitDTO(
                        10, "Café", "Produit disponible dans le catalogue actuel."),
                new RecommandationProduitDTO(11, "Thé", "Déjà acheté."),
                new RecommandationProduitDTO(12, "Tasse", "Indisponible.")
        ), RecommandationDTO.Source.LLM);
        when(chatClient.prompt().user(ArgumentMatchers.<Consumer<ChatClient.PromptUserSpec>>any())
                .options(ArgumentMatchers.any(OllamaOptions.class))
                .call().responseEntity(RecommandationDTO.class))
                .thenReturn(new ResponseEntity<ChatResponse, RecommandationDTO>(null, generated));

        RecommandationDTO response = recommendationService.recommander(5).join();

        assertEquals(List.of(new RecommandationProduitDTO(
                        10, "Café", "Produit disponible dans le catalogue actuel.")),
                response.getProduits());
    }

    @Test
    void preservesFallbackSourceReturnedByTheLlmCircuitBreaker() {
        RecommandationDTO generatedFallback = new RecommandationDTO(5, List.of(
                new RecommandationProduitDTO(
                        10, "Café", "Produit fréquemment commandé par les clients.")
        ), RecommandationDTO.Source.FALLBACK);
        when(chatClient.prompt().user(ArgumentMatchers.<Consumer<ChatClient.PromptUserSpec>>any())
                .options(ArgumentMatchers.any(OllamaOptions.class))
                .call().responseEntity(RecommandationDTO.class))
                .thenReturn(new ResponseEntity<ChatResponse, RecommandationDTO>(null, generatedFallback));

        RecommandationDTO response = recommendationService.recommander(5).join();

        assertEquals(RecommandationDTO.Source.FALLBACK, response.getSource());
    }

    @Test
    void replacesAReasonThatIsOnlyAProductLabelWithTheFallback() {
        when(commandeClient.getAll()).thenReturn(List.of(
                new CommandeDto(1, "CMD-1", 8, 10, 4, 6000, null, "LIVREE")
        ));
        RecommandationDTO generated = new RecommandationDTO(5, List.of(
                new RecommandationProduitDTO(10, "Café", "savon de corps")
        ), RecommandationDTO.Source.LLM);
        when(chatClient.prompt().user(ArgumentMatchers.<Consumer<ChatClient.PromptUserSpec>>any())
                .options(ArgumentMatchers.any(OllamaOptions.class))
                .call().responseEntity(RecommandationDTO.class))
                .thenReturn(new ResponseEntity<ChatResponse, RecommandationDTO>(null, generated));

        RecommandationDTO response = recommendationService.recommander(5).join();

        assertEquals(RecommandationDTO.Source.FALLBACK, response.getSource());
        assertEquals(1, response.getProduits().size());
        assertEquals(10, response.getProduits().get(0).getId());
    }

    @Test
    void returnsFallbackWhenTheLlmFutureFails() {
        List<CommandeDto> allOrders = List.of(
                new CommandeDto(1, "CMD-1", 8, 10, 4, 6000, null, "LIVREE")
        );
        when(commandeClient.getAll()).thenReturn(allOrders);
        when(chatClient.prompt().user(ArgumentMatchers.<Consumer<ChatClient.PromptUserSpec>>any())
                .options(ArgumentMatchers.any(OllamaOptions.class))
                .call().responseEntity(RecommandationDTO.class))
                .thenThrow(new IllegalStateException("Ollama indisponible"));

        RecommandationDTO response = recommendationService.recommander(5).join();

        assertEquals(RecommandationDTO.Source.FALLBACK, response.getSource());
        assertEquals(1, response.getProduits().size());
        assertEquals(10, response.getProduits().get(0).getId());
    }

    @Test
    void returnsDegradedFallbackWhenTheCatalogueServiceFails() {
        when(produitClient.getAll()).thenThrow(mock(FeignException.class));

        RecommandationDTO response = recommendationService.recommander(5).join();

        assertEquals(RecommandationDTO.Source.FALLBACK, response.getSource());
        assertTrue(response.getProduits().isEmpty());
    }
}
