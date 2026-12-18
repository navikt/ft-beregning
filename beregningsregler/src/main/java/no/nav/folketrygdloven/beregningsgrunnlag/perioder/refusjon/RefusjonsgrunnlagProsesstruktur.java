package no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagResultat.Refusjonsandel;

final class RefusjonsgrunnlagProsesstruktur {

    private final RefusjonsgrunnlagModell input; // Input fra steget
    private final List<RefusjonskravProsesstruktur> kravgrunnlag = new ArrayList<>(); // Mellomregninger fra reglene
    private final List<Refusjonsandel> refusjonsandeler = new ArrayList<>(); // Sluttresultat

    RefusjonsgrunnlagProsesstruktur(RefusjonsgrunnlagModell input) {
        this.input = input;
    }

    RefusjonsgrunnlagModell getInput() {
        return input;
    }

    List<RefusjonskravProsesstruktur> getKravgrunnlag() {
        return Collections.unmodifiableList(kravgrunnlag);
    }

    void leggTilKravgrunnlag(RefusjonskravProsesstruktur grunnlag) {
        kravgrunnlag.add(grunnlag);
    }

    List<Refusjonsandel> getRefusjonsandeler() {
        return Collections.unmodifiableList(refusjonsandeler);
    }

    void leggTilRefusjonsandeler(List<Refusjonsandel> andeler) {
        refusjonsandeler.addAll(andeler);
    }
}
