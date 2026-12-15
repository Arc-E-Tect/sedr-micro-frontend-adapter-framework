package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.persistence.adapter;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.Session;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.persistence.entity.SessionEntity;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.outbound.persistence.repository.SpringDataSessionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Unit tests for the persistence adapters.
 *
 * <p>Tests verify that adapters correctly translate between the domain model
 * and JPA entities, and that they delegate to the correct repository methods.
 * Repository behaviour is mocked – the ORM itself is not exercised here.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("Persistence adapters – unit tests")
class PersistenceAdapterTest {

    @Mock
    private SpringDataSessionRepository sessionRepository;

    @InjectMocks
    private SessionStoreAdapter sessionStoreAdapter;

    // -----------------------------------------------------------------
    // SessionStoreAdapter
    // -----------------------------------------------------------------

    @Test
    @DisplayName("save – delegates to repository with correct entity mapping")
    void session_save_delegatesToRepository() {
        Session session = buildSession("sid-001", Instant.now().plusSeconds(1800));

        sessionStoreAdapter.save(session);

        verify(sessionRepository).save(any(SessionEntity.class));
    }

    @Test
    @DisplayName("findById – maps entity back to domain Session")
    void session_findById_mapsToDomain() {
        Instant expiresAt = Instant.now().plusSeconds(1800);
        SessionEntity entity = new SessionEntity(
                "sid-002", "token-value", Instant.now().plusSeconds(3600),
                "user-sub", expiresAt);
        when(sessionRepository.findById("sid-002")).thenReturn(Optional.of(entity));

        Optional<Session> result = sessionStoreAdapter.findById("sid-002");

        assertThat(result).isPresent();
        assertThat(result.get().sessionId()).isEqualTo("sid-002");
        assertThat(result.get().subject()).isEqualTo("user-sub");
    }

    @Test
    @DisplayName("findById – returns empty when session does not exist")
    void session_findById_unknownId_returnsEmpty() {
        when(sessionRepository.findById("missing")).thenReturn(Optional.empty());

        assertThat(sessionStoreAdapter.findById("missing")).isEmpty();
    }

    @Test
    @DisplayName("deleteById – delegates to repository")
    void session_deleteById_delegatesToRepository() {
        sessionStoreAdapter.deleteById("sid-003");

        verify(sessionRepository).deleteById("sid-003");
    }

    @Test
    @DisplayName("purgeExpiredSessions – delegates to repository.deleteExpiredSessions")
    void session_purgeExpiredSessions_delegatesToRepository() {
        sessionStoreAdapter.purgeExpiredSessions();

        verify(sessionRepository).deleteExpiredSessions(any(java.time.Instant.class));
    }

    @Test
    @DisplayName("SessionEntity – all getters return correctly constructed values")
    void sessionEntity_accessors() {
        Instant tokenExpiry = Instant.now().plusSeconds(3600);
        Instant sessionExpiry = Instant.now().plusSeconds(1800);
        SessionEntity entity = new SessionEntity(
                "sid-x", "tkval", tokenExpiry, "subj", sessionExpiry);

        assertThat(entity.getSessionId()).isEqualTo("sid-x");
        assertThat(entity.getUserTokenValue()).isEqualTo("tkval");
        assertThat(entity.getUserTokenExpiresAt()).isEqualTo(tokenExpiry);
        assertThat(entity.getSubject()).isEqualTo("subj");
        assertThat(entity.getSessionExpiresAt()).isEqualTo(sessionExpiry);
    }

    // -----------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------

    private Session buildSession(String sessionId, Instant expiresAt) {
        UserToken token = new UserToken("token-value", Instant.now().plusSeconds(3600), "user-sub");
        return new Session(sessionId, token, expiresAt, "user-sub");
    }
}
