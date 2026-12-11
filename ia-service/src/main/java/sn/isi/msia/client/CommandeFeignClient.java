package sn.isi.msia.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import sn.isi.msia.dto.CommandeDto;

import java.util.List;

@FeignClient(name = "service-commande")
public interface CommandeFeignClient {

    @GetMapping("/api/commandes/client/{clientId}")
    List<CommandeDto> getByClientId(@PathVariable("clientId") Integer clientId);

    @GetMapping("/api/commandes")
    List<CommandeDto> getAll();

    @GetMapping("/api/commandes/{id}")
    CommandeDto getById(@PathVariable("id") Integer id);
}
