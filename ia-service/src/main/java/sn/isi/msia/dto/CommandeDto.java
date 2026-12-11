package sn.isi.msia.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CommandeDto {
    private Integer id;
    private String numCommande;
    private Integer clientId;
    private Integer produitId;
    private Integer quantiteCommande;
    private double montantTotal;
    private LocalDate dateCommande;
    private String statut;
}
