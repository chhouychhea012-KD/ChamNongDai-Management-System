ALTER TABLE workspace_invite ADD token_digest char(64);
CREATE UNIQUE INDEX workspace_invite_code ON workspace_invite(token_digest) WHERE token_digest IS NOT NULL;
