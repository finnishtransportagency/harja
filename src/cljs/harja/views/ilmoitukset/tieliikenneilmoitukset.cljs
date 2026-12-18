(ns harja.views.ilmoitukset.tieliikenneilmoitukset
  "Tieliikenneilmoituksien pääsivu."
  (:require [harja.tiedot.ilmoitukset.tieliikenneilmoitukset :as tiedot]
            [harja.tiedot.ilmoitukset.tietyoilmoitukset :as tietyoilmoitukset-tiedot]
            [harja.domain.tieliikenneilmoitukset :refer
             [kuittausvaatimukset-str ilmoitustyypin-lyhenne-ja-nimi
              +ilmoitusten-selitteet+ kuittaustyypin-selite kuittaustyypin-lyhenne
              tilan-selite vaikutuksen-selite] :as domain]
            [harja.domain.palautevayla-domain :as palautevayla]
            [harja.tuck-remoting.ilmoitukset-ohjain :as ilmoitukset-ws]
            [harja.ui.bootstrap :as bs]
            [harja.ui.komponentti :as komp]
            [harja.ui.grid :refer [grid]]
            [harja.ui.yleiset :refer [ajax-loader] :as yleiset]
            [harja.ui.kentat :as kentat]
            [harja.tiedot.istunto :as istunto]
            [harja.tiedot.raportit :as raportit]
            [harja.ui.napit :as napit]
            [harja.ui.lomake :as lomake]
            [harja.ui.protokollat :as protokollat]
            [harja.fmt :as fmt]
            [harja.tiedot.navigaatio :as nav]
            [harja.pvm :as pvm]
            [harja.views.kartta :as kartta]
            [harja.views.ilmoituskuittaukset :as kuittaukset]
            [harja.views.ilmoitukset.ilmoituksen-tiedot :as it]
            [harja.views.ilmoitukset.tietyoilmoitukset :as tietyoilmoitukset-view]
            [harja.domain.tierekisteri :as tr-domain]
            [harja.ui.valinnat :as valinnat]
            [harja.ui.notifikaatiot :as notifikaatiot]
            [tuck.core :refer [tuck]]
            [harja.tiedot.ilmoitukset.viestit :as v]
            [harja.domain.oikeudet :as oikeudet]
            [harja.tiedot.kartta :as kartta-tiedot]
            [clojure.string :as str])
  (:require-macros [cljs.core.async.macros :refer [go]]
                   [harja.tyokalut.ui :refer [for*]]))

(def selitehaku
  (reify protokollat/Haku
    (hae [_ teksti]
      (go (let [haku second
                selitteet +ilmoitusten-selitteet+
                itemit (if (< (count teksti) 1)
                         selitteet
                         (filter #(not= (.indexOf (.toLowerCase (haku %))
                                          (.toLowerCase teksti)) -1)
                           selitteet))]
            (vec (sort itemit)))))))

(defn vihjeet [{ws-kuuntelu-aktiivinen? :aktiivinen? :as ws-ilmoitusten-kuuntelu}]
  [yleiset/vihje-elementti
   [:div
    [:div
     [:span "Ilmoituksia päivitetään automaattisesti. Yhteydenottopyynnöt "]
     [:span.bold "lihavoidaan"]
     [:span ", edellinen valinta korostetaan "]
     [:span.vihje-hento-korostus "sinisellä"]
     [:span ", virka-apupyynnöt "]
     [:span.selite-virkaapu "punaisella"]
     [:span " selitelaatikossa."]]
    [:div [:i (if ws-kuuntelu-aktiivinen?
                "Uusien ilmoitusten reaaliaikahaku aktiivinen"
                (str "Uusia ilmoituksia haetaan " (/ tiedot/taustahaun-viive-ms 1000) " sekunnin välein."))]]]])

(defn ilmoituksen-tiedot [e! ilmoitus aiheet-ja-tarkenteet]
  [:div
   [:span
    [:div.margin-vertical-16
     [napit/takaisin "Listaa ilmoitukset" #(e! (v/->PoistaIlmoitusValinta)) {:luokka "nappi-reunaton"}]]
    [it/ilmoitus e! ilmoitus aiheet-ja-tarkenteet]]])

(defn- kuittaus-tooltip [{:keys [kuittaustyyppi kuitattu kuittaaja] :as kuittaus} napin-kuittaustyypi kuitattu? oikeus?]
  (let [selite (kuittaustyypin-selite (or kuittaustyyppi napin-kuittaustyypi))]
    (conj
      (if kuitattu?
        [:div
         selite
         [:br]
         (pvm/pvm-aika kuitattu)
         [:br] (:etunimi kuittaaja) " " (:sukunimi kuittaaja)
         [:br]]

        [:div
         selite
         [:br]
         "Ei tehty"
         [:br]])

      (if oikeus?
        "Kuittaa klikkaamalla"
        "Ei oikeutta kuitata"))))


(defn kuittauslista [e! pikakuittaus {id :id kuittaukset :kuittaukset :as ilmoitus}]
  (let [oikeus? (oikeudet/voi-kirjoittaa? oikeudet/ilmoitukset-ilmoitukset @nav/valittu-urakka-id)
        kuittaukset-tyypin-mukaan (group-by :kuittaustyyppi kuittaukset)
        pikakuittaus? (and pikakuittaus (= id (get-in pikakuittaus [:ilmoitus :id])))]
    [:span
     (when pikakuittaus?
       [kuittaukset/pikakuittaus e! pikakuittaus])
     [:div.kuittauslista
      (for*
        [kuittaustyyppi domain/kuittaustyypit
         :let [kuitattu? (contains? kuittaukset-tyypin-mukaan kuittaustyyppi)]]
        [yleiset/tooltip {}
         [:div.kuittaus {:class (str (name kuittaustyyppi)
                                  (when-not kuitattu?
                                    "-ei-kuittausta")
                                  (when-not oikeus?
                                    " ei-sallittu"))
                         :on-click #(do (.stopPropagation %)
                                      (.preventDefault %)
                                      (when oikeus?
                                        (e! (v/->AloitaPikakuittaus ilmoitus kuittaustyyppi))))}
          [:span (kuittaustyypin-lyhenne kuittaustyyppi)]]
         [kuittaus-tooltip (last (kuittaukset-tyypin-mukaan kuittaustyyppi)) kuittaustyyppi kuitattu? oikeus?]])]]))

(defn ilmoitusten-hakuehdot [e! valinnat-nyt aiheet-ja-tarkenteet]
  (let [valittu-aihe (:aihe valinnat-nyt)
        tarkenteet (filter
                     #(or (nil? valittu-aihe)
                        (= valittu-aihe (:aihe-id %)))
                     (flatten (map :tarkenteet aiheet-ja-tarkenteet)))]
    [lomake/lomake
     {:luokka "css-grid sm-css-block css-grid-columns-12x1 css-grid-columns-gap-16 padding-horizontal-16"
      :muokkaa! #(e! (v/->AsetaValinnat %))
      :tarkkaile-ulkopuolisia-muutoksia? true
      :footer-fn (fn [data]
                   [napit/tallenna "Tyhjennä hakuehdot"
                    #(e! (v/->PalautaOletusHakuEhdot))
                    {:disabled @tiedot/oletus-valinnat?
                     :luokka "button-secondary-default"}])}
     [
      (valinnat/aikavalivalitsin "Tiedotettu urakkaan aikavälillä"
        tiedot/aikavalit
        (merge valinnat-nyt {:palstoita-vapaa-aikavali? true})
        {:vakioaikavali :valitetty-urakkaan-vakioaikavali
         :alkuaika :valitetty-urakkaan-alkuaika
         :loppuaika :valitetty-urakkaan-loppuaika}
        false
        {:rivi-luokka "grid-column-end-span-2"
         :aikavalivalitsin-flex? true
         :vayla-tyyli? true})
      (valinnat/aikavalivalitsin "Toimenpiteet aloitettu"
        tiedot/toimenpiteiden-aikavalit
        (merge valinnat-nyt {:palstoita-vapaa-aikavali? true})
        {:vakioaikavali :toimenpiteet-aloitettu-vakioaikavali
         :alkuaika :toimenpiteet-aloitettu-alkuaika
         :loppuaika :toimenpiteet-aloitettu-loppuaika}
        false
        {:rivi-luokka "grid-column-end-span-2"
         :aikavalivalitsin-flex? true
         :palstoja 2
         :vayla-tyyli? true})


      {:nimi :hakuehto :otsikko "Hakusana"
       :placeholder "Hae tekstillä..."
       :tyyppi :string
       :vayla-tyyli? true
       :pituus-max 64
       :rivi-luokka "grid-column-end-span-4"
       ::lomake/col-luokka "width-full"
       :palstoja 2}
      {:nimi :aihe
       :palstoja 2
       :rivi-luokka "grid-column-end-span-2"
       ::lomake/col-luokka "width-full"
       :vayla-tyyli? true
       :otsikko "Aihe"
       :placeholder ""
       :tyyppi :valinta
       :jos-tyhja "Aiheita ei saatavilla"
       :valinnat (if
                   (seq aiheet-ja-tarkenteet) (into [nil] (map :aihe-id aiheet-ja-tarkenteet))
                   [])
       :valinta-nayta #(or (palautevayla/hae-aihe aiheet-ja-tarkenteet %) "Ei rajoitusta")
       :aseta (fn [data aihe]
                (-> data
                  (assoc :aihe aihe)
                  (assoc :tarkenne [])))}
      {:nimi :tarkenne
       :palstoja 2
       :rivi-luokka "grid-column-end-span-2"
       ::lomake/col-luokka "width-full"
       :otsikko "Tarkenne"
       :jos-tyhja (if (empty? tarkenteet)
                    "Aiheella ei tarkenteita"
                    "")
       :vayla-tyyli? true
       :tyyppi :komponentti
       :komponentti (fn [{:keys [muokkaa-lomaketta data]}]
                       [valinnat/checkbox-pudotusvalikko
                        (mapv (fn [tarkenne]
                                {:id (:tarkenne-id tarkenne)
                                 :nimi (:nimi tarkenne)
                                 :valittu? (contains? (set (or (:tarkenne data) #{}))
                                             (:tarkenne-id tarkenne))})
                          tarkenteet)
                        (fn [{:keys [id]} valittu?]
                          (let [valitut (set (or (:tarkenne data) #{}))
                                uudet-valitut (if valittu?
                                                (conj valitut id)
                                                (disj valitut id))]
                            (muokkaa-lomaketta
                              (assoc data :tarkenne (vec uudet-valitut)))))
                        [" tarkenne valittu" " tarkennetta valittu"]
                        {:valintojen-maara (count (:tarkenne data))
                         :skrollattava? true
                         :vayla-tyyli? true
                         :class "tarkenne-alasveto"}])}
      {:nimi :tr-numero
       :palstoja 2
       :rivi-luokka "grid-column-end-span-1"
       ::lomake/col-luokka "width-full"
       :vayla-tyyli? true
       :otsikko "Tienumero"
       :placeholder "Rajaa tienumerolla"
       :tyyppi :positiivinen-numero :kokonaisluku? true}
      {:nimi :tunniste
       :palstoja 2
       :rivi-luokka "grid-column-end-span-2"
       ::lomake/col-luokka "width-full"
       :vayla-tyyli? true
       :otsikko "Tunniste"
       :placeholder "Rajaa tunnisteella"
       :tyyppi :string}
      {:nimi :ilmoittaja-nimi
       :palstoja 2
       :rivi-luokka "grid-column-end-span-5"
       ::lomake/col-luokka "width-full"
       :vayla-tyyli? true
       :otsikko "Ilmoittajan nimi"
       :placeholder "Rajaa ilmoittajan nimellä"
       :tyyppi :string}
      {:nimi :ilmoittaja-puhelin
       :palstoja 2
       :rivi-luokka "grid-column-end-span-4"
       ::lomake/col-luokka "width-full"
       :vayla-tyyli? true
       :otsikko "Ilmoittajan puhelinnumero"
       :placeholder "Rajaa ilmoittajan puhelinnumerolla"
       :tyyppi :puhelin}
      {:nimi :selite
       :label-for-id "hakuehto"
       :palstoja 2
       :otsikko "Selite"
       :placeholder "Hae ja valitse selite"
       :tyyppi :haku
       :hae-kun-yli-n-merkkia 0
       :nayta second :fmt second
       :lahde selitehaku
       :rivi-luokka "grid-column-end-span-12"
       ::lomake/col-luokka "width-half"}
      {:nimi :tilat
       :otsikko "Tila"
       :tyyppi :checkbox-group
       :vayla-tyyli? true
       :vaihtoehdot tiedot/tila-filtterit
       :palstoja 2
       :rivi-luokka "grid-column-end-span-3"
       ::lomake/col-luokka "width-full"
       :vaihtoehto-nayta tilan-selite}
      {:nimi :tyypit
       :otsikko "Tyyppi"
       :tyyppi :checkbox-group
       :vayla-tyyli? true
       :palstoja 2
       :rivi-luokka "grid-column-end-span-3"
       ::lomake/col-luokka "width-full"
       :vaihtoehdot [:toimenpidepyynto :tiedoitus :kysely]
       :vaihtoehto-nayta ilmoitustyypin-lyhenne-ja-nimi}
      {:nimi :vaikutukset
       :otsikko "Vaikutukset"
       :tyyppi :checkbox-group
       :palstoja 1
       :rivi-luokka "grid-column-end-span-3"
       ::lomake/col-luokka "width-full"
       :vayla-tyyli? true
       :vaihtoehdot tiedot/vaikutukset-filtterit
       :vaihtoehto-nayta vaikutuksen-selite
       :vihje kuittausvaatimukset-str}
      {:nimi :aloituskuittauksen-ajankohta
       :otsikko "Aloituskuittaus annettu"
       :rivi-luokka "grid-column-end-span-2"
       ::lomake/col-luokka "width-full"
       :vayla-tyyli? true
       :tyyppi :radio-group
       :palstoja 2
       :vaihtoehdot [:kaikki :alle-tunti :myohemmin]
       :vaihtoehto-nayta (fn [arvo]
                           ({:kaikki "Älä rajoita aloituskuittauksella"
                             :alle-tunti "Alle tunnin kuluessa"
                             :myohemmin "Yli tunnin päästä"}
                            arvo))}]
     valinnat-nyt]))

(defn ilmoitustyypin-selite [ilmoitustyyppi]
  (let [tyyppi (domain/ilmoitustyypin-lyhenne ilmoitustyyppi)]
    [:div {:class [tyyppi "text-nowrap"]} tyyppi]))

(defn tunniste-tooltip [tunniste]
  [:div
   [:div.harmaa-teksti "Tunniste"]
   [:span (or tunniste "-")]])

(defn- tarkenne-tai-selite-teksti [aiheet-ja-tarkenteet {:keys [tarkenne selitteet]}]
  (or (palautevayla/hae-tarkenne aiheet-ja-tarkenteet tarkenne)
    (when selitteet
      (str
        (if (= 1 (count selitteet))
          "Selite:\n"
          "Selitteet:\n")
        (domain/parsi-selitteet selitteet)))))

(defn ilmoitusten-paanakyma
  [e! {ws-ilmoitusten-kuuntelu :ws-ilmoitusten-kuuntelu
       valinnat-nyt :valinnat
       kuittaa-monta :kuittaa-monta
       haetut-ilmoitukset :ilmoitukset
       ilmoituksen-haku-kaynnissa? :ilmoituksen-haku-kaynnissa?
       pikakuittaus :pikakuittaus
       aiheet-ja-tarkenteet :aiheet-ja-tarkenteet :as ilmoitukset
       lajittelu-suunta :lajittelu-suunta}]

  (let [{valitut-ilmoitukset :ilmoitukset :as kuittaa-monta-nyt} kuittaa-monta
        valitse-ilmoitus! (when kuittaa-monta-nyt
                            #(e! (v/->ValitseKuitattavaIlmoitus %)))
        pikakuittaus-ilmoitus-id (when pikakuittaus
                                   (get-in pikakuittaus [:ilmoitus :id]))

        tunteja-valittu (-> valinnat-nyt :valitetty-urakkaan-vakioaikavali :tunteja)
        vapaa-alkuaika (-> valinnat-nyt :valitetty-urakkaan-alkuaika)
        vapaa-loppuaika (-> valinnat-nyt :valitetty-urakkaan-loppuaika)
        tuntia-sitten (pvm/tuntia-sitten tunteja-valittu)
        valittu-alkupvm (if tunteja-valittu tuntia-sitten vapaa-alkuaika)
        valittu-loppupvm (if tunteja-valittu (pvm/nyt) vapaa-loppuaika)]


    [:span.ilmoitukset
     [ilmoitusten-hakuehdot e! valinnat-nyt aiheet-ja-tarkenteet]
     [:div
      [:div.margin-top-16
       [kentat/tee-kentta {:tyyppi :checkbox
                           :teksti "Hae ilmoituksia taustalla"}
        tiedot/hae-ilmoituksia-taustalla?]]

      [:div.margin-top-16
       [kentat/tee-kentta {:tyyppi :checkbox
                           :teksti "Äänimerkki uusista ilmoituksista"}
        tiedot/aanimerkki-uusista-ilmoituksista?]]

      ;; FIXME: Tämä on väliaikainen toiminto WS-kuuntelijan testikäyttöä varten.
      ;;        Käyttäjä voi aktivoida/deaktivoida WS-kuuntelun.
      ;;        Asetus tallennnetaan localstorageen, jolloin valittu asetus on aktiivinen myös refreshin jälkeen.
      ;; 2024-11-28: Kokeellinen ilmoitusten reaaliaikahaku otettu pois käytöstä, koska se ei toimi kunnolla
      ;;             Jatketaan testikäyttöä myöhemmin, jos koemme sen tarpeelliseksi tai päätetään ominaisuuden poistosta.

      #_[:div.margin-top-16
         [kentat/tee-kentta {:tyyppi :checkbox
                             :teksti "Aktivoi kokeellinen ilmoitusten reaaliaikahaku (testikäyttö)"}
          tiedot/ws-kuuntelija-ominaisuus?]]

      [vihjeet ws-ilmoitusten-kuuntelu]

      (when-not kuittaa-monta-nyt
        [napit/yleinen-toissijainen "Kuittaa monta ilmoitusta" #(e! (v/->AloitaMonenKuittaus))
         {:luokka "pull-right kuittaa-monta"}])

      (when kuittaa-monta-nyt
        [kuittaukset/kuittaa-monta-lomake e! kuittaa-monta])

      [:h2 (str (count haetut-ilmoitukset) " ilmoitusta"
             (when @nav/valittu-urakka (str " urakassa " (or (:lyhyt_nimi @nav/valittu-urakka) (:nimi @nav/valittu-urakka)))))]

      [grid
       {:tyhja (if haetut-ilmoitukset
                 "Ei löytyneitä tietoja"
                 [ajax-loader "Haetaan ilmoituksia"])
        :data-cy "ilmoitukset-grid"
        :rivi-klikattu (when (and (not ilmoituksen-haku-kaynnissa?)
                               (nil? pikakuittaus))
                         (or valitse-ilmoitus!
                           #(e! (v/->ValitseIlmoitus (:id %)))))
        :piilota-toiminnot true
        :max-rivimaara 500
        :max-rivimaaran-ylitys-viesti "Yli 500 ilmoitusta. Tarkenna hakuehtoja."
        :rivin-luokka #(when (and pikakuittaus (not= (:id %) pikakuittaus-ilmoitus-id))
                         "ilmoitusrivi-fade")

        :raporttivienti #{:excel :pdf}
        :raporttivienti-lapinakyva? true
        :raporttiparametrit (raportit/urakkaraportin-parametrit
                              (:id @nav/valittu-urakka)
                              :ilmoitukset-raportti
                              {:urakka @nav/valittu-urakka
                               :hallintayksikko @nav/valittu-hallintayksikko
                               :tiedot haetut-ilmoitukset
                               :filtterit @tiedot/ilmoitukset
                               :alkupvm valittu-alkupvm
                               :loppupvm valittu-loppupvm
                               :urakkatyyppi (:tyyppi @nav/valittu-urakka)})}

       [(when kuittaa-monta-nyt
          {:otsikko " "
           :tasaa :keskita
           :tyyppi :komponentti
           :komponentti (fn [rivi]
                          (let [liidosta-tullut? (not (:ilmoitusid rivi))
                                kirjoitusoikeus? (oikeudet/voi-kirjoittaa? oikeudet/ilmoitukset-ilmoitukset
                                                   (:urakka rivi))]
                            [:span (when liidosta-tullut?
                                     {:title tiedot/vihje-liito})
                             [kentat/raksiboksi {:disabled (or liidosta-tullut?
                                                             (not kirjoitusoikeus?))
                                                 :toiminto (when (and (not ilmoituksen-haku-kaynnissa?)
                                                                   (nil? pikakuittaus))
                                                             #(valitse-ilmoitus! rivi))}
                              (boolean (valitut-ilmoitukset rivi))]]))
           :leveys "40px"})
        (when-not @nav/valittu-urakka
          {:otsikko "Urakka" :otsikkorivi-luokka "urakka" :leveys ""
           :hae #(if-not (str/blank? (:lyhytnimi %))
                   (:lyhytnimi %)
                   (fmt/lyhennetty-urakan-nimi (:urakkanimi %)))
           :solun-tooltip (fn [rivi]
                            (when-not (= (:urakkanimi rivi) (or (:lyhytnimi rivi) (fmt/lyhennetty-urakan-nimi (:urakkanimi rivi))))
                              {:teksti (:urakkanimi rivi)
                               :suunta :oikea}))})
        {:otsikko "Saapunut" :nimi :valitetty-urakkaan
         :hae (comp pvm/pvm-aika :valitetty-urakkaan)
         :otsikkorivi-luokka "saapunut" :leveys ""
         :solun-tooltip (fn [rivi]
                          {:tooltip-tyyppi :komponentti
                           :tooltip-komponentti (tunniste-tooltip (:tunniste rivi))})
         :sarake-sort {:fn #(e! (v/->MuutaIlmoitusHaunLajittelua))
                       :suunta lajittelu-suunta}}
        {:otsikko "Tyyppi" :nimi :ilmoitustyyppi
         :tyyppi :komponentti
         :komponentti #(ilmoitustyypin-selite (:ilmoitustyyppi %))
         :otsikkorivi-luokka "tyyppi" :leveys ""}
        {:otsikko "Tarkenne" :nimi :tarkenne
         :tyyppi :string
         :luokka "pitka-teksti"
         :hae (partial tarkenne-tai-selite-teksti aiheet-ja-tarkenteet)
         :otsikkorivi-luokka "selite" :leveys ""}
        {:otsikko "Kuvaus" :nimi :lisatieto :otsikkorivi-luokka "lisatieto"
         :leveys ""
         :luokka "lisatieto-rivi"
         :solun-tooltip (fn [rivi]
                          {:teksti (:lisatieto rivi)})}

        {:otsikko "Tie" :nimi :tierekisteri
         :hae #(tr-domain/tierekisteriosoite-tekstina (:tr %) {:teksti-tie? false})
         :tyyppi :string
         :otsikkorivi-luokka "tie" :leveys ""}
        {:otsikko "Kuittaukset" :nimi :kuittaukset
         :tyyppi :komponentti
         :komponentti (partial kuittauslista e! pikakuittaus)
         :otsikkorivi-luokka "kuittaukset" :leveys ""}
        {:otsikko "Tila" :nimi :tila :otsikkorivi-luokka "tila"
         :leveys ""
         :hae #(let [selite (tilan-selite (:tila %))]
                 (cond
                   (= :ei-valitetty (:tila %))
                   nil
                   (:aiheutti-toimenpiteita %)
                   (str selite " (Toimenpitein)")
                   :else
                   selite))}
        {:otsikko "Toimenpiteet aloitettu" :nimi :toimenpiteet-aloitettu
         :tyyppi :pvm :fmt pvm/pvm-aika
         :otsikkorivi-luokka "aloitettu" :leveys ""}]
       (mapv #(merge %
                (when (:yhteydenottopyynto %)
                  {:lihavoi true})
                (when (= (:id %) (:edellinen-valittu-ilmoitus-id ilmoitukset))
                  {:korosta-hennosti true}))

         haetut-ilmoitukset)]]]))

(defn- oletus-hakuehdot? [haku-ehdot]
  (if (and (= (:tyypit haku-ehdot) (:tyypit tiedot/oletus-valinnat))
        (= (:tilat haku-ehdot) (:tilat tiedot/oletus-valinnat))
        (str/blank? (:ilmoittaja-nimi haku-ehdot))
        (str/blank? (:hakuehto haku-ehdot))
        (str/blank? (:ilmoittaja-puhelin haku-ehdot))
        (empty? (:vaikutukset haku-ehdot))
        (or (nil? (:selite haku-ehdot)) (nil? (first (:selite haku-ehdot))))
        (str/blank? (:tunniste haku-ehdot))
        (str/blank? (:tr-numero haku-ehdot))
        (empty? (:tarkenne haku-ehdot))
        (str/blank? (:aihe haku-ehdot))
        (= (:toimenpiteet-aloitettu-vakioaikavali haku-ehdot) (:toimenpiteet-aloitettu-vakioaikavali tiedot/oletus-valinnat))
        (= (:valitetty-urakkaan-vakioaikavali haku-ehdot) (:valitetty-urakkaan-vakioaikavali tiedot/oletus-valinnat))
        (= (:aloituskuittauksen-ajankohta haku-ehdot) (:aloituskuittauksen-ajankohta tiedot/oletus-valinnat)))
    true
    false))


(defn- ilmoitukset* [e! {valinnat :valinnat :as ilmoitukset-tila}]
  (e! (v/->YhdistaValinnat @tiedot/valinnat))
  (komp/luo
    (komp/lippu tiedot/karttataso-ilmoitukset)
    (komp/kuuntelija :ilmoitus-klikattu (fn [_ i] (e! (v/->ValitseIlmoitus (:id i)))))
    (komp/watcher tiedot/valinnat (fn [_ vanhat-valinnat uudet-valinnat]
                                    (e! (v/->YhdistaValinnat uudet-valinnat))
                                    ;; Aloita WS-ilmoitusten kuuntelu uudestaan, mikäli valinnat muuttuvat.
                                    ;; Tarkkaillaan valinnoista vain "perussuodattiemien" muutoksia, jotta palvelinta
                                    ;; ei kuormiteta liikaa muutoksilla palvelinpuolen kuuntelijoihin.
                                    (let [vanhat (select-keys vanhat-valinnat [:urakka :urakkatyyppi :urakoitsija :hallintayksikko])
                                          uudet (select-keys uudet-valinnat [:urakka :urakkatyyppi :urakoitsija :hallintayksikko])]
                                      (when (not= vanhat uudet)
                                        (when @tiedot/ws-kuuntelija-ominaisuus?
                                          (e! (ilmoitukset-ws/->AloitaKuuntelu uudet-valinnat)))))))

    ;; FIXME: Tämä on väliaikainen ominaisuus WS-kuuntelijan testikäyttöä varten.
    #_(komp/watcher tiedot/ws-kuuntelija-ominaisuus?
        (fn [_ _ uusi-tila]
          (if (true? uusi-tila)
            (e! (ilmoitukset-ws/->AloitaYhteysJaKuuntelu valinnat))
            (e! (ilmoitukset-ws/->KatkaiseYhteys)))))
    (komp/watcher tiedot/ilmoitukset (fn [_ _ uudet]
                                       (let [uudet-hakuehdot
                                             (select-keys (:valinnat uudet)
                                               (conj (keys tiedot/oletus-valinnat) :vaikutukset :tunniste :tr-numero :tarkenne :aihe))
                                             ]
                                         (if (oletus-hakuehdot? uudet-hakuehdot)
                                           (reset! tiedot/oletus-valinnat? true)
                                           (reset! tiedot/oletus-valinnat? false)))))
    (komp/sisaan-ulos #(do
                         (e! (v/->HaeAiheetJaTarkenteet))
                         (notifikaatiot/pyyda-notifikaatiolupa)
                         (reset! nav/kartan-edellinen-koko @nav/kartan-koko)
                         (nav/vaihda-kartan-koko! :M)
                         (nav/vaihda-urakkatyyppi! {:nimi "Kaikki" :arvo :kaikki})
                         (when @nav/valittu-ilmoitus-id
                           (e! (v/->ValitseIlmoitus @nav/valittu-ilmoitus-id)))
                         (kartta-tiedot/kasittele-infopaneelin-linkit!
                           {:ilmoitus {:toiminto (fn [ilmoitus-infopaneelista]
                                                   (e! (v/->ValitseIlmoitus (:id ilmoitus-infopaneelista))))
                                       :teksti "Valitse ilmoitus"}})

                         ;; Kun näkymään tullaan, yhdistetään navigaatiosta tulevat valinnat
                         (e! (v/->YhdistaValinnat @tiedot/valinnat))

                         ;; Aloita uusi WS-yhteys, sekä uusien ilmoituksien kuuntely WebSocketin kautta
                         ;; Kuuntelun aloittamisen yhteydessä annetaan käyttöliittymästä optioksi "valinnat",
                         ;; jotka toimivat suodattimina WebSocketin kautta vastaanotettaville ilmoituksille
                         ;; FIXME: Tämä on väliaikainen ehtolause WS-kuuntelijan testikäyttöä varten.
                         ;;        Otetaan tämä ehtolause pois käytöstä, jos WS-kuuntelu koetaan testeissä vakaaksi.
                         #_(when @tiedot/ws-kuuntelija-ominaisuus?
                             (e! (ilmoitukset-ws/->AloitaYhteysJaKuuntelu valinnat))))
      #(do
         (kartta-tiedot/kasittele-infopaneelin-linkit! nil)
         (nav/vaihda-kartan-koko! @nav/kartan-edellinen-koko)

         ;; Katkaise WS-yhteys ja lopeta samalla uusien ilmoitusten kuuntelu WebSocketin kautta
         ;; FIXME: Tämä on väliaikainen ehtolause WS-kuuntelijan testikäyttöä varten.
         ;;        Otetaan tämä ehtolause pois käytöstä, jos WS-kuuntelu koetaan testeissä vakaaksi.
         #_(when @tiedot/ws-kuuntelija-ominaisuus?
             (e! (ilmoitukset-ws/->KatkaiseYhteys)))))
    (fn [e! {:keys [valittu-ilmoitus aiheet-ja-tarkenteet] :as ilmoitukset}]
      [:span
       [kartta/kartan-paikka]
       (if (and @nav/valittu-ilmoitus-id valittu-ilmoitus)
         [ilmoituksen-tiedot e! valittu-ilmoitus aiheet-ja-tarkenteet]
         [ilmoitusten-paanakyma e! ilmoitukset])])))


(defn ilmoitukset []
  (fn []
    (if-not (istunto/ominaisuus-kaytossa? :tietyoilmoitukset)
      [tuck tiedot/ilmoitukset ilmoitukset*]
      [bs/tabs {:style :tabs :classes "tabs-taso1"
                :active (nav/valittu-valilehti-atom :ilmoitukset)}

       "Tieliikenne"
       :tieliikenne
       [tuck tiedot/ilmoitukset ilmoitukset*]

       "Tietyö"
       :tietyo
       [tuck tietyoilmoitukset-tiedot/tietyoilmoitukset tietyoilmoitukset-view/ilmoitukset*]])))
