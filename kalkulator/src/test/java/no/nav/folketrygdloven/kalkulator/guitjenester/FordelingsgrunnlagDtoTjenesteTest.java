package no.nav.folketrygdloven.kalkulator.guitjenester;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BGAndelArbeidsforholdDto;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningsgrunnlagDto;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningsgrunnlagPeriodeDto;
import no.nav.folketrygdloven.kalkulator.modell.beregningsgrunnlag.BeregningsgrunnlagPrStatusOgAndelDto;
import no.nav.folketrygdloven.kalkulator.modell.refusjon.FordelingGrunnlag;
import no.nav.folketrygdloven.kalkulator.modell.refusjon.Refusjonsandel;
import no.nav.folketrygdloven.kalkulator.modell.refusjon.Refusjonsperiode;
import no.nav.folketrygdloven.kalkulator.modell.typer.Arbeidsgiver;
import no.nav.folketrygdloven.kalkulator.modell.typer.Beløp;
import no.nav.folketrygdloven.kalkulator.modell.typer.InternArbeidsforholdRefDto;
import no.nav.folketrygdloven.kalkulator.tid.Intervall;
import no.nav.folketrygdloven.kalkulus.felles.JournalpostId;
import no.nav.folketrygdloven.kalkulus.kodeverk.AktivitetStatus;
import no.nav.folketrygdloven.kalkulus.kodeverk.AndelKilde;
import no.nav.folketrygdloven.kalkulus.kodeverk.Inntektskategori;
import no.nav.folketrygdloven.kalkulus.kodeverk.RefusjonKilde;
import no.nav.folketrygdloven.kalkulus.kodeverk.RefusjonUtfall;
import no.nav.folketrygdloven.kalkulus.kodeverk.RefusjonUtfallÅrsak;
import no.nav.folketrygdloven.kalkulus.response.fordelingsgrunnlag.gui.RefusjonsandelDto;
import no.nav.folketrygdloven.kalkulus.typer.AktørId;

class FordelingsgrunnlagDtoTjenesteTest {

    private static final LocalDate PERIODE_FOM = LocalDate.of(2026, 1, 1);
    private static final LocalDate PERIODE_MELLOM = LocalDate.of(2026, 1, 31);
    private static final LocalDate PERIODE_TOM = LocalDate.of(2026, 2, 28);
    private static final String ORGNR = "000000000";

    private final BeregningsgrunnlagGuiTjeneste guiTjeneste = new BeregningsgrunnlagGuiTjeneste();

    @Test
    void mapper_fordelingsgrunnlag_med_andeler_perioder_og_valgfrie_felt() {
        var virksomhetsref = InternArbeidsforholdRefDto.namedRef("test-virksomhet");
        var virksomhetsandel = new Refusjonsandel(
                Arbeidsgiver.virksomhet(ORGNR),
                virksomhetsref,
                RefusjonKilde.SAKSBEHANDLER,
                null,
                List.of(
                        new Refusjonsperiode(
                                Intervall.fraOgMedTilOgMed(PERIODE_FOM, PERIODE_MELLOM),
                                Beløp.fra(new BigDecimal("1250.50")),
                                RefusjonUtfall.REDUSERT,
                                RefusjonUtfallÅrsak.ALLEREDE_DIREKTE_UTBETALT),
                        new Refusjonsperiode(
                                Intervall.fraOgMedTilOgMed(PERIODE_MELLOM.plusDays(1), PERIODE_TOM),
                                Beløp.fra(new BigDecimal("875.25")),
                                RefusjonUtfall.INNVILGET,
                                null)));
        var journalpostId = new JournalpostId("JP-test-1");
        var aktørId = AktørId.dummy();
        var personandel = new Refusjonsandel(
                Arbeidsgiver.person(aktørId),
                InternArbeidsforholdRefDto.nullRef(),
                RefusjonKilde.INNTEKTSMELDING,
                journalpostId,
                List.of(new Refusjonsperiode(
                        Intervall.fraOgMedTilOgMed(PERIODE_FOM, PERIODE_TOM),
                        Beløp.fra(new BigDecimal("640.00")),
                        null,
                        null)));
        var grunnlag = new FordelingGrunnlag(List.of(virksomhetsandel, personandel));

        var resultat = guiTjeneste.lagFordelingsgrunnlagDto(grunnlag);

        assertThat(resultat.refusjonsandeler()).hasSize(2);
        var virksomhetsDto = resultat.refusjonsandeler().get(0);
        assertThat(virksomhetsDto.arbeidsgiverIdent()).isEqualTo(ORGNR);
        assertThat(virksomhetsDto.arbeidsforholdId()).isEqualTo(virksomhetsref.getReferanse());
        assertThat(virksomhetsDto.kilde()).isEqualTo(RefusjonKilde.SAKSBEHANDLER);
        assertThat(virksomhetsDto.journalpostId()).isNull();
        assertThat(virksomhetsDto.refusjonsperioder()).hasSize(2);

        var førstePeriode = virksomhetsDto.refusjonsperioder().get(0);
        assertThat(førstePeriode.fom()).isEqualTo(PERIODE_FOM);
        assertThat(førstePeriode.tom()).isEqualTo(PERIODE_MELLOM);
        assertThat(førstePeriode.refusjonPrMnd().verdi()).isEqualByComparingTo("1250.50");
        assertThat(førstePeriode.utfall()).isEqualTo(RefusjonUtfall.REDUSERT);
        assertThat(førstePeriode.utfallÅrsak()).isEqualTo(RefusjonUtfallÅrsak.ALLEREDE_DIREKTE_UTBETALT);

        var andrePeriode = virksomhetsDto.refusjonsperioder().get(1);
        assertThat(andrePeriode.fom()).isEqualTo(PERIODE_MELLOM.plusDays(1));
        assertThat(andrePeriode.tom()).isEqualTo(PERIODE_TOM);
        assertThat(andrePeriode.refusjonPrMnd().verdi()).isEqualByComparingTo("875.25");
        assertThat(andrePeriode.utfall()).isEqualTo(RefusjonUtfall.INNVILGET);
        assertThat(andrePeriode.utfallÅrsak()).isNull();

        var personDto = resultat.refusjonsandeler().get(1);
        assertThat(personDto.arbeidsgiverIdent()).isEqualTo(aktørId.getId());
        assertThat(personDto.arbeidsforholdId()).isNull();
        assertThat(personDto.kilde()).isEqualTo(RefusjonKilde.INNTEKTSMELDING);
        assertThat(personDto.journalpostId()).isEqualTo(journalpostId);
        assertThat(personDto.refusjonsperioder()).hasSize(1);
        var personperiode = personDto.refusjonsperioder().get(0);
        assertThat(personperiode.fom()).isEqualTo(PERIODE_FOM);
        assertThat(personperiode.tom()).isEqualTo(PERIODE_TOM);
        assertThat(personperiode.refusjonPrMnd().verdi()).isEqualByComparingTo("640.00");
        assertThat(personperiode.utfall()).isNull();
        assertThat(personperiode.utfallÅrsak()).isNull();
    }

    @Test
    void tomt_fordelingsgrunnlag_mappes_til_tom_liste() {
        var resultat = guiTjeneste.lagFordelingsgrunnlagDto(new FordelingGrunnlag(List.of()));

        assertThat(resultat.refusjonsandeler()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(AndelKilde.class)
    void andel_i_første_periode_bruker_eksisterende_kildeklassifisering(AndelKilde kilde) {
        var bg = lagBeregningsgrunnlag();
        var periode = lagPeriode(bg, PERIODE_FOM, null);
        var ref = InternArbeidsforholdRefDto.namedRef("eksisterende");
        leggTilAndel(periode, ORGNR, ref, kilde, 1L);

        assertThat(mapTilkommet(bg, ORGNR, ref)).isEqualTo(EnumSet.of(
            AndelKilde.PROSESS_PERIODISERING, AndelKilde.PROSESS_PERIODISERING_TILKOMMET_INNTEKT,
            AndelKilde.SAKSBEHANDLER_FORDELING, AndelKilde.PROSESS_OMFORDELING).contains(kilde));
    }

    @Test
    void manglende_match_i_første_periode_er_tilkommet_selv_uten_match_i_senere_perioder() {
        var bg = lagBeregningsgrunnlag();
        var første = lagPeriode(bg, PERIODE_FOM, PERIODE_MELLOM);
        var ref = InternArbeidsforholdRefDto.namedRef("eksisterende");
        leggTilAndel(første, ORGNR, ref, AndelKilde.PROSESS_START, 1L);
        var senere = lagPeriode(bg, PERIODE_MELLOM.plusDays(1), null);
        var senereRef = InternArbeidsforholdRefDto.namedRef("senere");
        leggTilAndel(senere, ORGNR, senereRef, AndelKilde.PROSESS_PERIODISERING, 2L);

        assertThat(mapTilkommet(bg, ORGNR, senereRef)).isTrue();
        assertThat(mapTilkommet(bg, ORGNR, InternArbeidsforholdRefDto.namedRef("uten-match"))).isTrue();
    }

    @Test
    void senere_perioder_endrer_ikke_klassifiseringen_i_første_periode() {
        var bg = lagBeregningsgrunnlag();
        var ref = InternArbeidsforholdRefDto.namedRef("eksisterende");
        var senere = lagPeriode(bg, PERIODE_MELLOM.plusDays(1), null);
        leggTilAndel(senere, ORGNR, ref, AndelKilde.PROSESS_PERIODISERING, 1L);
        var første = lagPeriode(bg, PERIODE_FOM, PERIODE_MELLOM);
        leggTilAndel(første, ORGNR, ref, AndelKilde.PROSESS_START, 1L);

        assertThat(mapTilkommet(bg, ORGNR, ref)).isFalse();
    }

    @Test
    void matcher_arbeidsgiver_og_referanse_eksakt_uten_null_som_wildcard() {
        var bg = lagBeregningsgrunnlag();
        var periode = lagPeriode(bg, PERIODE_FOM, null);
        var ref = InternArbeidsforholdRefDto.namedRef("første");
        var annenRef = InternArbeidsforholdRefDto.namedRef("andre");
        var annenArbeidsgiver = "999999999";
        leggTilAndel(periode, ORGNR, ref, AndelKilde.PROSESS_START, 1L);
        leggTilAndel(periode, ORGNR, annenRef, AndelKilde.PROSESS_PERIODISERING, 2L);
        leggTilAndel(periode, annenArbeidsgiver, ref, AndelKilde.PROSESS_PERIODISERING, 3L);
        leggTilAndel(periode, annenArbeidsgiver, InternArbeidsforholdRefDto.nullRef(), AndelKilde.PROSESS_START, 4L);

        assertThat(mapTilkommet(bg, ORGNR, ref)).isFalse();
        assertThat(mapTilkommet(bg, ORGNR, annenRef)).isTrue();
        assertThat(mapTilkommet(bg, annenArbeidsgiver, ref)).isTrue();
        assertThat(mapTilkommet(bg, ORGNR, null)).isTrue();
        assertThat(mapTilkommet(bg, ORGNR, InternArbeidsforholdRefDto.nullRef())).isTrue();
        assertThat(mapTilkommet(bg, annenArbeidsgiver, null)).isFalse();
        assertThat(mapTilkommet(bg, annenArbeidsgiver, InternArbeidsforholdRefDto.nullRef())).isFalse();
    }

    @Test
    void manglende_beregningsgrunnlag_eller_perioder_gir_false() {
        var andel = lagRefusjonsandel(ORGNR, null);
        var fordeling = new FordelingGrunnlag(List.of(andel));

        assertThat(guiTjeneste.lagFordelingsgrunnlagDto(fordeling, Optional.empty()).refusjonsandeler())
            .extracting(RefusjonsandelDto::erTilkommetArbeidsforhold).containsExactly(false);
        assertThat(mapTilkommet(lagBeregningsgrunnlag(), ORGNR, null)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(RefusjonKilde.class)
    void endret_im_periode_eller_overstyrt_beløp_gjør_ikke_eksisterende_andel_tilkommet(RefusjonKilde kilde) {
        var bg = lagBeregningsgrunnlag();
        var periode = lagPeriode(bg, PERIODE_FOM, null);
        var ref = InternArbeidsforholdRefDto.namedRef("eksisterende");
        var andel = leggTilAndel(periode, ORGNR, ref, AndelKilde.PROSESS_START, 1L);
        BeregningsgrunnlagPrStatusOgAndelDto.Builder.oppdatere(andel).medOverstyrtPrÅr(Beløp.fra(500000)).build(periode);
        var refusjon = new Refusjonsandel(Arbeidsgiver.virksomhet(ORGNR), ref, kilde,
            kilde == RefusjonKilde.INNTEKTSMELDING ? new JournalpostId("ny-journalpost") : null,
            List.of(new Refusjonsperiode(Intervall.fraOgMed(PERIODE_TOM.plusDays(1)), Beløp.fra(2000), RefusjonUtfall.INNVILGET, null)));

        var resultat = guiTjeneste.lagFordelingsgrunnlagDto(new FordelingGrunnlag(List.of(refusjon)), Optional.of(bg));

        assertThat(resultat.refusjonsandeler().getFirst().erTilkommetArbeidsforhold()).isFalse();
        assertThat(resultat.refusjonsandeler().getFirst().refusjonsperioder().getFirst().fom()).isEqualTo(PERIODE_TOM.plusDays(1));
    }

    private boolean mapTilkommet(BeregningsgrunnlagDto bg, String orgnr, InternArbeidsforholdRefDto ref) {
        return guiTjeneste.lagFordelingsgrunnlagDto(new FordelingGrunnlag(List.of(lagRefusjonsandel(orgnr, ref))), Optional.of(bg))
            .refusjonsandeler().getFirst().erTilkommetArbeidsforhold();
    }

    private static Refusjonsandel lagRefusjonsandel(String orgnr, InternArbeidsforholdRefDto ref) {
        return new Refusjonsandel(Arbeidsgiver.virksomhet(orgnr), ref, RefusjonKilde.SAKSBEHANDLER, null, List.of());
    }

    private static BeregningsgrunnlagDto lagBeregningsgrunnlag() {
        return BeregningsgrunnlagDto.builder().medSkjæringstidspunkt(PERIODE_FOM).build();
    }

    private static BeregningsgrunnlagPeriodeDto lagPeriode(BeregningsgrunnlagDto bg, LocalDate fom, LocalDate tom) {
        return BeregningsgrunnlagPeriodeDto.ny().medBeregningsgrunnlagPeriode(fom, tom).build(bg);
    }

    private static BeregningsgrunnlagPrStatusOgAndelDto leggTilAndel(BeregningsgrunnlagPeriodeDto periode, String orgnr,
        InternArbeidsforholdRefDto ref, AndelKilde kilde, Long andelsnr) {
        return BeregningsgrunnlagPrStatusOgAndelDto.ny().medAndelsnr(andelsnr)
            .medAktivitetStatus(AktivitetStatus.ARBEIDSTAKER).medInntektskategori(Inntektskategori.ARBEIDSTAKER)
            .medKilde(kilde).medBGAndelArbeidsforhold(BGAndelArbeidsforholdDto.builder()
                .medArbeidsgiver(Arbeidsgiver.virksomhet(orgnr)).medArbeidsforholdRef(ref))
            .build(periode);
    }
}
