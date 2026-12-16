-- Only runs on new databases, like V49.1. V70 uses a blood_group type that
-- never existed; V70.1 turns its columns into the text the application stores.
CREATE DOMAIN blood_group AS VARCHAR(255);
