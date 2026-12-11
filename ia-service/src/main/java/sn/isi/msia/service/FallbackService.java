package sn.isi.msia.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import sn.isi.msia.config.IAProperties;
import sn.isi.msia.dto.AnalyseDTO;
import sn.isi.msia.dto.ClientDto;
import sn.isi.msia.dto.CommandeDto;
import sn.isi.msia.dto.DescriptionDTO;
import sn.isi.msia.dto.ProduitDto;
import sn.isi.msia.dto.RecommandationDTO;
import sn.isi.msia.dto.RecommandationProduitDTO;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FallbackService {

    private final IAProperties properties;

    public RecommandationDTO recommandation(
            Integer clientId,
            List<ProduitDto> catalogue,
            List<CommandeDto> historiqueClient,
            List<CommandeDto> toutesCommandes
    ) {
        Set<Integer> dejaAchetes = historiqueClient.stream()
                .map(CommandeDto::getProduitId)
                .collect(Collectors.toSet());
        Map<Integer, Integer> quantitesCommandees = toutesCommandes.stream()
                .filter(commande -> commande.getProduitId() != null)
                .collect(Collectors.groupingBy(
                        CommandeDto::getProduitId,
                        Collectors.summingInt(commande ->
                                commande.getQuantiteCommande() == null ? 0 : commande.getQuantiteCommande())
                ));
        Map<Integer, ProduitDto> produitsParId = catalogue.stream()
                .filter(produit -> produit.getId() != null)
                .collect(Collectors.toMap(ProduitDto::getId, Function.identity(), (first, ignored) -> first));

        List<RecommandationProduitDTO> recommandations = quantitesCommandees.entrySet().stream()
                .filter(entry -> !dejaAchetes.contains(entry.getKey()))
                .filter(entry -> produitsParId.containsKey(entry.getKey()))
                .filter(entry -> produitsParId.get(entry.getKey()).isDisponible())
                .sorted(Map.Entry.<Integer, Integer>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(3)
                .map(entry -> {
                    ProduitDto produit = produitsParId.get(entry.getKey());
                    return new RecommandationProduitDTO(
                            produit.getId(),
                            produit.getLibelle(),
                            "Produit fréquemment commandé (" + entry.getValue() + " unité(s))."
                    );
                })
                .toList();

        return new RecommandationDTO(clientId, recommandations, RecommandationDTO.Source.FALLBACK);
    }

    public DescriptionDTO description(ProduitDto produit, String modele) {
        String nom = produit.getLibelle() == null ? "Ce produit" : produit.getLibelle();
        String categorie = produit.getCategorie() == null ? "catégorie non renseignée" : produit.getCategorie();
        double prix = produit.getPrix() == null ? 0.0 : produit.getPrix();
        String texte = String.format(
                Locale.ROOT,
                "%s est un produit de catégorie %s au prix de %.2f.",
                nom,
                categorie,
                prix);
        return new DescriptionDTO(produit.getId(), texte, modele);
    }

    public DescriptionDTO descriptionIndisponible(Integer produitId) {
        return new DescriptionDTO(
                produitId,
                "Description temporairement indisponible. Réessayez plus tard.",
                "fallback");
    }

    public AnalyseDTO analyse(CommandeDto commande, ProduitDto produit) {
        double montantEleve = properties.analyse().montantEleve();
        if (commande.getMontantTotal() >= montantEleve) {
            return new AnalyseDTO(commande.getId(), AnalyseDTO.Niveau.ELEVE,
                    "Le montant total dépasse le seuil configuré de " + montantEleve + ".");
        }

        if (produit == null) {
            return new AnalyseDTO(commande.getId(), AnalyseDTO.Niveau.MOYEN,
                    "Produit indisponible; analyse partielle fondée uniquement sur le montant total.");
        }

        if (commande.getQuantiteCommande() == null
                || produit.getQuantite() == null
                || produit.getPrix() == null) {
            return new AnalyseDTO(commande.getId(), AnalyseDTO.Niveau.MOYEN,
                    "Données insuffisantes pour vérifier le stock et le montant.");
        }

        boolean stockInsuffisant = commande.getQuantiteCommande() > produit.getQuantite();
        double montantAttendu = produit.getPrix() * commande.getQuantiteCommande();
        boolean prixIncoherent = Math.abs(montantAttendu - commande.getMontantTotal()) > 0.01;

        if (stockInsuffisant && prixIncoherent) {
            return new AnalyseDTO(commande.getId(), AnalyseDTO.Niveau.ELEVE,
                    "Stock insuffisant et montant incohérent avec le prix unitaire multiplié par la quantité.");
        }
        if (stockInsuffisant) {
            return new AnalyseDTO(commande.getId(), AnalyseDTO.Niveau.MOYEN,
                    "La quantité commandée dépasse le stock disponible.");
        }
        if (prixIncoherent) {
            return new AnalyseDTO(commande.getId(), AnalyseDTO.Niveau.MOYEN,
                    "Le montant ne correspond pas au prix unitaire multiplié par la quantité.");
        }

        return new AnalyseDTO(commande.getId(), AnalyseDTO.Niveau.FAIBLE,
                "Aucune anomalie simple détectée et montant sous le seuil configuré.");
    }
}
