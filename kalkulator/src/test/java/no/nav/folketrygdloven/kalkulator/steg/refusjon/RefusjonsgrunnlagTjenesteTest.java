package no.nav.folketrygdloven.kalkulator.steg.refusjon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import no.nav.folketrygdloven.beregningsgrunnlag.regelmodell.Periode;
import no.nav.folketrygdloven.kalkulator.KoblingReferanseMock;
import no.nav.folketrygdloven.kalkulator.input.BeregningsgrunnlagInput;
import no.nav.folketrygdloven.kalkulator.input.ForeldrepengerGrunnlag;
import no.nav.folketrygdloven.kalkulator.input.StegProsesseringInput;
import no.nav.folketrygdloven.kalkulator.input.VurderRefusjonBeregningsgrunnlagInput;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BGAndelArbeidsforholdDto;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningsgrunnlagDto;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningsgrunnlagGrunnlagDtoBuilder;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningsgrunnlagPeriodeDto;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningsgrunnlagPrStatusOgAndelDto;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningAktivitetAggregatDto;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningAktivitetDto;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningRefusjonOverstyringDto;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningRefusjonOverstyringerDto;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningRefusjonPeriodeDto;
import no.nav.folketrygdloven.kalkulator.modell.iay.InntektArbeidYtelseGrunnlagDto;
import no.nav.folketrygdloven.kalkulator.modell.iay.InntektArbeidYtelseGrunnlagDtoBuilder;
import no.nav.folketrygdloven.kalkulator.modell.iay.InntektsmeldingDto;
import no.nav.folketrygdloven.kalkulator.modell.iay.InntektsmeldingDtoBuilder;
import no.nav.folketrygdloven.kalkulator.modell.iay.RefusjonDto;
import no.nav.folketrygdloven.kalkulator.modell.refusjon.FordelingGrunnlag;
import no.nav.folketrygdloven.kalkulator.modell.refusjon.Refusjonsandel;
import no.nav.folketrygdloven.kalkulator.modell.refusjon.Refusjonsperiode;
import no.nav.folketrygdloven.kalkulator.modell.typer.Arbeidsgiver;
import no.nav.folketrygdloven.kalkulator.modell.typer.Beløp;
import no.nav.folketrygdloven.kalkulator.modell.typer.InternArbeidsforholdRefDto;
import no.nav.folketrygdloven.kalkulator.simulering.KalkulatorSimuleringInterface;
import no.nav.folketrygdloven.kalkulator.simulering.KalkulatorSimuleringTjeneste;
import no.nav.folketrygdloven.kalkulator.steg.BeregningsgrunnlagTjeneste;
import no.nav.folketrygdloven.kalkulator.testutilities.BeregningIAYTestUtil;
import no.nav.folketrygdloven.kalkulator.tid.Intervall;
import no.nav.folketrygdloven.kalkulus.felles.JournalpostId;
import no.nav.folketrygdloven.kalkulus.kodeverk.AktivitetStatus;
import no.nav.folketrygdloven.kalkulus.kodeverk.BeregningsgrunnlagTilstand;
import no.nav.folketrygdloven.kalkulus.kodeverk.Dekningsgrad;
import no.nav.folketrygdloven.kalkulus.kodeverk.FagsakYtelseType;
import no.nav.folketrygdloven.kalkulus.kodeverk.InntektsmeldingType;
import no.nav.folketrygdloven.kalkulus.kodeverk.OpptjeningAktivitetType;
import no.nav.folketrygdloven.kalkulus.kodeverk.PeriodeÅrsak;
import no.nav.folketrygdloven.kalkulus.kodeverk.RefusjonKilde;
import no.nav.folketrygdloven.kalkulus.kodeverk.RefusjonUtfall;

class RefusjonsgrunnlagTjenesteTest {

    private static final LocalDate FOM = LocalDate.of(2026, 1, 1);
    private static final InternArbeidsforholdRefDto REF = InternArbeidsforholdRefDto.namedRef("første");
    private final RefusjonsgrunnlagTjeneste tjeneste = new RefusjonsgrunnlagTjeneste();
    private final KalkulatorSimuleringInterface simulering = new KalkulatorSimuleringTjeneste();

    @Test
    void skal_periodisere_refusjon_på_eksisterende_andel() {
        var arbeidsgiver = Arbeidsgiver.virksomhet("999999999");
        var input = input(inntektsmelding(arbeidsgiver, REF, "101", "1234.56")
            .leggTil(new RefusjonDto(Beløp.fra(2000), FOM.plusMonths(3)))
            .medRefusjon(Beløp.fra(new BigDecimal("1234.56")), FOM.plusMonths(4).minusDays(1)).build());
        var bg = input.getBeregningsgrunnlag();
        var første = bg.getBeregningsgrunnlagPerioder().getFirst();
        BeregningsgrunnlagPrStatusOgAndelDto.ny().medAktivitetStatus(AktivitetStatus.ARBEIDSTAKER)
            .medArbforholdType(OpptjeningAktivitetType.ARBEID).medBeregnetPrÅr(Beløp.fra(400000))
            .medBGAndelArbeidsforhold(BGAndelArbeidsforholdDto.builder().medArbeidsgiver(arbeidsgiver)
                .medArbeidsforholdRef(REF).medArbeidsperiodeFom(FOM.minusYears(1))).build(første);
        BeregningsgrunnlagPeriodeDto.oppdater(første).medBeregningsgrunnlagPeriode(FOM, FOM.plusMonths(2).minusDays(1)).build();
        BeregningsgrunnlagPeriodeDto.kopier(første).medBeregningsgrunnlagPeriode(FOM.plusMonths(2), null)
            .leggTilPeriodeÅrsak(PeriodeÅrsak.GRADERING).build(bg);
        var aktiviteter = BeregningAktivitetAggregatDto.builder()
            .medSkjæringstidspunktOpptjening(FOM)
            .leggTilAktivitet(BeregningAktivitetDto.builder()
                .medArbeidsgiver(arbeidsgiver).medArbeidsforholdRef(REF)
                .medOpptjeningAktivitetType(OpptjeningAktivitetType.ARBEID)
                .medPeriode(Intervall.fraOgMed(FOM.minusYears(1))).build())
            .build();
        var grunnlag = BeregningsgrunnlagGrunnlagDtoBuilder.oppdatere(Optional.of(input.getBeregningsgrunnlagGrunnlag()))
            .medRegisterAktiviteter(aktiviteter).build(BeregningsgrunnlagTilstand.FORESLÅTT);
        input = input.medBeregningsgrunnlagGrunnlag(grunnlag);
        var iay = input.getIayGrunnlag();
        var vurdering = tjeneste.opprettFordelingGrunnlag(input).orElseThrow();
        var simulertFordeling = simulering.simulerRefusjonskrav(input);

        assertThat(simulertFordeling).isEqualTo(vurdering.fordelingGrunnlag());
        assertThat(vurdering.regelsporinger().regelsporingerGrunnlag()).isNotEmpty();
        assertThat(input.getBeregningsgrunnlag()).isSameAs(bg);
        assertThat(input.getIayGrunnlag()).isSameAs(iay);
        assertThat(bg.getBeregningsgrunnlagPerioder()).hasSize(2);
        var fastsetting = tjeneste.fastsettRefusjonsgrunnlag(input);
        assertThat(fastsetting.fordelingGrunnlag()).isEqualTo(vurdering.fordelingGrunnlag());

        input.leggTilToggle(BeregningsgrunnlagInput.REFUSJON_TOGGLE, true);
        var stegInput = new VurderRefusjonBeregningsgrunnlagInput(
            new StegProsesseringInput(input, BeregningsgrunnlagTilstand.FORESLÅTT));
        var resultat = new BeregningsgrunnlagTjeneste().vurderRefusjonskravForBeregninggrunnlag(stegInput);

        assertThat(resultat.getFordelingGrunnlag()).contains(vurdering.fordelingGrunnlag());
        var perioder = resultat.getBeregningsgrunnlag().getBeregningsgrunnlagPerioder();
        assertThat(perioder).extracting(BeregningsgrunnlagPeriodeDto::getPeriode).containsExactly(
            Intervall.fraOgMedTilOgMed(FOM, FOM.plusMonths(2).minusDays(1)),
            Intervall.fraOgMedTilOgMed(FOM.plusMonths(2), FOM.plusMonths(3).minusDays(1)),
            Intervall.fraOgMedTilOgMed(FOM.plusMonths(3), FOM.plusMonths(4).minusDays(1)),
            Intervall.fraOgMed(FOM.plusMonths(4)));
        assertThat(perioder).extracting(p -> p.getBeregningsgrunnlagPrStatusOgAndelList().getFirst()
            .getBgAndelArbeidsforhold().orElseThrow().getRefusjonskravPrÅr()).containsExactly(
                Beløp.fra(new BigDecimal("14814.72")), Beløp.fra(new BigDecimal("14814.72")),
                Beløp.fra(24000), Beløp.ZERO);
        assertThat(perioder).allSatisfy(p -> {
            assertThat(p.getBeregningsgrunnlagPrStatusOgAndelList()).singleElement().satisfies(andel -> {
                assertThat(andel.getArbeidsgiver()).contains(arbeidsgiver);
                assertThat(andel.getArbeidsforholdRef()).contains(REF);
                assertThat(andel.getBeregnetPrÅr()).isEqualTo(Beløp.fra(400000));
            });
        });
        assertThat(resultat.getFordelingGrunnlag().orElseThrow().refusjonsandeler()).singleElement().satisfies(andel -> {
            assertThat(andel.arbeidsgiver()).isEqualTo(arbeidsgiver);
            assertThat(andel.arbeidsforholdRef()).isEqualTo(REF);
            assertThat(andel.journalpostId()).isEqualTo(new JournalpostId("101"));
            assertThat(andel.kilde()).isEqualTo(RefusjonKilde.INNTEKTSMELDING);
            assertThat(andel.refusjonsperioder()).containsExactly(
                periode(FOM, FOM.plusMonths(3).minusDays(1), "1234.56"),
                periode(FOM.plusMonths(3), FOM.plusMonths(4).minusDays(1), "2000"),
                periode(FOM.plusMonths(4), new Periode(FOM, null).getTom(), "0"));
        });
        assertThat(bg.getBeregningsgrunnlagPerioder()).hasSize(2);
        assertThat(første.getBeregningsgrunnlagPrStatusOgAndelList().getFirst()
            .getBgAndelArbeidsforhold().orElseThrow().getRefusjon()).isEmpty();
    }

    @Test
    void skal_returnere_tomt_fordelingsgrunnlag_når_det_ikke_er_krav() {
        assertThat(tjeneste.fastsettRefusjonsgrunnlag(input()).fordelingGrunnlag().refusjonsandeler()).isEmpty();
    }

    @Test
    void skal_avvise_input_med_tomt_fordelingsgrunnlag() {
        var input = input().medFordelingGrunnlag(new FordelingGrunnlag(List.of()));
        assertThatThrownBy(() -> tjeneste.fastsettRefusjonsgrunnlag(input))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Fordelingsgrunnlag skal ikke være satt ved fastsetting av refusjonsgrunnlag.");
        assertThatThrownBy(() -> tjeneste.opprettFordelingGrunnlag(input))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Fordelingsgrunnlag skal ikke være satt ved fastsetting av refusjonsgrunnlag.");
        assertThatThrownBy(() -> simulering.simulerRefusjonskrav(input))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Fordelingsgrunnlag skal ikke være satt ved fastsetting av refusjonsgrunnlag.");
    }

    @Test
    void skal_avvise_input_med_fordelingsgrunnlag_som_inneholder_refusjon() {
        var andel = new Refusjonsandel(Arbeidsgiver.virksomhet("999999999"), REF, RefusjonKilde.INNTEKTSMELDING,
            new JournalpostId("101"), List.of(periode(FOM, new Periode(FOM, null).getTom(), "1000")));
        var input = input().medFordelingGrunnlag(new FordelingGrunnlag(List.of(andel)));

        assertThatThrownBy(() -> tjeneste.fastsettRefusjonsgrunnlag(input))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Fordelingsgrunnlag skal ikke være satt ved fastsetting av refusjonsgrunnlag.");
    }

    @Test
    void skal_slippe_journalpostfeil_fra_reglene_ut() {
        var im = inntektsmelding(Arbeidsgiver.virksomhet("999999999"), REF, null, "1000").build();
        var input = input(im);

        assertThatThrownBy(() -> tjeneste.fastsettRefusjonsgrunnlag(input))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("Journalpost er påkrevd");
    }

    @Test
    void skal_returnere_uendret_bg_for_ytelser_uten_refusjonsperiodisering() {
        var input = input();
        var ikkeStøttet = new BeregningsgrunnlagInput(new KoblingReferanseMock(FOM, FagsakYtelseType.FRISINN),
            input.getIayGrunnlag(), null, List.of(), null).medBeregningsgrunnlagGrunnlag(input.getBeregningsgrunnlagGrunnlag());

        assertThat(tjeneste.opprettFordelingGrunnlag(ikkeStøttet)).isEmpty();
        assertThat(simulering.simulerRefusjonskrav(ikkeStøttet).refusjonsandeler()).isEmpty();
        var resultat = tjeneste.fastsettRefusjonsgrunnlag(ikkeStøttet);

        assertThat(resultat.beregningsgrunnlag()).isSameAs(input.getBeregningsgrunnlag());
        assertThat(resultat.fordelingGrunnlag().refusjonsandeler()).isEmpty();
        assertThat(resultat.regelsporinger().regelsporingerGrunnlag()).isEmpty();
    }

    @Test
    void skal_ikke_bruke_overstyrt_startdato_for_matchende_arbeidsforhold() {
        var arbeidsgiver = Arbeidsgiver.virksomhet("999999999");
        var originalInput = input(inntektsmelding(arbeidsgiver, REF, "101", "1000").build());
        var overstyringer = BeregningRefusjonOverstyringerDto.builder()
            .leggTilOverstyring(new BeregningRefusjonOverstyringDto(arbeidsgiver, null,
                List.of(new BeregningRefusjonPeriodeDto(REF, FOM.plusDays(10))), null)).build();
        var grunnlag = BeregningsgrunnlagGrunnlagDtoBuilder.oppdatere(Optional.of(originalInput.getBeregningsgrunnlagGrunnlag()))
            .medRefusjonOverstyring(overstyringer).build(BeregningsgrunnlagTilstand.FORESLÅTT);
        var input = originalInput.medBeregningsgrunnlagGrunnlag(grunnlag);

        assertThat(tjeneste.fastsettRefusjonsgrunnlag(input).fordelingGrunnlag().refusjonsandeler())
            .singleElement().satisfies(andel -> assertThat(andel.refusjonsperioder()).containsExactly(
                periode(FOM, new Periode(FOM, null).getTom(), "1000")));
    }

    @Test
    void skal_ikke_bruke_senere_permisjonsstart_for_refusjonskrav() {
        var im = inntektsmelding(Arbeidsgiver.virksomhet("999999999"), REF, "101", "1000")
            .medStartDatoPermisjon(FOM.plusDays(10))
            .medInntektsmeldingType(InntektsmeldingType.REFUSJONSKRAV)
            .build();

        assertThat(tjeneste.fastsettRefusjonsgrunnlag(input(im)).fordelingGrunnlag().refusjonsandeler())
            .singleElement().satisfies(andel -> assertThat(andel.refusjonsperioder()).containsExactly(
                periode(FOM, new Periode(FOM, null).getTom(), "1000")));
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
        var bg = BeregningsgrunnlagDto.builder().medSkjæringstidspunkt(FOM).medGrunnbeløp(Beløp.fra(90000))
            .leggTilBeregningsgrunnlagPeriode(BeregningsgrunnlagPeriodeDto.ny().medBeregningsgrunnlagPeriode(FOM, null))
            .build();
        var grunnlag = BeregningsgrunnlagGrunnlagDtoBuilder.oppdatere(Optional.empty())
            .medBeregningsgrunnlag(bg).build(BeregningsgrunnlagTilstand.FORESLÅTT);
        return new BeregningsgrunnlagInput(new KoblingReferanseMock(FOM, FOM.minusDays(1)), iay, null, List.of(),
            new ForeldrepengerGrunnlag(Dekningsgrad.DEKNINGSGRAD_100, false)).medBeregningsgrunnlagGrunnlag(grunnlag);
    }

    private static InntektsmeldingDtoBuilder inntektsmelding(
        Arbeidsgiver arbeidsgiver, InternArbeidsforholdRefDto ref, String journalpostId, String beløp) {
        return InntektsmeldingDtoBuilder.builder().medArbeidsgiver(arbeidsgiver).medArbeidsforholdId(ref)
            .medJournalpostId(journalpostId == null ? null : new JournalpostId(journalpostId))
            .medStartDatoPermisjon(FOM).medBeløp(Beløp.fra(30000)).medRefusjon(Beløp.fra(new BigDecimal(beløp)));
    }

    private static Refusjonsperiode periode(LocalDate fom, LocalDate tom, String månedsbeløp) {
        return new Refusjonsperiode(Intervall.fraOgMedTilOgMed(fom, tom),
            Beløp.fra(new BigDecimal(månedsbeløp)), RefusjonUtfall.INNVILGET, null);
    }
}
