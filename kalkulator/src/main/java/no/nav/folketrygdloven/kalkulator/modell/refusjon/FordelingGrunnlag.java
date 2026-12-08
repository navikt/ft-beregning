package no.nav.folketrygdloven.kalkulator.modell.refusjon;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

import no.nav.folketrygdloven.kalkulator.modell.typer.Arbeidsgiver;
import no.nav.folketrygdloven.kalkulator.modell.typer.InternArbeidsforholdRefDto;
import no.nav.folketrygdloven.kalkulus.kodeverk.RefusjonKilde;

/**
 * Grunnlag som inneholder informasjon om fordeling av beregningsgrunnlaget
 * (kun refusjon oktober 2026, på sikt er tanken gradering og utbetalingsperioder)
 */
public record FordelingGrunnlag(List<Refusjonsandel> refusjonsandeler) {

    public FordelingGrunnlag {
        refusjonsandeler = Collections.unmodifiableList(new ArrayList<>(refusjonsandeler));
        validerDomeneregler(refusjonsandeler);
    }

    public List<Refusjonsandel> hentGjeldendeAndeler() {
        var saksbehandlerAndeler = refusjonsandeler.stream()
            .filter(andel -> andel.kilde().equals(RefusjonKilde.SAKSBEHANDLER))
            .toList();
        var gjeldendeAndeler = new ArrayList<>(saksbehandlerAndeler);
        gjeldendeAndeler.addAll(hentIMAndelerUtenSbhAndelForSammeArbeidsgiver(saksbehandlerAndeler));
        return gjeldendeAndeler;
    }

    private List<Refusjonsandel> hentIMAndelerUtenSbhAndelForSammeArbeidsgiver(List<Refusjonsandel> saksbehandlerAndeler) {
        return refusjonsandeler.stream()
            .filter(andel -> andel.kilde().equals(RefusjonKilde.INNTEKTSMELDING))
            .filter(andel -> saksbehandlerAndeler.stream()
                .noneMatch(saksbehandlerAndel -> saksbehandlerAndel.arbeidsgiver().equals(andel.arbeidsgiver())
                    && saksbehandlerAndel.arbeidsforholdRef().equals(andel.arbeidsforholdRef())))
            .toList();
    }

    @Override
    public String toString() {
        return "FordelingGrunnlagDto[refusjonsandeler=" + refusjonsandeler + "]";
    }

    private static void validerDomeneregler(List<Refusjonsandel> refusjonsandeler) {
        var nøkler = new HashSet<RefusjonsandelNøkkel>();
        for (var andel : refusjonsandeler) {
            var nøkkel = new RefusjonsandelNøkkel(andel.arbeidsgiver(), andel.arbeidsforholdRef(), andel.kilde());
            if (!nøkler.add(nøkkel)) {
                throw new IllegalArgumentException("Flere refusjonsandeler med samme arbeidsgiver, arbeidsforholdsreferanse og kilde.");
            }
        }
    }

    private record RefusjonsandelNøkkel(Arbeidsgiver arbeidsgiver, InternArbeidsforholdRefDto arbeidsforholdRef, RefusjonKilde kilde) {
    }
}
