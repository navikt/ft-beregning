package no.nav.folketrygdloven.kalkulator.steg.refusjon;

import static no.nav.fpsak.tidsserie.LocalDateInterval.TIDENES_ENDE;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;

import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.Periode;
import no.nav.folketrygdloven.kalkulator.adapter.vltilregelmodell.periodisering.FinnAnsettelsesPeriode;
import no.nav.folketrygdloven.kalkulator.felles.FinnYrkesaktiviteterForBeregningTjeneste;
import no.nav.folketrygdloven.kalkulator.input.BeregningsgrunnlagInput;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BGAndelArbeidsforholdDto;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningsgrunnlagDto;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningsgrunnlagPeriodeDto;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningsgrunnlagPrStatusOgAndelDto;
import no.nav.folketrygdloven.kalkulator.modell.refusjon.FordelingGrunnlag;
import no.nav.folketrygdloven.kalkulator.modell.refusjon.Refusjonsandel;
import no.nav.folketrygdloven.kalkulator.modell.refusjon.Refusjonsperiode;
import no.nav.folketrygdloven.kalkulator.modell.typer.Beløp;
import no.nav.folketrygdloven.kalkulator.modell.typer.Refusjon;
import no.nav.folketrygdloven.kalkulus.kodeverk.AktivitetStatus;
import no.nav.folketrygdloven.kalkulus.kodeverk.AndelKilde;
import no.nav.folketrygdloven.kalkulus.kodeverk.OpptjeningAktivitetType;
import no.nav.folketrygdloven.kalkulus.kodeverk.PeriodeÅrsak;
import no.nav.folketrygdloven.kalkulus.kodeverk.RefusjonKilde;
import no.nav.folketrygdloven.kalkulus.kodeverk.RefusjonUtfall;
import no.nav.folketrygdloven.kalkulus.kodeverk.Utfall;

public final class PeriodiserBeregningsgrunnlagForRefusjon {

    private PeriodiserBeregningsgrunnlagForRefusjon() {
    }

    public static BeregningsgrunnlagDto periodiser(BeregningsgrunnlagInput input, FordelingGrunnlag fordelingGrunnlag) {
        var eksisterendeBeregningsgrunnlag = Objects.requireNonNull(input.getBeregningsgrunnlag(), "Beregningsgrunnlag må være satt.");
        var skjæringstidspunkt = eksisterendeBeregningsgrunnlag.getSkjæringstidspunkt();
        var gjeldendeRefusjonAndeler = fordelingGrunnlag.hentGjeldendeAndeler();
        var periodeÅrsakerPerDato = finnPeriodeÅrsaker(gjeldendeRefusjonAndeler);
        var grunnlagBuilder = BeregningsgrunnlagDto.builder(eksisterendeBeregningsgrunnlag).fjernAllePerioder();

        eksisterendeBeregningsgrunnlag.getBeregningsgrunnlagPerioder()
            .stream()
            .flatMap(periode -> periodiserPeriode(input, periode, gjeldendeRefusjonAndeler, periodeÅrsakerPerDato, skjæringstidspunkt).stream())
            .forEach(grunnlagBuilder::leggTilBeregningsgrunnlagPeriode);

        return grunnlagBuilder.build();
    }

    private static Map<LocalDate, List<PeriodeÅrsak>> finnPeriodeÅrsaker(List<Refusjonsandel> gjeldendeAndeler) {
        var periodeÅrsakerPerDato = new TreeMap<LocalDate, List<PeriodeÅrsak>>();
        gjeldendeAndeler.stream().map(Refusjonsandel::refusjonsperioder).forEach(refusjonsperioder -> {
            refusjonsperioder.forEach(PeriodiserBeregningsgrunnlagForRefusjon::validerRefusjonsperiode);
            var sortertePerioder = refusjonsperioder.stream().sorted(Comparator.comparing(periode -> periode.periode().getFomDato())).toList();
            validerIngenOverlapp(sortertePerioder);
            leggTilPeriodeÅrsaker(sortertePerioder, periodeÅrsakerPerDato);
        });
        return periodeÅrsakerPerDato;
    }

    private static void leggTilPeriodeÅrsaker(List<Refusjonsperiode> refusjonsperioder, Map<LocalDate, List<PeriodeÅrsak>> periodeÅrsakerPerDato) {
        for (var indeks = 0; indeks < refusjonsperioder.size(); indeks++) {
            var refusjonsperiode = refusjonsperioder.get(indeks);
            var periode = refusjonsperiode.periode();
            if (!(indeks == 0 && refusjonsperiode.refusjonPrMnd().erNullEller0())) {
                periodeÅrsakerPerDato.computeIfAbsent(periode.getFomDato(), _ -> new ArrayList<>()).add(utledÅrsak(refusjonsperiode));
            }
            if (periode.getTomDato().isBefore(TIDENES_ENDE)) {
                var dagenEtter = periode.getTomDato().plusDays(1);
                var erSistePeriode = indeks + 1 == refusjonsperioder.size();
                if (erSistePeriode || refusjonsperioder.get(indeks + 1).periode().getFomDato().isAfter(dagenEtter)) {
                    periodeÅrsakerPerDato.computeIfAbsent(dagenEtter, _ -> new ArrayList<>()).add(PeriodeÅrsak.REFUSJON_OPPHØRER);
                }
            }
        }
    }

    private static List<BeregningsgrunnlagPeriodeDto.Builder> periodiserPeriode(BeregningsgrunnlagInput input,
                                                                                BeregningsgrunnlagPeriodeDto opprinneligPeriode,
                                                                                List<Refusjonsandel> gjeldendeAndeler,
                                                                                Map<LocalDate, List<PeriodeÅrsak>> periodeÅrsakerPerDato,
                                                                                LocalDate skjæringstidspunkt) {
        var refusjonsandelerPerAndelsnummer = finnMatchendeAndeler(opprinneligPeriode, gjeldendeAndeler);
        var periodestartdatoer = finnPeriodestartdatoer(opprinneligPeriode, periodeÅrsakerPerDato);
        return periodestartdatoer.stream().map(periodeFom -> {
            var nestePeriodestartdato = periodestartdatoer.higher(periodeFom);
            var periodeTom =
                nestePeriodestartdato == null ? opprinneligPeriode.getBeregningsgrunnlagPeriodeTom() : nestePeriodestartdato.minusDays(1);
            return lagPeriode(input, opprinneligPeriode, periodeFom, periodeTom, refusjonsandelerPerAndelsnummer, gjeldendeAndeler,
                periodeÅrsakerPerDato, skjæringstidspunkt);
        }).toList();
    }

    private static Map<Long, List<Refusjonsandel>> finnMatchendeAndeler(BeregningsgrunnlagPeriodeDto opprinneligPeriode,
                                                                        List<Refusjonsandel> gjeldendeAndeler) {
        var refusjonsandelerPerAndelsnummer = new HashMap<Long, List<Refusjonsandel>>();
        gjeldendeAndeler.forEach(refusjonsandel -> {
            // Som den gamle inputmapperen: uspesifisert IM-ref treffer første andel, spesifisert ref krever likhet.
            opprinneligPeriode.getBeregningsgrunnlagPrStatusOgAndelList().stream()
                .filter(bgAndel -> matcherRefusjonsandel(bgAndel, refusjonsandel))
                .findFirst()
                .ifPresent(
                    bgAndel -> refusjonsandelerPerAndelsnummer.computeIfAbsent(bgAndel.getAndelsnr(), _ -> new ArrayList<>()).add(refusjonsandel));
        });
        return refusjonsandelerPerAndelsnummer;
    }

    private static TreeSet<LocalDate> finnPeriodestartdatoer(BeregningsgrunnlagPeriodeDto opprinneligPeriode,
                                                             Map<LocalDate, List<PeriodeÅrsak>> periodeÅrsakerPerDato) {
        var periodestartdatoer = new TreeSet<LocalDate>();
        periodestartdatoer.add(opprinneligPeriode.getBeregningsgrunnlagPeriodeFom());
        periodeÅrsakerPerDato.keySet().stream().filter(opprinneligPeriode.getPeriode()::inkluderer).forEach(periodestartdatoer::add);
        return periodestartdatoer;
    }

    private static BeregningsgrunnlagPeriodeDto.Builder lagPeriode(BeregningsgrunnlagInput input,
                                                                   BeregningsgrunnlagPeriodeDto opprinneligPeriode,
                                                                   LocalDate periodeFom,
                                                                   LocalDate periodeTom,
                                                                   Map<Long, List<Refusjonsandel>> refusjonsandelerPerAndelsnummer,
                                                                   List<Refusjonsandel> gjeldendeAndeler,
                                                                   Map<LocalDate, List<PeriodeÅrsak>> periodeÅrsakerPerDato,
                                                                   LocalDate skjæringstidspunkt) {
        var periodeBuilder = BeregningsgrunnlagPeriodeDto.kopier(opprinneligPeriode)
            .fjernAlleBeregningsgrunnlagPrStatusOgAndeler()
            .medBeregningsgrunnlagPeriode(periodeFom, periodeTom);
        if (!periodeFom.equals(skjæringstidspunkt)) {
            periodeBuilder.leggTilPeriodeÅrsaker(periodeÅrsakerPerDato.getOrDefault(periodeFom, List.of()));
        }
        //Eksisterende bgandel kopieres med oppdatert refusjon, hvis ingen endring blir refusjonen uendret
        opprinneligPeriode.getBeregningsgrunnlagPrStatusOgAndelList().stream()
            .map(bgAndel -> kopierAndelMedRefusjon(bgAndel, refusjonsandelerPerAndelsnummer, periodeFom))
            .forEach(periodeBuilder::leggTilBeregningsgrunnlagPrStatusOgAndel);
        //Hvis refusjonsandel ikke finnes fra før, opprettes ny bgAndel med ny refusjon
        gjeldendeAndeler.stream()
            .filter(refusjonsandel -> refusjonsandelerPerAndelsnummer.values().stream()
                .noneMatch(refusjonPerAndelsnummer -> refusjonPerAndelsnummer.contains(refusjonsandel)))
            .map(refusjonsandel -> lagNyAndel(input, refusjonsandel, periodeFom, skjæringstidspunkt))
            .forEach(nyAndel -> nyAndel.ifPresent(periodeBuilder::leggTilBeregningsgrunnlagPrStatusOgAndel));

        // Andelsbuilderen summerer brutto på nytt. Periodens øvrige beregningsdata skal beholdes.
        return periodeBuilder.medBruttoPrÅr(opprinneligPeriode.getBruttoPrÅr());
    }

    private static BeregningsgrunnlagPrStatusOgAndelDto.Builder kopierAndelMedRefusjon(BeregningsgrunnlagPrStatusOgAndelDto bgAndel,
                                                                                       Map<Long, List<Refusjonsandel>> refusjonsandelerPerAndelsnummer,
                                                                                       LocalDate periodeFom) {
        var andelBuilder = BeregningsgrunnlagPrStatusOgAndelDto.kopier(bgAndel);
        var matchendeRefusjonsandeler = refusjonsandelerPerAndelsnummer.getOrDefault(bgAndel.getAndelsnr(), List.of());
        if (!matchendeRefusjonsandeler.isEmpty()) {
            var refusjonskrav = finnRefusjonskrav(matchendeRefusjonsandeler, periodeFom);
            var arbeidsforholdBuilder = andelBuilder.getBgAndelArbeidsforholdDtoBuilder();
            arbeidsforholdBuilder.medRefusjon(lagRefusjon(refusjonskrav, bgAndel.getBgAndelArbeidsforhold().orElseThrow().getRefusjon()));
            andelBuilder.medBGAndelArbeidsforhold(arbeidsforholdBuilder);
        }
        return andelBuilder;
    }

    private static Optional<BeregningsgrunnlagPrStatusOgAndelDto.Builder> lagNyAndel(BeregningsgrunnlagInput input,
                                                                                     Refusjonsandel refusjonsandel,
                                                                                     LocalDate periodeFom,
                                                                                     LocalDate skjæringstidspunkt) {
        var refusjonskrav = finnRefusjonskrav(List.of(refusjonsandel), periodeFom);
        if (refusjonskrav.beløpPrÅr().compareTo(Beløp.ZERO) <= 0) {
            return Optional.empty();
        }
        var arbeidsperiode = finnArbeidsperiode(input, refusjonsandel);
        if (arbeidsperiode.filter(periode -> periode.getTom().isBefore(skjæringstidspunkt)).isPresent()) {
            return Optional.empty();
        }
        var arbeidsforholdBuilder = BGAndelArbeidsforholdDto.builder()
            .medArbeidsgiver(refusjonsandel.arbeidsgiver())
            .medArbeidsforholdRef(refusjonsandel.arbeidsforholdRef())
            .medRefusjon(lagRefusjon(refusjonskrav, Optional.empty()));
        arbeidsperiode.ifPresent(periode -> arbeidsforholdBuilder.medArbeidsperiodeFom(periode.getFom()).medArbeidsperiodeTom(periode.getTom()));
        return Optional.of(BeregningsgrunnlagPrStatusOgAndelDto.ny()
            .medBGAndelArbeidsforhold(arbeidsforholdBuilder)
            .medKilde(AndelKilde.PROSESS_PERIODISERING)
            .medAktivitetStatus(AktivitetStatus.ARBEIDSTAKER)
            .medArbforholdType(OpptjeningAktivitetType.ARBEID));
    }

    private static Optional<Periode> finnArbeidsperiode(BeregningsgrunnlagInput input, Refusjonsandel refusjonsandel) {
        var skjæringstidspunkt = input.getSkjæringstidspunktForBeregning();
        var ansettelsesperioder = FinnYrkesaktiviteterForBeregningTjeneste.finnYrkesaktiviteter(input.getIayGrunnlag(),
                input.getBeregningsgrunnlagGrunnlag(), skjæringstidspunkt).stream()
            .filter(yrkesaktivitet -> yrkesaktivitet.gjelderFor(refusjonsandel.arbeidsgiver(), refusjonsandel.arbeidsforholdRef()))
            .flatMap(yrkesaktivitet -> yrkesaktivitet.getAlleAnsettelsesperioder().stream())
            .toList();
        return FinnAnsettelsesPeriode.finnMinMaksPeriode(ansettelsesperioder, skjæringstidspunkt);
    }

    private static Refusjonskrav finnRefusjonskrav(List<Refusjonsandel> refusjonsandeler, LocalDate dato) {
        return refusjonsandeler.stream()
            .flatMap(andel -> andel.refusjonsperioder().stream()
                .filter(periode -> periode.periode().inkluderer(dato))
                .map(periode -> new Refusjonskrav(periode, andel.kilde())))
            .reduce((_, _) -> {
                throw new IllegalArgumentException("Overlappende refusjonsperioder treffer samme BG-andel.");
            })
            .orElseGet(() -> new Refusjonskrav(null, finnRefusjonKilde(refusjonsandeler)));
    }

    private static Refusjon lagRefusjon(Refusjonskrav nyttRefusjonskrav, Optional<Refusjon> eksisterendeRefusjonBgAndel) {
        var nyttRefusjonsbeløpPrÅr = nyttRefusjonskrav.beløpPrÅr();
        var skalNullstilles = nyttRefusjonskrav.skalNullstille();
        var fordeltRefusjonBeløp = videreførEllerNullstill(eksisterendeRefusjonBgAndel.map(Refusjon::getFordeltRefusjonPrÅr), skalNullstilles);
        var manueltFordeltRefusjon = videreførEllerNullstill(eksisterendeRefusjonBgAndel.map(Refusjon::getManueltFordeltRefusjonPrÅr),
            skalNullstilles);
        var hjemmel = eksisterendeRefusjonBgAndel.map(Refusjon::getHjemmelForRefusjonskravfrist).orElse(null);

        return switch (nyttRefusjonskrav.kilde()) {
            case INNTEKTSMELDING -> new Refusjon(nyttRefusjonsbeløpPrÅr,
                videreførEllerNullstill(eksisterendeRefusjonBgAndel.map(Refusjon::getSaksbehandletRefusjonPrÅr), skalNullstilles),
                fordeltRefusjonBeløp, manueltFordeltRefusjon, hjemmel, nyttRefusjonskrav.utfall());
            case SAKSBEHANDLER -> new Refusjon(eksisterendeRefusjonBgAndel.map(Refusjon::getRefusjonskravPrÅr).orElse(null),
                skalNullstilles ? Beløp.ZERO : nyttRefusjonsbeløpPrÅr, fordeltRefusjonBeløp, manueltFordeltRefusjon, hjemmel,
                nyttRefusjonskrav.utfall());
        };
    }

    private static PeriodeÅrsak utledÅrsak(Refusjonsperiode periode) {
        if (periode.utfall() == RefusjonUtfall.AVSLÅTT) {
            return PeriodeÅrsak.REFUSJON_AVSLÅTT;
        }
        return periode.refusjonPrMnd().erNullEller0() ? PeriodeÅrsak.REFUSJON_OPPHØRER : PeriodeÅrsak.ENDRING_I_REFUSJONSKRAV;
    }

    private static boolean matcherRefusjonsandel(BeregningsgrunnlagPrStatusOgAndelDto bgAndel, Refusjonsandel refusjonsandel) {
        if (bgAndel.getArbeidsgiver().filter(refusjonsandel.arbeidsgiver()::equals).isEmpty()) {
            return false;
        }
        var arbeidsforholdRef = refusjonsandel.arbeidsforholdRef();
        return !arbeidsforholdRef.gjelderForSpesifiktArbeidsforhold() || bgAndel.getArbeidsforholdRef().filter(arbeidsforholdRef::equals).isPresent();
    }

    private static RefusjonKilde finnRefusjonKilde(List<Refusjonsandel> refusjonsandeler) {
        return refusjonsandeler.stream()
            .map(Refusjonsandel::kilde)
            .filter(RefusjonKilde.SAKSBEHANDLER::equals)
            .findFirst()
            .orElse(RefusjonKilde.INNTEKTSMELDING);
    }

    private static Beløp videreførEllerNullstill(Optional<Beløp> beløp, boolean skalNullstille) {
        return beløp.map(b -> skalNullstille ? Beløp.ZERO : b).orElse(null);
    }

    private static void validerRefusjonsperiode(Refusjonsperiode periode) {
        if (periode.utfall() == null) {
            throw new IllegalArgumentException("Refusjonsperioden mangler utfall.");
        }
        if (periode.refusjonPrMnd() == null || periode.refusjonPrMnd().compareTo(Beløp.ZERO) < 0) {
            throw new IllegalArgumentException("Refusjonsperioden må ha et ikke-negativt månedsbeløp.");
        }
    }

    private static void validerIngenOverlapp(List<Refusjonsperiode> sortertePerioder) {
        for (var indeks = 1; indeks < sortertePerioder.size(); indeks++) {
            var forrigePeriode = sortertePerioder.get(indeks - 1);
            var periode = sortertePerioder.get(indeks);
            if (forrigePeriode.periode().overlapper(periode.periode())) {
                throw new IllegalArgumentException("Refusjonsperioder innen samme refusjonsandel kan ikke overlappe.");
            }
        }
    }

    private record Refusjonskrav(Refusjonsperiode periode, RefusjonKilde kilde) {
        Beløp beløpPrÅr() {
            return periode == null ? Beløp.ZERO : periode.refusjonPrMnd().multipliser(12);
        }

        Utfall utfall() {
            return periode == null ? Utfall.UDEFINERT : mapUtfall();
        }

        private Utfall mapUtfall() {
            return switch (periode.utfall()) {
                case INNVILGET, REDUSERT -> Utfall.GODKJENT;
                case AVSLÅTT -> Utfall.UNDERKJENT;
                case IKKE_VURDERT -> Utfall.UDEFINERT;
            };
        }

        boolean skalNullstille() {
            return beløpPrÅr().erNullEller0() || utfall() == Utfall.UNDERKJENT;
        }
    }
}
