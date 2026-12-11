package sn.isi.servicecommande.gateway;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import sn.isi.servicecommande.client.ProduitClient;
import sn.isi.servicecommande.dto.ProduitDto;
import sn.isi.servicecommande.exception.ServiceIndisponibleException;

@Component
@RequiredArgsConstructor
@Slf4j
public class ProduitGateway {
    private final ProduitClient produitClient;

    // Création d'une commande : on exige la vraie réponse, sinon l'erreur remonte
    @CircuitBreaker(name = "produit")
    @Retry(name = "produit")
    public ProduitDto getById(Integer id) {
        return produitClient.getById(id);
    }

    // Consultation : on accepte une réponse dégradée (produit à null)
    @CircuitBreaker(name = "produit", fallbackMethod = "produitAbsent")
    public ProduitDto getByIdOuNull(Integer id) {
        return produitClient.getById(id);
    }

    private ProduitDto produitAbsent(Integer id, Throwable t) {
        log.warn("Produit {} indisponible, réponse dégradée : {}", id, t.toString());
        return null;
    }
}
