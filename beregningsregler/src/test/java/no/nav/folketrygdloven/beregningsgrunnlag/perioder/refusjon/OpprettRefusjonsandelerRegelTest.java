package no.nav.folketrygdloven.beregningsgrunnlag.perioder.refusjon;

import static no.nav.fpsak.tidsserie.LocalDateInterval.TIDENES_ENDE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.Periode;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.Arbeidsgiver;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Arbeidsforholdsinformasjon;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Kravperioder;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Permisjon;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Permisjonstype;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Refusjonsendring;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Refusjonskrav;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Utbetalingsperiode;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Yrkesaktivitet;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Ytelse;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Ytelsestype;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagResultat;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagResultat.Refusjonsandel.Refusjonsperiode;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.Utfall;

class OpprettRefusjonsandelerRegelTest {

    private static final LocalDate STP = LocalDate.of(2026, 1, 1);
    private static final Arbeidsforholdsinformasjon ARBEID = new Arbeidsforholdsinformasjon(Arbeidsgiver.medOrgnr("999999999"), "arbeid");
    private final FastsettRefusjonsgrunnlagRegel regel = new FastsettRefusjonsgrunnlagRegel();

    @Test
    void skal_spore_alle_regelsteg_og_opprinnelige_fakta() {
        var krav = krav(aktivitet(List.of()));
        var resultat = regel.fastsett(foreldrepenger(krav));

        assertThat(resultat.regelResultat().sporing().sporing()).contains(
            VelgRelevanteRefusjonskrav.ID, FastsettStartdatoForRefusjon.ID, FastsettGyldigeRefusjonsperioder.ID,
            PeriodiserRefusjonskrav.ID, VurderMinsteRefusjonsbeløp.ID, OpprettRefusjonsandeler.ID,
            "startdatoPrArbeidsgiver", "gyldigePerioder", "minsteUtbetalteRefusjonskravPrMåned");
        assertThat(resultat.regelResultat().sporing().input()).contains("refusjonPerMnd", "yrkesaktiviteter").doesNotContain("kravperioder");
        assertThat(regel.evaluer(foreldrepenger(krav))).isNotNull();
    }

    @Test
    void skal_ignorere_meldinger_uten_krav_eller_yrkesaktivitet_før_validering() {
        var utenKrav = new Refusjonskrav(ARBEID, null, null, null, null, List.of(), List.of(aktivitet(List.of())), List.of());
        var utenAktivitet = new Refusjonskrav(ARBEID, null, BigDecimal.TEN, null, null, List.of(), List.of(), List.of());
        var medKrav = krav(aktivitet(List.of()));

        var resultat = regel.fastsett(foreldrepenger(utenKrav, utenAktivitet, medKrav));

        assertThat(resultat.refusjonsandeler()).hasSize(1);
    }

    @Test
    void skal_behandle_krav_med_kun_endringer() {
        var krav = new Refusjonskrav(ARBEID, "101", null, null, null,
            List.of(new Refusjonsendring(STP.plusDays(2), new BigDecimal("1000"))),
            List.of(aktivitet(List.of())), List.of());

        assertPerioder(regel.fastsett(foreldrepenger(krav)),
            periode(STP, STP.plusDays(1), "0"), periode(STP.plusDays(2), TIDENES_ENDE, "1000"));
    }

    @Test
    void skal_bruke_siste_endring_før_startdato_og_la_opphør_overstyre_endring_samme_dag() {
        var krav = new Refusjonskrav(ARBEID, "101", new BigDecimal("1000"), STP.plusDays(4), null,
            List.of(new Refusjonsendring(STP.minusDays(1), new BigDecimal("3000")),
                new Refusjonsendring(STP.minusDays(2), new BigDecimal("2000")),
                new Refusjonsendring(STP.plusDays(5), new BigDecimal("4000"))),
            List.of(aktivitet(List.of())), List.of());

        assertPerioder(regel.fastsett(foreldrepenger(krav)),
            periode(STP, STP.plusDays(4), "3000"), periode(STP.plusDays(5), TIDENES_ENDE, "0"));
    }

    @ParameterizedTest
    @CsvSource({"10.82,0", "10.83,0", "10.84,10.84", "-100,0"})
    void skal_vurdere_minste_beløp_og_komprimere_nullperioder(String beløp, String forventet) {
        var krav = new Refusjonskrav(ARBEID, "101", new BigDecimal(beløp), null, null,
            List.of(new Refusjonsendring(STP.plusDays(2), BigDecimal.ONE)), List.of(aktivitet(List.of())), List.of());
        var resultat = regel.fastsett(foreldrepenger(krav));

        if ("0".equals(forventet)) {
            assertPerioder(resultat, periode(STP, TIDENES_ENDE, "0"));
        } else {
            assertPerioder(resultat, periode(STP, STP.plusDays(1), forventet), periode(STP.plusDays(2), TIDENES_ENDE, "0"));
        }
    }

    @Test
    void skal_bevare_krav_uten_perioder_når_opphør_er_før_startdato() {
        var krav = new Refusjonskrav(ARBEID, "101", new BigDecimal("1000"), STP.minusDays(1), null,
            List.of(), List.of(aktivitet(List.of())), List.of());

        assertPerioder(regel.fastsett(foreldrepenger(krav)));
    }

    @Test
    void skal_ikke_øke_dato_ved_opphør_på_tidenes_ende() {
        var krav = new Refusjonskrav(ARBEID, "101", new BigDecimal("1000"), TIDENES_ENDE, null,
            List.of(), List.of(aktivitet(List.of())), List.of());

        assertPerioder(regel.fastsett(foreldrepenger(krav)), periode(STP, TIDENES_ENDE, "1000"));
    }

    @ParameterizedTest
    @CsvSource({"-1,0", "0,10", "5,10"})
    void skal_bevare_valg_mellom_ansettelsesstart_skjæringstidspunkt_og_im_start(int ansattFra, int forventetFra) {
        var aktivitet = new Yrkesaktivitet(List.of(new Periode(STP.plusDays(ansattFra), null)), List.of(), List.of());
        var krav = new Refusjonskrav(ARBEID, "101", new BigDecimal("1000"), null, STP.plusDays(10),
            List.of(), List.of(aktivitet), List.of());

        assertPerioder(regel.fastsett(foreldrepenger(krav)), periode(STP.plusDays(forventetFra), TIDENES_ENDE, "1000"));
    }

    @ParameterizedTest
    @CsvSource({"14,0", "15,1", "20,1"})
    void skal_kun_forskyve_start_ved_hel_permisjon_over_14_dager(int dager, int forventetFra) {
        var permisjon = permisjon(STP.plusDays(1L - dager), STP, Permisjonstype.ANNEN);
        var krav = krav(aktivitet(List.of(permisjon)));

        assertPerioder(regel.fastsett(foreldrepenger(krav)), periode(STP.plusDays(forventetFra), TIDENES_ENDE, "1000"));
    }

    @Test
    void skal_ikke_forskyve_start_ved_delvis_permisjon() {
        var permisjon = new Permisjon(new Periode(STP.minusMonths(1), STP.plusDays(10)), new BigDecimal("99"), Permisjonstype.ANNEN);

        assertPerioder(regel.fastsett(foreldrepenger(krav(aktivitet(List.of(permisjon))))), periode(STP, TIDENES_ENDE, "1000"));
    }

    @Test
    void skal_bruke_skjæringstidspunkt_ved_permisjon_uten_sluttdato() {
        var permisjon = permisjon(STP.minusMonths(1), TIDENES_ENDE, Permisjonstype.ANNEN);

        assertPerioder(regel.fastsett(foreldrepenger(krav(aktivitet(List.of(permisjon))))), periode(STP, TIDENES_ENDE, "1000"));
    }

    @Test
    void skal_kreve_permisjon_i_alle_tilknyttede_yrkesaktiviteter() {
        var medPermisjon = aktivitet(List.of(permisjon(STP.minusMonths(1), STP.plusDays(10), Permisjonstype.ANNEN)));
        var utenPermisjon = aktivitet(List.of());

        assertPerioder(regel.fastsett(foreldrepenger(krav(medPermisjon, utenPermisjon))), periode(STP, TIDENES_ENDE, "1000"));
    }

    @Test
    void skal_avgrense_permisjon_til_ansettelse_før_14_dagers_vurderingen() {
        var aktivitet = new Yrkesaktivitet(List.of(new Periode(STP.minusDays(5), null)),
            List.of(permisjon(STP.minusMonths(1), STP.plusDays(2), Permisjonstype.ANNEN)), List.of());

        assertPerioder(regel.fastsett(foreldrepenger(krav(aktivitet))), periode(STP, TIDENES_ENDE, "1000"));
    }

    @Test
    void skal_slå_sammen_permisjoner_over_helg_før_14_dagers_vurderingen() {
        var permisjoner = List.of(
            permisjon(LocalDate.of(2025, 12, 19), LocalDate.of(2025, 12, 26), Permisjonstype.ANNEN),
            permisjon(LocalDate.of(2025, 12, 29), LocalDate.of(2026, 1, 5), Permisjonstype.ANNEN));

        assertPerioder(regel.fastsett(foreldrepenger(krav(aktivitet(permisjoner)))),
            periode(LocalDate.of(2026, 1, 6), TIDENES_ENDE, "1000"));
    }

    @ParameterizedTest
    @EnumSource(value = Permisjonstype.class, names = {"VELFERDSPERMISJON", "ANNEN_PERMISJON_LOVFESTET"})
    void skal_trekke_fra_k9_ytelser_ved_velferdspermisjon(Permisjonstype type) {
        var krav = krav(aktivitet(List.of(permisjon(STP.minusMonths(1), STP.plusDays(10), type))));
        var ytelse = new Ytelse(new Periode(STP.minusDays(1), STP.plusDays(10)), Ytelsestype.OMSORGSPENGER);
        var modell = new RefusjonsgrunnlagModell(List.of(krav), STP, Ytelsestype.FORELDREPENGER, List.of(ytelse), List.of(), false);

        assertPerioder(regel.fastsett(modell), periode(STP, TIDENES_ENDE, "1000"));
    }

    @Test
    void skal_avgrense_foreldrepengerpermisjon_fra_skjæringstidspunktet() {
        var krav = krav(aktivitet(List.of(permisjon(STP.minusMonths(1), STP.plusDays(10), Permisjonstype.PERMISJON_MED_FORELDREPENGER))));

        assertPerioder(regel.fastsett(foreldrepenger(krav)), periode(STP, TIDENES_ENDE, "1000"));
    }

    @Test
    void skal_trekke_fra_ytelser_ved_foreldrepengerpermisjon() {
        var krav = krav(aktivitet(List.of(permisjon(STP.minusMonths(1), STP.plusDays(10), Permisjonstype.PERMISJON_MED_FORELDREPENGER))));
        var ytelse = new Ytelse(new Periode(STP.minusDays(1), STP.plusDays(10)), Ytelsestype.SVANGERSKAPSPENGER);
        var modell = new RefusjonsgrunnlagModell(List.of(krav), STP, Ytelsestype.FORELDREPENGER, List.of(ytelse), List.of(), false);

        assertPerioder(regel.fastsett(modell), periode(STP, TIDENES_ENDE, "1000"));
    }

    @ParameterizedTest
    @MethodSource("startdatoForUtbetalingsgradYtelser")
    void skal_bruke_seneste_av_arbeidsstart_permisjon_utbetaling_og_skjæringstidspunkt(
        int ansattFra, int førsteUtbetaling, int permisjonTil, int forventetFra) {
        var utbetaling = utbetaling(STP.plusDays(førsteUtbetaling), TIDENES_ENDE, "100", null);
        var aktivitet = new Yrkesaktivitet(List.of(new Periode(STP.plusDays(ansattFra), null)),
            List.of(permisjon(STP.minusMonths(2), STP.plusDays(permisjonTil), Permisjonstype.ANNEN)), List.of(utbetaling));
        var krav = new Refusjonskrav(ARBEID, "101", new BigDecimal("1000"), null, STP.plusDays(100),
            List.of(), List.of(aktivitet), List.of(utbetaling));
        var modell = new RefusjonsgrunnlagModell(List.of(krav), STP, Ytelsestype.SVANGERSKAPSPENGER,
            List.of(), List.of(utbetaling), true);

        assertPerioder(regel.fastsett(modell), periode(STP.plusDays(forventetFra), TIDENES_ENDE, "1000"));
    }

    private static Stream<Arguments> startdatoForUtbetalingsgradYtelser() {
        return Stream.of(Arguments.of(-100, -10, -5, 0), Arguments.of(-100, 5, 10, 11),
            Arguments.of(-100, 20, 10, 20), Arguments.of(10, 5, -2, 10));
    }

    @Test
    void skal_gi_tomme_perioder_når_ansettelsen_slutter_før_start() {
        var utbetaling = utbetaling(STP.plusDays(10), TIDENES_ENDE, "100", null);
        var aktivitet = new Yrkesaktivitet(List.of(new Periode(STP.minusMonths(1), STP.plusDays(5))), List.of(), List.of(utbetaling));
        var krav = new Refusjonskrav(ARBEID, "101", new BigDecimal("1000"), null, null,
            List.of(), List.of(aktivitet), List.of(utbetaling));
        var modell = new RefusjonsgrunnlagModell(List.of(krav), STP, Ytelsestype.SVANGERSKAPSPENGER,
            List.of(), List.of(utbetaling), true);

        assertPerioder(regel.fastsett(modell));
    }

    @Test
    void skal_kreve_både_fravær_hos_arbeidsgiver_og_utbetaling_for_ytelsen() {
        var fravær = List.of(utbetaling(STP, STP.plusDays(20), "0", "50"));
        var utbetaling = List.of(utbetaling(STP.plusDays(5), STP.plusDays(10), "100", null));
        var aktivitet = new Yrkesaktivitet(List.of(new Periode(STP.minusMonths(1), null)), List.of(), utbetaling);
        var krav = new Refusjonskrav(ARBEID, "101", new BigDecimal("1000"), null, null, List.of(), List.of(aktivitet), fravær);
        var modell = new RefusjonsgrunnlagModell(List.of(krav), STP, Ytelsestype.SVANGERSKAPSPENGER, List.of(), utbetaling, true);

        assertPerioder(regel.fastsett(modell),
            periode(STP.plusDays(5), STP.plusDays(10), "1000"), periode(STP.plusDays(11), TIDENES_ENDE, "0"));
    }

    @ParameterizedTest
    @CsvSource({"0,0", "0,100", "100,0"})
    void skal_gi_tomme_perioder_når_fravær_eller_utbetaling_mangler(String gradHosArbeidsgiver, String gradForYtelsen) {
        var utbetaling = utbetaling(STP, TIDENES_ENDE, gradForYtelsen, null);
        var aktivitet = new Yrkesaktivitet(List.of(new Periode(STP.minusYears(1), null)), List.of(), List.of(utbetaling));
        var utenFravær = new Refusjonskrav(ARBEID, "101", new BigDecimal("1000"), null, null, List.of(),
            List.of(aktivitet), List.of(utbetaling(STP, TIDENES_ENDE, gradHosArbeidsgiver, "100")));
        var modell = new RefusjonsgrunnlagModell(List.of(utenFravær), STP, Ytelsestype.SVANGERSKAPSPENGER,
            List.of(), List.of(utbetaling), true);

        assertPerioder(regel.fastsett(modell));
    }

    @Test
    void skal_avvise_manglende_utbetalingsgradgrunnlag_for_andre_ytelser() {
        var modell = new RefusjonsgrunnlagModell(List.of(krav(aktivitet(List.of()))), STP, Ytelsestype.SVANGERSKAPSPENGER,
            List.of(), List.of(), false);

        assertThatThrownBy(() -> regel.fastsett(modell)).isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Forventet utbetalingsgrader");
    }

    @Test
    void skal_avvise_duplikate_arbeidsforhold_uavhengig_av_journalpost_og_perioder() {
        var arbeidsforhold = new Arbeidsforholdsinformasjon(Arbeidsgiver.medOrgnr("999999999"), "første");
        var sammeArbeidsforhold = new Arbeidsforholdsinformasjon(Arbeidsgiver.medOrgnr("999999999"), "første");
        var krav = List.of(
            krav(arbeidsforhold, "101", kravperiode(STP, STP.plusDays(9), "1000")),
            krav(sammeArbeidsforhold, "102", kravperiode(STP.plusDays(10), null, "2000")));
        var modell = foreldrepenger(krav.toArray(Refusjonskrav[]::new));

        assertThatThrownBy(() -> regel.fastsett(modell))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Flere refusjonskrav med samme arbeidsgiver og arbeidsforholdsreferanse.");
    }

    @Test
    void skal_avvise_duplikater_uten_arbeidsforholdsreferanse() {
        var arbeidsforhold = new Arbeidsforholdsinformasjon(Arbeidsgiver.medOrgnr("999999999"), null);
        var sammeArbeidsforhold = new Arbeidsforholdsinformasjon(Arbeidsgiver.medOrgnr("999999999"), null);
        var krav = List.of(
            krav(arbeidsforhold, "101", kravperiode(STP, null, "1000")),
            krav(sammeArbeidsforhold, "102", kravperiode(STP, null, "2000")));
        var modell = foreldrepenger(krav.toArray(Refusjonskrav[]::new));

        assertThatThrownBy(() -> regel.fastsett(modell))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("samme arbeidsgiver og arbeidsforholdsreferanse");
    }

    @Test
    void skal_skille_arbeidsgivertyper_med_samme_identifikator() {
        var virksomhet = new Arbeidsforholdsinformasjon(Arbeidsgiver.medOrgnr("999999999"), "første");
        var person = new Arbeidsforholdsinformasjon(Arbeidsgiver.medAktørId("999999999"), "første");
        var modell = foreldrepenger(
            krav(virksomhet, "101", kravperiode(STP, null, "1000")),
            krav(person, "102", kravperiode(STP, null, "2000")));

        assertThat(regel.fastsett(modell).refusjonsandeler()).hasSize(2);
    }

    @Test
    void skal_bevare_journalpost_og_beløp_i_regelresultatets_perioder() {
        var arbeidsforhold = new Arbeidsforholdsinformasjon(Arbeidsgiver.medOrgnr("999999999"), "første");
        var modell = foreldrepenger(krav(arbeidsforhold, "101",
            kravperiode(STP.plusDays(10), null, "0"),
            kravperiode(STP, STP.plusDays(9), "1234.56")));

        var resultat = regel.fastsett(modell);

        assertThat(resultat.refusjonsandeler()).singleElement().satisfies(andel -> {
            assertThat(andel.arbeidsgiver()).isSameAs(arbeidsforhold.arbeidsgiver());
            assertThat(andel.internArbeidsforholdId()).isEqualTo("første");
            assertThat(andel.journalpostId()).isEqualTo("101");
            assertThat(andel.refusjonKilde()).isEqualTo(
                no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonKilde.INNTEKTSMELDING);
            assertThat(andel.refusjonskrav()).extracting(p -> p.periode().getFom()).containsExactly(STP, STP.plusDays(10));
            assertThat(andel.refusjonskrav()).extracting(p -> p.refusjonPrMnd())
                .containsExactly(new BigDecimal("1234.56"), BigDecimal.ZERO);
            assertThat(andel.refusjonskrav()).allSatisfy(p -> {
                assertThat(p.journalpostId()).isEqualTo("101");
                assertThat(p.utfall()).isEqualTo(Utfall.GODKJENT);
            });
        });
    }

    @Test
    void skal_flytte_endringer_til_neste_gyldige_utbetalingsperiode_og_bevare_opphør() {
        var utbetalingsperioder = List.of(
            utbetaling(STP, STP.plusDays(10), "100", null),
            utbetaling(STP.plusDays(21), STP.plusDays(30), "100", null));
        var aktivitet = new Yrkesaktivitet(List.of(new Periode(STP.minusYears(1), null)), List.of(), utbetalingsperioder);
        var krav = new Refusjonskrav(ARBEID, "101", new BigDecimal("1000"), STP.plusDays(25), STP,
            List.of(new Refusjonsendring(STP.minusDays(1), new BigDecimal("2000")),
                new Refusjonsendring(STP.plusDays(15), new BigDecimal("3000"))),
            List.of(aktivitet), utbetalingsperioder);
        var modell = new RefusjonsgrunnlagModell(List.of(krav), STP, Ytelsestype.SVANGERSKAPSPENGER,
            List.of(), utbetalingsperioder, true);

        assertPerioder(regel.fastsett(modell),
            periode(STP, STP.plusDays(10), "2000"),
            periode(STP.plusDays(11), STP.plusDays(20), "0"),
            periode(STP.plusDays(21), STP.plusDays(25), "3000"),
            periode(STP.plusDays(26), TIDENES_ENDE, "0"));
    }

    private static RefusjonsgrunnlagModell foreldrepenger(Refusjonskrav... krav) {
        return new RefusjonsgrunnlagModell(List.of(krav), STP, Ytelsestype.FORELDREPENGER, List.of(), List.of(), false);
    }

    private static Refusjonskrav krav(Yrkesaktivitet... aktiviteter) {
        return new Refusjonskrav(ARBEID, "101", new BigDecimal("1000"), null, null, List.of(), List.of(aktiviteter), List.of());
    }

    private static Refusjonskrav krav(Arbeidsforholdsinformasjon arbeidsforhold, String journalpostId, Kravperioder... perioder) {
        var sortert = java.util.Arrays.stream(perioder)
            .sorted(java.util.Comparator.comparing(p -> p.periode().getFom())).toList();
        return new Refusjonskrav(arbeidsforhold, journalpostId, sortert.getFirst().refusjonPerMnd(), null, STP,
            sortert.stream().skip(1).map(p -> new Refusjonsendring(p.periode().getFom(), p.refusjonPerMnd())).toList(),
            List.of(aktivitet(List.of())), List.of());
    }

    private static Yrkesaktivitet aktivitet(List<Permisjon> permisjoner) {
        return new Yrkesaktivitet(List.of(new Periode(STP.minusYears(1), null)), permisjoner, List.of());
    }

    private static Permisjon permisjon(LocalDate fom, LocalDate tom, Permisjonstype type) {
        return new Permisjon(new Periode(fom, tom), new BigDecimal("100"), type);
    }

    private static Utbetalingsperiode utbetaling(LocalDate fom, LocalDate tom, String grad, String aktivitetsgrad) {
        return new Utbetalingsperiode(new Periode(fom, tom), new BigDecimal(grad),
            aktivitetsgrad == null ? null : new BigDecimal(aktivitetsgrad));
    }

    private static Kravperioder kravperiode(LocalDate fom, LocalDate tom, String månedsbeløp) {
        return new Kravperioder(new Periode(fom, tom), new BigDecimal(månedsbeløp));
    }

    private static Refusjonsperiode periode(LocalDate fom, LocalDate tom, String beløp) {
        return new Refusjonsperiode(new Periode(fom, tom), new BigDecimal(beløp), Utfall.GODKJENT, "101");
    }

    private static void assertPerioder(RefusjonsgrunnlagResultat resultat, Refusjonsperiode... forventet) {
        assertThat(resultat.refusjonsandeler()).singleElement().satisfies(a -> assertThat(a.refusjonskrav()).containsExactly(forventet));
    }
}
