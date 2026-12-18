package no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon;

import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.Utfall;
import no.nav.fpsak.nare.doc.RuleDocumentation;
import no.nav.fpsak.nare.evaluation.Evaluation;
import no.nav.fpsak.nare.specification.LeafSpecification;
import no.nav.fpsak.tidsserie.LocalDateInterval;
import no.nav.fpsak.tidsserie.LocalDateSegment;
import no.nav.fpsak.tidsserie.LocalDateTimeline;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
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
        var arbeidsgiver = kravgrunnlag.getKrav().arbeidsforholdsinformasjon().arbeidsgiver();
        var tidligsteInnvilgedeRefusjonsdato = alleInntektsmeldinger.stream()
            .filter(im -> im.arbeidsgiver().erOrganisasjon() == arbeidsgiver.erOrganisasjon()
                && im.arbeidsgiver().getIdentifikator().equals(arbeidsgiver.getIdentifikator()))
            .filter(this::kreverRefusjon)
            .map(this::finnFørsteDagMedInnvilgetRefusjon)
            .min(Comparator.naturalOrder())
            .orElseThrow();
        var tidslinjeSomSkalVurderes = new LocalDateTimeline<>(List.of(new LocalDateSegment<Utfall>(førsteMuligeDagMedRefusjon, LocalDateInterval.TIDENES_ENDE, Utfall.IKKE_VURDERT)));
        var segment = new LocalDateTimeline<>(List.of(new LocalDateSegment<Utfall>(tidligsteInnvilgedeRefusjonsdato, LocalDateInterval.TIDENES_ENDE, Utfall.GODKJENT)));
        return tidslinjeSomSkalVurderes.combine(segment,
            (intervall, segmentSomSkalVurderes, segmentSomErGodkjent) ->
                new LocalDateSegment<>(intervall, segmentSomErGodkjent == null ? Utfall.UNDERKJENT : segmentSomErGodkjent.getValue()),
            LocalDateTimeline.JoinStyle.LEFT_JOIN);
    }

    private boolean kreverRefusjon(RefusjonsgrunnlagModell.ForenkletInntektsmelding im) {
        return im.refusjonPrMnd().compareTo(BigDecimal.ZERO) > 0
            || im.endringer().stream().anyMatch(e -> e.refusjonPerMnd().compareTo(BigDecimal.ZERO) > 0);
    }

    private LocalDate finnFørsteDagMedInnvilgetRefusjon(RefusjonsgrunnlagModell.ForenkletInntektsmelding im) {
        if (im.refusjonPrMnd().compareTo(BigDecimal.ZERO) > 0) {
            var førsteDagMedRefusjon = im.startdatoPermisjon();
            var mottattDato = im.mottattDato();
            return erRefusjonInnenforFristGittMottattDato(mottattDato, førsteDagMedRefusjon);
        } else {
            var tidligsteDatoMedRefusjon = im.endringer()
                .stream()
                .filter(e -> e.refusjonPerMnd().compareTo(BigDecimal.ZERO) > 0)
                .map(RefusjonsgrunnlagModell.Refusjonsendring::fom)
                .min(Comparator.naturalOrder())
                .orElseThrow();
            return erRefusjonInnenforFristGittMottattDato(im.mottattDato(), tidligsteDatoMedRefusjon);
        }
    }

    private static LocalDate erRefusjonInnenforFristGittMottattDato(LocalDate mottattDato, LocalDate førsteDagMedRefusjon) {
        var tidligsteMuligeDatoMedRefusjonUtifraMottattDato = mottattDato.minusMonths(REFUSJONSFRIST_MND).withDayOfMonth(1);
        if (førsteDagMedRefusjon.isBefore(tidligsteMuligeDatoMedRefusjonUtifraMottattDato)) {
            return tidligsteMuligeDatoMedRefusjonUtifraMottattDato;
        }
        return førsteDagMedRefusjon;
    }

}
