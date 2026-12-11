package sn.isi.serviceproduit;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ServiceProduitApplication {

    public static void main(String[] args) {
        SpringApplication.run(ServiceProduitApplication.class, args);
    }

}
