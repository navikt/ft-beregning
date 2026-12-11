package no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.Optional;

import no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon.FastsettRefusjonsgrunnlagRegel.Kravgrunnlag;
import no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon.FastsettRefusjonsgrunnlagRegel.RefusjonsgrunnlagProsesstruktur;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.Periode;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Ytelsestype;
import no.nav.fpsak.nare.doc.RuleDocumentation;
import no.nav.fpsak.nare.evaluation.Evaluation;
import no.nav.fpsak.nare.specification.LeafSpecification;

@RuleDocumentation(FastsettStartdatoForRefusjon.ID)
public class FastsettStartdatoForRefusjon extends LeafSpecification<RefusjonsgrunnlagProsesstruktur> {

    static final String ID = FastsettRefusjonsgrunnlagRegel.ID + ".3";
    static final String BESKRIVELSE = "Fastsett startdato for refusjon fra ansettelse, permisjon og ytelse";

    public FastsettStartdatoForRefusjon() {
        super(ID, BESKRIVELSE);
    }

    @Override
    public Evaluation evaluate(RefusjonsgrunnlagProsesstruktur prosesstruktur) {
        var input = prosesstruktur.input();
        for (var grunnlag : prosesstruktur.kravgrunnlag()) {
            grunnlag.ansattperioder = grunnlag.krav.yrkesaktiviteter().stream()
                .flatMap(a -> a.ansettelsesperioder().stream())
                .filter(p -> !p.getTom().isBefore(input.skjæringstidspunkt().minusDays(1)))
                .toList();
            grunnlag.startdato = utledStartdato(input, grunnlag);
        }
        var resultat = ja();
        resultat.setEvaluationProperty("startdatoPrArbeidsgiver", prosesstruktur.kravgrunnlag().stream()
            .map(g -> g.krav.arbeidsforholdsinformasjon().arbeidsgiver().getIdentifikator() + "-" + g.startdato)
            .toList());
        return resultat;
    }

    private static LocalDate utledStartdato(RefusjonsgrunnlagModell input, Kravgrunnlag grunnlag) {
        var skjæringstidspunkt = input.skjæringstidspunkt();
        var ansettelsesstart = grunnlag.ansattperioder.stream().map(Periode::getFom).min(Comparator.naturalOrder()).orElseThrow();
        var førsteDagEtterPermisjon = Refusjonspermisjon.finnFørsteDagEtterPermisjon(input, grunnlag.krav, ansettelsesstart);
        if (førsteDagEtterPermisjon.isEmpty()) {
            return skjæringstidspunkt;
        }
        var førsteDag = førsteDagEtterPermisjon.get();
        if (input.ytelsestype() == Ytelsestype.FORELDREPENGER) {
            if (førsteDag.isBefore(skjæringstidspunkt)) {
                return skjæringstidspunkt;
            }
            return Optional.ofNullable(grunnlag.krav.startdatoPermisjon())
                .filter(d -> d.isAfter(førsteDag)).orElse(førsteDag);
        }
        if (!input.harUtbetalingsgradGrunnlag()) {
            throw new IllegalStateException("Forventet utbetalingsgrader men fant ikke UtbetalingsgradGrunnlag.");
        }
        var førsteDatoMedUtbetaling = grunnlag.krav.yrkesaktiviteter().stream()
            .map(RefusjonsgrunnlagModell.Yrkesaktivitet::utbetalingsperioder)
            .flatMap(Collection::stream)
            .filter(p -> p.utbetalingsgrad().compareTo(BigDecimal.ZERO) != 0)
            .map(p -> p.periode().getFom())
            .min(Comparator.naturalOrder());
        return førsteDatoMedUtbetaling
            .map(dato -> førsteDag.isAfter(dato) ? førsteDag : dato)
            .map(dato -> skjæringstidspunkt.isAfter(dato) ? skjæringstidspunkt : dato)
            .orElse(skjæringstidspunkt);
    }
}
