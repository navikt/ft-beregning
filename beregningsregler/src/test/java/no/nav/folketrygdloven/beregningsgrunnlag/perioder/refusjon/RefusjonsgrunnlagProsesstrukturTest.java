package no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.Periode;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.Arbeidsgiver;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Arbeidsforholdsinformasjon;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Kravperioder;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Refusjonskrav;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Ytelsestype;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagResultat.Refusjonsandel;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonKilde;

class RefusjonsgrunnlagProsesstrukturTest {

    private static final LocalDate STARTDATO = LocalDate.of(2026, 1, 1);
    private static final Arbeidsgiver ARBEIDSGIVER = Arbeidsgiver.medOrgnr("999999999");
    private static final Refusjonskrav KRAV = new Refusjonskrav(
        new Arbeidsforholdsinformasjon(ARBEIDSGIVER, "arbeid"), "101", BigDecimal.TEN, null, null,
        List.of(), List.of(), List.of());

    @Test
    void skal_opprette_egne_lister_for_hver_regelkjoring() {
        var input = new RefusjonsgrunnlagModell(List.of(KRAV), STARTDATO, Ytelsestype.FORELDREPENGER, List.of(), List.of(), false);
        var prosesstruktur = new RefusjonsgrunnlagProsesstruktur(input);
        var annenProsesstruktur = new RefusjonsgrunnlagProsesstruktur(input);
        var kravgrunnlag = new RefusjonskravProsesstruktur(KRAV);
        var andel = new Refusjonsandel(ARBEIDSGIVER, "arbeid", "101", RefusjonKilde.INNTEKTSMELDING, List.of());
        var andeler = new ArrayList<>(List.of(andel));

        prosesstruktur.leggTilKravgrunnlag(kravgrunnlag);
        prosesstruktur.leggTilRefusjonsandeler(andeler);
        andeler.clear();

        assertThat(prosesstruktur.getInput()).isSameAs(input);
        assertThat(prosesstruktur.getKravgrunnlag()).containsExactly(kravgrunnlag);
        assertThat(prosesstruktur.getRefusjonsandeler()).containsExactly(andel);
        assertThat(annenProsesstruktur.getKravgrunnlag()).isEmpty();
        assertThat(annenProsesstruktur.getRefusjonsandeler()).isEmpty();
        assertThatThrownBy(() -> prosesstruktur.getKravgrunnlag().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> prosesstruktur.getRefusjonsandeler().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void skal_bevare_opprinnelig_krav_og_tillate_oppdatering_av_mellomresultater() {
        var prosesstruktur = new RefusjonskravProsesstruktur(KRAV);
        var periode = new Periode(STARTDATO, null);
        var kravperiode = new Kravperioder(periode, BigDecimal.TEN);
        var ansattperioder = new ArrayList<>(List.of(periode));
        var gyldigePerioder = new ArrayList<>(List.of(periode));
        var kravperioder = new ArrayList<>(List.of(kravperiode));

        assertThat(prosesstruktur.getKrav()).isSameAs(KRAV);
        assertThat(prosesstruktur.getAnsattperioder()).isEmpty();
        assertThat(prosesstruktur.getGyldigePerioder()).isEmpty();
        assertThat(prosesstruktur.getKravperioder()).isEmpty();
        assertThat(prosesstruktur.getStartdato()).isNull();

        prosesstruktur.setAnsattperioder(ansattperioder);
        prosesstruktur.setGyldigePerioder(gyldigePerioder);
        prosesstruktur.setKravperioder(kravperioder);
        prosesstruktur.setStartdato(STARTDATO);
        ansattperioder.clear();
        gyldigePerioder.clear();
        kravperioder.clear();

        assertThat(prosesstruktur.getAnsattperioder()).containsExactly(periode);
        assertThat(prosesstruktur.getGyldigePerioder()).containsExactly(periode);
        assertThat(prosesstruktur.getKravperioder()).containsExactly(kravperiode);
        assertThat(prosesstruktur.getStartdato()).isEqualTo(STARTDATO);
        assertThatThrownBy(() -> prosesstruktur.getAnsattperioder().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> prosesstruktur.getGyldigePerioder().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> prosesstruktur.getKravperioder().clear()).isInstanceOf(UnsupportedOperationException.class);

        prosesstruktur.setKravperioder(List.of());
        assertThat(prosesstruktur.getKravperioder()).isEmpty();
    }
}
