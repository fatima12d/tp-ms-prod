package sn.isi.msia.service;

import feign.FeignException;
import org.junit.jupiter.api.Test;
import sn.isi.msia.client.CommandeFeignClient;
import sn.isi.msia.client.ProduitFeignClient;
import sn.isi.msia.config.IAProperties;
import sn.isi.msia.dto.AnalyseDTO;
import sn.isi.msia.dto.CommandeDto;
import sn.isi.msia.dto.ProduitDto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AnalyseServiceTest {

    @Test
    void returnsPartialAnalysisWhenProductServiceFails() {
        CommandeFeignClient commandeClient = mock(CommandeFeignClient.class);
        ProduitFeignClient produitClient = mock(ProduitFeignClient.class);
        CommandeDto commande = new CommandeDto(2, "CMD-2", 3, 6, 2, 12000, null, "EN_COURS");
        when(commandeClient.getById(2)).thenReturn(commande);
        when(produitClient.getById(6)).thenThrow(mock(FeignException.class));

        AnalyseService service = new AnalyseService(
                commandeClient,
                produitClient,
                new FallbackService(new IAProperties("qwen2.5:0.5b", new IAProperties.Analyse(100000))));

        AnalyseDTO response = service.analyser(2).join();

        assertEquals(AnalyseDTO.Niveau.MOYEN, response.getNiveau());
        assertTrue(response.getJustification().contains("analyse partielle"));
    }

    @Test
    void returnsLowRiskWhenOrderedQuantityIsBelowAvailableStock() {
        CommandeFeignClient commandeClient = mock(CommandeFeignClient.class);
        ProduitFeignClient produitClient = mock(ProduitFeignClient.class);
        CommandeDto commande = new CommandeDto(4, "CMD-4", 6, 8, 4, 20000, null, "EN_COURS");
        ProduitDto produit = new ProduitDto(8, "Crème main", null, "Cosmétique", 5000.0, 10, true);
        when(commandeClient.getById(4)).thenReturn(commande);
        when(produitClient.getById(8)).thenReturn(produit);

        AnalyseService service = new AnalyseService(
                commandeClient,
                produitClient,
                new FallbackService(new IAProperties("qwen2.5:0.5b", new IAProperties.Analyse(100000))));

        AnalyseDTO response = service.analyser(4).join();

        assertEquals(AnalyseDTO.Niveau.FAIBLE, response.getNiveau());
        assertTrue(response.getJustification().contains("Aucune anomalie"));
    }

    @Test
    void returnsMediumRiskWhenOrderedQuantityExceedsAvailableStock() {
        CommandeFeignClient commandeClient = mock(CommandeFeignClient.class);
        ProduitFeignClient produitClient = mock(ProduitFeignClient.class);
        CommandeDto commande = new CommandeDto(4, "CMD-4", 6, 8, 10, 50000, null, "EN_COURS");
        ProduitDto produit = new ProduitDto(8, "Crème main", null, "Cosmétique", 5000.0, 4, true);
        when(commandeClient.getById(4)).thenReturn(commande);
        when(produitClient.getById(8)).thenReturn(produit);

        AnalyseService service = new AnalyseService(
                commandeClient,
                produitClient,
                new FallbackService(new IAProperties("qwen2.5:0.5b", new IAProperties.Analyse(100000))));

        AnalyseDTO response = service.analyser(4).join();

        assertEquals(AnalyseDTO.Niveau.MOYEN, response.getNiveau());
        assertTrue(response.getJustification().contains("dépasse le stock"));
    }
}
