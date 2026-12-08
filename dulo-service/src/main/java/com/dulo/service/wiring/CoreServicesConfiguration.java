package com.dulo.service.wiring;

import com.dulo.core.access.port.out.UserRepository;
import com.dulo.core.access.service.AccessPolicy;
import com.dulo.core.access.service.CurrentUserService;
import com.dulo.core.access.service.UserAdministrationService;
import com.dulo.core.audit.port.out.ChangeEventRepository;
import com.dulo.core.audit.recording.ChangeRecorder;
import com.dulo.core.audit.service.AuditLogService;
import com.dulo.core.event.port.out.EventRepository;
import com.dulo.core.event.service.EventFields;
import com.dulo.core.event.service.EventService;
import com.dulo.core.family.port.out.FamilyRepository;
import com.dulo.core.family.service.FamilyFields;
import com.dulo.core.family.service.FamilyService;
import com.dulo.core.identity.port.out.IdentityProvidersPort;
import com.dulo.core.identity.port.out.SignInsPort;
import com.dulo.core.identity.port.out.SigningKeyRepository;
import com.dulo.core.identity.service.IdentityProviderService;
import com.dulo.core.identity.service.SignInService;
import com.dulo.core.identity.service.SigningKeyService;
import com.dulo.core.person.port.out.PersonRepository;
import com.dulo.core.person.service.PersonFields;
import com.dulo.core.person.service.PersonService;
import com.dulo.core.place.port.out.PlaceRepository;
import com.dulo.core.place.service.PlaceFields;
import com.dulo.core.place.service.PlaceService;
import com.dulo.core.related.port.out.RelatedRecordsRepository;
import com.dulo.core.related.service.HistoryRelatedReader;
import com.dulo.core.related.service.RecordTypes;
import com.dulo.core.related.service.RelatedRecordsReader;
import com.dulo.core.server.port.in.ServerInfo;
import com.dulo.core.server.service.ServerInfoService;
import com.dulo.core.setup.port.out.ConfigurationReportPort;
import com.dulo.core.setup.port.out.SetupTokenPort;
import com.dulo.core.setup.service.SetupService;
import com.dulo.core.shared.port.out.UnitOfWork;
import com.dulo.core.tree.port.out.FeatureOverridesPort;
import com.dulo.core.tree.port.out.TreeSettingsRepository;
import com.dulo.core.tree.service.TreeService;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.util.Optional;

/** Creates the framework-free application services and connects them to their ports. */
@Configuration(proxyBeanMethods = false)
public class CoreServicesConfiguration {

    /** The version when the build left no build information, e.g. when run from an IDE. */
    static final String UNKNOWN_VERSION = "unknown";

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    ChangeRecorder changeRecorder(final ChangeEventRepository events, final Clock clock) {
        return new ChangeRecorder(events, clock);
    }

    @Bean
    AccessPolicy accessPolicy(
            final UserRepository users,
            final TreeSettingsRepository trees,
            final FeatureOverridesPort featureOverrides) {
        return new AccessPolicy(users, trees, featureOverrides);
    }

    @Bean
    AuditLogService auditLogService(
            final ChangeEventRepository events,
            final AccessPolicy accessPolicy,
            final HistoryRelatedReader history,
            final UnitOfWork unitOfWork) {
        return new AuditLogService(events, accessPolicy, history, unitOfWork);
    }

    @Bean
    CurrentUserService currentUserService(
            final UserRepository users,
            final AccessPolicy accessPolicy,
            final UnitOfWork unitOfWork) {
        return new CurrentUserService(users, accessPolicy, unitOfWork);
    }

    @Bean
    EventService eventService(
            final EventRepository events,
            final PersonRepository people,
            final PlaceRepository places,
            final FamilyRepository families,
            final ChangeEventRepository changes,
            final AccessPolicy accessPolicy,
            final RelatedRecordsReader related,
            final HistoryRelatedReader history,
            final ChangeRecorder recorder,
            final UnitOfWork unitOfWork) {
        return new EventService(
                events,
                people,
                places,
                families,
                changes,
                accessPolicy,
                related,
                history,
                recorder,
                unitOfWork);
    }

    @Bean
    FamilyService familyService(
            final FamilyRepository families,
            final PersonRepository people,
            final EventRepository events,
            final ChangeEventRepository changes,
            final AccessPolicy accessPolicy,
            final RelatedRecordsReader related,
            final HistoryRelatedReader history,
            final ChangeRecorder recorder,
            final UnitOfWork unitOfWork) {
        return new FamilyService(
                families,
                people,
                events,
                changes,
                accessPolicy,
                related,
                history,
                recorder,
                unitOfWork);
    }

    @Bean
    HistoryRelatedReader historyRelatedReader(
            final RelatedRecordsReader records,
            final ChangeEventRepository events,
            final UserRepository users,
            final TreeSettingsRepository trees) {
        return new HistoryRelatedReader(
                records,
                events,
                users,
                trees,
                new RecordTypes(
                        PersonFields.INSTANCE,
                        FamilyFields.INSTANCE,
                        PlaceFields.INSTANCE,
                        EventFields.INSTANCE));
    }

    @Bean
    IdentityProviderService identityProviderService(final IdentityProvidersPort providers) {
        return new IdentityProviderService(providers);
    }

    @Bean
    PersonService personService(
            final PersonRepository people,
            final FamilyRepository families,
            final EventRepository events,
            final ChangeEventRepository changes,
            final AccessPolicy accessPolicy,
            final RelatedRecordsReader related,
            final HistoryRelatedReader history,
            final ChangeRecorder recorder,
            final UnitOfWork unitOfWork) {
        return new PersonService(
                people,
                families,
                events,
                changes,
                accessPolicy,
                related,
                history,
                recorder,
                unitOfWork);
    }

    @Bean
    PlaceService placeService(
            final PlaceRepository places,
            final EventRepository events,
            final ChangeEventRepository changes,
            final AccessPolicy accessPolicy,
            final RelatedRecordsReader related,
            final HistoryRelatedReader history,
            final ChangeRecorder recorder,
            final UnitOfWork unitOfWork) {
        return new PlaceService(
                places, events, changes, accessPolicy, related, history, recorder, unitOfWork);
    }

    @Bean
    RelatedRecordsReader relatedRecordsReader(final RelatedRecordsRepository repository) {
        return new RelatedRecordsReader(repository);
    }

    /** The version comes from the build information Maven writes into the JAR. */
    @Bean
    ServerInfoService serverInfoService(
            final ObjectProvider<BuildProperties> build,
            final AccessPolicy accessPolicy,
            final UnitOfWork unitOfWork) {
        final BuildProperties properties = build.getIfAvailable();
        final String version =
                Optional.ofNullable(properties)
                        .map(BuildProperties::getVersion)
                        .orElse(UNKNOWN_VERSION);
        return new ServerInfoService(new ServerInfo(version), accessPolicy, unitOfWork);
    }

    @Bean
    SetupService setupService(
            final UserRepository users,
            final TreeSettingsRepository trees,
            final IdentityProvidersPort providers,
            final FeatureOverridesPort featureOverrides,
            final SetupTokenPort setupToken,
            final ConfigurationReportPort configurationReport,
            final ChangeRecorder recorder,
            final UnitOfWork unitOfWork) {
        return new SetupService(
                users,
                trees,
                providers,
                featureOverrides,
                setupToken,
                configurationReport,
                recorder,
                unitOfWork);
    }

    @Bean
    SignInService signInService(
            final UserRepository users,
            final IdentityProvidersPort providers,
            final ChangeRecorder recorder,
            final UnitOfWork unitOfWork,
            final Clock clock) {
        return new SignInService(users, providers, recorder, unitOfWork, clock);
    }

    @Bean
    SigningKeyService signingKeyService(
            final SigningKeyRepository keys, final UnitOfWork unitOfWork) {
        return new SigningKeyService(keys, unitOfWork);
    }

    @Bean
    UserAdministrationService userAdministrationService(
            final UserRepository users,
            final AccessPolicy accessPolicy,
            final ChangeRecorder recorder,
            final SignInsPort signIns,
            final UnitOfWork unitOfWork) {
        return new UserAdministrationService(users, accessPolicy, recorder, signIns, unitOfWork);
    }

    @Bean
    TreeService treeService(
            final TreeSettingsRepository trees,
            final FeatureOverridesPort featureOverrides,
            final AccessPolicy accessPolicy,
            final ChangeRecorder recorder,
            final UnitOfWork unitOfWork) {
        return new TreeService(trees, featureOverrides, accessPolicy, recorder, unitOfWork);
    }
}
