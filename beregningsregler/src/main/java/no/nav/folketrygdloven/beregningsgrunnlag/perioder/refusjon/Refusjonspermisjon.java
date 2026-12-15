package no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon;

import static no.nav.fpsak.tidsserie.LocalDateInterval.TIDENES_ENDE;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.Periode;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Permisjon;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Permisjonstype;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Refusjonskrav;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Yrkesaktivitet;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Ytelsestype;
import no.nav.fpsak.tidsserie.LocalDateInterval;
import no.nav.fpsak.tidsserie.LocalDateSegment;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.fpsak.tidsserie.StandardCombinators;

// TODO Denne bør overta for FinnFørsteDagEtterPermisjon.finn
final class Refusjonspermisjon {

    private static final Set<Ytelsestype> K9_YTELSER = Set.of(Ytelsestype.OMSORGSPENGER, Ytelsestype.OPPLÆRINGSPENGER,
        Ytelsestype.PLEIEPENGER_SYKT_BARN, Ytelsestype.PLEIEPENGER_NÆRSTÅENDE);
    private static final Set<Ytelsestype> YTELSER_FOR_FORELDREPENGEPERMISJON = Set.of(Ytelsestype.FORELDREPENGER,
        Ytelsestype.SVANGERSKAPSPENGER, Ytelsestype.PLEIEPENGER_SYKT_BARN, Ytelsestype.PLEIEPENGER_NÆRSTÅENDE);

    private Refusjonspermisjon() {
    }

    static Optional<LocalDate> finnFørsteDagEtterPermisjon(RefusjonsgrunnlagModell input,
                                                         Refusjonskrav krav, LocalDate ansettelsesstart) {
        var permisjon = krav.yrkesaktiviteter().stream()
            .map(a -> finnPermisjonOver14Dager(input, a))
            .reduce((a, b) -> a.intersection(b, StandardCombinators::alwaysTrueForMatch))
            .orElse(LocalDateTimeline.empty());
        var beregningstidspunkt = input.skjæringstidspunkt().minusDays(1);
        var periode = permisjon.getLocalDateIntervals().stream().filter(p -> p.contains(beregningstidspunkt)).findFirst();
        if (periode.isEmpty()) {
            return Optional.of(ansettelsesstart);
        }
        var tom = periode.get().getTomDato();
        return tom.equals(TIDENES_ENDE) ? Optional.empty() : Optional.of(tom.plusDays(1));
    }

    private static LocalDateTimeline<Boolean> finnPermisjonOver14Dager(RefusjonsgrunnlagModell input, Yrkesaktivitet aktivitet) {
        var permisjoner = aktivitet.permisjoner().stream()
            .filter(p -> p.prosentsats().compareTo(BigDecimal.valueOf(100)) >= 0)
            .map(p -> justerEtterYtelser(input, p))
            .reduce(LocalDateTimeline::crossJoin).orElse(LocalDateTimeline.empty());
        var innenforAnsettelse = permisjoner.intersection(tidslinje(aktivitet.ansettelsesperioder()));
        return new LocalDateTimeline<>(komprimerOverHelg(innenforAnsettelse).compress().stream()
            .filter(s -> s.getLocalDateInterval().days() > 14).toList());
    }

    private static LocalDateTimeline<Boolean> justerEtterYtelser(RefusjonsgrunnlagModell input, Permisjon permisjon) {
        var resultat = tidslinje(List.of(permisjon.periode()));
        Set<Ytelsestype> ytelser;
        if (permisjon.type() == Permisjonstype.PERMISJON_MED_FORELDREPENGER) {
            ytelser = YTELSER_FOR_FORELDREPENGEPERMISJON;
            resultat = resultat.disjoint(new LocalDateTimeline<>(input.skjæringstidspunkt(), TIDENES_ENDE, true));
        } else if (permisjon.type() == Permisjonstype.VELFERDSPERMISJON
            || permisjon.type() == Permisjonstype.ANNEN_PERMISJON_LOVFESTET) {
            ytelser = K9_YTELSER;
        } else {
            return resultat;
        }
        for (var type : ytelser) {
            var ytelsesperioder = input.ytelser().stream().filter(y -> y.type() == type)
                .map(RefusjonsgrunnlagModell.Ytelse::periode).toList();
            resultat = resultat.disjoint(komprimerOverHelg(tidslinje(ytelsesperioder)));
        }
        return resultat;
    }

    private static LocalDateTimeline<Boolean> tidslinje(List<Periode> perioder) {
        return new LocalDateTimeline<>(perioder.stream()
            .map(p -> new LocalDateSegment<>(p.getFom(), p.getTom(), true)).toList(),
            StandardCombinators::alwaysTrueForMatch);
    }

    private static LocalDateTimeline<Boolean> komprimerOverHelg(LocalDateTimeline<Boolean> tidslinje) {
        List<LocalDateSegment<Boolean>> segmenter = new ArrayList<>();
        for (var segment : tidslinje.compress().segmenter()) {
            if (!segmenter.isEmpty()) {
                var forrige = segmenter.getLast();
                var helgMellom = forrige.getTom().getDayOfWeek() == DayOfWeek.FRIDAY
                    && segment.getFom().toEpochDay() - forrige.getTom().toEpochDay() == 3;
                if (forrige.getLocalDateInterval().abuts(segment.getLocalDateInterval()) || helgMellom) {
                    segmenter.set(segmenter.size() - 1, new LocalDateSegment<>(
                        new LocalDateInterval(forrige.getFom(), segment.getTom()), true));
                    continue;
                }
            }
            segmenter.add(segment);
        }
        return new LocalDateTimeline<>(segmenter);
    }
}
