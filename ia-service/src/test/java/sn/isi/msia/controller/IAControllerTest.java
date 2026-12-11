package sn.isi.msia.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import sn.isi.msia.dto.RecommandationDTO;
import sn.isi.msia.exception.ResourceNotFoundException;
import sn.isi.msia.service.AnalyseService;
import sn.isi.msia.service.DescriptionService;
import sn.isi.msia.service.RecommendationService;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(IAController.class)
class IAControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RecommendationService recommendationService;

    @MockitoBean
    private DescriptionService descriptionService;

    @MockitoBean
    private AnalyseService analyseService;

    @Test
    void returnsRecommendationWithHttp200() throws Exception {
        when(recommendationService.recommander(5)).thenReturn(CompletableFuture.completedFuture(
                new RecommandationDTO(5, List.of(), RecommandationDTO.Source.LLM)));

        MvcResult result = mockMvc.perform(get("/ia/recommandations/5"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientId").value(5))
                .andExpect(jsonPath("$.source").value("LLM"));
    }

    @Test
    void returns404WhenClientDoesNotExist() throws Exception {
        when(recommendationService.recommander(404))
                .thenThrow(new ResourceNotFoundException("Client 404 introuvable."));

        mockMvc.perform(get("/ia/recommandations/404"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Client 404 introuvable."));
    }
}
