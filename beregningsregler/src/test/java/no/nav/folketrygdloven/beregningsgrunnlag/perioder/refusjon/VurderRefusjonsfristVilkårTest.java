package no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon;

import static no.nav.fpsak.tidsserie.LocalDateInterval.TIDENES_ENDE;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.Arbeidsgiver;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Arbeidsforholdsinformasjon;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.ForenkletInntektsmelding;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Refusjonskrav;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Ytelsestype;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.Utfall;
import no.nav.fpsak.tidsserie.LocalDateSegment;
import no.nav.fpsak.tidsserie.LocalDateTimeline;

class VurderRefusjonsfristVilkårTest {

    private static final LocalDate STARTDATO = LocalDate.of(2026, 1, 1);

    @Test
    void skal_godkjenne_hele_perioden_når_kravet_er_mottatt_innen_fristen() {
        var tidslinje = vurderVilkår(LocalDate.of(2026, 3, 15));

        assertThat(tidslinje.stream().toList()).containsExactly(
            new LocalDateSegment<>(STARTDATO, TIDENES_ENDE, Utfall.GODKJENT));
    }

    @Test
    void skal_underkjenne_perioden_før_fristen_og_godkjenne_resten() {
        var tidslinje = vurderVilkår(LocalDate.of(2026, 5, 15));

        assertThat(tidslinje.stream().toList()).containsExactly(
            new LocalDateSegment<>(STARTDATO, LocalDate.of(2026, 1, 31), Utfall.UNDERKJENT),
            new LocalDateSegment<>(LocalDate.of(2026, 2, 1), TIDENES_ENDE, Utfall.GODKJENT));
    }

    private static LocalDateTimeline<Utfall> vurderVilkår(LocalDate mottattDato) {
        var arbeidsgiver = Arbeidsgiver.medOrgnr("999999999");
        var beløp = new BigDecimal("1000");
        var krav = new Refusjonskrav(new Arbeidsforholdsinformasjon(arbeidsgiver, "arbeid"), "101",
            beløp, null, STARTDATO, List.of(), List.of(), List.of());
        var inntektsmelding = new ForenkletInntektsmelding(Arbeidsgiver.medOrgnr("999999999"),
            STARTDATO, beløp, mottattDato, "101", List.of());
        var modell = new RefusjonsgrunnlagModell(List.of(krav), STARTDATO, Ytelsestype.FORELDREPENGER,
            List.of(), List.of(inntektsmelding), List.of(), false);
        var kravgrunnlag = new RefusjonskravProsesstruktur(krav);
        kravgrunnlag.setStartdato(STARTDATO);
        var prosesstruktur = new RefusjonsgrunnlagProsesstruktur(modell);
        prosesstruktur.leggTilKravgrunnlag(kravgrunnlag);

        new VurderRefusjonsfristVilkår().evaluate(prosesstruktur);

        return kravgrunnlag.getVilkårsvurderinger();
    }
}
