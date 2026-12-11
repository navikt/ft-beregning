package no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon;

import static no.nav.fpsak.tidsserie.LocalDateInterval.TIDENES_ENDE;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon.FastsettRefusjonsgrunnlagRegel.RefusjonsgrunnlagProsesstruktur;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.Periode;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Kravperioder;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Refusjonsendring;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Refusjonskrav;
import no.nav.fpsak.nare.doc.RuleDocumentation;
import no.nav.fpsak.nare.evaluation.Evaluation;
import no.nav.fpsak.nare.specification.LeafSpecification;
import no.nav.fpsak.tidsserie.LocalDateSegment;
import no.nav.fpsak.tidsserie.LocalDateTimeline;
import no.nav.fpsak.tidsserie.StandardCombinators;

@RuleDocumentation(PeriodiserRefusjonskrav.ID)
public class PeriodiserRefusjonskrav extends LeafSpecification<RefusjonsgrunnlagProsesstruktur> {

    static final String ID = FastsettRefusjonsgrunnlagRegel.ID + ".5";
    static final String BESKRIVELSE = "Periodiser refusjonskrav etter endringer, gyldige perioder og opphør";

    public PeriodiserRefusjonskrav() {
        super(ID, BESKRIVELSE);
    }

    @Override
    public Evaluation evaluate(RefusjonsgrunnlagProsesstruktur prosesstruktur) {
        prosesstruktur.kravgrunnlag().forEach(g -> g.kravperioder = periodiser(g.krav, g.startdato, g.gyldigePerioder));
        var resultat = ja();
        resultat.setEvaluationProperty("kravperioder", prosesstruktur.kravgrunnlag().stream().map(g -> g.kravperioder).toList());
        return resultat;
    }

    private static List<Kravperioder> periodiser(Refusjonskrav krav, LocalDate startdato, List<Periode> gyldigePerioder) {
        if (gyldigePerioder.isEmpty()) {
            return List.of();
        }
        var endringer = finnEndringer(krav, startdato, gyldigePerioder);
        var segmenter = endringer.entrySet().stream()
            .map(e -> new LocalDateSegment<>(e.getKey(), TIDENES_ENDE, e.getValue())).toList();
        var endringRefusjonTidslinje = new LocalDateTimeline<>(segmenter, StandardCombinators::coalesceRightHandSide);
        var gyldigTidslinje = new LocalDateTimeline<>(gyldigePerioder.stream()
            .map(p -> LocalDateSegment.emptySegment(p.getFom(), p.getTom())).toList());
        return endringRefusjonTidslinje.intersection(gyldigTidslinje)
            .combine(new LocalDateSegment<>(startdato, TIDENES_ENDE, BigDecimal.ZERO),
                StandardCombinators::sum, LocalDateTimeline.JoinStyle.RIGHT_JOIN)
            .compress().stream()
            .map(s -> new Kravperioder(new Periode(s.getFom(), s.getTom()), s.getValue())).toList();
    }

    private static Map<LocalDate, BigDecimal> finnEndringer(Refusjonskrav krav, LocalDate startdato, List<Periode> gyldigePerioder) {
        Map<LocalDate, BigDecimal> endringer = new TreeMap<>();
        endringer.put(startdato, Optional.ofNullable(krav.refusjonPerMnd()).orElse(BigDecimal.ZERO));
        krav.endringer().stream().sorted(Comparator.comparing(Refusjonsendring::fom))
            .forEach(endring -> {
                var fom = finnEndringsdato(gyldigePerioder, endring.fom());
                if (fom.isBefore(startdato)) {
                    endringer.put(startdato, endring.refusjonPerMnd());
                } else if (fom.isBefore(TIDENES_ENDE)) {
                    endringer.put(fom, endring.refusjonPerMnd());
                }
            });
        if (krav.refusjonOpphører() != null && !TIDENES_ENDE.equals(krav.refusjonOpphører())) {
            endringer.put(krav.refusjonOpphører().plusDays(1), BigDecimal.ZERO);
        }
        return endringer;
    }

    private static LocalDate finnEndringsdato(List<Periode> gyldigePerioder, LocalDate endringsdato) {
        if (gyldigePerioder.stream().anyMatch(p -> p.inneholder(endringsdato))) {
            return endringsdato;
        }
        return gyldigePerioder.stream().filter(p -> p.getFom().isAfter(endringsdato))
            .map(Periode::getFom).min(Comparator.naturalOrder()).orElse(TIDENES_ENDE);
    }
}
