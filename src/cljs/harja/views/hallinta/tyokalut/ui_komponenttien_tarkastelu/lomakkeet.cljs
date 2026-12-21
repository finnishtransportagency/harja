(ns harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.lomakkeet
  (:require [clojure.string :as str]
            [reagent.core :as r]

            [harja.ui.perus :as ui]
            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.perus.rekisteri :as rekisteri]
            [harja.ui.napit :as napit]
            [harja.ui.kentat :as kentat]
            [harja.ui.yleiset :as yleiset]
            [harja.ui.bootstrap :as bootstrap]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.kehys :as kehys]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.rekisterointi :refer [register!]]))

(def ^:private urakkatyypit
  [:hoito :paallyste :vesivayla])

(def ^:private urakkatyypin-nimi
  {:hoito "Hoito"
   :paallyste "Päällyste"
   :vesivayla "Vesiväylä"})

;; Simulaattorin asetukset ovat EDN-dataa, joten arvo voi olla minkä tahansa tyyppinen.
(defn- vektori [arvo]
  (if (coll? arvo) (vec arvo) []))

(defn- joukko [arvo]
  (if (coll? arvo) (set arvo) #{}))

(defn- numero-tai [arvo oletus]
  (if (number? arvo) arvo oletus))

(defn- positiivinen-numero [arvo]
  (when (and (number? arvo) (pos? arvo)) arvo))

;; Kentät kutsuvat valinta-nayta-funktiota myös toisella argumentilla, siksi muuttuva aritia.
(defn- vaihtoehdon-teksti [vaihtoehto & _]
  (if (keyword? vaihtoehto) (name vaihtoehto) (str vaihtoehto)))

(defn- vaihtoehto-arvo [vaihtoehto]
  (if (or (keyword? vaihtoehto) (string? vaihtoehto)) vaihtoehto (str vaihtoehto)))

(defn- sisalto-renderoijana [sisalto]
  (fn [solmu tila _lapsi-fn]
    [sisalto (assoc solmu :simulaattori-tila tila)]))

(defn- rivit-argumentit
  "Muuntaa `[otsikko arvo]`-parit yleiset-komponentin muotoon. Tyhjä arvo jää nil:ksi."
  [rivit]
  (mapcat (fn [[otsikko arvo]] [(str otsikko) (some-> arvo str)])
    (filter sequential? (vektori rivit))))

(defn- suodatin [komponentti]
  ;; Jokaisella hakukentällä on oma arvo, jotta kirjoittaminen muuttaa vain yhtä kenttää
  (r/with-let [arvot (r/atom {:variaatio "" :haku "" :alue "" :kuvaus "" :koko-rivi ""})
               vain-puutteelliset? (r/atom false)]
    (let [ankkuri (kehys/ankkuri komponentti)]
      [kehys/kortti komponentti
       [:p "Suodatin antaa kentälle id:n. Käyttöpaikka omistaa arvon ja muutoksen käsittelyn."]
       [kehys/sanastovariaatiot komponentti
        (fn [asetukset]
          [ui/suodatin (merge {:otsikko "Leveysvariaatio"
                               :id (str ankkuri "-variaatio")}
                         asetukset)
           (fn [{:keys [id]}]
             [kentat/tee-kentta
              {:tyyppi :string
               :elementin-id id
               :placeholder "Kokeile leveyttä"}
              (r/cursor arvot [:variaatio])])])]
       [ui/suodatinrivi {:data-cy (str ankkuri "-rivi")}
        [ui/suodatin {:otsikko "Urakka"
                      :id (str ankkuri "-haku")
                      :leveys :pieni}
         (fn [{:keys [id]}]
           [kentat/tee-kentta
            {:tyyppi :string
             :elementin-id id
             :placeholder "Hae urakan nimellä..."}
            (r/cursor arvot [:haku])])]
        [ui/suodatin {:otsikko "Alue"
                      :id (str ankkuri "-alue")
                      :leveys :keski}
         (fn [{:keys [id]}]
           [kentat/tee-kentta
            {:tyyppi :string
             :elementin-id id
             :placeholder "Valitse alue"}
            (r/cursor arvot [:alue])])]
        [ui/suodatin {:otsikko "Kuvaus"
                      :id (str ankkuri "-kuvaus")
                      :leveys :suuri}
         (fn [{:keys [id]}]
           [kentat/tee-kentta
            {:tyyppi :string
             :elementin-id id
             :placeholder "Kirjoita kuvaus"}
            (r/cursor arvot [:kuvaus])])]
        [ui/suodatin {:otsikko "Koko rivi"
                      :id (str ankkuri "-koko-rivi")
                      :leveys :taysi}
         (fn [{:keys [id]}]
           [kentat/tee-kentta
            {:tyyppi :string
             :elementin-id id
             :placeholder "Koko käytettävissä oleva leveys"}
            (r/cursor arvot [:koko-rivi])])]
        [ui/suodatin {:id (str ankkuri "-puutteelliset") :leveys :pieni}
         [kentat/tee-kentta
          {:tyyppi :checkbox
           :teksti "Näytä vain puutteelliset"}
          vain-puutteelliset?]]]
       [:p {:data-cy (str ankkuri "-arvo")}
        (str "Haku: \"" (:haku @arvot) "\", vain puutteelliset: " @vain-puutteelliset?)]])))

(defn- kentan-asetukset
  "Yhdistää labelin, ohjeen ja virheen esikatselun syötekenttään
  kentat/tee-kentta odottaa kentän id:tä avaimessa :elementin-id"
  [asetukset {:keys [id] :as attribuutit}]
  (cond-> (merge asetukset (dissoc attribuutit :id))
    id (assoc :elementin-id id)
    ;; Käytä päivämääräkentän näkyvää labelia kalenterin oletusnimen sijaan
    (and id (= :pvm (:tyyppi asetukset))) (assoc :aria-label nil)))

(defn- lomake [komponentti]
  (r/with-let [nimi (r/atom "")
               tyyppi (r/atom :hoito)
               lataus? (r/atom false)
               tallennettu? (r/atom false)
               virhe (r/atom nil)]
    (let [ankkuri (kehys/ankkuri komponentti)
          tallenna! (fn []
                      (when-not @lataus?
                        (reset! lataus? true)
                        (js/setTimeout
                          (fn []
                            (reset! lataus? false)
                            (if (seq @nimi)
                              (do (reset! virhe nil)
                                (reset! tallennettu? true))
                              (do (reset! tallennettu? false)
                                (reset! virhe "Nimi puuttuu"))))
                          300)))
          tyhjenna! (fn []
                      (when-not @lataus?
                        (reset! nimi "")
                        (reset! tallennettu? false)
                        (reset! virhe nil)))]
      [kehys/kortti komponentti
       [:p "Näkymä omistaa arvot ja tallennuksen ehdot. Rakenteet omistavat id-yhteydet ja roolit."]
       [ui/lomake {:id (str ankkuri "-form")
                   :otsikko "Muokkaa nimeä"
                   :submit-fn tallenna!
                   :vali :keski
                   :data-cy (str ankkuri "-lomake")}
        [ui/kenttaryhma
         {:otsikko "Nimi"
          :id (str ankkuri "-nimi")
          :ohje "Anna vähintään yksi merkki."
          :virhe @virhe
          :pakollinen? true
          :disabled? @lataus?}
         (fn [attribuutit]
           [kentat/tee-kentta
            (kentan-asetukset {:tyyppi :string :placeholder "Esimerkiksi Harja"} attribuutit)
            nimi])]
        [ui/kenttaryhma
         {:otsikko "Tyyppi"
          :id (str ankkuri "-tyyppi")
          :ohje "Valitse lomakkeen käyttötarkoitus."}
         (fn [{:keys [id aria-describedby]}]
           [yleiset/livi-pudotusvalikko
            {:elementin-id id
             :aria-describedby aria-describedby
             :valinta @tyyppi
             :valitse-fn #(reset! tyyppi %)
             :format-fn urakkatyypin-nimi
             :vayla-tyyli? true
             :disabled @lataus?}
            urakkatyypit])]
        [ui/toimintoryhma {:data-cy (str ankkuri "-toiminnot")}
         [napit/nappi "Tallenna" (constantly nil)
          {:data-cy (str ankkuri "-tallenna")
           :disabled @lataus?
           :tallennus-kaynnissa? @lataus?
           :type "submit"
           :esta-prevent-default? true}]
         [napit/nappi "Tyhjennä" tyhjenna!
          {:data-cy (str ankkuri "-tyhjenna")
           :disabled @lataus?
           :variantti :toissijainen}]]
        [ui/tilaviesti
         {:tila (cond @lataus? :lataus
                  @virhe :virhe
                  :else :onnistui)
          :viesti (cond @lataus? "Tallennetaan..."
                    @virhe "Tallennus epäonnistui, tarkista lomake"
                    @tallennettu? "Nimi tallennettu")
          :data-cy (str ankkuri "-tila")}]]])))

(defn- rivi [komponentti]
  (let [ankkuri (kehys/ankkuri komponentti)]
    [kehys/kortti komponentti
     [yleiset/rivi {:koko {:lg 4 :md 6 :xs 12}}
      [:div {:data-cy (str ankkuri "-sarake-a")} "Sarake A"]
      [:div {:data-cy (str ankkuri "-sarake-b")} "Sarake B"]
      [:div {:data-cy (str ankkuri "-sarake-c")} "Sarake C"]]]))

(defn- tekstikentta [komponentti]
  (r/with-let [arvo (r/atom "")]
    (let [ankkuri (kehys/ankkuri komponentti)]
      [kehys/kortti komponentti
       [:p "Arvo on käyttöpaikan omistama. Kenttä välittää muutokset atomiin."]
       [:div {:data-cy (str ankkuri "-kentta")}
        [kentat/tee-kentta
         {:tyyppi :string
          :elementin-id (str ankkuri "-input")
          :placeholder "Kirjoita tekstiä..."}
         arvo]]
       [:p {:data-cy (str ankkuri "-arvo")}
        (str "Arvo: \"" @arvo "\"")]])))

(defn- numerokentta [komponentti]
  (r/with-let [arvo (r/atom nil)]
    (let [ankkuri (kehys/ankkuri komponentti)]
      [kehys/kortti komponentti
       [:p "Kenttä hyväksyy vain numeroita. Arvo on käyttöpaikan omistama."]
       [:div {:data-cy (str ankkuri "-kentta")}
        [kentat/tee-kentta
         {:tyyppi :numero
          :elementin-id (str ankkuri "-input")
          :desimaalien-maara 2
          :kokonaisosan-maara 6
          :vaadi-ei-negatiivinen? true}
         arvo]]
       [:p {:data-cy (str ankkuri "-arvo")}
        (str "Arvo: " (pr-str @arvo))]])))

(defn- paivamakentta [komponentti]
  (r/with-let [arvo (r/atom nil)]
    (let [ankkuri (kehys/ankkuri komponentti)]
      [kehys/kortti komponentti
       [:p "Päivämäärä ja validointi ovat käyttöpaikan vastuulla."]
       [:div {:data-cy (str ankkuri "-kentta")}
        [kentat/tee-kentta
         {:tyyppi :pvm
          :elementin-id (str ankkuri "-input")
          :placeholder "pp.kk.vvvv"}
         arvo]]])))

(defn- tekstialue [komponentti]
  (r/with-let [arvo (r/atom "")]
    (let [ankkuri (kehys/ankkuri komponentti)]
      [kehys/kortti komponentti
       [:p "Monirivisen tekstin arvo ja merkkirajoitus ovat käyttöpaikan vastuulla."]
       [:div {:data-cy (str ankkuri "-kentta")}
        [kentat/tee-kentta
         {:tyyppi :text
          :elementin-id (str ankkuri "-input")
          :koko [80 4]
          :placeholder "Kirjoita lisätiedot..."}
         arvo]]])))

(defn- sahkopostikentta [komponentti]
  (r/with-let [arvo (r/atom "")]
    (let [ankkuri (kehys/ankkuri komponentti)]
      [kehys/kortti komponentti
       [:p "Kenttä käyttää selaimen sähköpostin validointia. Arvo on käyttöpaikan omistama."]
       [:div {:data-cy (str ankkuri "-kentta")}
        [kentat/tee-kentta
         {:tyyppi :email
          :elementin-id (str ankkuri "-input")
          :placeholder "nimi@esimerkki.fi"}
         arvo]]
       [:p {:data-cy (str ankkuri "-arvo")}
        (str "Arvo: \"" @arvo "\"")]])))

(defn- puhelinkentta [komponentti]
  (r/with-let [arvo (r/atom "")]
    (let [ankkuri (kehys/ankkuri komponentti)]
      [kehys/kortti komponentti
       [:p "Puhelinnumeron kenttä. Arvo on käyttöpaikan omistama."]
       [:div {:data-cy (str ankkuri "-kentta")}
        [kentat/tee-kentta
         {:tyyppi :puhelin
          :vayla-tyyli? true
          :elementin-id (str ankkuri "-input")
          :placeholder "040 1234567"}
         arvo]]
       [:p {:data-cy (str ankkuri "-arvo")}
        (str "Arvo: \"" @arvo "\"")]])))

(defn- radiokentta [komponentti]
  (r/with-let [valittu (r/atom "Keski")]
    (let [ankkuri (kehys/ankkuri komponentti)]
      [kehys/kortti komponentti
       [:p "Vaihtoehdoista valitaan yksi. Arvo on käyttöpaikan omistama."]
       [:div {:data-cy (str ankkuri "-kentta")}
        [kentat/tee-kentta
         {:tyyppi :radio
          :valinnat ["Matala" "Keski" "Korkea"]}
         valittu]]
       [:p {:data-cy (str ankkuri "-arvo")}
        (str "Arvo: " (pr-str @valittu))]])))

(defn- checkbox-ryhma [komponentti]
  (r/with-let [valitut (r/atom #{"Foo" "Baz"})]
    (let [ankkuri (kehys/ankkuri komponentti)]
      [kehys/kortti komponentti
       [:p "Monta vaihtoehtoa voi olla valittuna. Arvo on joukko."]
       [:div {:data-cy (str ankkuri "-kentta")}
        [kentat/tee-kentta
         {:tyyppi :checkbox-group
          :vaihtoehdot ["Foo" "Bar" "Baz" "Quux"]
          :vaihtoehto-nayta str}
         valitut]]
       [:p {:data-cy (str ankkuri "-arvo")}
        (str "Arvo: " (pr-str (sort @valitut)))]])))

(defn- radio-group-kentta [komponentti]
  (r/with-let [valittu (r/atom "Keski")]
    (let [ankkuri (kehys/ankkuri komponentti)]
      [kehys/kortti komponentti
       [:p "Vaihtoehdoista valitaan yksi. Arvo on käyttöpaikan omistama."]
       [:div {:data-cy (str ankkuri "-kentta")}
        [kentat/tee-kentta
         {:tyyppi :radio-group
          :vaihtoehdot ["Matala" "Keski" "Korkea"]
          :vaihtoehto-nayta str}
         valittu]]
       [:p {:data-cy (str ankkuri "-arvo")}
        (str "Arvo: " (pr-str @valittu))]])))

(defn- valinta-kentta [komponentti]
  (r/with-let [valittu (r/atom "Keski")]
    (let [ankkuri (kehys/ankkuri komponentti)]
      [kehys/kortti komponentti
       [:p "Pudotusvalikko tee-kentän kautta. Arvo on käyttöpaikan omistama."]
       [:div {:data-cy (str ankkuri "-kentta")}
        [kentat/tee-kentta
         {:tyyppi :valinta
          :valinnat ["Matala" "Keski" "Korkea"]
          :valinta-nayta str
          :elementin-id (str ankkuri "-valinta")}
         valittu]]
       [:p {:data-cy (str ankkuri "-arvo")}
        (str "Arvo: " (pr-str @valittu))]])))

(defn- dropdown-valikko [komponentti]
  (let [ankkuri (kehys/ankkuri komponentti)]
    [kehys/kortti komponentti
     [:p "Otsikko ja vaihtoehtolista. Avautuminen ei kuulu komponenttiin, joten tässä näkyy vain otsikko."]
     [:div {:data-cy (str ankkuri "-valikko")}
      [bootstrap/dropdown "Valikko" [[:a {:href "#"} "Ensimmäinen"] [:a {:href "#"} "Toinen"]]]]]))

(defn- valintaruutu [komponentti]
  (r/with-let [valittu? (r/atom false)]
    (let [ankkuri (kehys/ankkuri komponentti)]
      [kehys/kortti komponentti
       [:div {:data-cy (str ankkuri "-kentta")}
        [kentat/tee-kentta
         {:tyyppi :checkbox
          :teksti "Hyväksy ehdot"
          :input-id (str ankkuri "-input")}
         valittu?]]
       [:p {:data-cy (str ankkuri "-arvo")}
        (str "Valittu: " (if @valittu? "kyllä" "ei"))]])))

(defn- raksiboksi [komponentti]
  (r/with-let [valittu? (r/atom false)]
    (let [ankkuri (kehys/ankkuri komponentti)]
      [kehys/kortti komponentti
       [:p "Raksiboksi käärii valintaruudun teksti- ja infoalueeseen. Arvon ja muutoksen käsittelee käyttöpaikka."]
       [:div {:data-cy (str ankkuri "-kentta")}
        [kentat/raksiboksi
         {:teksti "Näytä vain aktiiviset"
          ;; Poimi change-eventistä checkboxin checked-arvo
          :toiminto #(reset! valittu? (.. % -target -checked))}
         valittu?]]
       [:p {:data-cy (str ankkuri "-arvo")}
        (str "Valittu: " (if @valittu? "kyllä" "ei"))]])))

(defn- pino [komponentti]
  (let [ankkuri (kehys/ankkuri komponentti)]
    [kehys/kortti komponentti
     [:p "Pino asettaa lapset allekkain. Välit omistaa rakenne."]
     [kehys/sanastovariaatiot komponentti
      (fn [asetukset]
        [ui/pino (assoc asetukset :data-cy (str ankkuri "-pino-variaatio"))
         [:div "Ensimmäinen lapsi"]
         [:div "Toinen lapsi"]])]
     [ui/pino {:data-cy (str ankkuri "-pino")}
      [:div {:data-cy (str ankkuri "-lapsi-a")} "Ensimmäinen lapsi"]
      [:div {:data-cy (str ankkuri "-lapsi-b")} "Toinen lapsi"]]
     [ui/pino {:data-cy (str ankkuri "-pieni")
               :vali :pieni}
      [:div "Pieni väli"]
      [:div "Pieni väli"]]]))

(defn- vaaka [komponentti]
  (let [ankkuri (kehys/ankkuri komponentti)]
    [kehys/kortti komponentti
     [:p "Vaaka asettaa lapset vierekkäin ja omistaa välit, tasaukset sekä rivityksen."]
     [kehys/sanastovariaatiot komponentti
      (fn [asetukset]
        [ui/vaaka (assoc asetukset :data-cy (str ankkuri "-vaaka-variaatio"))
         [napit/nappi "Ensimmäinen" (constantly nil)]
         [napit/nappi "Toinen" (constantly nil)]])]
     [ui/pino {:data-cy (str ankkuri "-esimerkit")}
      [ui/vaaka {:data-cy (str ankkuri "-normaali")
                 :vali :pieni
                 :ristitasaus :keskelle}
       [napit/nappi "Ensimmäinen" (constantly nil)]
       [napit/nappi "Toinen" (constantly nil)
        {:variantti :toissijainen}]]
      [ui/vaaka {:data-cy (str ankkuri "-rivitetty")
                 :vali :suuri
                 :rivita? true
                 :tasaus :valiin
                 :ristitasaus :loppu}
       [:span "Pitkä, rivittyvä sisältö vasemmalla"]
       [:span "Toinen sisältö oikealla"]]
      [ui/vaaka {:data-cy (str ankkuri "-tyhja")}]]]))

(defn- sailio [komponentti]
  (let [ankkuri (kehys/ankkuri komponentti)]
    [kehys/kortti komponentti
     [:p "Säiliö rajaa sisällön leveyden ja sivun vaakasuuntaiset sisäreunat ilman ulkomarginaaleja."]
     [kehys/sanastovariaatiot komponentti
      (fn [asetukset]
        [ui/sailio (assoc asetukset :data-cy (str ankkuri "-sailio-variaatio"))
         [:p "Muuta leveyttä ja sisäreunaa yllä olevista valitsimista."]])]
     [ui/sailio {:data-cy (str ankkuri "-sailio")
                 :leveys :keski
                 :sisareuna :pieni}
      [ui/pino {:data-cy (str ankkuri "-sisalto")}
       [:span "Säiliön sisältö käyttää nimettyjä leveys- ja sisäreunatokeneita."]
       [:span "Käyttöpaikka omistaa ulkopuolisen sijoittelun."]]]
     [ui/sailio {:data-cy (str ankkuri "-tyhja")
                 :leveys :pieni
                 :sisareuna :pieni}]
     [ui/sailio {:data-cy (str ankkuri "-keskitetty")
                 :leveys :pieni
                 :sisareuna :pieni
                 :keskita? true}]]))

(defn- osio [komponentti]
  (let [ankkuri (kehys/ankkuri komponentti)]
    [kehys/kortti komponentti
     [:p "Osio yhdistää otsikon ja sisältöalueen saavutettavasti käyttöpaikan antamalla id:llä."]
     [kehys/sanastovariaatiot komponentti
      (fn [asetukset]
        [ui/osio (merge {:id (str ankkuri "-osio-variaatio")
                         :otsikko "Valittu väli"}
                   asetukset)
         [:div "Ensimmäinen sisältöalue"]
         [:div "Toinen sisältöalue"]])]
     [ui/osio {:id (str ankkuri "-osio")
               :otsikko "Urakan yhteenveto"
               :otsikkotaso 3
               :vali :suuri}
      [:div {:data-cy (str ankkuri "-lapsi-a")} "Osio ei rakenna korttipintaa tai aseta ulkomarginaaleja."]
      [:div {:data-cy (str ankkuri "-lapsi-b")} "Osion lasten väli noudattaa osion :vali-tokenia."]]
     [ui/osio {:id (str ankkuri "-tyhja")
               :otsikko "Tyhjä osio"
               :otsikkotaso 3}]]))

(defn- ruudukko [komponentti]
  (let [ankkuri (kehys/ankkuri komponentti)]
    [kehys/kortti komponentti
     [:p "Kokeile tasapalstoja ja erilevyisiä palstoja. Numeroarvolla kapealla näytöllä käytetään yhtä palstaa; palstamääräkartta sallii myös muun määrän."]
     [kehys/sanastovariaatiot komponentti
      (fn [asetukset]
        [ui/ruudukko (merge {:data-cy (str ankkuri "-ruudukko-variaatio")
                             :palstoja 2}
                       asetukset)
         [:div "Ensimmäinen ruutu"]
         [:div "Toinen ruutu"]])]
     (into [ui/pino {:data-cy (str ankkuri "-tasapalstat")}]
       (for [palstoja (sort (get-in (rekisteri/hae :ruudukko) [:asetukset :palstoja :arvot]))]
         ^{:key palstoja}
         [:div
          [:p (str palstoja " palstaa")]
          (into [ui/ruudukko {:data-cy (str ankkuri "-palstoja-" palstoja)
                              :palstoja palstoja
                              :vali :keski}]
            (for [indeksi (range palstoja)]
              ^{:key indeksi}
              [:div {:data-cy (str ankkuri "-palstoja-" palstoja "-" indeksi)}
               (str "Solu " (inc indeksi))]))]))
     [ui/ruudukko {:data-cy (str ankkuri "-tyhja")
                   :palstoja 2}]]))

(defn- suodatinrivi [komponentti]
  ;; Anna kentälle sama id kuin labelin for-attribuutissa, jotta labelin klikkaus fokusoi kentän
  (r/with-let [arvot (r/atom {:alku "" :loppu ""})]
    [kehys/kortti komponentti
     [:p "Rivi rivittää suodattimet. Suodattimen kentän sisällön antaa käyttöpaikka."]
     [ui/suodatinrivi {:data-cy (kehys/ankkuri komponentti "-rivi")}
      (for [[avain otsikko] [[:alku "Alku"] [:loppu "Loppu"]]]
        ^{:key avain}
        [ui/suodatin {:otsikko otsikko :id (kehys/ankkuri komponentti "-" (name avain)) :leveys :pieni}
         (fn [{:keys [id]}]
           [kentat/tee-kentta {:tyyppi :string :elementin-id id} (r/cursor arvot [avain])])])]]))

(defn- toimintoryhma [komponentti]
  (r/with-let [painettu (r/atom nil)]
    (let [ankkuri (kehys/ankkuri komponentti)]
      [kehys/kortti komponentti
       [:p "Ryhmä pitää toimintopainikkeet yhdessä. Painikkeiden toiminnan antaa käyttöpaikka."]
       [ui/toimintoryhma {:data-cy (str ankkuri "-toiminnot")}
        [napit/nappi "Tallenna" #(reset! painettu "Tallenna")
         {:data-cy (str ankkuri "-tallenna")}]
        [napit/nappi "Tyhjennä" #(reset! painettu "Tyhjennä")
         {:data-cy (str ankkuri "-tyhjenna")
          :variantti :toissijainen}]]
       [:p {:data-cy (str ankkuri "-arvo")}
        (str "Viimeksi painettu: " (or @painettu "ei mitään"))]])))

(defn- tilaviesti [komponentti]
  (r/with-let [tila (r/atom :onnistui)]
    (let [ankkuri (kehys/ankkuri komponentti)]
      [kehys/kortti komponentti
       [:p "Tila ja viesti tulevat käyttöpaikalta. Viestisäiliö näkyy aina."]
       [ui/toimintoryhma {:data-cy (str ankkuri "-tilat")}
        [napit/nappi "Lataus" #(reset! tila :lataus)
         {:data-cy (str ankkuri "-lataus")
          :variantti :toissijainen}]
        [napit/nappi "Onnistui" #(reset! tila :onnistui)
         {:data-cy (str ankkuri "-onnistui")
          :variantti :toissijainen}]
        [napit/nappi "Virhe" #(reset! tila :virhe)
         {:data-cy (str ankkuri "-virhe")
          :variantti :toissijainen}]]
       [ui/tilaviesti {:tila @tila
                       :viesti (case @tila
                                 :lataus "Tallennetaan..."
                                 :onnistui "Nimi tallennettu"
                                 :virhe "Tallennus epäonnistui")
                       :data-cy (str ankkuri "-tila")}]])))

(defn- kenttaryhma [komponentti]
  (r/with-let [arvo (r/atom "")]
    (let [ankkuri (kehys/ankkuri komponentti)]
      [kehys/kortti komponentti
       [:p "Natiivi kenttä saa id:n ja ARIA-attribuutit, jolloin label, ohje ja virhe liittyvät siihen."]
       [kehys/sanastovariaatiot komponentti
        (fn [asetukset]
          [ui/kenttaryhma
           (merge {:otsikko "Leveysvariaatio"
                   :id (str ankkuri "-variaatio")}
             asetukset)
           (fn [kentta-attribuutit]
             [:input (merge {:type "text"
                             :value @arvo
                             :placeholder "Kokeile leveyttä"
                             :on-change #(reset! arvo (.. % -target -value))}
                       kentta-attribuutit)])])]
       [ui/kenttaryhma {:otsikko "Natiivi kenttä (ei Harja-komponentti)"
                        :id (str ankkuri "-natiivi")
                        :ohje "Anna vähintään yksi merkki."
                        :virhe (when (empty? @arvo) "Arvo puuttuu")
                        :pakollinen? true
                        :data-cy (str ankkuri "-natiivi-ryhma")}
        (fn [{:keys [id aria-describedby aria-invalid aria-required disabled?]}]
          [:input {:id id
                   :type "text"
                   :value @arvo
                   :on-change #(reset! arvo (.. % -target -value))
                   :aria-describedby aria-describedby
                   :aria-invalid aria-invalid
                   :aria-required aria-required
                   :disabled disabled?}])]
       [:p "Sama ARIA-sopimus välitetään myös Harjan tee-kentta-kentälle."]
       [ui/kenttaryhma {:otsikko "tee-kentta"
                        :id (str ankkuri "-tee-kentta")
                        :leveys :suuri
                        :data-cy (str ankkuri "-tee-kentta-ryhma")}
        (fn [attribuutit]
          [kentat/tee-kentta (kentan-asetukset {:tyyppi :string} attribuutit) arvo])]
       (into [ui/pino {:data-cy (str ankkuri "-leveydet")}]
         (map (fn [leveys]
                (let [id (str ankkuri "-" (name leveys))]
                  ^{:key leveys}
                  [ui/kenttaryhma {:otsikko (str "Leveys " (name leveys))
                                   :id id
                                   :leveys leveys}
                   (fn [kentta-attribuutit]
                     [:input (merge {:type "text"
                                     :value @arvo
                                     :on-change #(reset! arvo (.. % -target -value))}
                               kentta-attribuutit)])])))
         (sanasto/jarjestetyt-arvot (:leveys sanasto/sanastot)))
       [:p {:data-cy (str ankkuri "-arvo")}
        (str "Arvo: \"" @arvo "\"")]])))

(defn- tietoja [komponentti]
  [kehys/kortti komponentti
   [:p "Otsikko-arvo-rivit. Tyhjä arvo jätetään pois."]
   [:div {:data-cy (kehys/ankkuri komponentti "-juuri")}
    [yleiset/tietoja {:class "body-text"}
     "Nimi" "Esimerkki Oy"
     "Tyhjä kenttä" nil
     "Tila" [:span {:data-cy (kehys/ankkuri komponentti "-arvo")} "Hyväksytty"]]]])

(defn- tietolista [komponentti]
  (let [ankkuri (kehys/ankkuri komponentti)]
    [kehys/kortti komponentti
     [:p "Semanttinen otsikko-arvo-lista ilman Bootstrap-luokkia. Nil-arvoiset rivit jätetään pois."]
     [kehys/sanastovariaatiot komponentti
      (fn [asetukset]
        [ui/tietolista
         (merge {:data-cy (str ankkuri "-tasaus-variaatio")
                 :rivit [{:otsikko "Tavoitehinta"
                          :arvo "4 860 000 €"}]}
           asetukset)])]
     [ui/kortti {:id (str ankkuri "-esimerkki")
                 :otsikko "Urakan tiedot"
                 :kuvaus "Responsiivinen kortin sisältö normaalilla ja pitkällä arvolla."
                 :toiminto [napit/nappi "Muokkaa" #(identity nil) {:variantti :toissijainen}]
                 :alatunniste [:span "Päivitetty 26.11.2026"]
                 :data-cy (str ankkuri "-kortti")}
      [ui/tietolista
       {:data-cy (str ankkuri "-juuri")
        :otsikkoleveys :suuri
        :arvojen-tasaus :loppu
        :rivit [{:otsikko "Nimi"
                 :arvo [:span {:data-cy (str ankkuri "-arvo")} "Pohjois-Suomen hoitourakka 2026–2030"]}
                {:otsikko "Tila"
                 :arvo "Hyväksytty"}
                {:otsikko "Kuvaus"
                 :arvo "Pitkä kuvaselitys rivityy tietolistan arvopalstassa myös kapealla näytöllä."}
                {:otsikko "Tyhjä lisätieto"
                 :arvo nil}
                {:otsikko "Korostettu yhteenvetorivi"
                 :arvo "4 860 000 €"
                 :korostettu? true}
                {:otsikko "Sisennetty osarivi"
                 :arvo "120 000 €"
                 :sisennys :pieni}]}]]]))

(defn- tietolista-simulaattorissa [solmu _tila _lapsi-fn]
  [ui/tietolista
   (merge {:data-cy "ui-simulaattori-tietolista"}
     (select-keys (:asetukset solmu)
       [:rivit :otsikkoleveys :arvojen-tasaus :tiivis? :viivat? :data-cy :luokka]))])

(register! :tietolista {:esikatselu tietolista
                        :renderoi tietolista-simulaattorissa})

(defn- tekstirooli [komponentti]
  (let [ankkuri (kehys/ankkuri komponentti)]
    [kehys/kortti komponentti
     [:p "Kappaleteksti annetaan merkkijonona. HTML:ää ei tulkita ja komponentti ei aseta ulkomarginaalia."]
     [kehys/sanastovariaatiot komponentti
      (fn [asetukset]
        [ui/tekstirooli
         (merge {:teksti "Tarjouksen mukaisten tavoitehintojen syöttö."
                 :data-cy (str ankkuri "-variaatio")}
           asetukset)])]
     [ui/tekstirooli {:teksti "Tämä lyhyt tilateksti käyttää rivielementtiä."
                      :elementti :rivi
                      :data-cy (str ankkuri "-rivi")}]]))

(defn- tekstirooli-simulaattorissa [solmu _tila _lapsi-fn]
  [ui/tekstirooli
   (merge {:data-cy "ui-simulaattori-tekstirooli"}
     (select-keys (:asetukset solmu) [:teksti :tyyli :vari :elementti :data-cy]))])

(register! :tekstirooli {:esikatselu tekstirooli
                         :renderoi tekstirooli-simulaattorissa})

(defn- koodi [komponentti]
  (let [ankkuri (kehys/ankkuri komponentti)]
    [kehys/kortti komponentti
     [:p "Esilaskettu teksti monospace-lohkossa. HTML:ää ei tulkita."]
     [ui/koodi {:teksti "{:komponentti :tilaviesti :asetukset {:tila :onnistui}}"
                :data-cy (str ankkuri "-esimerkki")}]]))

(defn- koodi-simulaattorissa [solmu _tila _lapsi-fn]
  [ui/koodi
   (merge {:data-cy "ui-simulaattori-koodi"}
     (select-keys (:asetukset solmu) [:teksti :data-cy]))])

(register! :koodi {:esikatselu koodi
                   :renderoi koodi-simulaattorissa})

(defn- puu [komponentti]
  (let [ankkuri (kehys/ankkuri komponentti)]
    [kehys/kortti komponentti
     [:p "Sisäkkäinen luettelo: lapsisolmut sisennetään vanhemman alle."]
     [ui/puu {:solmut [{:teksti ":pino"
                        :lapset [{:teksti ":tilaviesti"}
                                 {:teksti ":vaaka"
                                  :lapset [{:teksti ":merkki"}]}]}]
              :data-cy (str ankkuri "-esimerkki")}]]))

(defn- puu-simulaattorissa [solmu _tila _lapsi-fn]
  [ui/puu
   (merge {:data-cy "ui-simulaattori-puu-solmu"}
     (select-keys (:asetukset solmu) [:solmut :data-cy]))])

(register! :puu {:esikatselu puu
                 :renderoi puu-simulaattorissa})

(defn- laatikko [komponentti]
  (let [ankkuri (kehys/ankkuri komponentti)]
    [kehys/kortti komponentti
     [:p "Yleinen sisältölaatiko, jonka sävy, reuna, sisennys ja leveys ovat nimettyjä asetuksia."]
     [kehys/sanastovariaatiot komponentti
      (fn [asetukset]
        [ui/laatikko
         (merge {:data-cy (str ankkuri "-variaatio")}
           asetukset)
         [ui/tekstirooli {:data-cy (str ankkuri "-eka-lapsi")
                          :teksti "Laatikon ensimmäinen lapsi."}]
         [ui/tekstirooli {:data-cy (str ankkuri "-toka-lapsi")
                          :teksti "Laatikon toinen lapsi."
                          :elementti :rivi}]])]
     [ui/laatikko {:savy :onnistui
                   :reuna :onnistui
                   :sisennys :pieni
                   :vali :pieni
                   :leveys :sisalto
                   :data-cy (str ankkuri "-sisaltoleveys")}
      [ui/tekstirooli {:teksti "Sisällön mittainen laatikko."}]]]))

;; Sanastoon lisätyt sävyt näkyvät esimerkeissä automaattisesti
(def ^:private savyt (sanasto/jarjestetyt-arvot (:savy sanasto/sanastot)))

(defn- kortti [komponentti]
  (r/with-let [maara (r/atom 120)
               auki? (r/atom true)]
    (let [ankkuri (kehys/ankkuri komponentti)]
      [kehys/kortti komponentti
       [:p "Yhteinen korttipohja: otsake, sisältö, valinnainen toiminto, sävy ja alatunniste."]
       [kehys/sanastovariaatiot komponentti
        (fn [asetukset]
          [ui/kortti (merge {:id (str ankkuri "-variaatio")
                             :otsikko "Valittu pintasävy"}
                       asetukset)
           [:p "Valitse sävy yllä olevasta valitsimesta."]])]
       [ui/kortti {:id (str ankkuri "-kaytto")
                   :otsikko "Laskun tiedot"
                   :savy :info
                   :data-cy (str ankkuri "-kaytto")}
        [ui/kenttaryhma {:id (str ankkuri "-maara")
                         :otsikko "Määrä €"
                         :leveys :pieni}
         (fn [{:keys [id]}]
           [kentat/tee-kentta {:tyyppi :euro :elementin-id id} maara])]]
       [ui/kortti {:id (str ankkuri "-avattava")
                   :otsikko "Tavoitehinnan ylitys"
                   :avattava? true
                   :auki? @auki?
                   :vaihda-fn #(reset! auki? %)
                   :merkki {:teksti (if @auki? "Avoin" "Päätetty")
                            :savy (if @auki? :varoitus :onnistui)
                            :muoto :tunniste}
                   :merkki-sijainti :otsikon-jalkeen
                   :data-cy (str ankkuri "-avattava")}
        [:p "Kortin sisältö avataan ja suljetaan käyttöpaikan omistamalla tilalla."]
        [ui/toimintoryhma {}
         [napit/nappi "Vahvista päätös" #(identity nil)]]]
       (into [ui/pino {:data-cy (str ankkuri "-savy-esimerkit")}]
         (map (fn [savy]
                ^{:key savy}
                [ui/kortti {:id (str ankkuri "-savy-" (name savy))
                            :otsikko (str "Sävy " (name savy))
                            :savy savy
                            :data-cy (str ankkuri "-savy-" (name savy))}
                 [:p (str "Kortin sävy on " (name savy) ".")]])
           savyt))
       [ui/kortti {:id (str ankkuri "-sisakka-ulompi")
                   :otsikko "Ulkokortti"
                   :savy :info
                   :data-cy (str ankkuri "-sisakka-ulompi")}
        [ui/kortti {:id (str ankkuri "-sisakka-sisempi")
                    :otsikko "Sisäkortti ilman sävyä"
                    :data-cy (str ankkuri "-sisakka-sisempi")}
         [:p "Sisäkortti palautuu ui-savy-ei-oletukseen."]]]])))

(defn- merkki [komponentti]
  (let [ankkuri (kehys/ankkuri komponentti)]
    [kehys/kortti komponentti
     [:p "Lyhyt tila- tai päätösteksti jaetulla sävysanastolla. Merkki ei omista ulkomarginaalia."]
     [kehys/sanastovariaatiot komponentti
      (fn [asetukset]
        [ui/merkki
         (merge {:id (str ankkuri "-variaatio")
                 :teksti "Valittu merkki"}
           asetukset)])]
     (into [ui/pino {:data-cy (str ankkuri "-savy-esimerkit")}]
       (map (fn [savy]
              ^{:key savy}
              [ui/merkki {:id (str ankkuri "-" (name savy))
                          :teksti (str "Sävy " (name savy))
                          :savy savy}])
         savyt))]))

(defn- merkki-simulaattorissa [solmu _tila _lapsi-fn]
  (let [{:keys [data-cy] :as asetukset} (:asetukset solmu)]
    [ui/merkki
     (merge {:id data-cy}
       (select-keys asetukset [:teksti :savy :muoto :data-cy]))]))

(register! :merkki {:esikatselu merkki
                    :renderoi merkki-simulaattorissa})

(defn- kortti-simulaattorissa [solmu _tila lapsi-fn]
  (r/with-let [auki? (r/atom (get-in solmu [:asetukset :auki?] false))]
    (let [asetukset (:asetukset solmu)]
      (into [ui/kortti
             ;; Otsikon ja avausnapin id:t muodostuvat kortin data-cy-arvosta
             (merge {:id (:data-cy asetukset)}
               (select-keys asetukset
                 [:otsikko :otsikkotaso :kuvaus :toiminto :merkki :alatunniste :sisennys :vali :savy
                  :ylasisennys :oikeasisennys :alasisennys :vasensisennys
                  :reuna :merkki-sijainti :avattava? :data-cy :luokka])
               (when (:avattava? asetukset)
                 {:auki? @auki?
                  :vaihda-fn #(reset! auki? %)}))]
        (map-indexed (fn [indeksi lapsi]
                       ^{:key indeksi}
                       [lapsi-fn lapsi])
          (:lapset solmu))))))

(register! :kortti {:esikatselu kortti
                    :renderoi kortti-simulaattorissa})

(defn- kenttaryhma-simulaattorissa [solmu _tila lapsi-fn]
  (let [{:keys [data-cy] :as asetukset} (:asetukset solmu)
        data-cy (or data-cy
                  (if-let [polku (:simulaattori-polku solmu)]
                    (str "ui-simulaattori-kenttaryhma-" (str/join "-" polku))
                    "ui-simulaattori-kenttaryhma"))]
    [ui/kenttaryhma
     (merge {:id data-cy
             :data-cy data-cy}
       (select-keys asetukset [:otsikko :ohje :virhe :pakollinen? :disabled? :leveys :data-cy :luokka]))
     (fn [kentta-attribuutit]
       [lapsi-fn (assoc (first (:lapset solmu))
                   :kentta-attribuutit kentta-attribuutit)])]))

(register! :kenttaryhma {:esikatselu kenttaryhma
                         :renderoi kenttaryhma-simulaattorissa})

;; Näytetään esimerkkitiedoston nimi ilman linkkiä,
;; jotta esikatselusta ei voi avata oikeaa liitettä (tästä tulee myös virhettä)
(defn- esimerkkiliite []
  [ui/tekstirooli {:teksti "tarkastus.pdf (esimerkkitiedosto)"}])

(defn- liitteet-esikatselu [komponentti]
  [kehys/kortti komponentti
   [:p "Esikatselu näyttää tällä hetkellä vain tiedostonimen. Liitteiden käsittely edellyttää urakkaa ja käyttöoikeuksia."]
   [:div {:data-cy (kehys/ankkuri komponentti "-juuri")}
    [esimerkkiliite]]])

(defn- liitteet-simulaattorissa [_solmu _tila _lapsi-fn]
  [:div {:data-cy "ui-simulaattori-liitteet"}
   [esimerkkiliite]])

(defn- tietoja-simulaattorissa [solmu _tila _lapsi-fn]
  (let [asetukset (:asetukset solmu)]
    [:div {:data-cy "ui-simulaattori-tietoja"}
     (apply yleiset/tietoja
       {:kavenna? (:kavenna? asetukset)
        :jata-kaventamatta (joukko (:jata-kaventamatta asetukset))
        :otsikot-omalla-rivilla? (:otsikot-omalla-rivilla? asetukset)
        :otsikot-samalla-rivilla (joukko (:otsikot-samalla-rivilla asetukset))
        :tyhja-rivi-otsikon-jalkeen (joukko (:tyhja-rivi-otsikon-jalkeen asetukset))
        :piirra-viivat? (get asetukset :piirra-viivat? true)}
       (rivit-argumentit (:rivit asetukset)))]))

(register! :tietoja {:esikatselu tietoja
                     :renderoi tietoja-simulaattorissa})
(register! :liitteet {:esikatselu liitteet-esikatselu
                      :renderoi liitteet-simulaattorissa})

(defn- taulukkotietonakyma-esikatselu [komponentti]
  [kehys/kortti komponentti
   [:p "Sama otsikko-arvo-data taulukkona. Tyhjä arvo jätetään pois."]
   [:div {:data-cy (kehys/ankkuri komponentti "-juuri")}
    [yleiset/taulukkotietonakyma {}
     "Nimi" "Esimerkki Oy"
     "Tyhjä kenttä" nil
     "Tila" [:span {:data-cy (kehys/ankkuri komponentti "-arvo")} "Hyväksytty"]]]])

(defn- taulukkotietonakyma-simulaattorissa [solmu _tila _lapsi-fn]
  [:div {:data-cy "ui-simulaattori-taulukkotietonakyma"}
   (apply yleiset/taulukkotietonakyma {}
     (rivit-argumentit (get-in solmu [:asetukset :rivit])))])

(register! :taulukkotietonakyma {:esikatselu taulukkotietonakyma-esikatselu
                                 :renderoi taulukkotietonakyma-simulaattorissa})

(defn- kaksi-palstaa-otsikkoja-ja-arvoja [komponentti]
  [kehys/kortti komponentti
   [:p "Vanha grid-pohjainen otsikko-arvo-näkymä. Tyhjä arvo jätetään pois."]
   [:div {:data-cy (kehys/ankkuri komponentti "-juuri")}
    [yleiset/kaksi-palstaa-otsikkoja-ja-arvoja {}
     "Nimi" "Esimerkki Oy"
     "Tyhjä kenttä" nil
     "Tila" [:span {:data-cy (kehys/ankkuri komponentti "-arvo")} "Hyväksytty"]]]])

(defn- kaksi-palstaa-simulaattorissa [solmu _tila _lapsi-fn]
  [:div {:data-cy "ui-simulaattori-kaksi-palstaa-otsikkoja-ja-arvoja"}
   (apply yleiset/kaksi-palstaa-otsikkoja-ja-arvoja {}
     (rivit-argumentit (get-in solmu [:asetukset :rivit])))])

(register! :kaksi-palstaa-otsikkoja-ja-arvoja {:esikatselu kaksi-palstaa-otsikkoja-ja-arvoja
                                               :renderoi kaksi-palstaa-simulaattorissa})

(defn- suodatin-simulaattorissa [solmu _tila lapsi-fn]
  (r/with-let [tunniste (or (get-in solmu [:asetukset :data-cy])
                          (str (gensym "ui-simulaattori-suodatin-")))
               haku (r/atom "")]
    [ui/suodatin
     (merge {:data-cy "ui-simulaattori-suodatin"}
       (select-keys (:asetukset solmu) [:otsikko :leveys :data-cy])
       {:id tunniste})
     (fn [kentta-attribuutit]
       (if-let [lapsi (first (:lapset solmu))]
         [lapsi-fn (assoc lapsi :kentta-attribuutit kentta-attribuutit)]
         [kentat/tee-kentta {:tyyppi :string :elementin-id (:id kentta-attribuutit)} haku]))]))

(register! :suodatin {:esikatselu suodatin
                      :renderoi suodatin-simulaattorissa})

(defn- lomake-simulaattorissa [solmu tila lapsi-fn]
  (let [{:keys [data-cy] :as asetukset} (:asetukset solmu)
        data-cy (or data-cy
                  (if-let [polku (:simulaattori-polku solmu)]
                    (str "ui-simulaattori-lomake-" (str/join "-" polku))
                    "ui-simulaattori-lomake"))]
    (into [ui/lomake
           (merge {:id data-cy
                   :data-cy data-cy
                   ;; Näytä Enterillä sama onnistumisviesti kuin Tallenna-napista
                   :submit-fn #(reset! (:tila tila) :onnistui)}
             (select-keys asetukset [:otsikko :vali :data-cy :luokka]))]
      (map-indexed (fn [indeksi lapsi]
                     ^{:key indeksi}
                     [lapsi-fn lapsi])
        (:lapset solmu)))))

(register! :lomake {:esikatselu lomake
                    :renderoi lomake-simulaattorissa})
(register! :rivi {:esikatselu rivi})

(defn- simulaattorin-atomi [solmu oletus]
  (if-let [tila-avain (get-in solmu [:asetukset :tila-avain])]
    (r/cursor (get-in solmu [:simulaattori-tila :arvot]) [tila-avain])
    (r/atom oletus)))

(defn- tekstikentta-simulaattorissa-sisalto [solmu]
  (r/with-let [arvo (simulaattorin-atomi solmu "")]
    [:div {:data-cy "ui-simulaattori-tekstikentta"}
     [kentat/tee-kentta
      (kentan-asetukset
        (merge {:tyyppi :string :vayla-tyyli? true}
          (select-keys (:asetukset solmu) [:placeholder :disabled?]))
        (:kentta-attribuutit solmu))
      arvo]]))

(defn- numerokentta-simulaattorissa-sisalto [solmu]
  (r/with-let [arvo (r/atom nil)]
    (let [asetukset (:asetukset solmu)]
      [:div {:data-cy "ui-simulaattori-numerokentta"}
       [kentat/tee-kentta
        (kentan-asetukset
          {:tyyppi :numero
           :vayla-tyyli? true
           :desimaalien-maara (numero-tai (:desimaalien-maara asetukset) 2)
           :kokonaisosan-maara (numero-tai (:kokonaisosan-maara asetukset) 6)
           :kokonaisluku? (:kokonaisluku? asetukset)
           :vaadi-ei-negatiivinen? (get asetukset :vaadi-ei-negatiivinen? true)}
          (:kentta-attribuutit solmu))
        arvo]])))

(defn- paivamakentta-simulaattorissa-sisalto [solmu]
  (r/with-let [arvo (r/atom nil)]
    [:div {:data-cy "ui-simulaattori-paivamakentta"}
     [kentat/tee-kentta
      (kentan-asetukset
        (merge {:tyyppi :pvm :vayla-tyyli? true}
          (select-keys (:asetukset solmu) [:placeholder :disabled?]))
        (:kentta-attribuutit solmu))
      arvo]]))

(defn- tekstialue-simulaattorissa-sisalto [solmu]
  (r/with-let [arvo (r/atom "")]
    [:div {:data-cy "ui-simulaattori-tekstialue"}
     [kentat/tee-kentta
      (kentan-asetukset
        (merge {:tyyppi :text :vayla-tyyli? true :koko [80 4]}
          (select-keys (:asetukset solmu) [:placeholder :disabled?]))
        (:kentta-attribuutit solmu))
      arvo]]))

(defn- sahkopostikentta-simulaattorissa-sisalto [solmu]
  (r/with-let [arvo (r/atom "")]
    [:div {:data-cy "ui-simulaattori-sahkopostikentta"}
     [kentat/tee-kentta
      (kentan-asetukset
        (merge {:tyyppi :email}
          (select-keys (:asetukset solmu) [:placeholder :disabled?]))
        (:kentta-attribuutit solmu))
      arvo]]))

(defn- puhelinkentta-simulaattorissa-sisalto [solmu]
  (r/with-let [arvo (r/atom "")]
    [:div {:data-cy "ui-simulaattori-puhelinkentta"}
     [kentat/tee-kentta
      (kentan-asetukset
        (merge {:tyyppi :puhelin :vayla-tyyli? true}
          (select-keys (:asetukset solmu) [:placeholder :pituus :vayla-tyyli? :disabled?]))
        (:kentta-attribuutit solmu))
      arvo]]))

(defn- valintaruutu-simulaattorissa-sisalto [solmu]
  (r/with-let [valittu? (simulaattorin-atomi solmu false)]
    [:div {:data-cy (or (get-in solmu [:asetukset :data-cy]) "ui-simulaattori-valintaruutu")}
     [kentat/tee-kentta
      (merge {:tyyppi :checkbox
              :input-id (get-in solmu [:kentta-attribuutit :id])}
        (select-keys (:asetukset solmu) [:teksti :disabled? :iso-clickalue?]))
      valittu?]]))

(defn- raksiboksi-simulaattorissa-sisalto [solmu]
  (r/with-let [valittu? (r/atom false)]
    [:div {:data-cy "ui-simulaattori-raksiboksi"}
     [kentat/raksiboksi
      (merge (select-keys (:asetukset solmu) [:teksti :tiivis? :disabled?])
        ;; Toiminto saa tapahtuman, ei uutta arvoa, joten arvo käännetään.
        {:toiminto (fn [_tapahtuma] (swap! valittu? not))})
      valittu?]]))

(defn- radiokentta-simulaattorissa-sisalto [solmu]
  (r/with-let [valittu (r/atom nil)]
    (let [{:keys [valinnat disabled?]} (:asetukset solmu)]
      [:div {:data-cy "ui-simulaattori-radiokentta"}
       [kentat/tee-kentta
        {:tyyppi :radio
         :valinnat (vektori valinnat)
         :valinta-nayta vaihtoehdon-teksti
         :disabled? disabled?}
        valittu]])))

(defn- checkbox-ryhma-simulaattorissa-sisalto [solmu]
  (r/with-let [valitut (r/atom #{})]
    (let [{:keys [vaihtoehdot palstoja disabloi]} (:asetukset solmu)]
      [:div {:data-cy "ui-simulaattori-checkbox-ryhma"}
       [kentat/tee-kentta
        {:tyyppi :checkbox-group
         :vaihtoehdot (mapv vaihtoehto-arvo (vektori vaihtoehdot))
         :vaihtoehto-nayta vaihtoehdon-teksti
         :palstoja (positiivinen-numero palstoja)
         ;; Komponentti kutsuu disabloi-funktiota jokaiselle vaihtoehdolle, siksi boolean muutetaan funktioksi.
         :disabloi (when disabloi (constantly true))}
        valitut]])))

(defn- radio-group-simulaattorissa-sisalto [solmu]
  (r/with-let [valittu (r/atom nil)]
    (let [{:keys [vaihtoehdot oletusarvo nayta-rivina? vayla-tyyli? disabloitu?]} (:asetukset solmu)]
      [:div {:data-cy "ui-simulaattori-radio-group"}
       [kentat/tee-kentta
        {:tyyppi :radio-group
         :vaihtoehdot (vektori vaihtoehdot)
         :vaihtoehto-nayta vaihtoehdon-teksti
         :oletusarvo oletusarvo
         :nayta-rivina? nayta-rivina?
         :vayla-tyyli? vayla-tyyli?
         :disabloitu? disabloitu?}
        valittu]])))

(defn- valinta-simulaattorissa-sisalto [solmu]
  (r/with-let [valittu (r/atom nil)]
    (let [{:keys [valinnat disabled? data-cy]} (:asetukset solmu)]
      [kentat/tee-kentta
       (kentan-asetukset
         {:tyyppi :valinta
          :valinnat (vektori valinnat)
          :valinta-nayta vaihtoehdon-teksti
          :disabled? disabled?
          :data-cy (or data-cy "ui-simulaattori-valinta")}
         (:kentta-attribuutit solmu))
       valittu])))

(register! :tekstikentta {:esikatselu tekstikentta
                          :renderoi (sisalto-renderoijana tekstikentta-simulaattorissa-sisalto)})
(register! :numerokentta {:esikatselu numerokentta
                          :renderoi (sisalto-renderoijana numerokentta-simulaattorissa-sisalto)})
(register! :paivamakentta {:esikatselu paivamakentta
                           :renderoi (sisalto-renderoijana paivamakentta-simulaattorissa-sisalto)})
(register! :tekstialue {:esikatselu tekstialue
                        :renderoi (sisalto-renderoijana tekstialue-simulaattorissa-sisalto)})
(register! :sahkopostikentta {:esikatselu sahkopostikentta
                              :renderoi (sisalto-renderoijana sahkopostikentta-simulaattorissa-sisalto)})
(register! :puhelinkentta {:esikatselu puhelinkentta
                           :renderoi (sisalto-renderoijana puhelinkentta-simulaattorissa-sisalto)})
(register! :valintaruutu {:esikatselu valintaruutu
                          :renderoi (sisalto-renderoijana valintaruutu-simulaattorissa-sisalto)})
(register! :checkbox {:esikatselu valintaruutu
                      :renderoi (sisalto-renderoijana valintaruutu-simulaattorissa-sisalto)})
(register! :raksiboksi {:esikatselu raksiboksi
                        :renderoi (sisalto-renderoijana raksiboksi-simulaattorissa-sisalto)})
(register! :radiokentta {:esikatselu radiokentta
                         :renderoi (sisalto-renderoijana radiokentta-simulaattorissa-sisalto)})
(register! :checkbox-ryhma {:esikatselu checkbox-ryhma
                            :renderoi (sisalto-renderoijana checkbox-ryhma-simulaattorissa-sisalto)})
(register! :radio-group {:esikatselu radio-group-kentta
                         :renderoi (sisalto-renderoijana radio-group-simulaattorissa-sisalto)})
(register! :valinta {:esikatselu valinta-kentta
                     :renderoi (sisalto-renderoijana valinta-simulaattorissa-sisalto)})
(register! :dropdown {:esikatselu dropdown-valikko})

(defn- asettelu-asetukset [solmu]
  ;; Layout-esikatselu käyttää rekisterissä sallittuja tyylejä; vanha :luokka säilyy.
  (dissoc (:asetukset solmu) :classes))

(defn- asettelu-simulaattorissa [id asettelu-fn]
  (fn [solmu _tila lapsi-fn]
    (into [asettelu-fn
           (merge {:data-cy (str "ui-simulaattori-" (name id))}
             (asettelu-asetukset solmu))]
      (map-indexed (fn [indeksi lapsi]
                     ^{:key indeksi}
                     [lapsi-fn lapsi])
        (:lapset solmu)))))

(defn- tilaviesti-simulaattorissa [solmu _tila _lapsi-fn]
  [ui/tilaviesti
   (merge {:data-cy "ui-simulaattori-tilaviesti"}
     (asettelu-asetukset solmu))])

(defn- osio-simulaattorissa [solmu _tila lapsi-fn]
  (let [data-cy (get-in solmu [:asetukset :data-cy])]
    (into [ui/osio
           (merge {:id data-cy
                   :data-cy data-cy}
             (asettelu-asetukset solmu))]
      (map-indexed (fn [indeksi lapsi]
                     ^{:key indeksi}
                     [lapsi-fn lapsi])
        (:lapset solmu)))))

(register! :pino {:esikatselu pino
                  :renderoi (asettelu-simulaattorissa :pino ui/pino)})
(register! :vaaka {:esikatselu vaaka
                   :renderoi (asettelu-simulaattorissa :vaaka ui/vaaka)})
(register! :sailio {:esikatselu sailio
                    :renderoi (asettelu-simulaattorissa :sailio ui/sailio)})
(register! :osio {:esikatselu osio
                  :renderoi osio-simulaattorissa})
(register! :ruudukko {:esikatselu ruudukko
                      :renderoi (asettelu-simulaattorissa :ruudukko ui/ruudukko)})
(register! :laatikko {:esikatselu laatikko
                      :renderoi (asettelu-simulaattorissa :laatikko ui/laatikko)})
(register! :suodatinrivi {:esikatselu suodatinrivi
                          :renderoi (asettelu-simulaattorissa :suodatinrivi ui/suodatinrivi)})
(register! :toimintoryhma {:esikatselu toimintoryhma
                           :renderoi (asettelu-simulaattorissa :toimintoryhma ui/toimintoryhma)})
(register! :tilaviesti {:esikatselu tilaviesti
                        :renderoi tilaviesti-simulaattorissa})
