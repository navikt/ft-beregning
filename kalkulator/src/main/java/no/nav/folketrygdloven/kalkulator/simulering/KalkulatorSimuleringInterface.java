package no.nav.folketrygdloven.kalkulator.simulering;

import no.nav.folketrygdloven.kalkulator.input.BeregningsgrunnlagInput;
import no.nav.folketrygdloven.kalkulator.modell.refusjon.FordelingGrunnlag;

public interface KalkulatorSimuleringInterface {

    /**
     * Simulerer refusjonskrav uten å periodisere eller endre input.
     *
     * @param input Input til simuleringen
     * @return Fordelingsgrunnlag med refusjonsperioder ut fra input
     */
    FordelingGrunnlag simulerRefusjonskrav(BeregningsgrunnlagInput input);
}
