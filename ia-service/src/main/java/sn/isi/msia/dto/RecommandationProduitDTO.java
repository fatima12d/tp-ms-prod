package sn.isi.msia.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RecommandationProduitDTO {
    private Integer id;
    private String nom;
    private String raison;
}
