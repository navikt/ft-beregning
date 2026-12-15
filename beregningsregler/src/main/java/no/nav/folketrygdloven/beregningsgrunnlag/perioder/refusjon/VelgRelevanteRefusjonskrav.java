package no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.stream.Collectors;

import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Refusjonskrav;
import no.nav.fpsak.nare.doc.RuleDocumentation;
import no.nav.fpsak.nare.evaluation.Evaluation;
import no.nav.fpsak.nare.specification.LeafSpecification;

@RuleDocumentation(VelgRelevanteRefusjonskrav.ID)
public class VelgRelevanteRefusjonskrav extends LeafSpecification<RefusjonsgrunnlagProsesstruktur> {

    static final String ID = FastsettRefusjonsgrunnlagRegel.ID + ".2";
    static final String BESKRIVELSE = "Velg inntektsmeldinger med refusjonskrav og relevant yrkesaktivitet";

    public VelgRelevanteRefusjonskrav() {
        super(ID, BESKRIVELSE);
    }

    @Override
    public Evaluation evaluate(RefusjonsgrunnlagProsesstruktur prosesstruktur) {
        var krav = prosesstruktur.getInput().refusjonskravListe().stream()
            .filter(VelgRelevanteRefusjonskrav::harRefusjon)
            .filter(k -> !k.yrkesaktiviteter().isEmpty())
            .toList();
        var arbeidsforhold = krav.stream().map(Refusjonskrav::arbeidsforholdsinformasjon)
            .map(a -> new ArbeidsforholdNøkkel(a.arbeidsgiver().erOrganisasjon(),
                a.arbeidsgiver().getIdentifikator(), a.arbeidsforholdId()))
            .collect(Collectors.toSet());
        if (arbeidsforhold.size() != krav.size()) {
            throw new IllegalArgumentException("Flere refusjonskrav med samme arbeidsgiver og arbeidsforholdsreferanse.");
        }
        krav.forEach(k -> {
            Objects.requireNonNull(k.journalpostId(), "Journalpost er påkrevd for refusjonskrav fra inntektsmelding");
            prosesstruktur.leggTilKravgrunnlag(new RefusjonskravProsesstruktur(k));
        });
        var resultat = ja();
        resultat.setEvaluationProperty("valgteRefusjonskrav", krav);
        return resultat;
    }

    private static boolean harRefusjon(Refusjonskrav krav) {
        return (krav.refusjonPerMnd() != null && krav.refusjonPerMnd().compareTo(BigDecimal.ZERO) != 0)
            || !krav.endringer().isEmpty();
    }

    private record ArbeidsforholdNøkkel(boolean organisasjon, String arbeidsgiverId, String arbeidsforholdId) {}
}
