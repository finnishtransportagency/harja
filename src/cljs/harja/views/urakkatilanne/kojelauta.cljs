(ns harja.views.urakkatilanne.kojelauta
  (:require [reagent.core :as r]
            [tuck.core :refer [tuck]]
            [harja.fmt :as fmt]
            [harja.pvm :as pvm]
            [harja.ui.komponentti :as komp]
            [harja.ui.kentat :as kentat]
            [harja.ui.napit :as napit]
            [harja.ui.ikonit :as ikonit]
            [harja.ui.yleiset :as yleiset]
            [harja.ui.valinnat :as valinnat]
            [harja.tiedot.navigaatio :as nav]
            [harja.tiedot.hallintayksikot :as hal]
            [harja.tiedot.palaute :as palaute-tiedot]
            [harja.tiedot.urakkatilanne.kojelauta :as tiedot]
            [harja.views.kartta :as kartta]
            [harja.views.urakkatilanne.taulukko-hoito :refer [taulukko-hoitourakat]]
            [harja.views.urakkatilanne.taulukko-yllapito :refer [taulukko-paallystysurakat]]))

(def
  ^{:doc "Näytetään uuden ominaisuuden vihjetekstiä jonkin aikaa, että käyttäjät oppivat mistä asiassa on kyse."}
  vihjeteksti-uudesta-ominaisuudesta
  [:p "Tämä on uusi osio, jonka tarkoituksena on parantaa tiedon läpinäkyvyyttä Harjan sisällä.
       Tässä vaiheessa osio näkyy vain pääkäyttäjille sekä Elinvoimakeskusten pääkäyttäjille ja urakanvalvojille.
       Myöhemmin laajennamme mahdollisesti tiedon näkyvyyttä myös urakoitsijoille heidän omien urakoidensa osalta. 
       Jos löydät tiedoista virheitä tai sinulla on muita toiveita tämän osion kehittämiseksi, voit "
   [:a.klikattava.alleviivaa {:href (palaute-tiedot/mailto-kehitystiimi)} "laittaa meille viestiä osoitteeseen harjapalaute@solita.fi"]])


(defn- mahdolliset-hoitokauden-alkuvuodet [pvm-nyt]
  (let [hoitokausia-taaksepain 4
        hoitokausia-eteenpain 6]
    (range (- (pvm/vuosi pvm-nyt) hoitokausia-taaksepain)
      (+ hoitokausia-eteenpain (pvm/vuosi pvm-nyt)))))


(defn suodattimet [e! {:keys [valinnat urakkahaku haku-kaynnissa?]}]
  (let [valittu-evk-id @nav/valittu-hallintayksikko-id
        evkt (mapv (fn [evk]
                     (assoc evk :nimi (hal/evknumero-ja-nimi evk)))
               (sort-by :evknumero @hal/vaylamuodon-hallintayksikot))
        valitut-evkt (if-let [url-evk (some #(when (= valittu-evk-id (:id %)) %) evkt)]
                       [url-evk]
                       (or (:evkt valinnat) []))
        valittujen-evk-idt (into #{} (map :id valitut-evkt))
        valittavat-evkt (into [{:id nil :nimi "Kaikki" :valittu? (empty? valitut-evkt)}]
                          (map #(assoc % :valittu? (contains? valittujen-evk-idt (:id %))) evkt))]
    [:div.kojelauta-suodattimet
     [yleiset/pudotusvalikko
      "Urakkatyyppi"
      {:valitse-fn #(do
                      (e! (tiedot/->AsetaSuodatin :urakkatyyppi %)))
       :valinta (:urakkatyyppi valinnat)
       :format-fn :nimi
       :vayla-tyyli? true
       :disabled haku-kaynnissa?}
      (filter (fn [ut]
                (#{:hoito :paallystys} (:arvo ut)))
        nav/+urakkatyypit+)]
     [:div.label-ja-alasveto
      [:label.alasvedon-otsikko "Elinvoimakeskus"]
      [valinnat/checkbox-pudotusvalikko
       valittavat-evkt
       (fn [evk valittu?]
         (let [valitut-evkt-uudet (cond
                                    (nil? (:id evk)) (if valittu? [] valitut-evkt)
                                    valittu? (conj (filterv #(not= (:id evk) (:id %)) valitut-evkt)
                                               (select-keys evk [:id :nimi :evknumero]))
                                    :else (filterv #(not= (:id evk) (:id %)) valitut-evkt))]
           (when-not (= valitut-evkt valitut-evkt-uudet)
             (e! (tiedot/->AsetaSuodatin :evkt valitut-evkt-uudet))
             (reset! nav/valittu-hallintayksikko-id
               (when (= 1 (count valitut-evkt-uudet))
                 (:id (first valitut-evkt-uudet))))
             (nav/paivita-url))))
       [" Elinvoimakeskus valittu" " Elinvoimakeskusta valittu"]
       {:vayla-tyyli? true :disabled haku-kaynnissa?}]]
     [yleiset/pudotusvalikko
      (if (= :paallystys (get-in valinnat [:urakkatyyppi :arvo]))
        "Vuosi"
        "Hoitokauden alkuvuosi")
      {:valitse-fn #(do
                      (e! (tiedot/->AsetaSuodatin :urakkavuosi %)))
       :valinta (:urakkavuosi valinnat)
       :vayla-tyyli? true
       :disabled haku-kaynnissa?}
      (mahdolliset-hoitokauden-alkuvuodet (pvm/nyt))]

     [:div.label-ja-alasveto
      [:label.alasvedon-otsikko {:for "urakkahaku"} "Hae urakkaa"]
      [kentat/tee-kentta
       {:elementin-id "urakkahaku" :tyyppi :haku
        :nayta :nimi
        :hae-kun-yli-n-merkkia 0
        :lahde urakkahaku
        :monivalinta? true
        :tarkkaile-ulkopuolisia-muutoksia? true
        :hakuikoni? true
        :placeholder "Käytä suurennuslasia tai anna nimi"
        :monivalinta-teksti #(case (count %)
                               0 ""
                               1 (:nimi (first %))
                               (str (count %) " urakkaa valittu"))
        :disabled? haku-kaynnissa?}
       (r/wrap (:urakat valinnat) #(e! (tiedot/->AsetaSuodatin :urakat %)))]]
     [:div.kojelauta-hae-nappi
      [napit/yleinen-ensisijainen "Hae"
       #(e! (tiedot/->HaeUrakat))
       {:disabled haku-kaynnissa?}]]]))


(defn listaus
  "Listauskomponentti, joka toimii pohjana eri urakkatyypeille, 
  ja hoitaa urakkatyypeille yhteisen suodattamisen elinvoimakeskuksen, vuoden sekä valitun urakan perusteella."
  [e! {:keys [valinnat urakat haku-kaynnissa?] :as app}]
  (let [valitut-urakat (:urakat valinnat)
        valittu-evk (get-in valinnat [:evk :id])
        valittu-hk-alkuvuosi (:urakkavuosi valinnat)
        ;; evk-suodatus
        urakat (if (nil? valittu-evk)
                 urakat
                 (filter #(= valittu-evk (:evk_id %)) urakat))
        ;; hoitokausisuodatus valittu-hk-alkuvuosi
        urakat (if (nil? valittu-hk-alkuvuosi)
                 urakat
                 (filter #(= valittu-hk-alkuvuosi (:hoitokauden_alkuvuosi %)) urakat))
        ;; urakkasuodatus
        urakat (if (empty? valitut-urakat)
                 urakat
                 (filter #((into #{} (map :id valitut-urakat)) (:id %)) urakat))]
    [:div
     (if (= :paallystys (get-in app [:valinnat :urakkatyyppi :arvo]))
       [taulukko-paallystysurakat e! {:urakat urakat
                                      :haku-kaynnissa? haku-kaynnissa?}]
       [taulukko-hoitourakat e! {:urakat urakat
                                 :haku-kaynnissa? haku-kaynnissa?}])]))

(defn tieturvallisuuspeiton-vienti
  [e! {:keys [valinnat tieturvallisuus-erittely-haku?]}]
  (when (= :hoito (get-in valinnat [:urakkatyyppi :arvo]))
    [:div.kojelauta-erittely
     [napit/yleinen-toissijainen
      "Lataa tieturvallisuustarkastusten erittely (CSV)"
      #(e! (tiedot/->LataaTieturvallisuusErittely nil))
      {:disabled tieturvallisuus-erittely-haku?
       :tallennus-kaynnissa? tieturvallisuus-erittely-haku?
       :vayla-tyyli? true
       :ikoni (ikonit/livicon-download)
       :data-cy "lataa-tieturvallisuuspeitto-csv"}]
     [:span.kojelauta-erittely-ohje
      "Sisältää suodattimien mukaisten urakoiden peitot jaksoittain."]]))

(defn- peittokartta-jakso-teksti [{:keys [jakso-alku jakso-loppu]}]
  (str (pvm/pvm-opt jakso-alku) "–" (pvm/pvm-opt jakso-loppu)))

(defn- peittokartta-vertailurivi [otsikko tallennettu uudelleen-laskettu]
  [:tr
   [:th {:scope "row"} otsikko]
   [:td tallennettu]
   [:td uudelleen-laskettu]])

(defn- peittokartta-yhteenvetokentta [otsikko arvo]
  [:div
   [:dt otsikko]
   [:dd arvo]])

(defn- vain-toleranssipeitto-arvo
  "Pituus tulee rajapinnan tasolta; prosentti on toleranssi- ja tarkan peiton erotus."
  [vastaus]
  (let [laskenta (:uudelleen-laskettu vastaus)
        pituus (some #(when (= :vain-toleranssipeitto (:tunniste %)) (:pituus %))
                 (:tasot vastaus))
        prosentti (when (and (some? (:toleroitu-prosentti laskenta))
                          (some? (:tarkka-prosentti laskenta)))
                    (- (:toleroitu-prosentti laskenta) (:tarkka-prosentti laskenta)))]
    (str (fmt/prosentti-opt prosentti 1) " (" (fmt/pituus-opt pituus) ")")))

(defn- peittokartta-peiton-tilanne [vastaus]
  (let [laskenta (:uudelleen-laskettu vastaus)
        peitto-arvo (fn [pituus-avain prosentti-avain]
                      (str (fmt/prosentti-opt (get laskenta prosentti-avain) 1)
                        " (" (fmt/pituus-opt (get laskenta pituus-avain)) ")"))]
    [:section.kojelauta-peittokartta-tilanne
     [:h3 "Peiton tilanne"]
     [:dl.kojelauta-peittokartta-yhteenveto
      (peittokartta-yhteenvetokentta
        "Tarkka peitto"
        (peitto-arvo :tarkka-pituus :tarkka-prosentti))
      (peittokartta-yhteenvetokentta
        "Toleranssipeitto"
        (peitto-arvo :toleroitu-pituus :toleroitu-prosentti))
      [:div {:data-cy "peittokartta-vain-toleranssipeitto"}
       [:dt "Vain toleranssipeitto"]
       [:dd (vain-toleranssipeitto-arvo vastaus)]
       [:dd.kojelauta-peittokartta-selite
        "Peitetty toleranssilla, ei 1 m:n sisällä. Ei ole kattamaton verkko."]]
      (peittokartta-yhteenvetokentta
        "Vaadittu verkko"
        (fmt/pituus-opt (:vaadittu-pituus laskenta)))
      (peittokartta-yhteenvetokentta
        "Tarkastuksia"
        (str (:tarkastuksia laskenta)
          " (API " (:api-tarkastuksia laskenta)
          ", UI " (:ui-tarkastuksia laskenta) ")"))
      (peittokartta-yhteenvetokentta
        "Tarkastuksia ilman alkuperäistä reittiä"
        (str (:puutteellisia-tarkastuksia laskenta) " / " (:tarkastuksia laskenta)
          " (API " (:api-tarkastuksia laskenta) ")"))]]))

(defn- laskennan-tila-teksti [tila]
  (if (= "puutteellinen" tila) "Likimääräinen" tila))

(defn- peittokartta-vertailu [e! {:keys [vastaus vertailu-auki?]}]
  (let [{:keys [tallennettu uudelleen-laskettu]} vastaus
        peitto-arvo (fn [kooste pituus-avain prosentti-avain]
                      (str (fmt/prosentti-opt (get kooste prosentti-avain) 1)
                        " (" (fmt/pituus-opt (get kooste pituus-avain)) ")"))]
    [:details.kojelauta-peittokartta-vertailu
     {:open (boolean vertailu-auki?)
      :data-cy "peittokartan-muutosvertailu"
      :on-toggle #(e!
                    (tiedot/->AsetaTieturvallisuusPeittokartanVertailunAvoimuus
                     (boolean (.-open (.-target %)))))}
     [:summary "Mitä on muuttunut?"]
     [:p "Urakoiden tilanteessa oleva tulos on viimeisin tallennettu tulos. "
      "Kartalla nyt näkyvä tulos on laskettu ajantasaisista tarkastuksista ja tieverkosta."]
     [:table.kojelauta-peittokartta-taulukko
      {:aria-label "Urakoiden tilanteen ja peittokartan nykyisen tuloksen vertailu"}
      [:thead
       [:tr
        [:th {:scope "col"} "Arvo"]
        [:th {:scope "col"} "Urakoiden tilanteessa"]
        [:th {:scope "col"} "Kartalla nyt"]]]
      [:tbody
       (peittokartta-vertailurivi
         "Vaadittu verkko"
         (fmt/pituus-opt (:vaadittu-pituus tallennettu))
         (fmt/pituus-opt (:vaadittu-pituus uudelleen-laskettu)))
       (peittokartta-vertailurivi
         "Tarkka peitto"
         (peitto-arvo tallennettu :tarkka-pituus :tarkka-prosentti)
         (peitto-arvo uudelleen-laskettu :tarkka-pituus :tarkka-prosentti))
       (peittokartta-vertailurivi
         "Toleranssipeitto"
         (peitto-arvo tallennettu :toleroitu-pituus :toleroitu-prosentti)
         (peitto-arvo uudelleen-laskettu :toleroitu-pituus :toleroitu-prosentti))
       (peittokartta-vertailurivi
         "Tarkastuksia"
         (str (:tarkastuksia tallennettu))
         (str (:tarkastuksia uudelleen-laskettu)))
       (peittokartta-vertailurivi
         "Ilman alkuperäistä reittiä"
         (str (:puutteellisia-tarkastuksia tallennettu))
         (str (:puutteellisia-tarkastuksia uudelleen-laskettu)))
       (peittokartta-vertailurivi
         "Laskennan tila"
         (laskennan-tila-teksti (:laskennan-tila tallennettu))
         (laskennan-tila-teksti (:laskennan-tila uudelleen-laskettu)))]]]))

(defn- taso-ilman-osuuksia?
  "Tason pituus on 0 m, joten geometriaa ei ole, koska piirrettävää ei ole. Tämä ei ole virhe."
  [{:keys [geometria pituus]}]
  (and (nil? geometria) (some? pituus) (zero? pituus)))

(defn- taso-puutteellinen?
  "Geometria puuttuu, vaikka taso ei ole tyhjä tai pituus on tuntematon."
  [{:keys [geometria] :as taso}]
  (and (nil? geometria) (not (taso-ilman-osuuksia? taso))))

(defn- peittokarttatasot [e! {:keys [vastaus nakyvat-tasot]}]
  [:div.kojelauta-peittokartta-tasot
   [:h3 "Karttatasot"]
   [:p "Väriä täydentävät tason nimi, viivan paksuus ja katkoviiva. Tooltip sisältää tason pituuden ja lähteen."]
   [:div.kojelauta-peittokartta-tasovalinnat
    (doall
      (for [{:keys [tunniste geometria pituus lahde] :as taso} (:tasot vastaus)]
        (let [{:keys [otsikko vari leveys katkoviiva]}
              (get tiedot/+peittokarttatasot+ tunniste)]
          ^{:key (name tunniste)}
          [:label.kojelauta-peittokartta-tasovalinta
           {:data-cy (str "peittokarttataso-" (name tunniste))}
           [:input
            {:type "checkbox"
             :checked (contains? nakyvat-tasot tunniste)
             :disabled (nil? geometria)
             :on-change #(e!
                           (tiedot/->VaihdaTieturvallisuusPeittokartanTaso
                            tunniste))}]
           [:span.kojelauta-peittokartta-viiva
            {:style {:border-color vari
                     :border-width (str (min leveys 5) "px")
                     :border-style (if katkoviiva "dashed" "solid")}}]
           [:span
            [:strong otsikko]
            [:span.kojelauta-peittokartta-tason-tiedot
             (str " " (fmt/pituus-opt pituus) " · " lahde
               (cond
                 (taso-ilman-osuuksia? taso) " · Ei osuuksia jaksolla"
                 (taso-puutteellinen? taso) " · Geometria puuttuu"))]]])))]])

(defn- peittokartta-vastaus [e! peittokartta]
  (let [{:keys [vastaus muutosilmoitus-nakyvilla?]} peittokartta
        puutteellinen? (some taso-puutteellinen? (:tasot vastaus))]
    [:<>
     [:div.kojelauta-peittokartta-otsikko
      [:div
       [:h2 "Peittojakson kartta"]
       [:p
        (get-in vastaus [:urakka :urakka-nimi])
        " · "
        (peittokartta-jakso-teksti (:jakso vastaus))]]
      [napit/yleinen-toissijainen
       "Sulje"
       #(e! (tiedot/->SuljeTieturvallisuusPeittokartta))
       {:data-attributes {:data-cy "sulje-tieturvallisuuspeiton-peittokartta"}}]]
     (when muutosilmoitus-nakyvilla?
       [:div.kojelauta-peittokartta-varoitus
        {:role "status"}
        [:strong "Peiton tiedoissa on uusia muutoksia. "]
        "Kartta näyttää ajantasaisen tilanteen. "
        "Urakoiden tilanteen mittari päivittyy seuraavassa yöajossa."])
     (when puutteellinen?
       [:div.kojelauta-peittokartta-varoitus
        {:role "status"}
        "Kaikkia karttatasoja ei voida piirtää. Taso, jonka geometria puuttuu, on poistettu kartalta ja merkitty luettelossa ”Geometria puuttuu”. "
        "Puuttuva geometria ei tarkoita, että tason pituus olisi nolla."])
     (when (pos? (or (get-in vastaus [:uudelleen-laskettu :puutteellisia-tarkastuksia]) 0))
       [:div.kojelauta-peittokartta-varoitus
        {:role "status"
         :data-cy "peittokartta-ilman-alkuperaista-reittia"}
        "Joidenkin tarkastusten alkuperäistä reittiä ei ole tallennettu. "
        "Peitto on laskettu verkolle leikatusta reitistä, joten tulos voi poiketa todellisesta."])
     [peittokartta-peiton-tilanne vastaus]
     [:div.kojelauta-peittokartta-lisatiedot
      [peittokarttatasot e! peittokartta]
      [peittokartta-vertailu e! peittokartta]]
     [:p.kojelauta-peittokartta-selitys
      "Kartta käyttää nykyistä lähdeaineistoa eikä palauta alkuperäistä geometriahistoriaa."]
     [kartta/kartan-paikka]]))

(defn- tieturvallisuus-peittokartta [e! {:keys [tieturvallisuus-peittokartta]}]
  (let [{:keys [tila jaksot valittu-jakso virhe] :as peittokartta}
        tieturvallisuus-peittokartta]
    (when-not (= :suljettu tila)
      [:section.kojelauta-peittokartta
       {:data-cy "tieturvallisuuspeiton-peittokartta"
        :aria-live "polite"}
       (if (#{:valmis :ei-geometriaa} tila)
         [peittokartta-vastaus e! peittokartta]
         [:<>
          [:div.kojelauta-peittokartta-otsikko
           [:div
            [:h2 "Peittojakson kartta"]
            [:p (:urakka-nimi peittokartta)]]
           [napit/yleinen-toissijainen
            "Sulje"
            #(e! (tiedot/->SuljeTieturvallisuusPeittokartta))
            {:data-attributes {:data-cy "sulje-tieturvallisuuspeiton-peittokartta"}}]]
          (case tila
            :jaksot-ladataan [yleiset/ajax-loader "Haetaan jaksoja"]
            :jakso-valittava
            [:div.kojelauta-peittokartta-jaksovalinta
             [:div {:data-cy "tieturvallisuuspeiton-peittokartta-jakso"}
              [yleiset/pudotusvalikko
               "14 vuorokauden jakso"
               {:valitse-fn #(e!
                               (tiedot/->ValitseTieturvallisuusPeittokartanJakso %))
                :valinta valittu-jakso
                :format-fn peittokartta-jakso-teksti
                :vayla-tyyli? true}
               jaksot]]
             [napit/yleinen-ensisijainen
              "Näytä kartalla"
              #(e! (tiedot/->HaeTieturvallisuusPeittokartanTiedot))
              {:disabled (nil? valittu-jakso)
               :data-attributes {:data-cy "nayta-tieturvallisuuspeiton-peittokartta"}}]]
            :ladataan [yleiset/ajax-loader "Lasketaan peiton karttatietoja"]
            :tyhja
            [:div.kojelauta-peittokartta-tyhja
             "Valitulla urakalla ei ole laskettuja 14 vuorokauden jaksoja."]
            :virhe
            [:div.kojelauta-peittokartta-virhe
             {:role "alert"}
             (str "Peittokartan tietojen haku epäonnistui. "
               (when virhe "Yritä uudelleen tai tarkista käyttöoikeus ja lähtötiedot."))]
            nil)])])))

(defn- kojelauta-sisalto [e! app]
  [:div.kojelauta-hallinta
   [:h1 "Urakoiden tilanne"]
   (when (pvm/ennen? (pvm/nyt) (pvm/->pvm "7.12.2024"))
     [yleiset/vihje vihjeteksti-uudesta-ominaisuudesta])
   [suodattimet e! app]
   [tieturvallisuuspeiton-vienti e! app]
   [tieturvallisuus-peittokartta e! app]
   [listaus e! app]])

(def kojelauta-komponentti
  (komp/luo
    (komp/ulos tiedot/siivoa-peittokartta!)
    (fn [e! app]
      (kojelauta-sisalto e! app))))

(defn kojelauta* [e! app]
  [kojelauta-komponentti e! app])

(defn kojelauta []
  [tuck tiedot/tila kojelauta*])
