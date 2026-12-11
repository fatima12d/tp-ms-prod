package sn.isi.msia.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.isi.msia.dto.AnalyseDTO;
import sn.isi.msia.dto.DescriptionDTO;
import sn.isi.msia.dto.RecommandationDTO;
import sn.isi.msia.service.AnalyseService;
import sn.isi.msia.service.DescriptionService;
import sn.isi.msia.service.RecommendationService;

import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/ia")
@RequiredArgsConstructor
public class IAController {

    private final RecommendationService recommendationService;
    private final DescriptionService descriptionService;
    private final AnalyseService analyseService;

    @GetMapping("/recommandations/{clientId}")
    public CompletableFuture<RecommandationDTO> recommandations(@PathVariable Integer clientId) {
        return recommendationService.recommander(clientId);
    }

    @PostMapping("/produits/{id}/description")
    public CompletableFuture<DescriptionDTO> description(@PathVariable Integer id) {
        return descriptionService.generer(id);
    }

    @GetMapping("/commandes/{id}/analyse")
    public CompletableFuture<AnalyseDTO> analyse(@PathVariable Integer id) {
        return analyseService.analyser(id);
    }
}
