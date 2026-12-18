package no.nav.folketrygdloven.kalkulator.adapter.vltilregelmodell.periodisering.refusjon;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.Periode;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.Arbeidsgiver;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Arbeidsforholdsinformasjon;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.ForenkletInntektsmelding;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Permisjon;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Permisjonstype;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Refusjonsendring;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Refusjonskrav;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Utbetalingsperiode;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Yrkesaktivitet;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Ytelse;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Ytelsestype;
import no.nav.folketrygdloven.kalkulator.adapter.vltilregelmodell.UtbetalingsgradTjeneste;
import no.nav.folketrygdloven.kalkulator.felles.FinnYrkesaktiviteterForBeregningTjeneste;
import no.nav.folketrygdloven.kalkulator.input.BeregningsgrunnlagInput;
import no.nav.folketrygdloven.kalkulator.input.UtbetalingsgradGrunnlag;
import no.nav.folketrygdloven.kalkulator.modell.iay.AktørYtelseDto;
import no.nav.folketrygdloven.kalkulator.modell.iay.InntektsmeldingAggregatDto;
import no.nav.folketrygdloven.kalkulator.modell.iay.InntektsmeldingDto;
import no.nav.folketrygdloven.kalkulator.modell.iay.YrkesaktivitetDto;
import no.nav.folketrygdloven.kalkulator.modell.iay.permisjon.PermisjonDto;
import no.nav.folketrygdloven.kalkulator.modell.svp.PeriodeMedUtbetalingsgradDto;
import no.nav.folketrygdloven.kalkulator.modell.typer.Aktivitetsgrad;
import no.nav.folketrygdloven.kalkulator.tid.Intervall;
import no.nav.folketrygdloven.kalkulus.kodeverk.YtelseType;

public final class MapRefusjonsgrunnlagFraVLTilRegel {

    private MapRefusjonsgrunnlagFraVLTilRegel() {
    }

    public static Optional<RefusjonsgrunnlagModell> map(BeregningsgrunnlagInput input) {
        return switch (input.getFagsakYtelseType()) {
            case FORELDREPENGER, SVANGERSKAPSPENGER, OMSORGSPENGER, PLEIEPENGER_SYKT_BARN,
                 OPPLÆRINGSPENGER, PLEIEPENGER_NÆRSTÅENDE -> Optional.of(mapGrunnlag(input));
            default -> Optional.empty();
        };
    }

    private static RefusjonsgrunnlagModell mapGrunnlag(BeregningsgrunnlagInput input) {
        var skjæringstidspunkt = input.getSkjæringstidspunktForBeregning();
        var yrkesaktiviteter = FinnYrkesaktiviteterForBeregningTjeneste.finnYrkesaktiviteter(
            input.getIayGrunnlag(), input.getBeregningsgrunnlagGrunnlag(), skjæringstidspunkt);
        var ytelser = input.getIayGrunnlag().getAktørYtelseFraRegister()
            .map(AktørYtelseDto::getAlleYtelser).orElse(Collections.emptyList()).stream()
            .map(y -> new Ytelse(mapPeriode(y.getPeriode()), mapYtelse(y.getYtelseType()))).toList();
        var utbetalingsgrunnlag = input.getYtelsespesifiktGrunnlag() instanceof UtbetalingsgradGrunnlag grunnlag ? grunnlag : null;
        var krav = input.getInntektsmeldinger().stream()
            .map(im -> {
                var aktiviteterForIm = yrkesaktiviteter.stream().filter(ya -> ya.gjelderFor(im))
                    .map(ya -> mapAktivitet(ya, utbetalingsgrunnlag)).toList();
                var utbetalingsperioder = utbetalingsgrunnlag == null ? List.<Utbetalingsperiode>of()
                    : UtbetalingsgradTjeneste.finnPerioderForArbeid(utbetalingsgrunnlag,
                        im.getArbeidsgiver(), im.getArbeidsforholdRef(), false).stream()
                        .flatMap(u -> u.getPeriodeMedUtbetalingsgrad().stream())
                        .map(MapRefusjonsgrunnlagFraVLTilRegel::mapUtbetalingsperiode).toList();
                var arbeidsgiver = im.getArbeidsgiver();
                var arbeidsforhold = new Arbeidsforholdsinformasjon(arbeidsgiver.getErVirksomhet()
                    ? Arbeidsgiver.medOrgnr(arbeidsgiver.getIdentifikator()) : Arbeidsgiver.medAktørId(arbeidsgiver.getIdentifikator()),
                    im.getArbeidsforholdRef().getReferanse());
                return new Refusjonskrav(arbeidsforhold,
                    im.getJournalpostId() == null ? null : im.getJournalpostId().getId(),
                    im.getRefusjonBeløpPerMnd() == null ? null : im.getRefusjonBeløpPerMnd().verdi(),
                    im.getRefusjonOpphører(), im.getStartDatoPermisjon().orElse(null),
                    im.getEndringerRefusjon().stream().map(e -> new Refusjonsendring(e.getFom(), e.getRefusjonsbeløp().verdi())).toList(),
                    aktiviteterForIm,
                    utbetalingsperioder);
            })
            .toList();
        var utbetalingsperioder = utbetalingsgrunnlag == null ? List.<Utbetalingsperiode>of()
            : utbetalingsgrunnlag.getUtbetalingsgradPrAktivitet().stream()
                .flatMap(u -> u.getPeriodeMedUtbetalingsgrad().stream())
                .map(MapRefusjonsgrunnlagFraVLTilRegel::mapUtbetalingsperiode).toList();
        var alleInntektsmeldinger = input.getIayGrunnlag().getInntektsmeldinger()
            .map(InntektsmeldingAggregatDto::getAlleInntektsmeldinger).orElse(List.of()).stream()
            .map(MapRefusjonsgrunnlagFraVLTilRegel::mapForenkletInntektsmelding).toList();
        return new RefusjonsgrunnlagModell(krav, skjæringstidspunkt,
            Ytelsestype.valueOf(input.getFagsakYtelseType().name()), ytelser, alleInntektsmeldinger, utbetalingsperioder,
            utbetalingsgrunnlag != null);
    }

    private static ForenkletInntektsmelding mapForenkletInntektsmelding(InntektsmeldingDto im) {
        var arbeidsgiver = im.getArbeidsgiver();
        return new ForenkletInntektsmelding(arbeidsgiver.getErVirksomhet()
            ? Arbeidsgiver.medOrgnr(arbeidsgiver.getIdentifikator()) : Arbeidsgiver.medAktørId(arbeidsgiver.getIdentifikator()),
            im.getStartDatoPermisjon().orElse(null),
            im.getRefusjonBeløpPerMnd() == null ? null : im.getRefusjonBeløpPerMnd().verdi(),
            im.getMottattDato(), im.getJournalpostId() == null ? null : im.getJournalpostId().getId(),
            im.getEndringerRefusjon().stream().map(e -> new Refusjonsendring(e.getFom(), e.getRefusjonsbeløp().verdi())).toList());
    }

    private static Yrkesaktivitet mapAktivitet(YrkesaktivitetDto aktivitet, UtbetalingsgradGrunnlag grunnlag) {
        return new Yrkesaktivitet(
            aktivitet.getAlleAnsettelsesperioder().stream().map(a -> mapPeriode(a.getPeriode())).toList(),
            aktivitet.getPermisjoner().stream().map(MapRefusjonsgrunnlagFraVLTilRegel::mapPermisjon).toList(),
            grunnlag == null ? List.of() : grunnlag.finnUtbetalingsgraderForArbeid(
                aktivitet.getArbeidsgiver(), aktivitet.getArbeidsforholdRef()).stream()
                .map(MapRefusjonsgrunnlagFraVLTilRegel::mapUtbetalingsperiode).toList());
    }

    private static Permisjon mapPermisjon(PermisjonDto permisjon) {
        var type = permisjon.getPermisjonsbeskrivelseType() == null ? Permisjonstype.ANNEN
            : switch (permisjon.getPermisjonsbeskrivelseType()) {
                case PERMISJON_MED_FORELDREPENGER -> Permisjonstype.PERMISJON_MED_FORELDREPENGER;
                case VELFERDSPERMISJON -> Permisjonstype.VELFERDSPERMISJON;
                case ANNEN_PERMISJON_LOVFESTET -> Permisjonstype.ANNEN_PERMISJON_LOVFESTET;
                default -> Permisjonstype.ANNEN;
            };
        return new Permisjon(mapPeriode(permisjon.getPeriode()), permisjon.getProsentsats().verdi(), type);
    }

    private static Ytelsestype mapYtelse(YtelseType type) {
        return switch (type) {
            case FORELDREPENGER, SVANGERSKAPSPENGER, OMSORGSPENGER, PLEIEPENGER_SYKT_BARN,
                 OPPLÆRINGSPENGER, PLEIEPENGER_NÆRSTÅENDE -> Ytelsestype.valueOf(type.name());
            default -> Ytelsestype.ANNEN;
        };
    }

    private static Utbetalingsperiode mapUtbetalingsperiode(PeriodeMedUtbetalingsgradDto periode) {
        return new Utbetalingsperiode(mapPeriode(periode.getPeriode()),
            periode.getUtbetalingsgrad() == null ? null : periode.getUtbetalingsgrad().verdi(),
            periode.getAktivitetsgrad().map(Aktivitetsgrad::verdi).orElse(null));
    }

    private static Periode mapPeriode(Intervall periode) {
        return new Periode(periode.getFomDato(), periode.getTomDato());
    }
}
