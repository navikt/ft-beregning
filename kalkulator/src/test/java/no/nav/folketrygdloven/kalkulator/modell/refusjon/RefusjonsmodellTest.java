package no.nav.folketrygdloven.kalkulator.modell.refusjon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import no.nav.folketrygdloven.kalkulator.modell.typer.Arbeidsgiver;
import no.nav.folketrygdloven.kalkulator.modell.typer.Beløp;
import no.nav.folketrygdloven.kalkulator.modell.typer.InternArbeidsforholdRefDto;
import no.nav.folketrygdloven.kalkulator.tid.Intervall;
import no.nav.folketrygdloven.kalkulus.felles.JournalpostId;
import no.nav.folketrygdloven.kalkulus.kodeverk.RefusjonKilde;
import no.nav.folketrygdloven.kalkulus.kodeverk.RefusjonUtfall;
import no.nav.folketrygdloven.kalkulus.kodeverk.RefusjonUtfallÅrsak;
import no.nav.folketrygdloven.kalkulus.typer.AktørId;

class RefusjonsmodellTest {

    private static final Arbeidsgiver ARBEIDSGIVER = Arbeidsgiver.virksomhet("123456789");
    private static final Arbeidsgiver ANNEN_ARBEIDSGIVER = Arbeidsgiver.virksomhet("987654321");
    private static final JournalpostId JOURNALPOST = new JournalpostId("JP-1");
    private static final JournalpostId ANNEN_JOURNALPOST = new JournalpostId("JP-2");

    @Test
    void periode_bevarer_verdier_ved_kopiering() {
        var periode = Intervall.fraOgMedTilOgMed(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));
        var refusjonPrMnd = Beløp.fra(new BigDecimal("1234.56"));
        var original = new Refusjonsperiode(periode, refusjonPrMnd, RefusjonUtfall.REDUSERT,
                RefusjonUtfallÅrsak.ALLEREDE_DIREKTE_UTBETALT);
        var kopi = new Refusjonsperiode(original.periode(), original.refusjonPrMnd(), original.utfall(),
                original.utfallÅrsak());

        assertThat(original.periode()).isEqualTo(periode);
        assertThat(original.refusjonPrMnd()).isEqualByComparingTo(refusjonPrMnd);
        assertThat(original.refusjonPrMnd().verdi()).isEqualByComparingTo("1234.56");
        assertThat(original.utfall()).isEqualTo(RefusjonUtfall.REDUSERT);
        assertThat(original.utfallÅrsak()).isEqualTo(RefusjonUtfallÅrsak.ALLEREDE_DIREKTE_UTBETALT);
        assertThat(kopi.periode()).isEqualTo(periode);
        assertThat(kopi.refusjonPrMnd()).isEqualByComparingTo(refusjonPrMnd);
        assertThat(kopi.utfall()).isEqualTo(RefusjonUtfall.REDUSERT);
        assertThat(kopi.utfallÅrsak()).isEqualTo(RefusjonUtfallÅrsak.ALLEREDE_DIREKTE_UTBETALT);
    }

    @Test
    void toString_viser_perioder_rekursivt_uten_sensitive_felter() {
        var førstePeriode = new Refusjonsperiode(
                Intervall.fraOgMedTilOgMed(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31)),
                Beløp.fra(new BigDecimal("1234.56")), RefusjonUtfall.REDUSERT,
                RefusjonUtfallÅrsak.ALLEREDE_DIREKTE_UTBETALT);
        var andrePeriode = new Refusjonsperiode(
                Intervall.fraOgMedTilOgMed(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28)),
                Beløp.fra(new BigDecimal("4321.09")), RefusjonUtfall.INNVILGET,
                RefusjonUtfallÅrsak.UTMELDT);
        var tredjePeriode = new Refusjonsperiode(
                Intervall.fraOgMedTilOgMed(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31)),
                Beløp.fra(new BigDecimal("9876.54")), RefusjonUtfall.AVSLÅTT,
                RefusjonUtfallÅrsak.IKKE_INNENFOR_FRIST);
        var virksomhetsref = InternArbeidsforholdRefDto.namedRef("SENSITIV-REF-1");
        var personref = InternArbeidsforholdRefDto.namedRef("SENSITIV-REF-2");
        var virksomhetsandel = new Refusjonsandel(ARBEIDSGIVER, virksomhetsref, RefusjonKilde.SAKSBEHANDLER, null,
                List.of(førstePeriode, andrePeriode));
        var personandel = new Refusjonsandel(Arbeidsgiver.person(new AktørId("1111111111111")), personref,
                RefusjonKilde.INNTEKTSMELDING, new JournalpostId("SENSITIV-JOURNALPOST"),
                List.of(tredjePeriode, andrePeriode));
        var grunnlag = new FordelingGrunnlag(List.of(virksomhetsandel, personandel));

        var førstePeriodeTekst = "RefusjonsperiodeDto[periode="
                + Intervall.fraOgMedTilOgMed(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31))
                + ", utfall=REDUSERT, utfallÅrsak=ALLEREDE_DIREKTE_UTBETALT]";
        var andrePeriodeTekst = "RefusjonsperiodeDto[periode="
                + Intervall.fraOgMedTilOgMed(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28))
                + ", utfall=INNVILGET, utfallÅrsak=UTMELDT]";
        var tredjePeriodeTekst = "RefusjonsperiodeDto[periode="
                + Intervall.fraOgMedTilOgMed(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31))
                + ", utfall=AVSLÅTT, utfallÅrsak=IKKE_INNENFOR_FRIST]";
        var virksomhetsandelTekst = "RefusjonsandelDto[kilde=SAKSBEHANDLER, refusjonsperioder=["
                + førstePeriodeTekst + ", " + andrePeriodeTekst + "]]";
        var personandelTekst = "RefusjonsandelDto[kilde=INNTEKTSMELDING, refusjonsperioder=["
                + tredjePeriodeTekst + ", " + andrePeriodeTekst + "]]";

        assertThat(førstePeriode).hasToString(førstePeriodeTekst);
        assertThat(andrePeriode).hasToString(andrePeriodeTekst);
        assertThat(tredjePeriode).hasToString(tredjePeriodeTekst);
        assertThat(virksomhetsandel).hasToString(virksomhetsandelTekst);
        assertThat(personandel).hasToString(personandelTekst);
        assertThat(grunnlag)
                .hasToString("FordelingGrunnlagDto[refusjonsandeler=[" + virksomhetsandelTekst + ", " + personandelTekst + "]]");

        var utdata = List.of(førstePeriode.toString(), andrePeriode.toString(), tredjePeriode.toString(), virksomhetsandel.toString(),
                personandel.toString(), grunnlag.toString());
        var sensitiveVerdier = List.of("123456789", "1111111111111", virksomhetsref.getUUIDReferanse().toString(),
                personref.getUUIDReferanse().toString(), "SENSITIV-JOURNALPOST", "1234.56", "4321.09", "9876.54",
                "SENSITIV FRITEKST 1", "SENSITIV FRITEKST 2", "SENSITIV FRITEKST 3");
        for (var tekst : utdata) {
            assertThat(tekst).doesNotContain(sensitiveVerdier.toArray(String[]::new));
        }
    }

    @Test
    void grunnlagsconstructor_tar_uforanderlig_snapshot_av_liste() {
        var andeler = new ArrayList<Refusjonsandel>();

        var grunnlag = new FordelingGrunnlag(andeler);
        andeler.add(null);

        var refusjonsandeler = grunnlag.refusjonsandeler();
        assertThat(refusjonsandeler).isEmpty();
        assertThatThrownBy(refusjonsandeler::clear).isInstanceOf(UnsupportedOperationException.class);
    }

    @Nested
    class AndelOgGrunnlag {

        @Test
        void journalpostkrav_for_kildene() {
            var inntektsmelding = lagRefusjonsandel("A-1", RefusjonKilde.INNTEKTSMELDING, JOURNALPOST);
            var saksbehandler = lagRefusjonsandel("A-1", RefusjonKilde.SAKSBEHANDLER, null);

            assertThat(inntektsmelding.journalpostId()).isEqualTo(JOURNALPOST);
            assertThat(saksbehandler.journalpostId()).isNull();
            assertThatThrownBy(() -> lagRefusjonsandel("A-1", RefusjonKilde.INNTEKTSMELDING, null))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Journalpost er påkrevd for kilde INNTEKTSMELDING.");
            assertThatThrownBy(() -> lagRefusjonsandel("A-1", RefusjonKilde.SAKSBEHANDLER, JOURNALPOST))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Journalpost er ikke tillatt for kilde SAKSBEHANDLER.");
        }

        @Test
        void samme_arbeidsgiver_og_arbeidsforhold_med_ulike_kilder_godtas() {
            var inntektsmelding = lagRefusjonsandel("A-1", RefusjonKilde.INNTEKTSMELDING, JOURNALPOST);
            var saksbehandler = lagRefusjonsandel("A-1", RefusjonKilde.SAKSBEHANDLER, null);

            var grunnlag = new FordelingGrunnlag(List.of(inntektsmelding, saksbehandler));

            assertThat(grunnlag.refusjonsandeler()).containsExactly(inntektsmelding, saksbehandler);
        }

        @Test
        void gjeldende_andeler_prioriterer_saksbehandler_andeler_for_samme_arbeidsforhold() {
            var overstyrtInntektsmelding = lagRefusjonsandel("A-1", RefusjonKilde.INNTEKTSMELDING, JOURNALPOST);
            var annenArbeidsgiver = lagRefusjonsandel(ANNEN_ARBEIDSGIVER, "A-1", RefusjonKilde.INNTEKTSMELDING, ANNEN_JOURNALPOST);
            var saksbehandler = lagRefusjonsandel("A-1", RefusjonKilde.SAKSBEHANDLER, null);
            var annetArbeidsforhold = lagRefusjonsandel("A-2", RefusjonKilde.INNTEKTSMELDING, JOURNALPOST);
            var ekstraSaksbehandler = lagRefusjonsandel("A-3", RefusjonKilde.SAKSBEHANDLER, null);
            var grunnlag = new FordelingGrunnlag(List.of(
                    overstyrtInntektsmelding, annenArbeidsgiver, saksbehandler, annetArbeidsforhold, ekstraSaksbehandler));

            var gjeldendeAndeler = grunnlag.hentGjeldendeAndeler();

            assertThat(gjeldendeAndeler)
                    .containsExactly(saksbehandler, ekstraSaksbehandler, annenArbeidsgiver, annetArbeidsforhold);
        }

        @Test
        void samme_triple_avvises_også_når_journalpostene_er_ulike() {
            var inntektsmelding = lagRefusjonsandel("A-1", RefusjonKilde.INNTEKTSMELDING, JOURNALPOST);
            var saksbehandler = lagRefusjonsandel("A-1", RefusjonKilde.SAKSBEHANDLER, null);
            var inntektsmeldingsandeler = List.of(inntektsmelding, lagRefusjonsandel("A-1", RefusjonKilde.INNTEKTSMELDING, ANNEN_JOURNALPOST));
            var saksbehandlerandeler = List.of(saksbehandler, lagRefusjonsandel("A-1", RefusjonKilde.SAKSBEHANDLER, null));

            assertThatThrownBy(() -> new FordelingGrunnlag(inntektsmeldingsandeler))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Flere refusjonsandeler med samme arbeidsgiver, arbeidsforholdsreferanse og kilde.");
            assertThatThrownBy(() -> new FordelingGrunnlag(saksbehandlerandeler))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Flere refusjonsandeler med samme arbeidsgiver, arbeidsforholdsreferanse og kilde.");
        }

        @Test
        void like_referanseverdier_i_ulike_objekter_regnes_som_duplikater() {
            var førsteRef = InternArbeidsforholdRefDto.namedRef("A-1");
            var andreRef = InternArbeidsforholdRefDto.ref(førsteRef.getUUIDReferanse());
            var førsteAndel = new Refusjonsandel(ARBEIDSGIVER, førsteRef, RefusjonKilde.SAKSBEHANDLER, null, List.of(lagStandardPeriode()));
            var andreAndel = new Refusjonsandel(ARBEIDSGIVER, andreRef, RefusjonKilde.SAKSBEHANDLER, null, List.of(lagStandardPeriode()));
            var andeler = List.of(førsteAndel, andreAndel);

            assertThatThrownBy(() -> new FordelingGrunnlag(andeler))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Flere refusjonsandeler med samme arbeidsgiver, arbeidsforholdsreferanse og kilde.");
        }

        @Test
        void nullreferanse_er_en_egen_nøkkel_ikke_et_vilkårlig_arbeidsforhold() {
            var utenSpesifiktArbeidsforhold = new Refusjonsandel(ARBEIDSGIVER, InternArbeidsforholdRefDto.nullRef(),
                    RefusjonKilde.SAKSBEHANDLER, null, List.of(lagStandardPeriode()));
            var spesifiktArbeidsforhold = lagRefusjonsandel("A-1", RefusjonKilde.SAKSBEHANDLER, null);
            var grunnlag = new FordelingGrunnlag(List.of(utenSpesifiktArbeidsforhold, spesifiktArbeidsforhold));
            var duplikateAndeler = List.of(utenSpesifiktArbeidsforhold, utenSpesifiktArbeidsforhold);

            assertThat(grunnlag.refusjonsandeler()).containsExactly(utenSpesifiktArbeidsforhold, spesifiktArbeidsforhold);
            assertThatThrownBy(() -> new FordelingGrunnlag(duplikateAndeler))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Flere refusjonsandeler med samme arbeidsgiver, arbeidsforholdsreferanse og kilde.");
        }

        @Test
        void ulike_arbeidsgivere_og_arbeidsforhold_godtas() {
            var sammeArbeidsforholdUlikArbeidsgiver = new FordelingGrunnlag(List.of(
                    lagRefusjonsandel(ARBEIDSGIVER, "A-1", RefusjonKilde.SAKSBEHANDLER, null),
                    lagRefusjonsandel(ANNEN_ARBEIDSGIVER, "A-1", RefusjonKilde.SAKSBEHANDLER, null)));
            var sammeArbeidsgiverUliktArbeidsforhold = new FordelingGrunnlag(List.of(
                    lagRefusjonsandel(ARBEIDSGIVER, "A-1", RefusjonKilde.SAKSBEHANDLER, null),
                    lagRefusjonsandel(ARBEIDSGIVER, "A-2", RefusjonKilde.SAKSBEHANDLER, null)));

            assertThat(sammeArbeidsforholdUlikArbeidsgiver.refusjonsandeler()).hasSize(2);
            assertThat(sammeArbeidsgiverUliktArbeidsforhold.refusjonsandeler()).hasSize(2);
        }

        @Test
        void aggregat_og_kopiering_bevarer_perioder_og_snapshot_av_lister() {
            var januar = periode("2026-01-01", "2026-01-31", "1234.56");
            var februar = periode("2026-02-01", "2026-02-28", "4321.09");
            var perioder = new ArrayList<>(List.of(januar));
            var andel = new Refusjonsandel(ARBEIDSGIVER, InternArbeidsforholdRefDto.namedRef("A-1"),
                    RefusjonKilde.INNTEKTSMELDING, JOURNALPOST, perioder);
            var andeler = new ArrayList<>(List.of(andel));
            var grunnlag = new FordelingGrunnlag(andeler);
            var kopiertAndel = new Refusjonsandel(andel.arbeidsgiver(), andel.arbeidsforholdRef(), andel.kilde(),
                    andel.journalpostId(), andel.refusjonsperioder());
            var kopi = new FordelingGrunnlag(grunnlag.refusjonsandeler());

            perioder.add(februar);
            andeler.clear();

            assertThat(andel.arbeidsforholdRef()).isEqualTo(InternArbeidsforholdRefDto.namedRef("A-1"));
            assertThat(kopiertAndel.arbeidsforholdRef()).isEqualTo(andel.arbeidsforholdRef());
            assertThat(andel.kilde()).isEqualTo(RefusjonKilde.INNTEKTSMELDING);
            assertThat(andel.journalpostId()).isEqualTo(JOURNALPOST);
            assertThat(andel.refusjonsperioder()).containsExactly(januar);
            assertThat(januar.refusjonPrMnd()).isEqualByComparingTo(Beløp.fra(new BigDecimal("1234.56")));
            assertThat(februar.refusjonPrMnd()).isEqualByComparingTo(Beløp.fra(new BigDecimal("4321.09")));
            assertThat(grunnlag.refusjonsandeler()).containsExactly(andel);
            assertThat(kopi.refusjonsandeler()).containsExactly(andel);
            var refusjonsandeler = grunnlag.refusjonsandeler();
            var refusjonsperioder = andel.refusjonsperioder();
            assertThatThrownBy(refusjonsandeler::clear).isInstanceOf(UnsupportedOperationException.class);
            assertThatThrownBy(refusjonsperioder::clear).isInstanceOf(UnsupportedOperationException.class);
        }

        private Refusjonsandel lagRefusjonsandel(String referanseSeed, RefusjonKilde kilde, JournalpostId journalpostId) {
            return lagRefusjonsandel(ARBEIDSGIVER, referanseSeed, kilde, journalpostId);
        }

        private Refusjonsandel lagRefusjonsandel(Arbeidsgiver arbeidsgiver, String referanseSeed, RefusjonKilde kilde,
                                     JournalpostId journalpostId) {
            return new Refusjonsandel(arbeidsgiver, InternArbeidsforholdRefDto.namedRef(referanseSeed), kilde,
                    journalpostId, List.of(lagStandardPeriode()));
        }

        private Refusjonsperiode lagStandardPeriode() {
            return new Refusjonsperiode(
                    Intervall.fraOgMedTilOgMed(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31)),
                    Beløp.ZERO, RefusjonUtfall.INNVILGET, null);
        }

        private Refusjonsperiode periode(String fom, String tom, String refusjonPrMnd) {
            return new Refusjonsperiode(Intervall.fraOgMedTilOgMed(LocalDate.parse(fom), LocalDate.parse(tom)),
                    Beløp.fra(new BigDecimal(refusjonPrMnd)), RefusjonUtfall.INNVILGET, RefusjonUtfallÅrsak.UTMELDT);
        }

    }
}
