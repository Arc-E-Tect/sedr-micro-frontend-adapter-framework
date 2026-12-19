package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.InnerToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.boot.session.autoconfigure.SessionAutoConfiguration;
import org.springframework.boot.session.jdbc.autoconfigure.JdbcSessionAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.session.web.http.SessionRepositoryFilter;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The user's session in Spring Boot's default store, the JDBC store, which writes only what changed.
 */
@DisplayName("UserSession, in the JDBC store")
class UserSessionJdbcStoreTest {

    private static final UserToken USER_TOKEN = new UserToken("user-1", Instant.now().plusSeconds(600), "jdoe");

    private final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    DataSourceAutoConfiguration.class,
                    DataSourceTransactionManagerAutoConfiguration.class,
                    JdbcTemplateAutoConfiguration.class,
                    TransactionAutoConfiguration.class,
                    SessionAutoConfiguration.class,
                    JdbcSessionAutoConfiguration.class))
            .withPropertyValues("spring.datasource.url=jdbc:h2:mem:user-session-test;DB_CLOSE_DELAY=-1");

    @Test
    @DisplayName("two replicas that store an inner token in a new session at once → the store takes both, the last one wins")
    @SuppressWarnings({"unchecked", "rawtypes"})
    void innerTokenOfTwoReplicas() {
        contextRunner.run(context -> {
            SessionRepository sessions = context.getBean(SessionRepository.class);
            String sessionId = startSession(sessions);
            InnerToken first = new InnerToken("inner-1", Map.of(), Instant.now().plusSeconds(600));
            InnerToken second = new InnerToken("inner-2", Map.of(), Instant.now().plusSeconds(600));

            // Both replicas read the session before either stored its token
            Session ofOneReplica = sessions.findById(sessionId);
            Session ofTheOther = sessions.findById(sessionId);
            UserSession.replaceInnerToken(ofOneReplica, first);
            sessions.save(ofOneReplica);
            UserSession.replaceInnerToken(ofTheOther, second);
            sessions.save(ofTheOther);

            assertThat(UserSession.innerToken(sessions.findById(sessionId))).contains(second);
        });
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static String startSession(SessionRepository sessions) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        String[] id = new String[1];
        new SessionRepositoryFilter<>(sessions).doFilter(request, response, new MockFilterChain() {
            @Override
            public void doFilter(jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res) {
                UserSession.start((jakarta.servlet.http.HttpServletRequest) req,
                        (jakarta.servlet.http.HttpServletResponse) res, USER_TOKEN);
                id[0] = ((jakarta.servlet.http.HttpServletRequest) req).getSession(false).getId();
            }
        });
        return id[0];
    }
}
