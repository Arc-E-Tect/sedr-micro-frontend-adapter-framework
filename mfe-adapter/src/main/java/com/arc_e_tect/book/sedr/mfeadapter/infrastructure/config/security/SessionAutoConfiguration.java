package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security;

import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.SessionStorePort;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.persistence.adapter.SessionStoreAdapter;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.persistence.entity.SessionEntity;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.persistence.repository.SpringDataSessionRepository;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * The session capability, {@code mfe-adapter.security.session.enabled=true}:
 * the session store, and with it a valid session for every proxied request.
 *
 * <p>Registers the framework's JPA package, so the session entity and its
 * repository are found next to the application's own.
 * A {@link SessionStorePort} bean of the application replaces the default
 * store; #15 (F-09) moves the plug point to Spring Session.
 */
@AutoConfiguration(beforeName = {
        "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration",
        "org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration"})
@ConditionalOnProperty(prefix = "mfe-adapter.security.session", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(MfeAdapterProperties.class)
@AutoConfigurationPackage(basePackageClasses = {SessionEntity.class, SpringDataSessionRepository.class})
@EnableScheduling
public class SessionAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public SessionStorePort sessionStorePort(SpringDataSessionRepository repository) {
        return new SessionStoreAdapter(repository);
    }
}
