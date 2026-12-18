package no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon;

import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.Utfall;
import no.nav.fpsak.nare.doc.RuleDocumentation;
import no.nav.fpsak.nare.evaluation.Evaluation;
import no.nav.fpsak.nare.specification.LeafSpecification;
import no.nav.fpsak.tidsserie.LocalDateTimeline;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

@RuleDocumentation(VurderRefusjonsfristVilkår.ID)
public class VurderRefusjonsfristVilkår extends LeafSpecification<RefusjonsgrunnlagProsesstruktur> {
    private static final Integer REFUSJONSFRIST_MND = 3;
    private static final Integer UTVIDET_REFUSJONSFRIST_MND = 6;

    static final String ID = FastsettRefusjonsgrunnlagRegel.ID + ".7";
    static final String BESKRIVELSE = "Vurder refusjonsfristvilkåret pr refusjonskrav";

    public VurderRefusjonsfristVilkår() {
        super(ID, BESKRIVELSE);
    }

    @Override
    public Evaluation evaluate(RefusjonsgrunnlagProsesstruktur prosesstruktur) {
        var alleInntektsmeldinger = prosesstruktur.getInput().alleInntektsmeldinger();
        prosesstruktur.getKravgrunnlag().stream().forEach(kravgrunnlag -> kravgrunnlag.setVilkårsvurderinger(lagVilkårstidslinje(kravgrunnlag, alleInntektsmeldinger)));
        var resultat = ja();
        resultat.setEvaluationProperty("kravperioder", prosesstruktur.getKravgrunnlag().stream()
            .map(RefusjonskravProsesstruktur::getKravperioder).toList());
        return resultat;
    }

    private LocalDateTimeline<Utfall> lagVilkårstidslinje(RefusjonskravProsesstruktur kravgrunnlag,
                                                          List<RefusjonsgrunnlagModell.ForenkletInntektsmelding> alleInntektsmeldinger) {
        var førsteMuligeDagMedRefusjon = kravgrunnlag.getStartdato();
        var relevanteInntektsmeldinger = alleInntektsmeldinger.stream()
            .filter(im -> im.arbeidsgiver().equals(kravgrunnlag.getKrav().arbeidsforholdsinformasjon().arbeidsgiver()))
            .map(im -> harInnvilgetRefusjon(im, førsteMuligeDagMedRefusjon))
            .toList();

        kravgrunnlag.getKrav().refusjonPerMnd()
        return null;
    }

    private boolean harInnvilgetRefusjon(RefusjonsgrunnlagModell.ForenkletInntektsmelding im, LocalDate førsteMuligeDagMedRefusjon) {
        if (im.refusjonPrMnd().compareTo(BigDecimal.ZERO) > 0) {
            return !førsteMuligeDagMedRefusjon.isBefore(im.mottattDato().minusMonths(REFUSJONSFRIST_MND).withDayOfMonth(1));
        }
    }

}
