package sn.isi.msia.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import sn.isi.msia.dto.ClientDto;

import java.util.List;

@FeignClient(name = "service-client")
public interface ClientFeignClient {

    @GetMapping("/api/clients")
    List<ClientDto> getAll();

    @GetMapping("/api/clients/{id}")
    ClientDto getById(@PathVariable("id") Integer id);
}
