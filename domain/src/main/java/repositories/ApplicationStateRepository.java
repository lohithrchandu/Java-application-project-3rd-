package repositories;

import java.util.Optional;

/**
 * Port for storing the backend's serialized application snapshot.
 *
 * <p>Implementations belong to the hosting application, keeping database and
 * framework dependencies out of the domain module.</p>
 */
public interface ApplicationStateRepository {
    Optional<String> load();

    void save(String serializedState);
}
