package com.pasteleriaPri.Pasteleria.repository;

import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Password recovery queries (spec 010). Deliberately not @Transactional: every read goes
 * to the database, and the updates have to bring their own transaction.
 */
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class ClientRepositoryResetTest {

    private static final Instant NOW = Instant.parse("2026-01-01T12:00:00Z");
    private static final Duration TWO_MINUTES = Duration.ofMinutes(2);
    private static final Duration THIRTY_MINUTES = Duration.ofMinutes(30);

    @Autowired
    private ClientRepository repo;
    @Autowired
    private TransactionTemplate transaction;

    private final List<Long> savedIds = new ArrayList<>();

    @AfterEach
    void deleteSavedClients() {
        repo.deleteAllById(savedIds);
    }

    private Client save(String email, ClientRole role) {
        Client client = repo.save(Client.builder().email(email).password("old-password").role(role).build());
        savedIds.add(client.getIdClient());
        return client;
    }

    private Client reload(Client client) {
        return repo.findById(client.getIdClient()).orElseThrow();
    }

    @Test
    void issueStoresTheHashWithAThirtyMinuteExpiry() {
        Client ana = save("reset-issue@test.com", ClientRole.CLIENT);

        assertThat(repo.issueResetToken(ana.getIdClient(), "hash-1", NOW)).isEqualTo(1);

        Client stored = reload(ana);
        assertThat(stored.getResetTokenHash()).isEqualTo("hash-1");
        assertThat(stored.getResetRequestedAt()).isEqualTo(NOW);
        assertThat(stored.getResetExpiresAt()).isEqualTo(NOW.plus(THIRTY_MINUTES));
    }

    @Test
    void issueJustUnderTwoMinutesLaterKeepsThePreviousLink() {
        Client ana = save("reset-too-soon@test.com", ClientRole.CLIENT);
        repo.issueResetToken(ana.getIdClient(), "hash-1", NOW);

        int rows = repo.issueResetToken(ana.getIdClient(), "hash-2", NOW.plus(TWO_MINUTES).minusMillis(1));

        assertThat(rows).isZero();
        assertThat(reload(ana).getResetTokenHash()).isEqualTo("hash-1");
        assertThat(reload(ana).getResetRequestedAt()).isEqualTo(NOW);
    }

    @Test
    void issueExactlyTwoMinutesLaterReplacesThePreviousLink() {
        Client ana = save("reset-replace@test.com", ClientRole.CLIENT);
        repo.issueResetToken(ana.getIdClient(), "hash-1", NOW);

        assertThat(repo.issueResetToken(ana.getIdClient(), "hash-2", NOW.plus(TWO_MINUTES))).isEqualTo(1);

        assertThat(repo.findByResetTokenHash("hash-1")).isEmpty();
        assertThat(repo.findByResetTokenHash("hash-2")).map(Client::getIdClient).contains(ana.getIdClient());
        assertThat(repo.consumeResetToken(ana.getIdClient(), "hash-1", "new-password", NOW.plus(TWO_MINUTES)))
                .isZero();
    }

    @Test
    void consumeChangesThePasswordRaisesTheVersionAndSpendsTheLink() {
        Client ana = save("reset-consume@test.com", ClientRole.CLIENT);
        Client bystander = save("reset-bystander@test.com", ClientRole.CLIENT);
        repo.issueResetToken(ana.getIdClient(), "hash-1", NOW);

        assertThat(repo.consumeResetToken(ana.getIdClient(), "hash-1", "new-password", NOW)).isEqualTo(1);

        Client stored = reload(ana);
        assertThat(stored.getPassword()).isEqualTo("new-password");
        assertThat(stored.getCredentialsVersion()).isEqualTo(1);
        assertThat(stored.getResetTokenHash()).isNull();
        assertThat(stored.getResetExpiresAt()).isNull();
        assertThat(reload(bystander).getPassword()).isEqualTo("old-password");

        assertThat(repo.consumeResetToken(ana.getIdClient(), "hash-1", "other-password", NOW)).isZero();
        assertThat(reload(ana).getPassword()).isEqualTo("new-password");

        repo.issueResetToken(ana.getIdClient(), "hash-2", NOW.plus(TWO_MINUTES));
        repo.consumeResetToken(ana.getIdClient(), "hash-2", "third-password", NOW.plus(TWO_MINUTES));
        assertThat(reload(ana).getCredentialsVersion()).isEqualTo(2);
    }

    @Test
    void linkStillWorksJustBeforeThirtyMinutes() {
        Client ana = save("reset-almost-expired@test.com", ClientRole.CLIENT);
        repo.issueResetToken(ana.getIdClient(), "hash-1", NOW);

        int rows = repo.consumeResetToken(ana.getIdClient(), "hash-1", "new-password",
                NOW.plus(THIRTY_MINUTES).minusMillis(1));

        assertThat(rows).isEqualTo(1);
    }

    @Test
    void linkIsExpiredExactlyAtThirtyMinutes() {
        Client ana = save("reset-expired@test.com", ClientRole.CLIENT);
        repo.issueResetToken(ana.getIdClient(), "hash-1", NOW);

        int rows = repo.consumeResetToken(ana.getIdClient(), "hash-1", "new-password", NOW.plus(THIRTY_MINUTES));

        assertThat(rows).isZero();
        assertThat(reload(ana).getPassword()).isEqualTo("old-password");
        assertThat(reload(ana).getCredentialsVersion()).isNull();
    }

    @ParameterizedTest
    @NullSource
    @EnumSource(value = ClientRole.class, names = "ADMIN")
    void issueNeverMatchesAnAccountThatIsNotAClient(ClientRole role) {
        Client account = save("reset-issue-" + role + "@test.com", role);

        assertThat(repo.issueResetToken(account.getIdClient(), "hash-1", NOW)).isZero();

        assertThat(reload(account).getResetTokenHash()).isNull();
    }

    @ParameterizedTest
    @NullSource
    @EnumSource(value = ClientRole.class, names = "ADMIN")
    void pendingLinkStopsWorkingWhenTheAccountIsNoLongerAClient(ClientRole role) {
        Client account = save("reset-role-" + role + "@test.com", ClientRole.CLIENT);
        repo.issueResetToken(account.getIdClient(), "hash-1", NOW);
        Client changed = reload(account);
        changed.setRole(role);
        repo.save(changed);

        assertThat(repo.consumeResetToken(account.getIdClient(), "hash-1", "new-password", NOW)).isZero();

        assertThat(reload(account).getPassword()).isEqualTo("old-password");
    }

    @Test
    void credentialsVersionIsZeroWhenNeverChangedAndEmptyWithoutAccount() {
        Client ana = save("reset-version@test.com", ClientRole.CLIENT);

        assertThat(repo.findCredentialsVersion(ana.getIdClient())).contains(0);
        assertThat(repo.findCredentialsVersion(-1L)).isEmpty();

        repo.issueResetToken(ana.getIdClient(), "hash-1", NOW);
        repo.consumeResetToken(ana.getIdClient(), "hash-1", "new-password", NOW);

        assertThat(repo.findCredentialsVersion(ana.getIdClient())).contains(1);
    }

    @Test
    void updatesDoNotLeaveAnAlreadyLoadedClientStale() {
        Client ana = save("reset-stale@test.com", ClientRole.CLIENT);

        transaction.executeWithoutResult(status -> {
            reload(ana);
            repo.issueResetToken(ana.getIdClient(), "hash-1", NOW);
            assertThat(reload(ana).getResetTokenHash()).isEqualTo("hash-1");

            repo.consumeResetToken(ana.getIdClient(), "hash-1", "new-password", NOW);
            assertThat(reload(ana).getPassword()).isEqualTo("new-password");
        });
    }
}
