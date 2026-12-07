ALTER TABLE jarjestelman_asetukset
    ADD COLUMN tieturvallisuuspeiton_yoajon_alku TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP;

COMMENT ON COLUMN jarjestelman_asetukset.tieturvallisuuspeiton_yoajon_alku IS
    'Yöajo käsittelee jaksot, jotka tulevat laskentakelpoisiksi aikaisintaan tästä ajankohdasta.';
