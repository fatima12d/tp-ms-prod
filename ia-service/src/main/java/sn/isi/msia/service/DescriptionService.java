package sn.isi.msia.service;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import sn.isi.msia.client.ProduitFeignClient;
import sn.isi.msia.dto.DescriptionDTO;
import sn.isi.msia.dto.ProduitDto;
import sn.isi.msia.exception.ResourceNotFoundException;

import java.util.concurrent.CompletableFuture;

@Service
@RequiredArgsConstructor
@Slf4j
public class DescriptionService {

    private final ProduitFeignClient produitClient;
    private final LlmService llmService;
    private final FallbackService fallbackService;

    public CompletableFuture<DescriptionDTO> generer(Integer produitId) {
        ProduitDto produit;
        try {
            produit = produitClient.getById(produitId);
        } catch (FeignException.NotFound exception) {
            throw new ResourceNotFoundException("Produit " + produitId + " introuvable.");
        } catch (FeignException exception) {
            log.warn("Produit indisponible; retour d'une description dégradée pour l'identifiant {}", produitId);
            return CompletableFuture.completedFuture(fallbackService.descriptionIndisponible(produitId));
        }
        if (produit == null) {
            throw new ResourceNotFoundException("Produit " + produitId + " introuvable.");
        }
        return llmService.genererDescription(produit)
                .exceptionally(error -> fallbackService.description(produit, "fallback"));
    }
}
