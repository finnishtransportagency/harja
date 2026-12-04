(ns harja.views.urakkarajaukset
  (:require [harja.domain.roolit :as roolit]
            [harja.tiedot.istunto :as istunto]
            [harja.tiedot.navigaatio :as nav]
            [harja.tiedot.navigaatio.reitit :as reitit]
            [harja.tiedot.urakoitsijat :as urakoitsijat]
            [harja.ui.pf-valikko :as pf-valikko]))


(defn- valintaryhma
  [{:keys [id otsikko data-cy valittu vaihda!]} vaihtoehdot]
  (let [otsikko-id (str id "-otsikko")]
    [:section.pf-v6-c-menu__group
     {:id id
      :role "group"
      :aria-labelledby otsikko-id
      :data-cy data-cy}

     [:div.pf-v6-c-menu__group-title {:id otsikko-id} otsikko]
     [:ul.pf-v6-c-menu__list.ei-marginia.ei-paddingia {:role "none"}
      (for [[avain nimi arvo] vaihtoehdot]
        (let [valittu? (= avain valittu)]
          ^{:key (str avain)}
          [pf-valikko/valinta {:teksti nimi
                               :valittu? valittu?
                               :valitse! #(when-not valittu? (vaihda! arvo))}]))]]))


(defn- urakkatyyppi [tyyppi]
  [valintaryhma
   {:id "alasveto-urakkatyyppi"
    :otsikko "Urakkatyyppi"
    :data-cy "murupolku-urakkatyyppi"
    :valittu tyyppi
    :vaihda! nav/vaihda-urakkatyyppi!}
   (mapv
     (juxt :arvo :nimi identity) nav/+urakkatyypit-ja-kaikki+)])


(defn- urakoitsija [tyyppi]
  (let [vaihtoehdot (case tyyppi
                      :kaikki @urakoitsijat/urakoitsijat-kaikki
                      :paallystys @urakoitsijat/urakoitsijat-paallystys
                      :tiemerkinta @urakoitsijat/urakoitsijat-tiemerkinta
                      :valaistus @urakoitsijat/urakoitsijat-valaistus
                      :siltakorjaus @urakoitsijat/urakoitsijat-siltakorjaus
                      :tekniset-laitteet @urakoitsijat/urakoitsijat-tekniset-laitteet
                      :vesivayla @urakoitsijat/urakoitsijat-vesivaylat
                      @urakoitsijat/urakoitsijat-hoito)
        urakoitsijat (sort-by :nimi
                       (vals (into {} (map (juxt :id identity)) vaihtoehdot)))]

    [valintaryhma
     {:id "alasveto-urakoitsija"
      :otsikko "Urakoitsija"
      :valittu (or (:id @nav/valittu-urakoitsija) :kaikki)
      :vaihda! nav/valitse-urakoitsija-varmistuksella!}
     (into
       [[:kaikki "Kaikki" nil]]
       (map (juxt :id :nimi identity)) urakoitsijat)]))


(defn urakkarajaukset []
  (when-not @nav/valittu-urakka
    (let [nykyinen-tyyppi (:arvo @nav/urakkatyyppi)
          tyyppi (case nykyinen-tyyppi
                   :teiden-hoito :hoito
                   nil :kaikki
                   nykyinen-tyyppi)
          nayta-urakoitsijat? (and
                                (not= (roolit/osapuoli @istunto/kayttaja) :urakoitsija)
                                (not= (:sivu @reitit/url-navigaatio) :raportit))]
      [pf-valikko/valikko
       {:id "urakkarajaukset"
        :teksti "Rajaukset"
        :aria-label "Urakoiden rajaukset"}

       (fn [_]
         [:<>
          [urakkatyyppi tyyppi]
          (when nayta-urakoitsijat?
            [:<>
             [:hr.pf-v6-c-divider.ei-marginia]
             [urakoitsija tyyppi]])])])))
