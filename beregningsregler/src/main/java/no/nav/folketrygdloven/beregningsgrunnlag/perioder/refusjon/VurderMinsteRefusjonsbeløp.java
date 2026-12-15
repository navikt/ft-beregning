package no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon;

import java.math.BigDecimal;
import java.util.List;

import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.Periode;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Kravperioder;
import no.nav.fpsak.nare.doc.RuleDocumentation;
import no.nav.fpsak.nare.evaluation.Evaluation;
import no.nav.fpsak.nare.specification.LeafSpecification;
import no.nav.fpsak.tidsserie.LocalDateSegment;
import no.nav.fpsak.tidsserie.LocalDateTimeline;

@RuleDocumentation(VurderMinsteRefusjonsbeløp.ID)
public class VurderMinsteRefusjonsbeløp extends LeafSpecification<RefusjonsgrunnlagProsesstruktur> {

    static final String ID = FastsettRefusjonsgrunnlagRegel.ID + ".6";
    static final String BESKRIVELSE = "Nullstill refusjonsbeløp på eller under minste utbetalte månedsbeløp";

    /**
     * Vi utbetaler kun refusjon dersom det utgjør en dagsats på 50 øre eller mer, dvs et årsbeløp på 130 kroner eller månedsbeløp på 10 kroner og 83 øre
     */
    private static final BigDecimal MINSTE_UTBETALTE_REFUSJONSKRAV_PR_MÅNED = new BigDecimal("10.83");

    public VurderMinsteRefusjonsbeløp() {
        super(ID, BESKRIVELSE);
    }

    @Override
    public Evaluation evaluate(RefusjonsgrunnlagProsesstruktur prosesstruktur) {
        prosesstruktur.getKravgrunnlag().forEach(g -> g.setKravperioder(vurderBeløp(g.getKravperioder())));
        var resultat = ja();
        resultat.setEvaluationProperty("minsteUtbetalteRefusjonskravPrMåned", MINSTE_UTBETALTE_REFUSJONSKRAV_PR_MÅNED);
        resultat.setEvaluationProperty("kravperioder", prosesstruktur.getKravgrunnlag().stream()
            .map(RefusjonskravProsesstruktur::getKravperioder).toList());
        return resultat;
    }

    private static List<Kravperioder> vurderBeløp(List<Kravperioder> perioder) {
        var segmenter = perioder.stream().map(p -> new LocalDateSegment<>(p.periode().getFom(), p.periode().getTom(),
            p.refusjonPerMnd().compareTo(MINSTE_UTBETALTE_REFUSJONSKRAV_PR_MÅNED) > 0 ? p.refusjonPerMnd() : BigDecimal.ZERO)).toList();
        return new LocalDateTimeline<>(segmenter).compress().stream()
            .map(s -> new Kravperioder(new Periode(s.getFom(), s.getTom()), s.getValue())).toList();
    }
}
