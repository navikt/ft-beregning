package no.nav.folketrygdloven.kalkulator.simulering;

import java.util.List;

import no.nav.folketrygdloven.kalkulator.input.BeregningsgrunnlagInput;
import no.nav.folketrygdloven.kalkulator.modell.refusjon.FordelingGrunnlag;
import no.nav.folketrygdloven.kalkulator.steg.refusjon.RefusjonsgrunnlagTjeneste;

public class KalkulatorSimuleringTjeneste implements KalkulatorSimuleringInterface {

    @Override
    public FordelingGrunnlag simulerRefusjonskrav(BeregningsgrunnlagInput input) {
        return new RefusjonsgrunnlagTjeneste().opprettFordelingGrunnlag(input)
                .map(RefusjonsgrunnlagTjeneste.RefusjonsvurderingResultat::fordelingGrunnlag)
                .orElseGet(() -> new FordelingGrunnlag(List.of()));
    }
}
