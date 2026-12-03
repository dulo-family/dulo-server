-- A database as the last release (see released.yaml) leaves it: every table has rows, and the
-- values are in the formats that release writes. Plain SQL that SQLite, PostgreSQL, MySQL and
-- MariaDB all run; released-<database>.sql then stores values the way that release does on one
-- database only. Timestamps are UTC.

INSERT INTO tree_settings (id, name, description, version)
VALUES ('019a1e00-0000-7000-8000-000000000001', 'Петрови', 'The Petrov family', 3);

INSERT INTO tree_feature (tree_id, feature) VALUES ('019a1e00-0000-7000-8000-000000000001', 'administration');
INSERT INTO tree_feature (tree_id, feature) VALUES ('019a1e00-0000-7000-8000-000000000001', 'events');
INSERT INTO tree_feature (tree_id, feature) VALUES ('019a1e00-0000-7000-8000-000000000001', 'people');
INSERT INTO tree_feature (tree_id, feature) VALUES ('019a1e00-0000-7000-8000-000000000001', 'tree-view');

-- Users: the root, one waiting for approval and one disabled.
INSERT INTO dulo_user (id, provider_id, external_subject, email, display_name, status, is_root, last_sign_in, version)
VALUES ('019a1e00-0000-7000-8000-000000000101', 'google', 'subject-ivan', 'ivan@example.com', 'Иван Петров', 'active', TRUE, '2026-11-21 08:00:00.000', 4);
INSERT INTO dulo_user (id, provider_id, external_subject, email, display_name, status, is_root, last_sign_in, version)
VALUES ('019a1e00-0000-7000-8000-000000000102', 'keycloak', 'subject-maria', NULL, NULL, 'pending', FALSE, '2026-11-22 09:30:00.000', 0);
INSERT INTO dulo_user (id, provider_id, external_subject, email, display_name, status, is_root, last_sign_in, version)
VALUES ('019a1e00-0000-7000-8000-000000000103', 'keycloak', 'subject-elena', 'elena@example.com', 'Elena', 'disabled', FALSE, '2026-11-23 10:45:00.000', 2);

INSERT INTO user_role (user_id, role_key, source) VALUES ('019a1e00-0000-7000-8000-000000000101', 'admin', 'claim');
INSERT INTO user_role (user_id, role_key, source) VALUES ('019a1e00-0000-7000-8000-000000000101', 'editor', 'manual');
INSERT INTO user_role (user_id, role_key, source) VALUES ('019a1e00-0000-7000-8000-000000000103', 'genealogist', 'manual');

-- Roles: built-in ones and a custom one.
INSERT INTO dulo_role (role_key, name, built_in, version) VALUES ('admin', 'Administrator', TRUE, 0);
INSERT INTO dulo_role (role_key, name, built_in, version) VALUES ('genealogist', 'Genealogist', FALSE, 1);
INSERT INTO dulo_role (role_key, name, built_in, version) VALUES ('viewer', 'Viewer', TRUE, 0);

INSERT INTO role_permission (role_key, feature, access) VALUES ('admin', 'administration', 'delete');
INSERT INTO role_permission (role_key, feature, access) VALUES ('admin', 'administration', 'edit');
INSERT INTO role_permission (role_key, feature, access) VALUES ('admin', 'administration', 'view');
INSERT INTO role_permission (role_key, feature, access) VALUES ('genealogist', 'people', 'create');
INSERT INTO role_permission (role_key, feature, access) VALUES ('genealogist', 'people', 'edit');
INSERT INTO role_permission (role_key, feature, access) VALUES ('genealogist', 'people', 'view');
INSERT INTO role_permission (role_key, feature, access) VALUES ('viewer', 'people', 'view');

INSERT INTO signing_key (id, material, created_at)
VALUES ('key-1', '{"kty":"RSA","kid":"key-1","n":"AQAB","e":"AQAB"}', '2026-11-20 10:00:00.000');

-- The audit history: a person created, a place deleted that an event linked to.
INSERT INTO change_event (event_id, occurred_at, actor_id, entity_type, entity_id, entity_version, kind, correlation_id, format_version, changes, removed_links)
VALUES ('019a1e00-0000-7000-8000-000000000601', '2026-11-20 10:15:30.123', '019a1e00-0000-7000-8000-000000000101', 'person', '019a1e00-0000-7000-8000-000000000301', 0, 'created', '019a1e00-0000-7000-8000-000000000701', 1,
        '[{"field":"sex","before":null,"after":"male"},{"field":"notes","before":null,"after":"Teacher"}]', '[]');
INSERT INTO change_event (event_id, occurred_at, actor_id, entity_type, entity_id, entity_version, kind, correlation_id, format_version, changes, removed_links)
VALUES ('019a1e00-0000-7000-8000-000000000602', '2026-11-20 10:16:00.456', '019a1e00-0000-7000-8000-000000000101', 'place', '019a1e00-0000-7000-8000-000000000299', 1, 'deleted', '019a1e00-0000-7000-8000-000000000702', 1,
        '[{"field":"name","before":"Пловдив","after":null}]', '[{"entityType":"event","entityId":"019a1e00-0000-7000-8000-000000000504","field":"place"}]');
-- Users who signed in after the change history existed: Maria once, Elena twice, then an
-- administrator disabled her. Ivan signed in before it, so he has no created entry.
INSERT INTO change_event (event_id, occurred_at, actor_id, entity_type, entity_id, entity_version, kind, correlation_id, format_version, changes, removed_links)
VALUES ('019a1e00-0000-7000-8000-000000000603', '2026-11-19 07:00:00.000', '019a1e00-0000-7000-8000-000000000103', 'user', '019a1e00-0000-7000-8000-000000000103', 0, 'created', '019a1e00-0000-7000-8000-000000000703', 1,
        '[{"field":"identityProvider","before":null,"after":"keycloak"},{"field":"externalSubject","before":null,"after":"subject-elena"},{"field":"email","before":null,"after":"elena@example.com"},{"field":"displayName","before":null,"after":"Elena"},{"field":"status","before":null,"after":"active"},{"field":"root","before":null,"after":false},{"field":"claimRoles","before":null,"after":[]},{"field":"manualRoles","before":null,"after":[]}]', '[]');
INSERT INTO change_event (event_id, occurred_at, actor_id, entity_type, entity_id, entity_version, kind, correlation_id, format_version, changes, removed_links)
VALUES ('019a1e00-0000-7000-8000-000000000604', '2026-11-22 09:30:00.000', '019a1e00-0000-7000-8000-000000000102', 'user', '019a1e00-0000-7000-8000-000000000102', 0, 'created', '019a1e00-0000-7000-8000-000000000704', 1,
        '[{"field":"identityProvider","before":null,"after":"keycloak"},{"field":"externalSubject","before":null,"after":"subject-maria"},{"field":"status","before":null,"after":"pending"},{"field":"root","before":null,"after":false},{"field":"claimRoles","before":null,"after":[]},{"field":"manualRoles","before":null,"after":[]}]', '[]');
INSERT INTO change_event (event_id, occurred_at, actor_id, entity_type, entity_id, entity_version, kind, correlation_id, format_version, changes, removed_links)
VALUES ('019a1e00-0000-7000-8000-000000000605', '2026-11-24 12:00:00.000', '019a1e00-0000-7000-8000-000000000101', 'user', '019a1e00-0000-7000-8000-000000000103', 2, 'changed', '019a1e00-0000-7000-8000-000000000705', 1,
        '[{"field":"status","before":"active","after":"disabled"}]', '[]');

-- Places: a country and a city inside it.
INSERT INTO place (id, name, sort_name, type, latitude, longitude, enclosed_by, version)
VALUES ('019a1e00-0000-7000-8000-000000000201', 'България', 'българия', 'country', NULL, NULL, NULL, 0);
INSERT INTO place (id, name, sort_name, type, latitude, longitude, enclosed_by, version)
VALUES ('019a1e00-0000-7000-8000-000000000202', 'Sofia', 'sofia', 'city', 42.6977, 23.3219, '019a1e00-0000-7000-8000-000000000201', 2);

-- People: Ivan, Maria (with her birth name as a second name) and their daughter Elena.
INSERT INTO person (id, sex, notes, sort_name, surname_sort_name, version)
VALUES ('019a1e00-0000-7000-8000-000000000301', 'male', 'Teacher', 'иван, петров', 'петров, иван', 1);
INSERT INTO person (id, sex, notes, sort_name, surname_sort_name, version)
VALUES ('019a1e00-0000-7000-8000-000000000302', 'female', NULL, 'maria, petrova', 'petrova, maria', 0);
INSERT INTO person (id, sex, notes, sort_name, surname_sort_name, version)
VALUES ('019a1e00-0000-7000-8000-000000000303', 'female', NULL, 'elena, petrova', 'petrova, elena', 0);

INSERT INTO person_name (person_id, position, type, given, surname, prefix, suffix, nickname, search_text)
VALUES ('019a1e00-0000-7000-8000-000000000301', 0, 'birth', 'Иван', 'Петров', NULL, NULL, NULL, 'иван петров');
INSERT INTO person_name (person_id, position, type, given, surname, prefix, suffix, nickname, search_text)
VALUES ('019a1e00-0000-7000-8000-000000000302', 0, 'married', 'Maria', 'Petrova', 'Dr.', NULL, 'Mimi', 'dr. maria mimi petrova');
INSERT INTO person_name (person_id, position, type, given, surname, prefix, suffix, nickname, search_text)
VALUES ('019a1e00-0000-7000-8000-000000000302', 1, 'birth', 'Maria', 'Ivanova', NULL, NULL, NULL, 'maria ivanova');
INSERT INTO person_name (person_id, position, type, given, surname, prefix, suffix, nickname, search_text)
VALUES ('019a1e00-0000-7000-8000-000000000303', 0, 'birth', 'Elena', 'Petrova', NULL, 'Jr.', NULL, 'elena petrova jr.');

-- The family of Ivan and Maria.
INSERT INTO family (id, relationship_type, version) VALUES ('019a1e00-0000-7000-8000-000000000401', 'married', 1);

INSERT INTO family_partner (family_id, position, person_id) VALUES ('019a1e00-0000-7000-8000-000000000401', 0, '019a1e00-0000-7000-8000-000000000301');
INSERT INTO family_partner (family_id, position, person_id) VALUES ('019a1e00-0000-7000-8000-000000000401', 1, '019a1e00-0000-7000-8000-000000000302');

INSERT INTO family_child (family_id, position, person_id, relation) VALUES ('019a1e00-0000-7000-8000-000000000401', 0, '019a1e00-0000-7000-8000-000000000303', 'birth');

-- Events: an exact date, a date without a day, a range, and a date that is only text.
INSERT INTO event (id, type, custom_type, date_modifier, date_start_year, date_start_month, date_start_day, date_end_year, date_end_month, date_end_day, date_text, sort_key, place_id, family_id, description, version)
VALUES ('019a1e00-0000-7000-8000-000000000501', 'marriage', NULL, 'exact', 1990, 6, 16, NULL, NULL, NULL, NULL, '19900616', '019a1e00-0000-7000-8000-000000000202', '019a1e00-0000-7000-8000-000000000401', NULL, 0);
INSERT INTO event (id, type, custom_type, date_modifier, date_start_year, date_start_month, date_start_day, date_end_year, date_end_month, date_end_day, date_text, sort_key, place_id, family_id, description, version)
VALUES ('019a1e00-0000-7000-8000-000000000502', 'birth', NULL, 'about', 1992, 3, NULL, NULL, NULL, NULL, NULL, '19920300', '019a1e00-0000-7000-8000-000000000202', NULL, 'Born at home', 1);
INSERT INTO event (id, type, custom_type, date_modifier, date_start_year, date_start_month, date_start_day, date_end_year, date_end_month, date_end_day, date_text, sort_key, place_id, family_id, description, version)
VALUES ('019a1e00-0000-7000-8000-000000000503', 'custom', 'Name day', 'exact', NULL, NULL, NULL, NULL, NULL, NULL, 'every spring', '99999999', NULL, NULL, NULL, 0);
INSERT INTO event (id, type, custom_type, date_modifier, date_start_year, date_start_month, date_start_day, date_end_year, date_end_month, date_end_day, date_text, sort_key, place_id, family_id, description, version)
VALUES ('019a1e00-0000-7000-8000-000000000504', 'residence', NULL, 'between', 1995, NULL, NULL, 2001, 5, NULL, NULL, '19950000', '019a1e00-0000-7000-8000-000000000201', NULL, NULL, 0);

INSERT INTO event_participant (event_id, position, person_id, participant_role) VALUES ('019a1e00-0000-7000-8000-000000000501', 0, '019a1e00-0000-7000-8000-000000000301', 'principal');
INSERT INTO event_participant (event_id, position, person_id, participant_role) VALUES ('019a1e00-0000-7000-8000-000000000501', 1, '019a1e00-0000-7000-8000-000000000302', 'principal');
INSERT INTO event_participant (event_id, position, person_id, participant_role) VALUES ('019a1e00-0000-7000-8000-000000000502', 0, '019a1e00-0000-7000-8000-000000000303', 'principal');
INSERT INTO event_participant (event_id, position, person_id, participant_role) VALUES ('019a1e00-0000-7000-8000-000000000502', 1, '019a1e00-0000-7000-8000-000000000302', 'other');
INSERT INTO event_participant (event_id, position, person_id, participant_role) VALUES ('019a1e00-0000-7000-8000-000000000503', 0, '019a1e00-0000-7000-8000-000000000301', 'principal');
INSERT INTO event_participant (event_id, position, person_id, participant_role) VALUES ('019a1e00-0000-7000-8000-000000000504', 0, '019a1e00-0000-7000-8000-000000000301', 'principal');
INSERT INTO event_participant (event_id, position, person_id, participant_role) VALUES ('019a1e00-0000-7000-8000-000000000504', 1, '019a1e00-0000-7000-8000-000000000302', 'principal');
