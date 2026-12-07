-- Enum-arvon on oltava committoitu ennen kuin sitä käytetään osittaisen indeksin ehdossa.
CREATE INDEX ajastetut_tehtavat_tieturvallisuuspeitto_idx
    ON ajastetut_tehtavat (luotu DESC)
    WHERE tyyppi = 'tieturvallisuuspeiton_paivitys';
