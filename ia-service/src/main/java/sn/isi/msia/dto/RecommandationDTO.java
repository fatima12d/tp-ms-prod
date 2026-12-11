package sn.isi.msia.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RecommandationDTO {
    private Integer clientId;
    private List<RecommandationProduitDTO> produits;
    private Source source;

    public enum Source {
        LLM,
        FALLBACK
    }
}
