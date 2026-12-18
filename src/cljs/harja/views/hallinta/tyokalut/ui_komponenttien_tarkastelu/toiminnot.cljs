(ns harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.toiminnot
  (:require [reagent.core :as r]
            [harja.ui.ikonit :as ikonit]
            [harja.ui.napit :as napit]
            [harja.ui.perus :as ui]
            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.yleiset :as yleiset]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.kehys :as kehys]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.simulaattori-ikonit :as simulaattori-ikonit]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.rekisterointi :refer [register!]]))

(defn- nappi [komponentti]
  (r/with-let [suoritettu? (r/atom false)]
    (let [ankkuri (kehys/ankkuri komponentti)
          toiminto #(reset! suoritettu? true)]
      [kehys/kortti komponentti
       [:p "Teksti, callback ja käyttöpaikan optiot kuten :variantti, :data-cy ja :disabled. Vanha :luokka-polku toimii variantin rinnalla."]
       [kehys/sanastovariaatiot komponentti
        (fn [asetukset]
          [napit/nappi "Variaatio" (constantly nil)
           (assoc asetukset :data-cy (str ankkuri "-variaatio"))])]
       (into [ui/vaaka {:data-cy (str ankkuri "-variantit")
                        :vali :pieni
                        :rivita? true}]
         (for [variantti (sort (get-in sanasto/sanastot [:nappivariantti :arvot]))]
           ^{:key variantti}
           [napit/nappi (name variantti) toiminto
            {:variantti variantti
             :data-cy (str ankkuri "-variantti-" (name variantti))}]))
       [ui/vaaka {:data-cy (str ankkuri "-tilat")
                  :vali :pieni
                  :rivita? true
                  :ristitasaus :keskelle}
        [napit/nappi "Estetty" toiminto
         {:variantti :ensisijainen
          :disabled true
          :data-cy (str ankkuri "-estetty")}]
        [napit/nappi "Tallennetaan" toiminto
         {:variantti :ensisijainen
          :tallennus-kaynnissa? true
          :data-cy (str ankkuri "-lataus")}]
        [napit/nappi "Vanha :luokka" toiminto
         {:luokka "nappi-toissijainen"
          :data-cy (str ankkuri "-luokka")}]]
        [napit/nappi "Lisää rivi" toiminto
         {:variantti :toissijainen
          :ikoni (simulaattori-ikonit/renderoi :lisaa)
          :data-cy (str ankkuri "-ikoni")}]
       [napit/nappi "Esimerkkitoiminto" toiminto
        {:data-cy (str ankkuri "-painike")
         :variantti :toissijainen}]
       [:p {:data-cy (str ankkuri "-tila")}
        (if @suoritettu? "Toiminto suoritettu" "Toimintoa ei ole suoritettu")]])))

(defn- tekstiarvo
  "Syötteen arvo vain, jos se on merkkijono. Muuten oletus, jotta syöte ei tuo markupia."
  [arvo oletus]
  (if (string? arvo) arvo oletus))

(defn- nappi-simulaattorissa [solmu tila _lapsi-fn]
  (let [{:keys [teksti variantti disabled tallennus-kaynnissa? data-cy ikoni luokka]} (:asetukset solmu)]
    [napit/nappi
     (tekstiarvo teksti "")
     (fn [] (reset! (:tila tila) :onnistui))
     {:variantti (or variantti (get-in sanasto/sanastot [:nappivariantti :oletus]))
      :disabled (true? disabled)
      :tallennus-kaynnissa? (true? tallennus-kaynnissa?)
      :ikoni (simulaattori-ikonit/renderoi ikoni)
      :data-cy (tekstiarvo data-cy "ui-simulaattori-nappi")
      :luokka luokka}]))

(defn- ikoni-ja-teksti [komponentti]
  [kehys/kortti komponentti
   [:p "Ikoni ja teksti vierekkäin. Ikoni on ensimmäinen argumentti, teksti toinen."]
   [:div {:data-cy (kehys/ankkuri komponentti "-juuri")}
    [ikonit/ikoni-ja-teksti [ikonit/livicon-info-sign] "Esimerkkiteksti"]]])

(defn- linkki [komponentti]
  (r/with-let [klikkaukset (r/atom 0)]
    (let [ankkuri (kehys/ankkuri komponentti)]
      [kehys/kortti komponentti
       [:p "Klikattava teksti. Käyttöpaikka antaa toiminnon, disabloitu linkki ei ole klikattava."]
       [:div {:data-cy (str ankkuri "-juuri")}
        [yleiset/linkki "Klikkaa minua" #(swap! klikkaukset inc) {:luokka "linkki" :block? true}]
        [yleiset/linkki "Raportti" #(swap! klikkaukset inc)
         {:ikoni (simulaattori-ikonit/renderoi :raportti)
          :block? true}]
        [yleiset/linkki "Disabloitu" #(swap! klikkaukset inc) {:disabloitu? true :block? true}]]
       [:p {:data-cy (str ankkuri "-arvo")}
        (str "Klikkauksia: " @klikkaukset)]])))

(defn- murupolku [komponentti]
  [kehys/kortti komponentti
   [:p "Sovelluksen yläosan navigaatio. Se renderöidään kerran harja.views.main-näkymässä, joten esikatselu ei renderöi toista instanssia."]
   [:div {:data-cy (kehys/ankkuri komponentti "-juuri")}
    [:p "Katso murupolku sivun yläreunasta."]]])

(defn- ikoni-ja-teksti-simulaattorissa [solmu _tila _lapsi-fn]
  (let [{:keys [ikoni teksti]} (:asetukset solmu)]
    [:div {:data-cy "ui-simulaattori-ikoni-ja-teksti"}
     [ikonit/ikoni-ja-teksti
      (or (simulaattori-ikonit/renderoi ikoni)
          [ikonit/livicon-info-sign])
      (tekstiarvo teksti "")]]))

(defn- linkki-simulaattorissa-sisalto [otsikko disabloitu? ikoni]
  (r/with-let [klikkaukset (r/atom 0)]
    [:div {:data-cy "ui-simulaattori-linkki"}
     [yleiset/linkki otsikko #(swap! klikkaukset inc)
      {:disabloitu? disabloitu?
       :ikoni (simulaattori-ikonit/renderoi ikoni)}]
     [:p (str "Klikkauksia: " @klikkaukset)]]))

(defn- linkki-simulaattorissa [solmu _tila _lapsi-fn]
  (let [{:keys [otsikko disabloitu? ikoni]} (:asetukset solmu)]
    [linkki-simulaattorissa-sisalto (tekstiarvo otsikko "") (true? disabloitu?) ikoni]))

(register! :nappi {:esikatselu nappi
                   :renderoi nappi-simulaattorissa})
(register! :ikoni-ja-teksti {:esikatselu ikoni-ja-teksti
                             :renderoi ikoni-ja-teksti-simulaattorissa})
;; Globaali singleton (harja.views.main): ei renderöijää, ks. rajaukset.
(register! :murupolku {:esikatselu murupolku})
(register! :linkki {:esikatselu linkki
                    :renderoi linkki-simulaattorissa})
