(ns harja.kyselyt.sanktio-konfiguraatio-test
  (:require [clojure.test :refer [deftest is]]
            [harja.domain.laadunseuranta.sanktion-laskenta :as sanktion-laskenta]
            [harja.kyselyt.sanktio-konfiguraatio :as sanktio-konfiguraatio]))


(deftest muunna-sanktio-konfiguraatiorivi-sailyttaa-yhteensopivan-lukittujen-summien-vektorin
  (let [rivi (sanktio-konfiguraatio/muunna-sanktio-konfiguraatiorivi
               {:profiili_urakkatyyppi "teiden-hoito"
                :soveltuvuuskonteksti "laatupoikkeama"
                :laji_koodi "A"
                :profiilirivi_summamaaritykset
                "[{\"maaritystapa\":\"automaattinen\",\"summa_euroina\":6000.00,\"ohjeteksti\":\"alkavalta viikolta\",\"jarjestys\":1},{\"maaritystapa\":\"manuaalinen\",\"summa_euroina\":null,\"ohjeteksti\":\"tai sopimuksen mukaan\",\"jarjestys\":2}]"})]
    (is (= [{:maaritystapa :automaattinen
             :summa-euroina 6000M
             :ohjeteksti "alkavalta viikolta"
             :jarjestys 1}
            {:maaritystapa :manuaalinen
             :summa-euroina nil
             :ohjeteksti "tai sopimuksen mukaan"
             :jarjestys 2}]
           (get-in rivi [:profiilirivi :summamaaritykset])))
    (is (= [6000M]
           (get-in rivi [:profiilirivi :lukitut-summat])))))

(deftest muunna-sanktio-konfiguraatiorivi-normalisoi-summaportaat
  (let [rivi (sanktio-konfiguraatio/muunna-sanktio-konfiguraatiorivi
               {:profiili_urakkatyyppi "vesivayla-hoito"
                :soveltuvuuskonteksti "urakka"
                :laji_koodi "sopimuksen_vastainen_toiminta"
                :profiilirivi_summamaaritykset
                "[{\"maaritystapa\":\"laskettu\",\"summa_euroina\":null,\"ohjeteksti\":null,\"jarjestys\":1,\"laskentatapa\":\"portaittainen_kertakohtainen_summa\",\"laskentaversio\":1,\"laskentaparametrit\":{},\"summaportaat\":[{\"sanktionumero\":1,\"summa_euroina\":2000.00},{\"sanktionumero\":2,\"summa_euroina\":4000.00},{\"sanktionumero\":3,\"summa_euroina\":5000.00}]}]"})
        maaritys (get-in rivi [:profiilirivi :summamaaritykset 0])]
    (is (= [{:sanktionumero 1 :summa-euroina 2000.00M}
            {:sanktionumero 2 :summa-euroina 4000.00M}
            {:sanktionumero 3 :summa-euroina 5000.00M}]
          (:summaportaat maaritys)))
    (is (= 2000.00M
          (sanktion-laskenta/laskettu-tulos maaritys
            {:laskettava-sanktionumero 1})))))
