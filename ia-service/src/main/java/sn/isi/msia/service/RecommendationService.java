package sn.isi.msia.service;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import sn.isi.msia.client.ClientFeignClient;
import sn.isi.msia.client.CommandeFeignClient;
import sn.isi.msia.client.ProduitFeignClient;
import sn.isi.msia.dto.ClientDto;
import sn.isi.msia.dto.CommandeDto;
import sn.isi.msia.dto.ProduitDto;
import sn.isi.msia.dto.RecommandationDTO;
import sn.isi.msia.dto.RecommandationProduitDTO;
import sn.isi.msia.exception.ResourceNotFoundException;

import java.util.List;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class RecommendationService {

    private final ClientFeignClient clientClient;
    private final ProduitFeignClient produitClient;
    private final CommandeFeignClient commandeClient;
    private final LlmService llmService;
    private final FallbackService fallbackService;

    public CompletableFuture<RecommandationDTO> recommander(Integer clientId) {
        ClientDto client;
        try {
            client = clientClient.getById(clientId);
        } catch (FeignException.NotFound exception) {
            throw new ResourceNotFoundException("Client " + clientId + " introuvable.");
        }
        if (client == null) {
            throw new ResourceNotFoundException("Client " + clientId + " introuvable.");
        }

        List<ProduitDto> catalogue;
        try {
            catalogue = produitClient.getAll();
        } catch (FeignException exception) {
            log.warn("Catalogue indisponible; réponse de recommandation dégradée pour le client {}", clientId);
            return fallback(clientId, List.of(), List.of(), List.of());
        }

        List<CommandeDto> historiqueClient;
        try {
            historiqueClient = commandeClient.getByClientId(clientId);
        } catch (FeignException exception) {
            log.warn("Historique des commandes indisponible; réponse dégradée pour le client {}", clientId);
            return fallback(clientId, catalogue, List.of(), List.of());
        }

        List<CommandeDto> toutesCommandes;
        try {
            toutesCommandes = commandeClient.getAll();
        } catch (FeignException exception) {
            log.warn("Commandes indisponibles; réponse dégradée pour le client {}", clientId);
            return fallback(clientId, catalogue, historiqueClient, List.of());
        }

        return llmService.recommander(clientId, catalogue, historiqueClient, toutesCommandes)
                .completeOnTimeout(
                        fallbackService.recommandation(clientId, catalogue, historiqueClient, toutesCommandes),
                        35,
                        TimeUnit.SECONDS)
                .thenApply(reponse -> filtrerHallucinations(clientId, reponse, catalogue, historiqueClient))
                .thenApply(reponse -> reponse.getProduits().isEmpty()
                        ? fallbackService.recommandation(clientId, catalogue, historiqueClient, toutesCommandes)
                        : reponse)
                .exceptionally(error -> fallbackService.recommandation(
                        clientId, catalogue, historiqueClient, toutesCommandes));
    }

    private CompletableFuture<RecommandationDTO> fallback(
            Integer clientId,
            List<ProduitDto> catalogue,
            List<CommandeDto> historiqueClient,
            List<CommandeDto> toutesCommandes
    ) {
        return CompletableFuture.completedFuture(
                fallbackService.recommandation(clientId, catalogue, historiqueClient, toutesCommandes));
    }

    private RecommandationDTO filtrerHallucinations(
            Integer clientId,
            RecommandationDTO reponse,
            List<ProduitDto> catalogue,
            List<CommandeDto> historiqueClient
    ) {
        if (reponse == null || reponse.getProduits() == null) {
            throw new IllegalStateException("Le modèle n'a pas retourné de liste de recommandations.");
        }

        Set<Integer> dejaAchetes = historiqueClient.stream()
                .map(CommandeDto::getProduitId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Integer, ProduitDto> produitsConnus = catalogue.stream()
                .filter(ProduitDto::isDisponible)
                .filter(produit -> produit.getId() != null)
                .collect(Collectors.toMap(ProduitDto::getId, Function.identity(), (first, ignored) -> first));

        Set<Integer> idsVus = new HashSet<>();
        List<RecommandationProduitDTO> produits = reponse.getProduits().stream()
                .filter(Objects::nonNull)
                .filter(recommandation -> recommandation.getId() != null)
                .filter(recommandation -> raisonValide(recommandation.getRaison()))
                .filter(recommandation -> !dejaAchetes.contains(recommandation.getId()))
                .filter(recommandation -> produitsConnus.containsKey(recommandation.getId()))
                .filter(recommandation -> idsVus.add(recommandation.getId()))
                .limit(3)
                .map(recommandation -> {
                    ProduitDto produit = produitsConnus.get(recommandation.getId());
                    return new RecommandationProduitDTO(
                            produit.getId(), produit.getLibelle(), recommandation.getRaison());
                })
                .toList();

        RecommandationDTO.Source source = reponse.getSource() == null
                ? RecommandationDTO.Source.LLM
                : reponse.getSource();
        return new RecommandationDTO(clientId, produits, source);
    }

    private boolean raisonValide(String raison) {
        if (raison == null || raison.isBlank()) {
            return false;
        }

        int nombreMots = raison.trim().split("\\s+").length;
        return nombreMots >= 5 && nombreMots <= 12;
    }
}
