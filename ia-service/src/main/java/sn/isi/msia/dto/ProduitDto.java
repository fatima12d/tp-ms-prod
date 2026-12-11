package sn.isi.msia.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProduitDto {
    private Integer id;
    private String libelle;
    private String description;
    private String categorie;
    private Double prix;
    private Integer quantite;
    private boolean disponible;
}
