(ns harja.views.urakka.valikatselmus.yhteiset
  (:require [harja.ui.patternfly :as pf]
            [harja.ui.ikonit :as ikonit]
            [harja.tiedot.istunto :as istunto]
            [harja.domain.oikeudet :as oikeudet]))


;; Varmistetaan, että on kirjoitusoikeudet. Välikatselmusta voi katsoa lukuoikeuksilla, mutta päätöksiä ei voi tehdä
;; lukuoikeuksilla
(defn onko-oikeudet-tehda-paatos? [urakka-id]
  (oikeudet/voi-kirjoittaa? oikeudet/urakat-kulut-valikatselmus urakka-id @istunto/kayttaja))

(defn onko-hoitokausi-menneisyydessa?
  "Tulkitaan, että hoitokausi on menneisyydessä, jos se on päättynyt edellisenä vuonna. Eli jos nykyhetki on 31.12.2021
  ja hoitopäättyy 30.09.2021 niin hoitokausi ei ole vielä menneisyydessä. Tehdään tulkinta tässä vaiheessa niin, että
  käyttäjille jää n. 3kk aikaa tehdä välikatselmukset ja sen jälkeen se lukitaan."
  [hoitokausi nykyhetki urakan-alkuvuosi]
  ;; Niin moni urakka ei ole tehnyt välikatselmusta, että otetaan tarkistus hetkeksi pois käytöstä
  false
  #_(let [hoitokauden-loppuvuosi (pvm/vuosi (second hoitokausi))
          nykyvuosi (pvm/vuosi nykyhetki)
          vanha-mhu? (lupaus-domain/vuosi-19-20? urakan-alkuvuosi)]
      (cond
        ;; Vanhemman MH urakat saa täyttää päätöksiä, vaikka hoitokausi olisi menneisyydessä
        (and vanha-mhu? (> nykyvuosi hoitokauden-loppuvuosi))
        false

        (and (not vanha-mhu?) (> nykyvuosi hoitokauden-loppuvuosi))
        true
        :else
        false)))


(defn- paatostila [paatos-tehty?]
  [pf/merkinta {:color (if paatos-tehty? "green" "yellow")}
   (if paatos-tehty? "Päätetty" "Avoin")])

(defn paatosotsikko-ja-avaus [e! otsikko paatos-tehty? paatos-avain avatut-paatokset avaa-paatos-fn]
  (let [avoin? (not (contains? avatut-paatokset paatos-avain))
        avaa-paatos! (fn [event]
                       (.preventDefault event)
                       (e! avaa-paatos-fn))]
    [pf/kortin-otsake
     {:onExpand (fn [event _]
                  (.stopPropagation event)
                  (avaa-paatos! event))
      :toggleButtonProps {:aria-label (str (if avoin? "Sulje " "Avaa ") otsikko)
                          :aria-expanded avoin?}
      :onClick avaa-paatos!}
     [pf/jousto {:alignItems {:default "alignItemsCenter"}}
      [pf/kortin-nimi {:component "h2"} otsikko]
      [paatostila paatos-tehty?]]]))

(defn paatosotsikko [otsikko paatos-tehty?]
  [pf/kortin-otsake
   [pf/jousto {:alignItems {:default "alignItemsCenter"}}
    [pf/kortin-nimi {:component "h2"} otsikko]
    [paatostila paatos-tehty?]]])


(defn paatosnapit [paatos-tehty? on-oikeudet? paatoksen-tiedot tallennus-kesken? voi-muokata? tallenna-paatos-fn poista-paatos-fn ei-oikeuksia-teksti-fn]
  (if (not paatos-tehty?)
    [:div.pf-v6-u-mt-md
     (if on-oikeudet?
       [pf/toimintopainike "primary" "Vahvista päätös" tallenna-paatos-fn
        {:ikoni [ikonit/harja-icon-status-selected]
         :disabled (or tallennus-kesken? (not voi-muokata?) (:virhe paatoksen-tiedot))}]
       (when ei-oikeuksia-teksti-fn (ei-oikeuksia-teksti-fn)))]
    [:div.pf-v6-u-mt-md
     (if on-oikeudet?
       [pf/toimintopainike "secondary"
        "Peru päätös"
        poista-paatos-fn
        {:ikoni [ikonit/harja-icon-action-undo]
         :disabled (or tallennus-kesken? (not voi-muokata?))}]
       (when ei-oikeuksia-teksti-fn (ei-oikeuksia-teksti-fn)))]))
