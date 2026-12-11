package sn.isi.serviceproduit.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class CacheMaintenanceScheduler {

    private final CacheManager cacheManager;

    @Scheduled(cron = "0 0 0 * * *", zone = "Africa/Dakar")
    public void clearProductCachesAtMidnight() {
        clearCache("produits");
        clearCache("produits-liste");
        clearCache("produits-disponibles");

        log.info("Vidage quotidien des caches produits terminé");
    }

    private void clearCache(String cacheName) {
        Cache cache = cacheManager.getCache(cacheName);
        if (cache != null) {
            cache.clear();
            log.info("Cache '{}' vidé", cacheName);
        } else {
            log.warn("Cache '{}' introuvable", cacheName);
        }
    }
}
