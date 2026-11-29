package pt.ua.tqs.penedomove.resident;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class InMemoryResidentRequestRepositoryTest {

    private static final Instant T= Instant.parse("2026-11-29T10:00:00Z");

    private static ResidentRequest request(String id, String accountId, String clientId, ResidentStatus status) {
        return new ResidentRequest(id, accountId, clientId, status, T);
    }

    @Test
    void savedRequestIsFoundByIdAndSaveReplacesIt() {
        var repository= new InMemoryResidentRequestRepository();

        repository.save(request("r1", "u1", "A", ResidentStatus.PENDING));
        repository.save(request("r1", "u1", "A", ResidentStatus.APPROVED));

        assertThat(repository.findById("r1")).contains(request("r1", "u1", "A", ResidentStatus.APPROVED));
        assertThat(repository.findById("zzz")).isEmpty();
    }

    @Test
    void requestsAreFoundByAccountAndByClient() {
        var repository= new InMemoryResidentRequestRepository();
        var r1= request("r1", "u1", "A", ResidentStatus.PENDING);
        var r2= request("r2", "u1", "B", ResidentStatus.PENDING);
        var r3= request("r3", "u2", "A", ResidentStatus.PENDING);
        repository.save(r1);
        repository.save(r2);
        repository.save(r3);

        assertThat(repository.findByAccountId("u1")).containsExactlyInAnyOrder(r1, r2);
        assertThat(repository.findByClientId("A")).containsExactlyInAnyOrder(r1, r3);
        assertThat(repository.findByClientId("Z")).isEmpty();
    }
}
