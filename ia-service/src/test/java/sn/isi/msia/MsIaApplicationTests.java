package sn.isi.msia;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.aop.support.AopUtils;
import sn.isi.msia.service.LlmService;

import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.cloud.config.enabled=false",
        "eureka.client.enabled=false"
})
class MsIaApplicationTests {

    @Autowired
    private LlmService llmService;

    @Test
    void contextLoads() {
        assertTrue(AopUtils.isAopProxy(llmService));
    }
}
