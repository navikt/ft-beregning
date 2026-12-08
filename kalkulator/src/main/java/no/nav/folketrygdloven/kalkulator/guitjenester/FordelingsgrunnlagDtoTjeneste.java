package no.nav.folketrygdloven.kalkulator.guitjenester;

import java.util.Objects;
import java.util.Optional;

import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningsgrunnlagDto;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningsgrunnlagPrStatusOgAndelDto;
import no.nav.folketrygdloven.kalkulator.modell.refusjon.FordelingGrunnlag;
import no.nav.folketrygdloven.kalkulator.modell.refusjon.Refusjonsandel;
import no.nav.folketrygdloven.kalkulator.modell.refusjon.Refusjonsperiode;
import no.nav.folketrygdloven.kalkulator.modell.typer.Arbeidsgiver;
import no.nav.folketrygdloven.kalkulator.modell.typer.InternArbeidsforholdRefDto;
import no.nav.folketrygdloven.kalkulus.response.fordelingsgrunnlag.gui.FordelingGrunnlagDto;
import no.nav.folketrygdloven.kalkulus.response.fordelingsgrunnlag.gui.RefusjonsandelDto;
import no.nav.folketrygdloven.kalkulus.response.fordelingsgrunnlag.gui.RefusjonsperiodeDto;

public class FordelingsgrunnlagDtoTjeneste {

    public FordelingGrunnlagDto lagFordelingsgrunnlagDto(
        FordelingGrunnlag fordelingsgrunnlag) {
        return lagFordelingsgrunnlagDto(fordelingsgrunnlag, Optional.empty());
    }

    public FordelingGrunnlagDto lagFordelingsgrunnlagDto(
        FordelingGrunnlag fordelingsgrunnlag, Optional<BeregningsgrunnlagDto> beregningsgrunnlag) {
        var refusjonsandeler = fordelingsgrunnlag.hentGjeldendeAndeler().stream()
                .map(andel -> mapRefusjonsandel(andel, beregningsgrunnlag))
                .toList();
        return new FordelingGrunnlagDto(refusjonsandeler);
    }

    private static RefusjonsandelDto mapRefusjonsandel(
            Refusjonsandel andel, Optional<BeregningsgrunnlagDto> beregningsgrunnlag) {
        var refusjonsperioder = andel.refusjonsperioder().stream()
                .map(FordelingsgrunnlagDtoTjeneste::mapRefusjonsperiode)
                .toList();
        return new RefusjonsandelDto(
                andel.arbeidsgiver().getIdentifikator(),
                mapArbeidsforholdRef(andel.arbeidsforholdRef()),
                andel.kilde(),
                andel.journalpostId(),
                refusjonsperioder,
                erTilkommetAndel(andel, beregningsgrunnlag));
    }

    private static boolean erTilkommetAndel(Refusjonsandel refusjonsandel,
            Optional<BeregningsgrunnlagDto> beregningsgrunnlag) {
        var førstePeriode = beregningsgrunnlag
            .flatMap(bg -> bg.getBeregningsgrunnlagPerioder().stream().findFirst());
        if (førstePeriode.isEmpty()) {
            return false;
        }

        var matchendeAndel = førstePeriode.get().getBeregningsgrunnlagPrStatusOgAndelList().stream()
            .filter(andel -> gjelderSammeArbeidsforhold(andel, refusjonsandel))
            .findFirst();
        if (matchendeAndel.isEmpty()) {
            return true;
        }

        return BeregningsgrunnlagDtoUtil.erTilkommetAndel(matchendeAndel.get());
    }

    private static boolean gjelderSammeArbeidsforhold(BeregningsgrunnlagPrStatusOgAndelDto andel, Refusjonsandel refusjonsandel) {
        return Objects.equals(andel.getArbeidsgiver().map(Arbeidsgiver::getIdentifikator).orElse(null),
                refusjonsandel.arbeidsgiver().getIdentifikator())
            && Objects.equals(andel.getArbeidsforholdRef().map(InternArbeidsforholdRefDto::getReferanse).orElse(null),
                mapArbeidsforholdRef(refusjonsandel.arbeidsforholdRef()));
    }

    private static RefusjonsperiodeDto mapRefusjonsperiode(
            Refusjonsperiode periode) {
        return new RefusjonsperiodeDto(
                periode.periode().getFomDato(),
                periode.periode().getTomDato(),
                periode.refusjonPrMnd() == null ? null : ModellTyperMapper.beløpTilDto(periode.refusjonPrMnd()),
                periode.utfall(),
                periode.utfallÅrsak());
    }

    private static String mapArbeidsforholdRef(InternArbeidsforholdRefDto arbeidsforholdRef) {
        return arbeidsforholdRef == null ? null : arbeidsforholdRef.getReferanse();
    }

}
