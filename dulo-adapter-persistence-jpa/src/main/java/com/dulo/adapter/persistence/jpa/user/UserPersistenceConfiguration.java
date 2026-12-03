package com.dulo.adapter.persistence.jpa.user;

import com.dulo.core.access.port.out.UserRepository;

import jakarta.persistence.EntityManager;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class UserPersistenceConfiguration {

    /**
     * @param entityManager the shared, transaction-bound entity manager
     */
    @Bean
    UserRepository userRepository(
            final UserJpaRepository repository, final EntityManager entityManager) {
        return new UserPersistenceAdapter(repository, entityManager);
    }
}
