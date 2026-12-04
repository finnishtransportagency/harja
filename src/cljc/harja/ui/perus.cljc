(ns harja.ui.perus
  "Harjan shared-komponenttien yhteinen public API.

  Komponenttien toteutukset ovat yksi namespace per komponentti -rakenteessa.
  Tämä namespace säilyttää nykyiset käyttöpaikkapolut ja pitää legacy-migraation yhteensopivana."
  (:require [harja.ui.perus.layout.osio :as osio]
            [harja.ui.perus.layout.pino :as pino]
            [harja.ui.perus.layout.ruudukko :as ruudukko]
            [harja.ui.perus.layout.sailio :as sailio]
            [harja.ui.perus.layout.vaaka :as vaaka]
            [harja.ui.perus.lomakkeet.kenttaryhma :as kenttaryhma]
            [harja.ui.perus.lomakkeet.lomake :as lomake]
            [harja.ui.perus.lomakkeet.suodatin :as suodatin]
            [harja.ui.perus.lomakkeet.suodatinrivi :as suodatinrivi]
            [harja.ui.perus.palaute.tilaviesti :as tilaviesti]
            [harja.ui.perus.sisalto.koodi :as koodi]
            [harja.ui.perus.sisalto.kortti :as kortti]
            [harja.ui.perus.sisalto.laatikko :as laatikko]
            [harja.ui.perus.sisalto.merkki :as merkki]
            [harja.ui.perus.sisalto.puu :as puu]
            [harja.ui.perus.sisalto.tekstirooli :as tekstirooli]
            [harja.ui.perus.sisalto.tietolista :as tietolista]
            [harja.ui.perus.toiminnot.toimintoryhma :as toimintoryhma]))

(def tilaviestin-roolit tilaviesti/tilaviestin-roolit)
(def tekstirooli tekstirooli/tekstirooli)
(def koodi koodi/koodi)
(def puun-virheet puu/puun-virheet)
(def puu puu/puu)
(def laatikko laatikko/laatikko)
(def pino pino/pino)
(def lomake lomake/lomake)
(def vaaka vaaka/vaaka)
(def sailio sailio/sailio)
(def osio osio/osio)
(def ruudukko ruudukko/ruudukko)
(def merkki merkki/merkki)
(def kortti kortti/kortti)
(def tietolista tietolista/tietolista)
(def suodatinrivi suodatinrivi/suodatinrivi)
(def suodatin suodatin/suodatin)
(def kenttaryhma kenttaryhma/kenttaryhma)
(def toimintoryhma toimintoryhma/toimintoryhma)
(def tilaviesti tilaviesti/tilaviesti)
