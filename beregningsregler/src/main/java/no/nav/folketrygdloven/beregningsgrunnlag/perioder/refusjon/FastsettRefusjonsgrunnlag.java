package no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon;

import java.util.Comparator;
import java.util.Objects;

import no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon.FastsettRefusjonsgrunnlagRegel.Kravgrunnlag;
import no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon.FastsettRefusjonsgrunnlagRegel.RefusjonsgrunnlagProsesstruktur;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagResultat.Refusjonsandel;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagResultat.Refusjonsandel.Refusjonsperiode;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonKilde;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.Utfall;
import no.nav.fpsak.nare.doc.RuleDocumentation;
import no.nav.fpsak.nare.evaluation.Evaluation;
import no.nav.fpsak.nare.specification.LeafSpecification;

@RuleDocumentation(FastsettRefusjonsgrunnlag.ID)
public class FastsettRefusjonsgrunnlag extends LeafSpecification<RefusjonsgrunnlagProsesstruktur> {

    static final String ID = FastsettRefusjonsgrunnlagRegel.ID + ".1";

    public FastsettRefusjonsgrunnlag() {
        super(ID, "Fastsett refusjonsandeler fra periodiserte refusjonskrav");
    }

    @Override
    public Evaluation evaluate(RefusjonsgrunnlagProsesstruktur prosesstruktur) {
        var refusjonsandeler = prosesstruktur.kravgrunnlag().stream().map(FastsettRefusjonsgrunnlag::lagAndel).toList();
        prosesstruktur.refusjonsandeler().addAll(refusjonsandeler);
        var resultat = ja();
        resultat.setEvaluationProperty("refusjonsandeler", refusjonsandeler);
        return resultat;
    }

    private static Refusjonsandel lagAndel(Kravgrunnlag grunnlag) {
        var krav = grunnlag.krav;
        var journalpostId = Objects.requireNonNull(krav.journalpostId(), "Journalpost er påkrevd for refusjonskrav fra inntektsmelding");
        var perioder = grunnlag.kravperioder.stream()
            .sorted(Comparator.comparing(p -> p.periode().getFom()))
            .map(p -> new Refusjonsperiode(p.periode(), p.refusjonPerMnd(), Utfall.GODKJENT, journalpostId))
            .toList();
        return new Refusjonsandel(krav.arbeidsforholdsinformasjon().arbeidsgiver(),
            krav.arbeidsforholdsinformasjon().arbeidsforholdId(), journalpostId, RefusjonKilde.INNTEKTSMELDING, perioder);
    }
}
