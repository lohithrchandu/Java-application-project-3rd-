package com.gather.backend.auth;

import com.gather.backend.auth.error.EmailAlreadyRegisteredException;
import java.util.Optional;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.stereotype.Component;

@Component
public class InMemoryUserStore {
    private final ConcurrentMap<String, UserAccount> users =
            new ConcurrentHashMap<>();

    public Optional<UserAccount> findByEmail(String email) {
        return Optional.ofNullable(users.get(email));
    }

    public UserAccount register(UserAccount account) {
        UserAccount existing = users.putIfAbsent(account.email(), account);
        if (existing != null) {
            throw new EmailAlreadyRegisteredException();
        }
        return account;
    }

    public void seed(UserAccount account) {
        users.putIfAbsent(account.email(), account);
    }

    public Map<String, UserAccount> snapshot() {
        return Map.copyOf(users);
    }

    public void restore(Map<String, UserAccount> storedUsers) {
        users.clear();
        users.putAll(storedUsers);
    }

    public boolean ownsRestaurant(String email, String restaurantId) {
        return findByEmail(email)
                .filter(account -> account.role() == UserRole.RESTAURANT)
                .map(account -> account.ownsRestaurant(restaurantId))
                .orElse(false);
    }
}
