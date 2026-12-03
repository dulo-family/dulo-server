-- On PostgreSQL, the last release stores the values of @Lob columns as large objects, and the
-- column holds the large object's oid. This turns the values released.sql inserted into that form.

UPDATE change_event
SET changes = lo_from_bytea(0, convert_to(changes, 'UTF8'))::text,
    removed_links = lo_from_bytea(0, convert_to(removed_links, 'UTF8'))::text;

UPDATE event
SET description = lo_from_bytea(0, convert_to(description, 'UTF8'))::text
WHERE description IS NOT NULL;

UPDATE person
SET notes = lo_from_bytea(0, convert_to(notes, 'UTF8'))::text
WHERE notes IS NOT NULL;
