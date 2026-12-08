package com.dulo.adapter.persistence.jpa.related;

import com.dulo.core.related.port.out.RelatedRecordsRepository;

import jakarta.persistence.EntityManager;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class RelatedRecordsPersistenceConfiguration {

    /**
     * @param entityManager the shared, transaction-bound entity manager
     */
    @Bean
    RelatedRecordsRepository relatedRecordsRepository(final EntityManager entityManager) {
        return new RelatedRecordsPersistenceAdapter(entityManager);
    }
}
