package no.nav.folketrygdloven.kalkulator.avklaringsbehov;

import static no.nav.fpsak.tidsserie.LocalDateInterval.TIDENES_ENDE;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import no.nav.folketrygdloven.kalkulator.KoblingReferanseMock;
import no.nav.folketrygdloven.kalkulator.avklaringsbehov.dto.OverstyrRefusjonDto;
import no.nav.folketrygdloven.kalkulator.avklaringsbehov.dto.RefusjonOverstyringAndel;
import no.nav.folketrygdloven.kalkulator.avklaringsbehov.dto.RefusjonOverstyringAndel.RefusjonOverstyringPeriode;
import no.nav.folketrygdloven.kalkulator.input.BeregningsgrunnlagInput;
import no.nav.folketrygdloven.kalkulator.input.ForeldrepengerGrunnlag;
import no.nav.folketrygdloven.kalkulator.input.HåndterBeregningsgrunnlagInput;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BGAndelArbeidsforholdDto;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningsgrunnlagDto;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningsgrunnlagGrunnlagDtoBuilder;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningsgrunnlagPeriodeDto;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningsgrunnlagPrStatusOgAndelDto;
import no.nav.folketrygdloven.kalkulator.modell.iay.InntektArbeidYtelseGrunnlagDtoBuilder;
import no.nav.folketrygdloven.kalkulator.modell.refusjon.FordelingGrunnlag;
import no.nav.folketrygdloven.kalkulator.modell.refusjon.Refusjonsandel;
import no.nav.folketrygdloven.kalkulator.modell.refusjon.Refusjonsperiode;
import no.nav.folketrygdloven.kalkulator.modell.typer.Arbeidsgiver;
import no.nav.folketrygdloven.kalkulator.modell.typer.Beløp;
import no.nav.folketrygdloven.kalkulator.modell.typer.InternArbeidsforholdRefDto;
import no.nav.folketrygdloven.kalkulator.modell.typer.Refusjon;
import no.nav.folketrygdloven.kalkulator.tid.Intervall;
import no.nav.folketrygdloven.kalkulus.felles.JournalpostId;
import no.nav.folketrygdloven.kalkulus.kodeverk.AktivitetStatus;
import no.nav.folketrygdloven.kalkulus.kodeverk.BeregningsgrunnlagTilstand;
import no.nav.folketrygdloven.kalkulus.kodeverk.Dekningsgrad;
import no.nav.folketrygdloven.kalkulus.kodeverk.OpptjeningAktivitetType;
import no.nav.folketrygdloven.kalkulus.kodeverk.RefusjonKilde;
import no.nav.folketrygdloven.kalkulus.kodeverk.RefusjonUtfall;
import no.nav.folketrygdloven.kalkulus.kodeverk.RefusjonUtfallÅrsak;
import no.nav.folketrygdloven.kalkulus.kodeverk.Utfall;

class RefusjonOverstyringHåndtererTest {

    private static final Arbeidsgiver ARBEIDSGIVER = Arbeidsgiver.virksomhet("999999999");
    private static final Arbeidsgiver ANNEN_ARBEIDSGIVER = Arbeidsgiver.virksomhet("888888888");
    private static final InternArbeidsforholdRefDto REF = InternArbeidsforholdRefDto.nullRef();
    private static final LocalDate FOM = LocalDate.of(2026, 1, 1);
    private static final LocalDate TOM = LocalDate.of(2026, 1, 31);

    private final Refusjonsandel inntektsmelding = new Refusjonsandel(ARBEIDSGIVER, REF, RefusjonKilde.INNTEKTSMELDING,
        new JournalpostId("1"), List.of(lagRefusjonsperiode(10000)));
    private final Refusjonsandel gammelSaksbehandlerandel = new Refusjonsandel(ARBEIDSGIVER, REF, RefusjonKilde.SAKSBEHANDLER, null,
        List.of(lagRefusjonsperiode(20000)));

    @Test
    void erstatter_saksbehandlers_andel_og_beholder_inntektsmeldingen() {
        var forrige = new FordelingGrunnlag(List.of(inntektsmelding, gammelSaksbehandlerandel));

        var nytt = RefusjonOverstyringHåndterer.lagNyttFordelingGrunnlag(forrige,
            lagOverstyring(lagOverstyrtAndel(ARBEIDSGIVER, RefusjonKilde.SAKSBEHANDLER, 15000)));

        assertThat(nytt.refusjonsandeler()).hasSize(2).contains(inntektsmelding).doesNotContain(gammelSaksbehandlerandel);
        assertThat(hentSaksbehandlerandel(nytt).refusjonsperioder()).containsExactly(lagRefusjonsperiode(15000));
        assertThat(forrige.refusjonsandeler()).containsExactly(inntektsmelding, gammelSaksbehandlerandel);
    }

    @Test
    void legger_til_saksbehandlers_andel_når_den_ikke_finnes_fra_før() {
        var forrige = new FordelingGrunnlag(List.of(inntektsmelding));

        var nytt = RefusjonOverstyringHåndterer.lagNyttFordelingGrunnlag(forrige,
            lagOverstyring(lagOverstyrtAndel(ANNEN_ARBEIDSGIVER, RefusjonKilde.SAKSBEHANDLER, 5000)));

        assertThat(nytt.refusjonsandeler()).hasSize(2).contains(inntektsmelding);
        assertThat(hentSaksbehandlerandel(nytt).arbeidsgiver()).isEqualTo(ANNEN_ARBEIDSGIVER);
    }

    @Test
    void ignorerer_overstyrte_andeler_med_kilde_inntektsmelding() {
        var forrige = new FordelingGrunnlag(List.of(inntektsmelding));

        var nytt = RefusjonOverstyringHåndterer.lagNyttFordelingGrunnlag(forrige,
            lagOverstyring(lagOverstyrtAndel(ARBEIDSGIVER, RefusjonKilde.INNTEKTSMELDING, 99999)));

        assertThat(nytt.refusjonsandeler()).containsExactly(inntektsmelding);
    }

    @Test
    void siste_overstyrte_andel_vinner_ved_duplikater() {
        var forrige = new FordelingGrunnlag(List.of());

        var nytt = RefusjonOverstyringHåndterer.lagNyttFordelingGrunnlag(forrige, lagOverstyring(
            lagOverstyrtAndel(ARBEIDSGIVER, RefusjonKilde.SAKSBEHANDLER, 15000),
            lagOverstyrtAndel(ARBEIDSGIVER, RefusjonKilde.SAKSBEHANDLER, 12000)));

        assertThat(nytt.refusjonsandeler()).hasSize(1);
        assertThat(hentSaksbehandlerandel(nytt).refusjonsperioder()).containsExactly(lagRefusjonsperiode(12000));
    }

    @Test
    void oppdaterer_ny_og_eksisterende_saksbehandlerrefusjon_og_periodiserer_endring_og_opphør() {
        var bg = lagBeregningsgrunnlag();
        var p = BeregningsgrunnlagPeriodeDto.ny().medBeregningsgrunnlagPeriode(FOM, null).build(bg);
        var ref1 = InternArbeidsforholdRefDto.namedRef("første");
        var ref2 = InternArbeidsforholdRefDto.namedRef("andre");
        var ref3 = InternArbeidsforholdRefDto.namedRef("tredje");
        leggTilAndel(p, ARBEIDSGIVER, ref1, 1L, 100000, Refusjon.medSaksbehandletRefusjonPrÅr(Beløp.fra(12000)));
        leggTilAndel(p, ARBEIDSGIVER, ref2, 2L, 200000, null);
        leggTilAndel(p, ARBEIDSGIVER, ref3, 3L, 300000,
            Refusjon.medRefusjonskravPrÅr(Beløp.fra(36000), null, Utfall.GODKJENT));
        var gammelOverstyring = lagRefusjonsandelForSbh(ARBEIDSGIVER, ref1, lagRefusjonsperiode(FOM, null, "1000"));
        var inntektsmeldingAndel = new Refusjonsandel(ARBEIDSGIVER, ref3, RefusjonKilde.INNTEKTSMELDING, new JournalpostId("101"),
            List.of(lagRefusjonsperiode(FOM, null, "3000")));
        var forrigeFordelingGrunnlag = new FordelingGrunnlag(List.of(gammelOverstyring, inntektsmeldingAndel));
        var håndterInput = new HåndterBeregningsgrunnlagInput(
            lagInput(bg).medFordelingGrunnlag(forrigeFordelingGrunnlag), BeregningsgrunnlagTilstand.FASTSATT_INN);
        var endringsdato = FOM.plusMonths(1);
        var opphørsdato = FOM.plusMonths(2);
        var årsak = RefusjonUtfallÅrsak.AVTALT_MED_ARBEIDSGIVER;
        var dto = lagOverstyring(
            lagOverstyrtAndel(ARBEIDSGIVER, ref1, RefusjonKilde.SAKSBEHANDLER,
                new RefusjonOverstyringPeriode(FOM, endringsdato.minusDays(1), BigDecimal.valueOf(1000), RefusjonUtfall.INNVILGET, årsak),
                new RefusjonOverstyringPeriode(endringsdato, opphørsdato.minusDays(1), BigDecimal.valueOf(4000), RefusjonUtfall.INNVILGET, årsak),
                new RefusjonOverstyringPeriode(opphørsdato, TIDENES_ENDE, BigDecimal.ZERO, RefusjonUtfall.INNVILGET, årsak)),
            lagOverstyrtAndel(ARBEIDSGIVER, ref2, RefusjonKilde.SAKSBEHANDLER,
                new RefusjonOverstyringPeriode(FOM, TIDENES_ENDE, BigDecimal.valueOf(6000), RefusjonUtfall.INNVILGET, årsak)));

        var resultat = RefusjonOverstyringHåndterer.håndter(håndterInput, dto);

        var nyeRefusjonsandeler = resultat.fordelingGrunnlag().refusjonsandeler();
        assertThat(nyeRefusjonsandeler).containsExactlyInAnyOrder(
            lagRefusjonsandelForSbh(ARBEIDSGIVER, ref1,
                new Refusjonsperiode(Intervall.fraOgMedTilOgMed(FOM, endringsdato.minusDays(1)), Beløp.fra(1000),
                    RefusjonUtfall.INNVILGET, årsak),
                new Refusjonsperiode(Intervall.fraOgMedTilOgMed(endringsdato, opphørsdato.minusDays(1)), Beløp.fra(4000),
                    RefusjonUtfall.INNVILGET, årsak),
                new Refusjonsperiode(Intervall.fraOgMed(opphørsdato), Beløp.ZERO, RefusjonUtfall.INNVILGET, årsak)),
            lagRefusjonsandelForSbh(ARBEIDSGIVER, ref2,
                new Refusjonsperiode(Intervall.fraOgMed(FOM), Beløp.fra(6000), RefusjonUtfall.INNVILGET, årsak)),
            inntektsmeldingAndel);

        var perioder = resultat.beregningsgrunnlagGrunnlag().getBeregningsgrunnlag().getBeregningsgrunnlagPerioder();
        assertThat(perioder).extracting(BeregningsgrunnlagPeriodeDto::getPeriode).containsExactly(
            Intervall.fraOgMedTilOgMed(FOM, endringsdato.minusDays(1)),
            Intervall.fraOgMedTilOgMed(endringsdato, opphørsdato.minusDays(1)), Intervall.fraOgMed(opphørsdato));
        assertThat(perioder).extracting(periode -> hentArbeidsforhold(periode, ref1).getSaksbehandletRefusjonPrÅr())
            .containsExactly(Beløp.fra(12000), Beløp.fra(48000), Beløp.ZERO);
        assertThat(perioder).allSatisfy(periode -> {
            assertThat(periode.getBeregningsgrunnlagPrStatusOgAndelList()).hasSize(3);
            assertThat(hentArbeidsforhold(periode, ref2).getSaksbehandletRefusjonPrÅr()).isEqualTo(Beløp.fra(72000));
            assertThat(hentArbeidsforhold(periode, ref3).getRefusjonskravPrÅr()).isEqualTo(Beløp.fra(36000));
        });
        assertThat(forrigeFordelingGrunnlag.refusjonsandeler()).containsExactly(gammelOverstyring, inntektsmeldingAndel);
        var opprinneligPeriode = bg.getBeregningsgrunnlagPerioder().getFirst();
        assertThat(hentArbeidsforhold(opprinneligPeriode, ref1).getSaksbehandletRefusjonPrÅr()).isEqualTo(Beløp.fra(12000));
        assertThat(hentArbeidsforhold(opprinneligPeriode, ref3).getRefusjonskravPrÅr()).isEqualTo(Beløp.fra(36000));
        assertThat(opprinneligPeriode.getPeriode()).isEqualTo(Intervall.fraOgMed(FOM));
    }

    private static BeregningsgrunnlagDto lagBeregningsgrunnlag() {
        return BeregningsgrunnlagDto.builder().medSkjæringstidspunkt(FOM).medGrunnbeløp(Beløp.fra(90000)).build();
    }

    private static BeregningsgrunnlagInput lagInput(BeregningsgrunnlagDto bg) {
        var grunnlag = BeregningsgrunnlagGrunnlagDtoBuilder.oppdatere(Optional.empty())
            .medBeregningsgrunnlag(bg).build(BeregningsgrunnlagTilstand.FORESLÅTT);
        return new BeregningsgrunnlagInput(new KoblingReferanseMock(FOM, FOM.minusDays(1)),
            InntektArbeidYtelseGrunnlagDtoBuilder.nytt().build(), null, List.of(),
            new ForeldrepengerGrunnlag(Dekningsgrad.DEKNINGSGRAD_100, false)).medBeregningsgrunnlagGrunnlag(grunnlag);
    }

    private static void leggTilAndel(BeregningsgrunnlagPeriodeDto p, Arbeidsgiver ag, InternArbeidsforholdRefDto ref,
                                     Long andelsnr, int beregnet, Refusjon refusjon) {
        BeregningsgrunnlagPrStatusOgAndelDto.ny().medAndelsnr(andelsnr).medAktivitetStatus(AktivitetStatus.ARBEIDSTAKER)
            .medArbforholdType(OpptjeningAktivitetType.ARBEID).medBeregnetPrÅr(Beløp.fra(beregnet))
            .medBGAndelArbeidsforhold(BGAndelArbeidsforholdDto.builder().medArbeidsgiver(ag).medArbeidsforholdRef(ref)
                .medArbeidsperiodeFom(FOM.minusYears(1)).medRefusjon(refusjon))
            .build(p);
    }

    private static BGAndelArbeidsforholdDto hentArbeidsforhold(BeregningsgrunnlagPeriodeDto p, InternArbeidsforholdRefDto ref) {
        return p.getBeregningsgrunnlagPrStatusOgAndelList().stream()
            .filter(andel -> andel.getArbeidsforholdRef().filter(ref::equals).isPresent())
            .findFirst().orElseThrow().getBgAndelArbeidsforhold().orElseThrow();
    }

    private static Refusjonsandel lagRefusjonsandelForSbh(Arbeidsgiver ag, InternArbeidsforholdRefDto ref, Refusjonsperiode... perioder) {
        return new Refusjonsandel(ag, ref, RefusjonKilde.SAKSBEHANDLER, null, List.of(perioder));
    }

    private static Refusjonsperiode lagRefusjonsperiode(LocalDate fom, LocalDate tom, String beløp) {
        return new Refusjonsperiode(Intervall.fraOgMedTilOgMed(fom, tom == null ? TIDENES_ENDE : tom),
            Beløp.fra(new BigDecimal(beløp)), RefusjonUtfall.INNVILGET, null);
    }

    private static Refusjonsandel hentSaksbehandlerandel(FordelingGrunnlag grunnlag) {
        return grunnlag.refusjonsandeler().stream().filter(a -> a.kilde() == RefusjonKilde.SAKSBEHANDLER).findFirst().orElseThrow();
    }

    private static OverstyrRefusjonDto lagOverstyring(RefusjonOverstyringAndel... andeler) {
        return new OverstyrRefusjonDto(List.of(andeler));
    }

    private static RefusjonOverstyringAndel lagOverstyrtAndel(Arbeidsgiver arbeidsgiver, RefusjonKilde kilde, int refusjonPrMnd) {
        return new RefusjonOverstyringAndel(arbeidsgiver, REF, kilde,
            List.of(new RefusjonOverstyringPeriode(FOM, TOM, BigDecimal.valueOf(refusjonPrMnd), RefusjonUtfall.INNVILGET, null)));
    }

    private static RefusjonOverstyringAndel lagOverstyrtAndel(Arbeidsgiver arbeidsgiver, InternArbeidsforholdRefDto ref, RefusjonKilde kilde,
                                                           RefusjonOverstyringPeriode... perioder) {
        return new RefusjonOverstyringAndel(arbeidsgiver, ref, kilde, List.of(perioder));
    }

    private static Refusjonsperiode lagRefusjonsperiode(int refusjonPrMnd) {
        return new Refusjonsperiode(Intervall.fraOgMedTilOgMed(FOM, TOM), Beløp.fra(BigDecimal.valueOf(refusjonPrMnd)),
            RefusjonUtfall.INNVILGET, null);
    }
}
