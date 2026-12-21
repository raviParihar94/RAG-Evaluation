package com.beelive.rag_eval;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import com.beelive.rag_eval.service.RagService;
import org.springframework.context.ApplicationContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@org.springframework.test.context.ActiveProfiles("local")
class RagEvaluationDemoAppApplicationTests {

    @Autowired
    private ApplicationContext context;

    @Test
    void contextLoads() {
        assertNotNull(context.getBean(RagService.class));
    }

}
