package sn.isi.msia.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import sn.isi.msia.dto.ProduitDto;

import java.util.List;

@FeignClient(name = "service-produit")
public interface ProduitFeignClient {

    @GetMapping("/api/produits")
    List<ProduitDto> getAll();

    @GetMapping("/api/produits/{id}")
    ProduitDto getById(@PathVariable("id") Integer id);
}
