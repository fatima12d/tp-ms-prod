package sn.isi.msia.service;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import sn.isi.msia.client.CommandeFeignClient;
import sn.isi.msia.client.ProduitFeignClient;
import sn.isi.msia.dto.AnalyseDTO;
import sn.isi.msia.dto.CommandeDto;
import sn.isi.msia.dto.ProduitDto;
import sn.isi.msia.exception.ResourceNotFoundException;

import java.util.concurrent.CompletableFuture;

@Service
@RequiredArgsConstructor
@Slf4j
public class AnalyseService {

    private final CommandeFeignClient commandeClient;
    private final ProduitFeignClient produitClient;
    private final FallbackService fallbackService;

    public CompletableFuture<AnalyseDTO> analyser(Integer commandeId) {
        CommandeDto commande = commandeClient.getById(commandeId);
        if (commande == null) {
            throw new ResourceNotFoundException("Commande " + commandeId + " introuvable.");
        }

        ProduitDto produit;
        try {
            produit = commande.getProduitId() == null
                    ? null
                    : produitClient.getById(commande.getProduitId());
        } catch (FeignException exception) {
            log.warn("Produit indisponible; analyse dégradée pour la commande {}", commandeId);
            return CompletableFuture.completedFuture(fallbackService.analyse(commande, null));
        }

        return CompletableFuture.completedFuture(fallbackService.analyse(commande, produit));
    }
}
