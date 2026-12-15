package com.arc_e_tect.book.sedr.referencemfa;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Reference application – context loads with the default configuration and the test profile")
class ReferenceApplicationTest {

    @Test
    @DisplayName("Spring context starts without errors")
    void contextLoads() {
        // If the context loads, the test passes.
    }
}
