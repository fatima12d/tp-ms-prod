package sn.isi.msia.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AnalyseDTO {
    private Integer commandeId;
    private Niveau niveau;
    private String justification;

    public enum Niveau {
        FAIBLE,
        MOYEN,
        ELEVE
    }
}
