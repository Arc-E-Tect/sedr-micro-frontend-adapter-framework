package com.arc_e_tect.mfa.examples.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;

@SpringBootTest
@ActiveProfiles({"security-mfa", "local"})
@DisplayName("The local profile")
class LocalProfileTest {

    @Autowired
    private WebApplicationContext context;

    @Test
    @DisplayName("gives the CSRF token's cookie the name that the MFE looks for")
    void csrfCookieHasTheNameTheMfeLooksFor() throws Exception {
        MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build()
                .perform(get("/auth/session"))
                .andExpect(cookie().exists("__Host-XSRF-TOKEN"));
    }
}
