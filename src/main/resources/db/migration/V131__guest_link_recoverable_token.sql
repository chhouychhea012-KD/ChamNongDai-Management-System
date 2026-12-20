-- Lets the owner see the same QR code again. The token is stored only AES-GCM encrypted
-- (key from QR_LINK_KEY); links created before this migration have no ciphertext and cannot be shown again.
ALTER TABLE gift_intake_link
    ADD COLUMN token_nonce bytea,
    ADD COLUMN token_cipher bytea,
    ADD CONSTRAINT gift_intake_token_pair CHECK ((token_nonce IS NULL) = (token_cipher IS NULL));
