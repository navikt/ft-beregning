package no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon;

import static no.nav.fpsak.tidsserie.LocalDateInterval.TIDENES_ENDE;

import java.math.BigDecimal;
import java.util.List;

import no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon.FastsettRefusjonsgrunnlagRegel.Kravgrunnlag;
import no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon.FastsettRefusjonsgrunnlagRegel.RefusjonsgrunnlagProsesstruktur;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.Periode;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Utbetalingsperiode;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Ytelsestype;
import no.nav.fpsak.nare.doc.RuleDocumentation;
import no.nav.fpsak.nare.evaluation.Evaluation;
import no.nav.fpsak.nare.specification.LeafSpecification;
import no.nav.fpsak.tidsserie.LocalDateTimeline;

@RuleDocumentation(FastsettGyldigeRefusjonsperioder.ID)
public class FastsettGyldigeRefusjonsperioder extends LeafSpecification<RefusjonsgrunnlagProsesstruktur> {

    static final String ID = FastsettRefusjonsgrunnlagRegel.ID + ".4";
    static final String BESKRIVELSE = "Fastsett gyldige refusjonsperioder for ytelsen";

    public FastsettGyldigeRefusjonsperioder() {
        super(ID, BESKRIVELSE);
    }

    @Override
    public Evaluation evaluate(RefusjonsgrunnlagProsesstruktur prosesstruktur) {
        prosesstruktur.kravgrunnlag().forEach(g -> g.gyldigePerioder = finnGyldigePerioder(prosesstruktur.input(), g));
        var resultat = ja();
        resultat.setEvaluationProperty("gyldigePerioder", prosesstruktur.kravgrunnlag().stream().map(g -> g.gyldigePerioder).toList());
        return resultat;
    }

    private static List<Periode> finnGyldigePerioder(RefusjonsgrunnlagModell input, Kravgrunnlag grunnlag) {
        var krav = grunnlag.krav;
        if (krav.refusjonOpphører() != null && krav.refusjonOpphører().isBefore(grunnlag.startdato)) {
            return List.of();
        }
        if (input.ytelsestype() == Ytelsestype.FORELDREPENGER) {
            return List.of(new Periode(grunnlag.startdato, TIDENES_ENDE));
        }
        if (!grunnlag.ansattperioder.isEmpty()
            && grunnlag.ansattperioder.stream().allMatch(p -> p.getTom().isBefore(grunnlag.startdato))) {
            return List.of();
        }
        if (!input.harUtbetalingsgradGrunnlag()) {
            throw new IllegalStateException("Forventet utbetalingsgrader men fant ikke UtbetalingsgradGrunnlag.");
        }
        //todo dette må vi vurdere om er nødvendig.
        // Vi forstår ikke helt hvorfor det sjekkes mot et krav sine utbetalingsperioder og alle arbeidsgiveres utbetalingsperioder
        var fraværHosArbeidsgiver = krav.utbetalingsperioder().stream()
            .filter(p -> harUtbetalingsgrad(p) || (p.aktivitetsgrad() != null && p.aktivitetsgrad().compareTo(BigDecimal.valueOf(100)) < 0))
            .map(p -> new LocalDateTimeline<>(p.periode().getFom(), p.periode().getTom(), true))
            .reduce(LocalDateTimeline::crossJoin).orElse(LocalDateTimeline.empty());
        var utbetalingForYtelse = input.utbetalingsperioder().stream()
            .filter(FastsettGyldigeRefusjonsperioder::harUtbetalingsgrad)
            .map(p -> new LocalDateTimeline<>(p.periode().getFom(), p.periode().getTom(), true))
            .reduce(LocalDateTimeline::crossJoin).orElse(LocalDateTimeline.empty());
        return fraværHosArbeidsgiver.intersection(utbetalingForYtelse).compress().getLocalDateIntervals().stream()
            .map(p -> new Periode(p.getFomDato(), p.getTomDato())).toList();
    }

    private static boolean harUtbetalingsgrad(Utbetalingsperiode periode) {
        return periode.utbetalingsgrad() != null && periode.utbetalingsgrad().compareTo(BigDecimal.ZERO) > 0;
    }
}
