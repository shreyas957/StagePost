-- Local development and tests only, so the password is not a secret.
-- The server connects as this user. It owns nothing; migrations grant it what it needs.
create role stagepost_app login password 'secret';
