package sn.isi.msia.service;

import feign.FeignException;
import org.junit.jupiter.api.Test;
import sn.isi.msia.config.IAProperties;
import sn.isi.msia.dto.DescriptionDTO;
import sn.isi.msia.client.ProduitFeignClient;
import sn.isi.msia.dto.ProduitDto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DescriptionServiceTest {

    @Test
    void returnsDegradedDescriptionWhenProductServiceFails() {
        ProduitFeignClient produitClient = mock(ProduitFeignClient.class);
        when(produitClient.getById(6)).thenThrow(mock(FeignException.class));

        DescriptionService service = new DescriptionService(
                produitClient,
                mock(LlmService.class),
                new FallbackService(new IAProperties("qwen2.5:0.5b", new IAProperties.Analyse(100000))));

        DescriptionDTO response = service.generer(6).join();

        assertEquals(6, response.getProduitId());
        assertEquals("fallback", response.getModele());
        assertTrue(response.getTexte().contains("temporairement indisponible"));
    }

    @Test
    void fallbackDescriptionUsesOnlyFactsFromTheProduct() {
        FallbackService fallbackService = new FallbackService(
                new IAProperties("qwen2.5:0.5b", new IAProperties.Analyse(100000)));
        ProduitDto produit = new ProduitDto(
                6, "Crème main", null, "Cosmétique", 5000.0, 10, true);

        DescriptionDTO response = fallbackService.description(produit, "fallback");

        assertEquals("Crème main est un produit de catégorie Cosmétique au prix de 5000.00.",
                response.getTexte());
        assertTrue(response.getTexte().contains("Cosmétique"));
    }
}
