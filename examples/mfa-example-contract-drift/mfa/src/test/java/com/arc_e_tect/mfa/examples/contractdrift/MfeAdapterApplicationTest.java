package com.arc_e_tect.examples.mfeadapter;

import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.MfeAdapterProxy;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.MfeAdapterProxyController;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("contract-drift")
@DisplayName("MfeAdapterApplication – context loads with the contract-drift profile")
class MfeAdapterApplicationTest {

    @Autowired
    private ApplicationContext context;

    @Test
    @DisplayName("forwards with its own controllers: the framework's catch-all /** controller is off")
    void ownControllersOnly() {
        assertThat(context.getBeansOfType(MfeAdapterProxyController.class)).isEmpty();
        assertThat(context.getBean(FamilyTiesController.class)).isNotNull();
        assertThat(context.getBean(MfeAdapterProxy.class)).isNotNull();
    }
}
