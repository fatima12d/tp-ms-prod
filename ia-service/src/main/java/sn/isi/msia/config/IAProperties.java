package sn.isi.msia.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "ia")
public record IAProperties(
        @DefaultValue("qwen2.5:0.5b") String modele,
        @DefaultValue Analyse analyse
) {
    public record Analyse(@DefaultValue("100000") double montantEleve) {
    }
}
