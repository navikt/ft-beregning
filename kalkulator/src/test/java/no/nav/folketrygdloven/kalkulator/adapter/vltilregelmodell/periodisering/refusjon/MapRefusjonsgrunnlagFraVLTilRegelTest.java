package no.nav.folketrygdloven.kalkulator.adapter.vltilregelmodell.periodisering.refusjon;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.Periode;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Permisjonstype;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Utbetalingsperiode;
import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.periodisering.refusjon.RefusjonsgrunnlagModell.Ytelsestype;
import no.nav.folketrygdloven.kalkulator.KoblingReferanseMock;
import no.nav.folketrygdloven.kalkulator.input.BeregningsgrunnlagInput;
import no.nav.folketrygdloven.kalkulator.input.ForeldrepengerGrunnlag;
import no.nav.folketrygdloven.kalkulator.input.SvangerskapspengerGrunnlag;
import no.nav.folketrygdloven.kalkulator.input.YtelsespesifiktGrunnlag;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningsgrunnlagDto;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningsgrunnlagGrunnlagDtoBuilder;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningsgrunnlagPeriodeDto;
import no.nav.folketrygdloven.kalkulator.modell.iay.InntektArbeidYtelseAggregatBuilder;
import no.nav.folketrygdloven.kalkulator.modell.iay.InntektArbeidYtelseGrunnlagDto;
import no.nav.folketrygdloven.kalkulator.modell.iay.InntektArbeidYtelseGrunnlagDtoBuilder;
import no.nav.folketrygdloven.kalkulator.modell.iay.InntektsmeldingDto;
import no.nav.folketrygdloven.kalkulator.modell.iay.InntektsmeldingDtoBuilder;
import no.nav.folketrygdloven.kalkulator.modell.iay.VersjonTypeDto;
import no.nav.folketrygdloven.kalkulator.modell.iay.YrkesaktivitetDtoBuilder;
import no.nav.folketrygdloven.kalkulator.modell.iay.YtelseDtoBuilder;
import no.nav.folketrygdloven.kalkulator.modell.iay.permisjon.PermisjonDtoBuilder;
import no.nav.folketrygdloven.kalkulator.modell.svp.AktivitetDto;
import no.nav.folketrygdloven.kalkulator.modell.svp.PeriodeMedUtbetalingsgradDto;
import no.nav.folketrygdloven.kalkulator.modell.svp.UtbetalingsgradPrAktivitetDto;
import no.nav.folketrygdloven.kalkulator.modell.typer.Aktivitetsgrad;
import no.nav.folketrygdloven.kalkulator.modell.typer.Arbeidsgiver;
import no.nav.folketrygdloven.kalkulator.modell.typer.Beløp;
import no.nav.folketrygdloven.kalkulator.modell.typer.InternArbeidsforholdRefDto;
import no.nav.folketrygdloven.kalkulator.modell.typer.Stillingsprosent;
import no.nav.folketrygdloven.kalkulator.modell.typer.Utbetalingsgrad;
import no.nav.folketrygdloven.kalkulator.testutilities.BeregningIAYTestUtil;
import no.nav.folketrygdloven.kalkulator.tid.Intervall;
import no.nav.folketrygdloven.kalkulus.felles.JournalpostId;
import no.nav.folketrygdloven.kalkulus.kodeverk.BeregningsgrunnlagTilstand;
import no.nav.folketrygdloven.kalkulus.kodeverk.Dekningsgrad;
import no.nav.folketrygdloven.kalkulus.kodeverk.FagsakYtelseType;
import no.nav.folketrygdloven.kalkulus.kodeverk.PermisjonsbeskrivelseType;
import no.nav.folketrygdloven.kalkulus.kodeverk.UttakArbeidType;
import no.nav.folketrygdloven.kalkulus.kodeverk.YtelseType;

class MapRefusjonsgrunnlagFraVLTilRegelTest {

    private static final LocalDate FOM = LocalDate.of(2026, 1, 1);
    private static final Arbeidsgiver ARBEIDSGIVER = Arbeidsgiver.virksomhet("999999999");
    private static final InternArbeidsforholdRefDto REF = InternArbeidsforholdRefDto.namedRef("første");

    @Test
    void skal_mappe_inntektsmeldingens_identitet_beløp_endringer_og_opphør() {
        var startdato = FOM.plusDays(3);
        var im = inntektsmelding(ARBEIDSGIVER, REF, "JP-101", "30000.25")
            .medStartDatoPermisjon(startdato)
            .leggTil(new no.nav.folketrygdloven.kalkulator.modell.iay.RefusjonDto(
                Beløp.fra(new BigDecimal("1234.56")), FOM.plusMonths(1)))
            .medRefusjon(Beløp.fra(new BigDecimal("30000.25")), FOM.plusMonths(2).minusDays(1))
            .build();

        var krav = MapRefusjonsgrunnlagFraVLTilRegel.map(input(im)).orElseThrow().refusjonskravListe().getFirst();

        assertThat(krav.arbeidsforholdsinformasjon().arbeidsgiver()).satisfies(arbeidsgiver -> {
            assertThat(arbeidsgiver.erOrganisasjon()).isTrue();
            assertThat(arbeidsgiver.getIdentifikator()).isEqualTo("999999999");
        });
        assertThat(krav.arbeidsforholdsinformasjon().arbeidsforholdId()).isEqualTo(REF.getReferanse());
        assertThat(krav.journalpostId()).isEqualTo("JP-101");
        assertThat(krav.refusjonPerMnd()).isEqualByComparingTo("30000.25");
        assertThat(krav.startdatoPermisjon()).isEqualTo(startdato);
        assertThat(krav.refusjonOpphører()).isEqualTo(FOM.plusMonths(2).minusDays(1));
        assertThat(krav.endringer()).containsExactly(new RefusjonsgrunnlagModell.Refusjonsendring(
            FOM.plusMonths(1), new BigDecimal("1234.56")));
    }

    @Test
    void skal_mappe_alle_permisjonstyper_til_regelmodellens_fire_grupper() {
        var im = inntektsmelding(ARBEIDSGIVER, REF, "101", "1000").build();
        var iay = iayMedArbeidOgInntektsmelding(im);
        var aktivitet = iay.getKladd().getAktørArbeidFraRegister().orElseThrow().hentAlleYrkesaktiviteter().iterator().next();
        var ya = YrkesaktivitetDtoBuilder.oppdatere(Optional.of(aktivitet));
        var typer = PermisjonsbeskrivelseType.values();
        for (var i = 0; i < typer.length; i++) {
            ya.leggTilPermisjon(permisjon(typer[i], i));
        }
        ya.leggTilPermisjon(permisjon(null, typer.length));
        ya.build();

        var mapped = MapRefusjonsgrunnlagFraVLTilRegel.map(input(iay.build())).orElseThrow();
        var mappedPermisjoner = mapped.refusjonskravListe().getFirst().yrkesaktiviteter().getFirst().permisjoner();

        assertThat(mappedPermisjoner).hasSize(typer.length + 1);
        for (var i = 0; i < typer.length; i++) {
            assertThat(mappedPermisjoner.get(i).type())
                .as("Permisjonstype %s", typer[i])
                .isEqualTo(forventetPermisjonstype(typer[i]));
        }
        assertThat(mappedPermisjoner.getLast().type()).isEqualTo(Permisjonstype.ANNEN);
    }

    @Test
    void skal_mappe_inngang_uten_inntektsmeldinger_til_tom_kravliste() {
        assertThat(MapRefusjonsgrunnlagFraVLTilRegel.map(input()).orElseThrow().refusjonskravListe()).isEmpty();
    }

    @Test
    void skal_mappe_registrerte_ytelser_til_seks_støttede_grupper_og_annen() {
        var iay = InntektArbeidYtelseGrunnlagDtoBuilder.nytt();
        var aggregat = InntektArbeidYtelseAggregatBuilder.oppdatere(
            iay.getKladd().getRegisterVersjon(), VersjonTypeDto.REGISTER);
        var aktørYtelse = aggregat.getAktørYtelseBuilder();
        for (var type : YtelseType.values()) {
            aktørYtelse.leggTilYtelse(YtelseDtoBuilder.ny()
                .medYtelseType(type).medPeriode(Intervall.fraOgMedTilOgMed(FOM, FOM.plusDays(1))));
        }
        iay.medData(aggregat.leggTilAktørYtelse(aktørYtelse));

        var mapped = MapRefusjonsgrunnlagFraVLTilRegel.map(input(iay.build())).orElseThrow();
        var mappedYtelser = mapped.ytelser();

        assertThat(mappedYtelser).hasSize(YtelseType.values().length);
        for (var i = 0; i < YtelseType.values().length; i++) {
            assertThat(mappedYtelser.get(i).type())
                .as("Ytelse %s", YtelseType.values()[i])
                .isEqualTo(forventetYtelsestype(YtelseType.values()[i]));
        }
    }

    @Test
    void skal_mappe_utbetalingsperioder_til_krav_aktivitet_og_grunnlag() {
        var im = inntektsmelding(ARBEIDSGIVER, REF, "101", "1000").build();
        var iay = iayMedArbeidOgInntektsmelding(im);
        var aktivitet = new AktivitetDto(ARBEIDSGIVER, REF, UttakArbeidType.ORDINÆRT_ARBEID);
        var vinduer = List.of(
            new PeriodeMedUtbetalingsgradDto(Intervall.fraOgMedTilOgMed(FOM, FOM.plusDays(10)),
                Utbetalingsgrad.fra(new BigDecimal("50")), Aktivitetsgrad.fra(new BigDecimal("37.5"))),
            new PeriodeMedUtbetalingsgradDto(Intervall.fraOgMedTilOgMed(FOM.plusDays(21), FOM.plusDays(30)),
                Utbetalingsgrad.fra(new BigDecimal("100"))));
        var grunnlag = new SvangerskapspengerGrunnlag(List.of(new UtbetalingsgradPrAktivitetDto(aktivitet, vinduer)));
        var mapped = MapRefusjonsgrunnlagFraVLTilRegel.map(input(iay.build(), FagsakYtelseType.SVANGERSKAPSPENGER, grunnlag))
            .orElseThrow();
        var forventet = List.of(
            new Utbetalingsperiode(new Periode(FOM, FOM.plusDays(10)), new BigDecimal("50"), new BigDecimal("37.5")),
            new Utbetalingsperiode(new Periode(FOM.plusDays(21), FOM.plusDays(30)), new BigDecimal("100"), null));

        assertThat(mapped.harUtbetalingsgradGrunnlag()).isTrue();
        assertThat(mapped.utbetalingsperioder()).containsExactlyElementsOf(forventet);
        assertThat(mapped.refusjonskravListe().getFirst().utbetalingsperioder()).containsExactlyElementsOf(forventet);
        assertThat(mapped.refusjonskravListe().getFirst().yrkesaktiviteter().getFirst().utbetalingsperioder())
            .containsExactlyElementsOf(forventet);
    }

    @Test
    void skal_støtte_alle_ytelser_som_har_refusjonsperiodisering() {
        var forventedeTyper = List.of(
            Map.entry(FagsakYtelseType.FORELDREPENGER, Ytelsestype.FORELDREPENGER),
            Map.entry(FagsakYtelseType.SVANGERSKAPSPENGER, Ytelsestype.SVANGERSKAPSPENGER),
            Map.entry(FagsakYtelseType.OMSORGSPENGER, Ytelsestype.OMSORGSPENGER),
            Map.entry(FagsakYtelseType.PLEIEPENGER_SYKT_BARN, Ytelsestype.PLEIEPENGER_SYKT_BARN),
            Map.entry(FagsakYtelseType.OPPLÆRINGSPENGER, Ytelsestype.OPPLÆRINGSPENGER),
            Map.entry(FagsakYtelseType.PLEIEPENGER_NÆRSTÅENDE, Ytelsestype.PLEIEPENGER_NÆRSTÅENDE));
        var iay = InntektArbeidYtelseGrunnlagDtoBuilder.nytt().build();
        var forventetPeriode = new Utbetalingsperiode(new Periode(FOM, FOM.plusDays(10)), new BigDecimal("50"), null);
        var aktivitet = new AktivitetDto(ARBEIDSGIVER, REF, UttakArbeidType.ORDINÆRT_ARBEID);
        var utbetalingsgrunnlag = new SvangerskapspengerGrunnlag(List.of(new UtbetalingsgradPrAktivitetDto(aktivitet,
            List.of(new PeriodeMedUtbetalingsgradDto(Intervall.fraOgMedTilOgMed(FOM, FOM.plusDays(10)),
                Utbetalingsgrad.fra(new BigDecimal("50")))))));

        for (var forventet : forventedeTyper) {
            var harUtbetalingsgrunnlag = forventet.getKey() != FagsakYtelseType.FORELDREPENGER;
            var ytelsespesifiktGrunnlag = harUtbetalingsgrunnlag ? utbetalingsgrunnlag
                : new ForeldrepengerGrunnlag(Dekningsgrad.DEKNINGSGRAD_100, false);
            var modell = MapRefusjonsgrunnlagFraVLTilRegel.map(
                input(iay, forventet.getKey(), ytelsespesifiktGrunnlag)).orElseThrow();

            assertThat(modell.ytelsestype()).isEqualTo(forventet.getValue());
            assertThat(modell.harUtbetalingsgradGrunnlag()).isEqualTo(harUtbetalingsgrunnlag);
            assertThat(modell.utbetalingsperioder())
                .containsExactlyElementsOf(harUtbetalingsgrunnlag ? List.of(forventetPeriode) : List.of());
        }
    }

    @Test
    void skal_sende_inntektsmelding_uten_krav_eller_yrkesaktivitet_videre_uten_journalpost() {
        var imUtenKrav = inntektsmelding(ARBEIDSGIVER, REF, null, "0").build();
        var utenKrav = MapRefusjonsgrunnlagFraVLTilRegel.map(input(imUtenKrav)).orElseThrow();
        assertThat(utenKrav.refusjonskravListe()).singleElement().satisfies(krav -> {
            assertThat(krav.journalpostId()).isNull();
            assertThat(krav.refusjonPerMnd()).isEqualByComparingTo(BigDecimal.ZERO);
        });

        var imUtenAktivitet = inntektsmelding(ARBEIDSGIVER, REF, null, "1000").build();
        var iayUtenArbeid = InntektArbeidYtelseGrunnlagDtoBuilder.nytt().medInntektsmeldinger(imUtenAktivitet).build();
        var utenAktivitet = MapRefusjonsgrunnlagFraVLTilRegel.map(input(iayUtenArbeid)).orElseThrow();
        assertThat(utenAktivitet.refusjonskravListe()).singleElement()
            .satisfies(krav -> assertThat(krav.yrkesaktiviteter()).isEmpty());
    }

    @Test
    void skal_mappe_arbeidsgiveridentitet_og_referanse_for_hvert_inntektsmeldingskrav() {
        var person = Arbeidsgiver.person(new no.nav.folketrygdloven.kalkulus.typer.AktørId("1111111111111"));
        var annenRef = InternArbeidsforholdRefDto.namedRef("andre");
        var utenReferanse = InternArbeidsforholdRefDto.nullRef();
        var im1 = inntektsmelding(ARBEIDSGIVER, REF, "101", "1000").build();
        var im2 = inntektsmelding(ARBEIDSGIVER, annenRef, "102", "2000").build();
        var im3 = inntektsmelding(person, utenReferanse, "103", "3000").build();
        var im4 = inntektsmelding(Arbeidsgiver.virksomhet("888888888"), REF, "104", "4000").build();
        var mapped = MapRefusjonsgrunnlagFraVLTilRegel.map(input(im1, im2, im3, im4)).orElseThrow();
        var krav = mapped.refusjonskravListe().stream()
            .sorted(java.util.Comparator.comparing(RefusjonsgrunnlagModell.Refusjonskrav::journalpostId)).toList();

        assertThat(krav).hasSize(4);
        assertThat(krav.get(0).arbeidsforholdsinformasjon().arbeidsgiver()).satisfies(arbeidsgiver -> {
            assertThat(arbeidsgiver.erOrganisasjon()).isTrue();
            assertThat(arbeidsgiver.getIdentifikator()).isEqualTo("999999999");
        });
        assertThat(krav.get(0).arbeidsforholdsinformasjon().arbeidsforholdId()).isEqualTo(REF.getReferanse());
        assertThat(krav.get(1).arbeidsforholdsinformasjon().arbeidsgiver()).satisfies(arbeidsgiver -> {
            assertThat(arbeidsgiver.erOrganisasjon()).isTrue();
            assertThat(arbeidsgiver.getIdentifikator()).isEqualTo("999999999");
        });
        assertThat(krav.get(1).arbeidsforholdsinformasjon().arbeidsforholdId()).isEqualTo(annenRef.getReferanse());
        assertThat(krav.get(2).arbeidsforholdsinformasjon().arbeidsgiver()).satisfies(arbeidsgiver -> {
            assertThat(arbeidsgiver.erOrganisasjon()).isFalse();
            assertThat(arbeidsgiver.getIdentifikator()).isEqualTo("1111111111111");
        });
        assertThat(krav.get(2).arbeidsforholdsinformasjon().arbeidsforholdId()).isEqualTo(utenReferanse.getReferanse());
        assertThat(krav.get(3).arbeidsforholdsinformasjon().arbeidsgiver()).satisfies(arbeidsgiver -> {
            assertThat(arbeidsgiver.erOrganisasjon()).isTrue();
            assertThat(arbeidsgiver.getIdentifikator()).isEqualTo("888888888");
        });
        assertThat(krav.get(3).arbeidsforholdsinformasjon().arbeidsforholdId()).isEqualTo(REF.getReferanse());
        assertThat(krav).extracting(RefusjonsgrunnlagModell.Refusjonskrav::journalpostId)
            .containsExactly("101", "102", "103", "104");
    }

    private static PermisjonDtoBuilder permisjon(PermisjonsbeskrivelseType type, int offset) {
        return PermisjonDtoBuilder.ny()
            .medPeriode(Intervall.fraOgMedTilOgMed(FOM.plusDays(offset), FOM.plusDays(offset + 1L)))
            .medProsentsats(Stillingsprosent.HUNDRED)
            .medPermisjonsbeskrivelseType(type);
    }

    private static Permisjonstype forventetPermisjonstype(PermisjonsbeskrivelseType type) {
        if (type == null) {
            return Permisjonstype.ANNEN;
        }
        return switch (type) {
            case PERMISJON_MED_FORELDREPENGER -> Permisjonstype.PERMISJON_MED_FORELDREPENGER;
            case VELFERDSPERMISJON -> Permisjonstype.VELFERDSPERMISJON;
            case ANNEN_PERMISJON_LOVFESTET -> Permisjonstype.ANNEN_PERMISJON_LOVFESTET;
            default -> Permisjonstype.ANNEN;
        };
    }

    private static Ytelsestype forventetYtelsestype(YtelseType type) {
        return switch (type) {
            case FORELDREPENGER -> Ytelsestype.FORELDREPENGER;
            case SVANGERSKAPSPENGER -> Ytelsestype.SVANGERSKAPSPENGER;
            case OMSORGSPENGER -> Ytelsestype.OMSORGSPENGER;
            case PLEIEPENGER_SYKT_BARN -> Ytelsestype.PLEIEPENGER_SYKT_BARN;
            case OPPLÆRINGSPENGER -> Ytelsestype.OPPLÆRINGSPENGER;
            case PLEIEPENGER_NÆRSTÅENDE -> Ytelsestype.PLEIEPENGER_NÆRSTÅENDE;
            default -> Ytelsestype.ANNEN;
        };
    }

    private static InntektArbeidYtelseGrunnlagDtoBuilder iayMedArbeidOgInntektsmelding(InntektsmeldingDto im) {
        var iay = InntektArbeidYtelseGrunnlagDtoBuilder.nytt().medInntektsmeldinger(im);
        BeregningIAYTestUtil.byggArbeidForBehandling(FOM, Intervall.fraOgMed(FOM.minusYears(1)),
            im.getArbeidsforholdRef(), im.getArbeidsgiver(), iay);
        return iay;
    }

    private static BeregningsgrunnlagInput input(InntektsmeldingDto... inntektsmeldinger) {
        var iay = InntektArbeidYtelseGrunnlagDtoBuilder.nytt();
        for (var im : inntektsmeldinger) {
            BeregningIAYTestUtil.byggArbeidForBehandling(FOM, Intervall.fraOgMed(FOM.minusYears(1)),
                im.getArbeidsforholdRef(), im.getArbeidsgiver(), iay);
        }
        iay.medInntektsmeldinger(inntektsmeldinger);
        return input(iay.build());
    }

    private static BeregningsgrunnlagInput input(InntektArbeidYtelseGrunnlagDto iay) {
        return input(iay, FagsakYtelseType.FORELDREPENGER, new ForeldrepengerGrunnlag(Dekningsgrad.DEKNINGSGRAD_100, false));
    }

    private static BeregningsgrunnlagInput input(InntektArbeidYtelseGrunnlagDto iay, FagsakYtelseType ytelseType,
                                                  YtelsespesifiktGrunnlag ytelsespesifiktGrunnlag) {
        var bg = BeregningsgrunnlagDto.builder().medSkjæringstidspunkt(FOM).medGrunnbeløp(Beløp.fra(90000))
            .leggTilBeregningsgrunnlagPeriode(BeregningsgrunnlagPeriodeDto.ny().medBeregningsgrunnlagPeriode(FOM, null))
            .build();
        var grunnlag = BeregningsgrunnlagGrunnlagDtoBuilder.oppdatere(Optional.empty())
            .medBeregningsgrunnlag(bg).build(BeregningsgrunnlagTilstand.FORESLÅTT);
        return new BeregningsgrunnlagInput(new KoblingReferanseMock(FOM, ytelseType), iay, null, List.of(),
            ytelsespesifiktGrunnlag).medBeregningsgrunnlagGrunnlag(grunnlag);
    }

    private static InntektsmeldingDtoBuilder inntektsmelding(Arbeidsgiver arbeidsgiver,
                                                              InternArbeidsforholdRefDto ref,
                                                              String journalpostId, String beløp) {
        return InntektsmeldingDtoBuilder.builder().medArbeidsgiver(arbeidsgiver).medArbeidsforholdId(ref)
            .medJournalpostId(journalpostId == null ? null : new JournalpostId(journalpostId))
            .medStartDatoPermisjon(FOM).medBeløp(Beløp.fra(30000)).medRefusjon(Beløp.fra(new BigDecimal(beløp)));
    }
}
