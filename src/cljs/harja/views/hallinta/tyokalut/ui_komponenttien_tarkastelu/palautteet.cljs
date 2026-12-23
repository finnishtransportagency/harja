(ns harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.palautteet
  (:require [reagent.core :as r]

            [harja.ui.napit :as napit]
            [harja.ui.leijuke :as leijuke]
            [harja.ui.yleiset :as yleiset]
            [harja.ui.sivupalkki :as sivupalkki]
            [harja.ui.perus.rekisteri :as rekisteri]
            [harja.ui.varmista-kayttajalta :as varmista]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.kehys :as kehys]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.simulaattori-ikonit :as simulaattori-ikonit]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.rekisterointi :refer [register!]]))

(defn- merkkijono [arvo]
  (when (string? arvo) arvo))

(defn- ajax-loader [komponentti]
  [kehys/kortti komponentti
   [:p "Latauskuva viestillä tai ilman. Sama-rivi? sijoittaa viestin kuvan viereen."]
   [:div {:data-cy (kehys/ankkuri komponentti "-juuri")}
    [yleiset/ajax-loader "Haetaan tietoja"]
    [:div {:data-cy (kehys/ankkuri komponentti "-sama-rivi")}
     [yleiset/ajax-loader "Haetaan tietoja" {:sama-rivi? true}]]]])

;; Asetuksista välitetään vain :viesti ja :sama-rivi?. :luokka jätetään pois, koska se liitetään CSS-luokaksi.
(defn- ajax-loader-simulaattorissa [solmu _tila _lapsi-fn]
  (let [{:keys [viesti sama-rivi?]} (:asetukset solmu)]
    [:div {:data-cy "ui-simulaattori-ajax-loader"}
     [yleiset/ajax-loader (merkkijono viesti) {:sama-rivi? (true? sama-rivi?)}]]))

(defn- vihje [komponentti]
  [kehys/kortti komponentti
   [:p "Kevyt ohjeteksti kuvakkeella."]
   [:div {:data-cy (kehys/ankkuri komponentti "-juuri")}
    [yleiset/vihje "Kentän arvo tallentuu automaattisesti."]]])

(defn- vihje-simulaattorissa [solmu _tila _lapsi-fn]
  [:div {:data-cy "ui-simulaattori-vihje"}
   [yleiset/vihje (merkkijono (get-in solmu [:asetukset :teksti]))]])

(defn- info-laatikko [komponentti]
  [kehys/kortti komponentti
   [:p "Tyypitelty ilmoitus. Tyyppi määrää ikonin ja värin."]
   [:div {:data-cy (kehys/ankkuri komponentti "-juuri")}
    ;; Rekisteriin lisätyt ilmoitustyypit näkyvät esikatselussa automaattisesti
    (for [tyyppi (sort (:variantit komponentti))]
      [:div {:key (name tyyppi)
             :data-cy (kehys/ankkuri komponentti "-" (name tyyppi))}
       [yleiset/info-laatikko
        tyyppi
        (str "Esimerkkiviesti: " (name tyyppi))
        nil
        nil
        (when (= :vahva-ilmoitus tyyppi)
          {:ikoni-fn #(simulaattori-ikonit/renderoi :huomio)})]])]])

(def ^:private simulaattorin-info-tyypit (:variantit (rekisteri/hae :info-laatikko)))

(defn- info-laatikko-simulaattorissa [solmu _tila _lapsi-fn]
  (let [{:keys [tyyppi ensisijainen-viesti toissijainen-viesti ikoni]} (:asetukset solmu)]
    [:div {:data-cy "ui-simulaattori-info-laatikko"}
     [yleiset/info-laatikko (get simulaattorin-info-tyypit tyyppi :neutraali)
      (merkkijono ensisijainen-viesti)
      (merkkijono toissijainen-viesti)
      nil
      (when ikoni
        {:ikoni-fn #(simulaattori-ikonit/renderoi ikoni)})]]))

(defn- varmista-kayttajalta [komponentti]
  (r/with-let [suoritettu (r/atom 0)]
    [kehys/kortti komponentti
     [:p "Toiminto ajetaan vain, jos käyttäjä hyväksyy dialogin. Peruuttaminen ei suorita toimintoa."]
     [napit/nappi "Avaa varmistus"
      #(varmista/varmista-kayttajalta
         {:otsikko "Vahvista toiminto"
          :sisalto [:p "Haluatko varmasti jatkaa?"]
          :hyvaksy "Jatka"
          :toiminto-fn (fn [] (swap! suoritettu inc))})
      {:data-cy (kehys/ankkuri komponentti "-avaa")
       :variantti :toissijainen}]
     [:p {:data-cy (kehys/ankkuri komponentti "-tila")}
      (str "Suoritettu: " @suoritettu)]]))

(defn- leijuke [komponentti]
  (r/with-let [auki? (r/atom false)]
    [kehys/kortti komponentti
     [:p "Sisällön päälle avautuva paneeli. Sulkeutuu ruksilla tai ESC-näppäimellä."]
     [:div {:data-cy (kehys/ankkuri komponentti "-juuri")}
      [napit/nappi "Avaa leijuke" #(swap! auki? not)
       {:data-cy (kehys/ankkuri komponentti "-avaa")
        :variantti :toissijainen}]
      (when @auki?
        [leijuke/leijuke {:otsikko "Leijukkeen otsikko"
                          :sulje! #(reset! auki? false)
                          :tallenna-fn #(reset! auki? false)
                          :peruuta-fn #(reset! auki? false)}
         [:p "Leijukkeen sisältö."]])]]))

(register! :ajax-loader {:esikatselu ajax-loader
                         :renderoi ajax-loader-simulaattorissa})
(register! :vihje {:esikatselu vihje
                   :renderoi vihje-simulaattorissa})
(register! :info-laatikko {:esikatselu info-laatikko
                           :renderoi info-laatikko-simulaattorissa})
(register! :varmista-kayttajalta {:esikatselu varmista-kayttajalta})
(defn- tooltip [komponentti]
  [kehys/kortti komponentti
   [:p "Sisältö näkyy kohteen päällä hiiren viennillä tai fokuksella."]
   [:div {:data-cy (kehys/ankkuri komponentti "-juuri")}
    [yleiset/tooltip {:suunta :oikea}
     ;; tab-indexin ansiosta tooltipia voi kokeilla myös Tabilla
     [:span {:tab-index 0 :data-cy (kehys/ankkuri komponentti "-kohde")} "Vie hiiri tähän"]
     "Tooltipin sisältö"]]])

(def ^:private simulaattorin-tooltip-suunnat #{:vasen :oikea :ylos :alas})

(defn- tooltip-simulaattorissa [solmu _tila _lapsi-fn]
  (let [{:keys [sisalto suunta]} (:asetukset solmu)]
    [:div {:data-cy "ui-simulaattori-tooltip"}
     [yleiset/tooltip {:suunta (get simulaattorin-tooltip-suunnat suunta :oikea)}
      [:span {:tab-index 0 :data-cy "ui-simulaattori-tooltip-kohde"} "Vie hiiri tähän"]
      (merkkijono sisalto)]]))

(defn- tila-indikaattori-simulaattorissa [solmu _tila _lapsi-fn]
  [:div {:data-cy "ui-simulaattori-tila-indikaattori"}
   [yleiset/tila-indikaattori (merkkijono (get-in solmu [:asetukset :tila]))]])

(defn- tila-indikaattori [komponentti]
  [kehys/kortti komponentti
   [:p "Pallo ja teksti tilan näyttämiseen. Tekstin muotoilun antaa käyttöpaikka."]
   [:div {:data-cy (kehys/ankkuri komponentti "-juuri")}
    [yleiset/tila-indikaattori "valmis" {:fmt-fn (constantly "Valmis")}]
    [yleiset/tila-indikaattori "kesken" {:fmt-fn (constantly "Kesken")}]
    [yleiset/tila-indikaattori "hylatty" {:fmt-fn (constantly "Hylätty")}]]])

(defn- toast-viesti [komponentti]
  [kehys/kortti komponentti
   [:p "Pieni inline-ilmoitus ikonilla. Luokka \"varoitus\" vaihtaa tyylin."]
   [:div {:data-cy (kehys/ankkuri komponentti "-juuri")}
    [yleiset/toast-viesti "Tallennus onnistui"]
    [:div {:data-cy (kehys/ankkuri komponentti "-varoitus")}
     [yleiset/toast-viesti "Tarkista tiedot" "varoitus"]]]])

(defn- sivupalkki-esikatselu [komponentti]
  (r/with-let [auki? (r/atom false)]
    [kehys/kortti komponentti
     [:p "Oikealle avautuva sivupalkki. Näkymä päättää avaamisen ja sulkemisen. Taustan klikkaus sulkee sen."]
     [:div {:data-cy (kehys/ankkuri komponentti "-juuri")}
      [napit/nappi "Avaa sivupalkki" #(reset! auki? true)
       {:data-cy (kehys/ankkuri komponentti "-avaa")
        :variantti :toissijainen}]]
     (when @auki?
       [sivupalkki/oikea {:leveys "600px" :jarjestys 1 :sulku-fn #(reset! auki? false)}
        [:div {:data-cy (kehys/ankkuri komponentti "-sisalto")}
         [:h3 "Sivupalkin sisältö"]
         [napit/nappi "Sulje" #(reset! auki? false)
          {:data-cy (kehys/ankkuri komponentti "-sulje")
           :variantti :toissijainen}]]])]))

(register! :leijuke {:esikatselu leijuke})
(register! :sivupalkki {:esikatselu sivupalkki-esikatselu})
(register! :toast-viesti {:esikatselu toast-viesti})
(register! :tila-indikaattori {:esikatselu tila-indikaattori
                               :renderoi tila-indikaattori-simulaattorissa})
(register! :tooltip {:esikatselu tooltip
                     :renderoi tooltip-simulaattorissa})
