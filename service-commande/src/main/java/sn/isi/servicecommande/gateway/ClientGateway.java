package sn.isi.servicecommande.gateway;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import sn.isi.servicecommande.client.Client;
import sn.isi.servicecommande.dto.ClientDto;
import sn.isi.servicecommande.exception.ServiceIndisponibleException;

@Component
@RequiredArgsConstructor
@Slf4j
public class ClientGateway {
    private final Client clientServiceClient;
    @CircuitBreaker(name = "client")
    @Retry(name = "client")
    public ClientDto getById(Integer id) {
        return clientServiceClient.getById(id);
    }

    @CircuitBreaker(name = "client", fallbackMethod = "clientAbsent")
    public ClientDto getByIdOuNull(Integer id) {
        return clientServiceClient.getById(id);
    }

    private ClientDto clientAbsent(Integer id, Throwable t) {
        log.warn("Client {} indisponible, réponse dégradée : {}", id, t.toString());
        return null;
    }
}
