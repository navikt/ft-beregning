package no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon;

import java.util.Objects;
import java.util.Optional;

import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.Periode;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagResultat.Refusjonsandel;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagResultat.Refusjonsandel.Refusjonsperiode;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonKilde;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.Utfall;
import no.nav.fpsak.nare.doc.RuleDocumentation;
import no.nav.fpsak.nare.evaluation.Evaluation;
import no.nav.fpsak.nare.specification.LeafSpecification;
import no.nav.fpsak.tidsserie.LocalDateSegment;
import no.nav.fpsak.tidsserie.LocalDateTimeline;

@RuleDocumentation(OpprettRefusjonsandeler.ID)
public class OpprettRefusjonsandeler extends LeafSpecification<RefusjonsgrunnlagProsesstruktur> {

    static final String ID = FastsettRefusjonsgrunnlagRegel.ID + ".1";

    public OpprettRefusjonsandeler() {
        super(ID, "Fastsett refusjonsandeler fra periodiserte refusjonskrav");
    }

    @Override
    public Evaluation evaluate(RefusjonsgrunnlagProsesstruktur prosesstruktur) {
        var refusjonsandeler = prosesstruktur.getKravgrunnlag().stream().map(OpprettRefusjonsandeler::lagAndel).toList();
        prosesstruktur.leggTilRefusjonsandeler(refusjonsandeler);
        var resultat = ja();
        resultat.setEvaluationProperty("refusjonsandeler", refusjonsandeler);
        return resultat;
    }

    private static Refusjonsandel lagAndel(RefusjonskravProsesstruktur grunnlag) {
        var krav = grunnlag.getKrav();
        var journalpostId = Objects.requireNonNull(krav.journalpostId(), "Journalpost er påkrevd for refusjonskrav fra inntektsmelding");
        var kravTidslinje = new LocalDateTimeline<>(grunnlag.getKravperioder().stream()
            .map(p -> new LocalDateSegment<>(p.periode().getFom(), p.periode().getTom(), p.refusjonPerMnd())).toList());
        var vilkårsvurderinger = Optional.ofNullable(grunnlag.getVilkårsvurderinger()).orElse(LocalDateTimeline.empty());
        var perioder = kravTidslinje.combine(vilkårsvurderinger,
                (intervall, kravsegment, vurdering) -> new LocalDateSegment<>(intervall,
                    new Refusjonsperiode(new Periode(intervall.getFomDato(), intervall.getTomDato()), kravsegment.getValue(),
                        vurdering == null ? Utfall.IKKE_VURDERT : vurdering.getValue(), journalpostId)),
                LocalDateTimeline.JoinStyle.LEFT_JOIN)
            .stream().map(LocalDateSegment::getValue).toList();
        return new Refusjonsandel(krav.arbeidsforholdsinformasjon().arbeidsgiver(),
            krav.arbeidsforholdsinformasjon().arbeidsforholdId(), journalpostId, RefusjonKilde.INNTEKTSMELDING, perioder);
    }
}
